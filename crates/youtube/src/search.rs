//! Track search. It goes out signed out, as every search of this provider does, because YouTube
//! files each signed-in search in the account's search history and the app searches while the
//! query is still being typed.

use std::time::Duration;

use anyhow::Result;
use serde_json::json;
use ytmusic::nav::Nav as _;
use ytmusic::{Client, Track, YtMusic, parse};

/// How long song results wait on the optional video search before going out without it.
const VIDEO_TIMEOUT: Duration = Duration::from_secs(5);

/// Retries an idempotent search request when a peer drops a TLS socket without `close_notify`.
pub(crate) async fn retry_transient<T, F, Fut>(mut op: F) -> Result<T>
where
    F: FnMut() -> Fut,
    Fut: std::future::Future<Output = Result<T>>,
{
    const DELAYS_MS: [u64; 2] = [150, 350];
    let mut delays = DELAYS_MS.iter().copied();
    loop {
        match op().await {
            Ok(value) => return Ok(value),
            Err(err) => {
                let text = format!("{err:#}").to_ascii_lowercase();
                let transient = text.contains("close_notify")
                    || text.contains("unexpected eof")
                    || text.contains("unexpected-eof")
                    || text.contains("connection error")
                    || text.contains("connection reset")
                    || text.contains("broken pipe")
                    || text.contains("sendrequest");
                let Some(wait_ms) = transient.then(|| delays.next()).flatten() else {
                    return Err(err);
                };
                tokio::time::sleep(Duration::from_millis(wait_ms)).await;
            }
        }
    }
}

/// Songs first, then music videos, since YouTube Music indexes both and a video may be the only
/// upload of a track. A failed or slow video search leaves the songs standing.
pub async fn tracks(api: &YtMusic, query: &str) -> Result<Vec<Track>> {
    let (songs, videos) = tokio::join!(
        retry_transient(|| api.search_songs_with(query, false)),
        tokio::time::timeout(VIDEO_TIMEOUT, videos(api, query)),
    );
    let mut tracks = songs?;
    for video in videos.ok().and_then(Result::ok).unwrap_or_default() {
        if !tracks.iter().any(|track| track.video_id == video.video_id) {
            tracks.push(video);
        }
    }
    Ok(tracks)
}

async fn videos(api: &YtMusic, query: &str) -> Result<Vec<Track>> {
    let response = api
        .execute_with(
            "search",
            Client::Music,
            json!({ "query": query, "params": ytmusic::search::VIDEOS }),
            false,
        )
        .await?;
    Ok(parse::find_renderers(&response, "musicShelfRenderer")
        .into_iter()
        .flat_map(|shelf| shelf.items(&["contents"]))
        .filter_map(parse::list_item_track)
        .filter(|track| track.video_id.is_some())
        .collect())
}
