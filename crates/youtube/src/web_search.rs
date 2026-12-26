//! Single-request fallback search over `https://music.youtube.com/search?q=...`.
//!
//! YouTube Music's `POST /youtubei/v1/search` endpoint frequently returns 403 or closes the TLS
//! socket without `close_notify` for unauthenticated clients. The public search page returns the
//! same `musicCardShelfRenderer` and `musicResponsiveListItemRenderer` JSON inside `initialData`,
//! covering top result songs, tracks, videos, albums, artists, and playlists in one HTTP GET.

use std::collections::HashSet;
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

use anyhow::{Context as _, Result};
use music::{Album, Found, Playlist, SavedArtist, Track};
use serde_json::Value;
use ytmusic::nav::Nav as _;
use ytmusic::parse;

/// Maximum time allowed for one web search page fetch.
const FETCH_TIMEOUT: Duration = Duration::from_secs(12);

/// Short TTL cache so typing and submitting the same query reuses one HTTP GET.
const CACHE_TTL: Duration = Duration::from_secs(15);

/// Browser User-Agent matching what YouTube Music serves full `initialData` for.
const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

#[derive(Clone, Default)]
struct CachedResults {
    tracks: Vec<Track>,
    albums: Vec<Album>,
    playlists: Vec<Playlist>,
    artists: Vec<SavedArtist>,
}

impl CachedResults {
    fn is_empty(&self) -> bool {
        self.tracks.is_empty()
            && self.albums.is_empty()
            && self.playlists.is_empty()
            && self.artists.is_empty()
    }

    fn into_found(self) -> Found {
        Found {
            tracks: Ok(self.tracks),
            albums: Ok(self.albums),
            playlists: Ok(self.playlists),
            artists: Ok(self.artists),
            mixed: None,
        }
    }
}

fn cache() -> &'static Mutex<Option<(String, Instant, CachedResults)>> {
    static CACHE: OnceLock<Mutex<Option<(String, Instant, CachedResults)>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(None))
}

/// Fetches and parses YouTube Music search results for `query` from the public search page.
pub(crate) async fn search(query: &str) -> Result<Found> {
    let key = query.trim().to_ascii_lowercase();
    if key.is_empty() {
        return Ok(CachedResults::default().into_found());
    }
    if let Ok(guard) = cache().lock()
        && let Some((cached_key, at, results)) = guard.as_ref()
        && cached_key == &key
        && at.elapsed() < CACHE_TTL
    {
        return Ok(results.clone().into_found());
    }

    let url = format!("https://music.youtube.com/search?q={}", encode_query(query));
    let response = tokio::time::timeout(
        FETCH_TIMEOUT,
        music::tls::client()
            .get(&url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .send(),
    )
    .await
    .context("youtube music web search timed out")?
    .context("cannot reach youtube music web search")?;

    let status = response.status();
    anyhow::ensure!(
        status.is_success(),
        "youtube music web search returned status {status}"
    );
    let html = tokio::time::timeout(FETCH_TIMEOUT, response.text())
        .await
        .context("youtube music web search body timed out")?
        .context("cannot read youtube music web search page")?;

    let data = extract_initial_data(&html)
        .context("youtube music web search page carried no initialData")?;
    let results = parse_results(&data);
    if !results.is_empty()
        && let Ok(mut guard) = cache().lock()
    {
        *guard = Some((key, Instant::now(), results.clone()));
    }
    Ok(results.into_found())
}

/// Extracts and decodes the `initialData.push({ path: '\/search', data: '...' })` JSON object.
fn extract_initial_data(html: &str) -> Option<Value> {
    let marker = html.find(r"'\/search'")?;
    let after_path = &html[marker..];
    let data_key = after_path.find("data:")?;
    let after_key = after_path[data_key + "data:".len()..].trim_start();
    let rest = after_key.strip_prefix('\'')?;
    let unescaped = decode_js_single_quoted(rest)?;
    serde_json::from_str(&unescaped).ok()
}

/// Unescapes a JavaScript single-quoted string literal into UTF-8 text.
fn decode_js_single_quoted(input: &str) -> Option<String> {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len().min(512 * 1024));
    let mut i = 0;
    while i < bytes.len() {
        let b = bytes[i];
        if b == b'\'' {
            return String::from_utf8(out).ok();
        }
        if b != b'\\' {
            out.push(b);
            i += 1;
            continue;
        }
        i += 1;
        if i >= bytes.len() {
            return None;
        }
        match bytes[i] {
            b'x' if i + 2 < bytes.len() => {
                let hex = std::str::from_utf8(&bytes[i + 1..i + 3]).ok()?;
                let val = u8::from_str_radix(hex, 16).ok()?;
                out.push(val);
                i += 3;
            }
            b'\\' => {
                out.push(b'\\');
                i += 1;
            }
            b'\'' => {
                out.push(b'\'');
                i += 1;
            }
            b'"' => {
                out.push(b'"');
                i += 1;
            }
            b'/' => {
                out.push(b'/');
                i += 1;
            }
            b'n' => {
                out.push(b'\n');
                i += 1;
            }
            b'r' => {
                out.push(b'\r');
                i += 1;
            }
            b't' => {
                out.push(b'\t');
                i += 1;
            }
            other => {
                out.push(b'\\');
                out.push(other);
                i += 1;
            }
        }
    }
    None
}

