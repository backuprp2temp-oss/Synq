use std::time::Duration;

use anyhow::Result;
use async_trait::async_trait;
use lyrics::catalog;
use music::{Lyrics, LyricsHit, LyricsLine, LyricsProvider, LyricsQuery, Voice};
use serde_json::{Value, json};
use ytmusic::{Client, YtMusic, nav::Nav as _, parse::find_renderers};

const SOURCE: &str = "YouTube Music";
const BROWSE_URL: &str = "https://music.youtube.com/youtubei/v1/browse";
const ANDROID_MUSIC_VERSION: &str = "7.27.52";
const ANDROID_MUSIC_UA: &str =
    "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 14)";
const ANDROID_SDK_VERSION: u32 = 34;
const TIMED_TIMEOUT: Duration = Duration::from_secs(5);

/// Public lyrics lookup has its own guest client and does not need a playback account.
pub struct YouTubeLyrics {
    api: YtMusic,
    http: reqwest::Client,
}

impl YouTubeLyrics {
    pub fn new() -> Self {
        Self {
            api: YtMusic::anonymous(),
            http: music::tls::client(),
        }
    }

    async fn sheet(&self, id: &str) -> Result<Option<Lyrics>> {
        let next = self
            .api
            .execute(
                "next",
                Client::Music,
                json!({
                    "videoId": id,
                    "playlistId": format!("RDAMVM{id}"),
                    "enablePersistentPlaylistPanel": true,
                }),
            )
            .await?;
        let Some(browse) = browse_id(&next) else {
            return Ok(None);
        };
        // Ask the Android Music client first because WEB_REMIX only serves plain text sheets.
        let mut fallback = None;
        match self.timed_sheet(browse).await {
            Ok(Some(sheet)) if sheet.synced() => return Ok(Some(sheet)),
            Ok(other) => fallback = other,
            Err(err) => log::debug!("youtube lyrics: android browse failed for {id}: {err}"),
        }
        if fallback.is_some() {
            return Ok(fallback);
        }
        let response = self
            .api
            .execute("browse", Client::Music, json!({"browseId": browse}))
            .await?;
        Ok(parse_lyrics(&response))
    }

    async fn timed_sheet(&self, browse: &str) -> Result<Option<Lyrics>> {
        let body = json!({
            "context": {
                "client": {
                    "clientName": "ANDROID_MUSIC",
                    "clientVersion": ANDROID_MUSIC_VERSION,
                    "androidSdkVersion": ANDROID_SDK_VERSION,
                    "hl": "en",
                    "gl": "US",
                }
            },
            "browseId": browse,
        });
        let response: Value = self
            .http
            .post(BROWSE_URL)
            .header(reqwest::header::USER_AGENT, ANDROID_MUSIC_UA)
            .timeout(TIMED_TIMEOUT)
            .json(&body)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;
        Ok(parse_lyrics(&response))
    }
}

impl Default for YouTubeLyrics {
    fn default() -> Self {
        Self::new()
    }
}

#[async_trait]
impl LyricsProvider for YouTubeLyrics {
    fn name(&self) -> &'static str {
        SOURCE
    }

    async fn search(&self, query: &LyricsQuery) -> Result<Vec<LyricsHit>> {
        if let Some(id) = query.id_for("youtube")
            && let Some(sheet) = self.sheet(id).await?
        {
            return Ok(vec![catalog::hit(SOURCE, query, sheet)]);
        }
        // On Android, YouTube's `POST /youtubei/v1/search` frequently 403s or drops TLS sockets,
        // so fall back to the other lyrics sources instead of stalling the lookup on a search.
        #[cfg(feature = "android")]
        {
            Ok(Vec::new())
        }
        #[cfg(not(feature = "android"))]
        {
            // Videos can lack lyrics even when the corresponding album recording has them. The
            // search goes out signed out so it stays out of the account's search history.
            let tracks = self
                .api
                .search_songs_with(&format!("{} {}", query.title, query.artist), false)
                .await?
                .into_iter()
                .map(super::wire::track)
                .collect();
            let mut hits = Vec::new();
            for (id, mut hit) in catalog::candidates(SOURCE, query, tracks) {
                if query.id_for("youtube") == Some(id.as_str()) {
                    continue;
                }
                if let Some(sheet) = self.sheet(&id).await? {
                    hit.lyrics = sheet;
                    hits.push(hit);
                }
            }
            Ok(hits)
        }
    }
}

fn browse_id(next: &Value) -> Option<&str> {
    find_renderers(next, "browseEndpoint")
        .into_iter()
        .find_map(|endpoint| {
            let kind = endpoint.str_at(&[
                "browseEndpointContextSupportedConfigs",
                "browseEndpointContextMusicConfig",
                "pageType",
            ]);
            let id = endpoint.str_at(&["browseId"])?;
            (kind == Some("MUSIC_PAGE_TYPE_TRACK_LYRICS") || id.starts_with("MPLYt")).then_some(id)
        })
}