/// Parses `musicCardShelfRenderer` and `itemSectionRenderer` items from `/search` `initialData`.
fn parse_results(data: &Value) -> CachedResults {
    let mut out = CachedResults::default();
    let mut seen_tracks = HashSet::new();
    let mut seen_albums = HashSet::new();
    let mut seen_artists = HashSet::new();
    let mut seen_playlists = HashSet::new();

    let Some(tabs) = data
        .at(&["contents", "tabbedSearchResultsRenderer", "tabs"])
        .and_then(Value::as_array)
    else {
        return out;
    };

    for tab in tabs {
        let Some(sections) = tab
            .at(&["tabRenderer", "content", "sectionListRenderer", "contents"])
            .and_then(Value::as_array)
        else {
            continue;
        };
        for section in sections {
            if let Some(card) = section.at(&["musicCardShelfRenderer"]) {
                parse_card_shelf(
                    card,
                    &mut out,
                    &mut seen_tracks,
                    &mut seen_albums,
                    &mut seen_artists,
                    &mut seen_playlists,
                );
            }
            if let Some(items) = section
                .at(&["itemSectionRenderer", "contents"])
                .and_then(Value::as_array)
            {
                for item in items {
                    if let Some(renderer) = item.at(&["musicResponsiveListItemRenderer"]) {
                        push_list_item(
                            renderer,
                            None,
                            &mut out,
                            &mut seen_tracks,
                            &mut seen_albums,
                            &mut seen_artists,
                            &mut seen_playlists,
                        );
                    }
                }
            }
            if let Some(items) = section
                .at(&["musicShelfRenderer", "contents"])
                .and_then(Value::as_array)
            {
                for item in items {
                    if let Some(renderer) = item.at(&["musicResponsiveListItemRenderer"]) {
                        push_list_item(
                            renderer,
                            None,
                            &mut out,
                            &mut seen_tracks,
                            &mut seen_albums,
                            &mut seen_artists,
                            &mut seen_playlists,
                        );
                    }
                }
            }
        }
    }

    out
}

fn parse_card_shelf(
    card: &Value,
    out: &mut CachedResults,
    seen_tracks: &mut HashSet<String>,
    seen_albums: &mut HashSet<String>,
    seen_artists: &mut HashSet<String>,
    seen_playlists: &mut HashSet<String>,
) {
    let title = card.run_text(&["title"]);
    let thumbs = parse::thumbnails(card);
    let cover = thumbs.last().map(|t| t.url.clone());
    let mut card_artist: Option<(String, Option<String>)> = None;

    if let Some(nav) = card.at(&["title", "runs", "0", "navigationEndpoint"]) {
        if let Some(browse_id) = nav.str_at(&["browseEndpoint", "browseId"]) {
            let page_type = nav
                .str_at(&[
                    "browseEndpoint",
                    "browseEndpointContextSupportedConfigs",
                    "browseEndpointContextMusicConfig",
                    "pageType",
                ])
                .unwrap_or_default();
            if page_type == "MUSIC_PAGE_TYPE_ARTIST"
                && browse_id.starts_with("UC")
                && let Some(name) = title.clone()
            {
                card_artist = Some((name.clone(), Some(browse_id.to_owned())));
                if seen_artists.insert(browse_id.to_owned()) {
                    out.artists.push(SavedArtist {
                        id: music::ItemId::provider(browse_id),
                        name,
                        cover,
                        added_at: None,
                    });
                }
            } else if page_type == "MUSIC_PAGE_TYPE_ALBUM"
                && let Some(name) = title.clone()
                && seen_albums.insert(browse_id.to_owned())
            {
                out.albums.push(Album {
                    id: music::ItemId::provider(browse_id),
                    name,
                    artists: subtitle_artist(card),
                    artist_refs: Vec::new(),
                    cover: cover.clone(),
                    cover_large: cover,
                    release_type: music::ReleaseType::Album,
                    year: 0,
                    track_count: 0,
                    release_date: None,
                    label: String::new(),
                    copyrights: Vec::new(),
                    added_at: None,
                });
            } else if page_type == "MUSIC_PAGE_TYPE_PLAYLIST"
                && let Some(name) = title.clone()
                && seen_playlists.insert(browse_id.to_owned())
            {
                let id = browse_id.strip_prefix("VL").unwrap_or(browse_id);
                out.playlists.push(Playlist {
                    revision: None,
                    id: music::ItemId::provider(id),
                    name,
                    owner: subtitle_artist(card),
                    owner_id: String::new(),
                    owned: false,
                    collaborative: false,
                    blend: false,
                    public: true,
                    cover,
                    cover_origin: music::CoverOrigin::Unknown,
                    track_count: 0,
                    modified_at: None,
                    read_only: false,
                });
            }
        } else if let Some(video_id) = nav.str_at(&["watchEndpoint", "videoId"])
            && let Some(name) = title
            && seen_tracks.insert(video_id.to_owned())
        {
            let artists = subtitle_artist(card);
            out.tracks.push(Track {
                id: Some(music::TrackId::Provider(video_id.to_owned())),
                name,
                playable: true,
                artists: artists.into(),
                cover: cover.map(Into::into),
                ..Track::default()
            });
        }
    }

    if let Some(contents) = card.at(&["contents"]).and_then(Value::as_array) {
        for item in contents {
            if let Some(renderer) = item.at(&["musicResponsiveListItemRenderer"]) {
                push_list_item(
                    renderer,
                    card_artist.as_ref(),
                    out,
                    seen_tracks,
                    seen_albums,
                    seen_artists,
                    seen_playlists,
                );
            }
        }
    }
}

fn push_list_item(
    renderer: &Value,
    card_artist: Option<&(String, Option<String>)>,
    out: &mut CachedResults,
    seen_tracks: &mut HashSet<String>,
    seen_albums: &mut HashSet<String>,
    seen_artists: &mut HashSet<String>,
    seen_playlists: &mut HashSet<String>,
) {
    let page_type = renderer
        .str_at(&[
            "navigationEndpoint",
            "browseEndpoint",
            "browseEndpointContextSupportedConfigs",
            "browseEndpointContextMusicConfig",
            "pageType",
        ])
        .unwrap_or_default();

    // Skip podcasts, episodes, and user profiles so results stay music-focused.
    if page_type == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
        || page_type == "MUSIC_PAGE_TYPE_USER_CHANNEL"
    {
        return;
    }

    match page_type {
        "MUSIC_PAGE_TYPE_ALBUM" => {
            if let Some(raw) = parse::list_item_album(renderer)
                && seen_albums.insert(raw.browse_id.clone())
            {
                out.albums.push(crate::wire::album(raw));
            }
        }
        "MUSIC_PAGE_TYPE_ARTIST" => {
            if let Some(artist) = crate::subscriptions::saved_artist(renderer)
                && seen_artists.insert(artist.id.to_string())
            {
                out.artists.push(artist);
            }
        }
        "MUSIC_PAGE_TYPE_PLAYLIST" => {
            if let Some(raw) = parse::list_item_playlist(renderer)
                && seen_playlists.insert(raw.id.clone())
            {
                out.playlists.push(crate::wire::playlist(raw, false, false));
            }
        }
        _ => {
            let subtitle = renderer
                .at(&[
                    "flexColumns",
                    "1",
                    "musicResponsiveListItemFlexColumnRenderer",
                    "text",
                ])
                .map(runs_text)
                .unwrap_or_default();
            if subtitle.starts_with("Episode") || subtitle.starts_with("Podcast") {
                return;
            }
            if let Some(raw) = parse::list_item_track(renderer)
                && let Some(video_id) = raw.video_id.as_deref()
                && seen_tracks.insert(video_id.to_owned())
            {
                let mut track = crate::wire::track(raw);
                if let Some((artist_name, artist_id)) = card_artist
                    && is_placeholder_artist(&track.artists)
                {
                    track.artists = artist_name.clone().into();
                    track.artist_refs = vec![music::ArtistRef {
                        name: artist_name.clone(),
                        id: artist_id.clone().map(music::ItemId::provider),
                        channel: false,
                    }]
                    .into();
                }
                out.tracks.push(track);
            }
        }
    }
}