/// Parses synced `timedLyricsData` when cue ranges are present, otherwise falls back to plain
/// text from `timedLyricsData` or `musicDescriptionShelfRenderer`.
fn parse_lyrics(response: &Value) -> Option<Lyrics> {
    if let Some(sheet) = find_timed_lyrics(response).and_then(parse_timed_array) {
        return Some(sheet);
    }
    find_renderers(response, "musicDescriptionShelfRenderer")
        .into_iter()
        .filter_map(|shelf| shelf.run_text(&["description"]))
        .find(|text| !text.trim().is_empty())
        .map(lyrics::plain)
}

fn find_timed_lyrics(value: &Value) -> Option<&[Value]> {
    match value {
        Value::Object(map) => {
            if let Some(items) = map.get("timedLyricsData").and_then(Value::as_array) {
                return Some(items.as_slice());
            }
            map.values().find_map(find_timed_lyrics)
        }
        Value::Array(items) => items.iter().find_map(find_timed_lyrics),
        _ => None,
    }
}

fn parse_timed_array(items: &[Value]) -> Option<Lyrics> {
    let mut synced = Vec::new();
    let mut plain = Vec::new();

    for item in items {
        let text = item
            .get("lyricLine")
            .and_then(Value::as_str)
            .map(str::trim_end)
            .unwrap_or_default();
        if !text.trim().is_empty() {
            plain.push(text.to_owned());
        }
        let Some(cue) = item.get("cueRange") else {
            continue;
        };
        let Some(start_ms) = cue.get("startTimeMilliseconds").and_then(millis) else {
            continue;
        };
        let end_ms = cue.get("endTimeMilliseconds").and_then(millis);
        if text.trim().is_empty() {
            continue;
        }
        synced.push(LyricsLine {
            start: Duration::from_millis(start_ms),
            end: end_ms.map(Duration::from_millis),
            text: text.to_owned(),
            romanized: None,
            words: None,
            secondary: Vec::new(),
            voice: Voice::Lead,
        });
    }

    if !synced.is_empty() {
        synced.sort_by_key(|line| line.start);
        return Some(Lyrics::Synced {
            lines: synced.into(),
        });
    }
    if plain.is_empty() {
        None
    } else {
        Some(lyrics::plain(plain.join("\n")))
    }
}

fn millis(value: &Value) -> Option<u64> {
    value
        .as_u64()
        .or_else(|| value.as_str().and_then(|raw| raw.parse::<u64>().ok()))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_synced_timed_lyrics_data() {
        let response = json!({
            "contents": {
                "elementRenderer": {
                    "model": {
                        "timedLyricsModel": {
                            "lyricsData": {
                                "timedLyricsData": [
                                    {
                                        "lyricLine": "♪",
                                        "cueRange": {
                                            "startTimeMilliseconds": "0",
                                            "endTimeMilliseconds": "13540"
                                        }
                                    },
                                    {
                                        "lyricLine": "Yeah",
                                        "cueRange": {
                                            "startTimeMilliseconds": "13540",
                                            "endTimeMilliseconds": "16260"
                                        }
                                    },
                                    {
                                        "lyricLine": "I've been tryna call",
                                        "cueRange": {
                                            "startTimeMilliseconds": 27370,
                                            "endTimeMilliseconds": 30200
                                        }
                                    }
                                ]
                            }
                        }
                    }
                }
            }
        });

        let parsed = parse_lyrics(&response).expect("synced lyrics should parse");
        match parsed {
            Lyrics::Synced { lines } => {
                assert_eq!(lines.len(), 3);
                assert_eq!(lines[0].text, "♪");
                assert_eq!(lines[0].start, Duration::from_millis(0));
                assert_eq!(lines[0].end, Some(Duration::from_millis(13540)));
                assert_eq!(lines[2].text, "I've been tryna call");
                assert_eq!(lines[2].start, Duration::from_millis(27370));
            }
            Lyrics::Plain { .. } => panic!("expected synced lyrics"),
        }
    }

    #[test]
    fn falls_back_to_plain_when_timed_lyrics_lack_cue_ranges() {
        let response = json!({
            "timedLyricsData": [
                { "lyricLine": "First line" },
                { "lyricLine": "Second line" }
            ]
        });

        let parsed = parse_lyrics(&response).expect("plain lyrics should parse");
        match parsed {
            Lyrics::Plain { text, .. } => {
                assert_eq!(text, "First line\nSecond line");
            }
            Lyrics::Synced { .. } => panic!("expected plain lyrics"),
        }
    }

    #[test]
    fn falls_back_to_description_shelf_renderer() {
        let response = json!({
            "contents": {
                "sectionListRenderer": {
                    "contents": [{
                        "musicDescriptionShelfRenderer": {
                            "description": {
                                "runs": [{ "text": "Line one\nLine two" }]
                            }
                        }
                    }]
                }
            }
        });

        let parsed = parse_lyrics(&response).expect("description shelf should parse");
        match parsed {
            Lyrics::Plain { text, .. } => {
                assert_eq!(text, "Line one\nLine two");
            }
            Lyrics::Synced { .. } => panic!("expected plain lyrics"),
        }
    }

    #[test]
    fn returns_none_when_no_lyrics_exist() {
        assert!(parse_lyrics(&json!({"timedLyricsData": []})).is_none());
        assert!(parse_lyrics(&json!({})).is_none());
    }
}