fn is_placeholder_artist(value: &str) -> bool {
    let trimmed = value.trim();
    trimmed.is_empty()
        || trimmed.eq_ignore_ascii_case("song")
        || trimmed.eq_ignore_ascii_case("video")
        || trimmed.eq_ignore_ascii_case("single")
        || trimmed.eq_ignore_ascii_case("ep")
}

fn is_duration(value: &str) -> bool {
    let mut parts = value.split(':');
    let Some(first) = parts.next() else {
        return false;
    };
    let rest: Vec<&str> = parts.collect();
    !rest.is_empty()
        && rest.len() <= 2
        && !first.is_empty()
        && first.bytes().all(|b| b.is_ascii_digit())
        && rest
            .iter()
            .all(|part| part.len() == 2 && part.bytes().all(|b| b.is_ascii_digit()))
}

fn subtitle_artist(card: &Value) -> String {
    let Some(runs) = card.at(&["subtitle", "runs"]).and_then(Value::as_array) else {
        return String::new();
    };
    let mut parts = Vec::new();
    for run in runs {
        let Some(text) = run.get("text").and_then(Value::as_str) else {
            continue;
        };
        let trimmed = text.trim();
        if trimmed.is_empty()
            || trimmed == "•"
            || trimmed.eq_ignore_ascii_case("song")
            || trimmed.eq_ignore_ascii_case("video")
            || trimmed.eq_ignore_ascii_case("artist")
            || trimmed.eq_ignore_ascii_case("album")
            || trimmed.eq_ignore_ascii_case("single")
            || trimmed.eq_ignore_ascii_case("ep")
            || trimmed.eq_ignore_ascii_case("playlist")
            || trimmed.contains("views")
            || trimmed.contains("monthly audience")
            || trimmed.contains("songs")
            || is_duration(trimmed)
        {
            continue;
        }
        parts.push(trimmed);
    }
    parts.join(", ")
}

fn runs_text(node: &Value) -> String {
    node.get("runs")
        .and_then(Value::as_array)
        .map(|runs| {
            runs.iter()
                .filter_map(|run| run.get("text").and_then(Value::as_str))
                .collect::<String>()
        })
        .unwrap_or_default()
}

fn encode_query(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for byte in input.bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(byte as char);
            }
            b' ' => out.push('+'),
            other => {
                out.push('%');
                out.push(HEX[(other >> 4) as usize] as char);
                out.push(HEX[(other & 0x0F) as usize] as char);
            }
        }
    }
    out
}

const HEX: &[u8; 16] = b"0123456789ABCDEF";

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn decodes_js_escaped_initial_data_with_utf8() {
        let html = r#"<script>initialData.push({path: '\/search', data: '\x7b\x22title\x22:\x22Caf\xc3\xa9 \x26 Rock\x22,\x22ok\x22:true\x7d'});</script>"#;
        let parsed = extract_initial_data(html).expect("valid initialData");
        assert_eq!(parsed["title"], "Café & Rock");
        assert_eq!(parsed["ok"], true);
    }

    #[test]
    fn parses_card_shelf_and_filters_non_music_items() {
        let data = serde_json::json!({
            "contents": {
                "tabbedSearchResultsRenderer": {
                    "tabs": [{
                        "tabRenderer": {
                            "content": {
                                "sectionListRenderer": {
                                    "contents": [
                                        {
                                            "musicCardShelfRenderer": {
                                                "title": {
                                                    "runs": [{
                                                        "text": "Daft Punk",
                                                        "navigationEndpoint": {
                                                            "browseEndpoint": {
                                                                "browseId": "UCartist123",
                                                                "browseEndpointContextSupportedConfigs": {
                                                                    "browseEndpointContextMusicConfig": {
                                                                        "pageType": "MUSIC_PAGE_TYPE_ARTIST"
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }]
                                                },
                                                "subtitle": {
                                                    "runs": [{"text": "Artist"}, {"text": " • "}, {"text": "72M monthly audience"}]
                                                },
                                                "thumbnail": {
                                                    "musicThumbnailRenderer": {
                                                        "thumbnail": {"thumbnails": [{"url": "https://img/artist.jpg", "width": 120, "height": 120}]}
                                                    }
                                                },
                                                "contents": [{
                                                    "musicResponsiveListItemRenderer": {
                                                        "flexColumns": [
                                                            {
                                                                "musicResponsiveListItemFlexColumnRenderer": {
                                                                    "text": {
                                                                        "runs": [{
                                                                            "text": "Instant Crush",
                                                                            "navigationEndpoint": {
                                                                                "watchEndpoint": { "videoId": "vidTop1" }
                                                                            }
                                                                        }]
                                                                    }
                                                                }
                                                            },
                                                            {
                                                                "musicResponsiveListItemFlexColumnRenderer": {
                                                                    "text": {
                                                                        "runs": [{"text": "Song"}, {"text": " • "}, {"text": "5:38"}]
                                                                    }
                                                                }
                                                            }
                                                        ]
                                                    }
                                                }]
                                            }
                                        },
                                        {
                                            "itemSectionRenderer": {
                                                "contents": [{
                                                    "musicResponsiveListItemRenderer": {
                                                        "navigationEndpoint": {
                                                            "browseEndpoint": {
                                                                "browseId": "MPSPpod1",
                                                                "browseEndpointContextSupportedConfigs": {
                                                                    "browseEndpointContextMusicConfig": {
                                                                        "pageType": "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }]
                                            }
                                        },
                                        {
                                            "itemSectionRenderer": {
                                                "contents": [{
                                                    "musicResponsiveListItemRenderer": {
                                                        "flexColumns": [
                                                            {
                                                                "musicResponsiveListItemFlexColumnRenderer": {
                                                                    "text": {
                                                                        "runs": [{
                                                                            "text": "Get Lucky",
                                                                            "navigationEndpoint": {
                                                                                "watchEndpoint": { "videoId": "vid123" }
                                                                            }
                                                                        }]
                                                                    }
                                                                }
                                                            },
                                                            {
                                                                "musicResponsiveListItemFlexColumnRenderer": {
                                                                    "text": {
                                                                        "runs": [{"text": "Song"}, {"text": " • "}, {"text": "Daft Punk"}]
                                                                    }
                                                                }
                                                            }
                                                        ],
                                                        "thumbnail": {
                                                            "musicThumbnailRenderer": {
                                                                "thumbnail": {"thumbnails": [{"url": "https://img/song.jpg", "width": 120, "height": 120}]}
                                                            }
                                                        }
                                                    }
                                                }]
                                            }
                                        }
                                    ]
                                }
                            }
                        }
                    }]
                }
            }
        });
        let results = parse_results(&data);
        assert_eq!(results.artists.len(), 1);
        assert_eq!(results.artists[0].name, "Daft Punk");
        assert_eq!(results.tracks.len(), 2);
        assert_eq!(results.tracks[0].name, "Instant Crush");
        assert_eq!(results.tracks[0].artists.as_ref(), "Daft Punk");
        assert_eq!(results.tracks[1].name, "Get Lucky");
        assert!(results.playlists.is_empty());
    }

    #[test]
    fn filters_duration_from_card_shelf_artist() {
        let card = serde_json::json!({
            "subtitle": {
                "runs": [
                    {"text": "Song"},
                    {"text": " • "},
                    {"text": "Adele"},
                    {"text": " • "},
                    {"text": "4:46"}
                ]
            }
        });
        assert_eq!(subtitle_artist(&card), "Adele");
        assert!(is_duration("4:46"));
        assert!(is_duration("1:02:34"));
        assert!(!is_duration("30"));
        assert!(!is_duration("Adele"));
    }

    #[test]
    fn encodes_query_component() {
        assert_eq!(encode_query("Daft Punk & Co"), "Daft+Punk+%26+Co");
    }
}
