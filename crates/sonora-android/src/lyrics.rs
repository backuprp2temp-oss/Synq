//! The lyrics sources Android asks and the sheets they answer with.
//!
//! This is the Android composition root for lyrics: it names the concrete sources the app
//! asks, in the order the desktop app prefers them, and asks them all at once through the
//! shared `logic` rules. The bridge never names a source itself.

use std::sync::Arc;
use std::time::Duration;

use anyhow::Result;
use async_trait::async_trait;
use lyrics::romanize::{Romanizer, Scripts};
use music::{LyricsHit, LyricsProvider, LyricsQuery, Track, WritingSystem};

/// The source names, in the order a fresh install prefers them.
///
/// The order matches the desktop app's default, minus the sources whose providers Android
/// does not carry yet. A source missing from the list ranks after the ones in it.
const PRIORITY: [&str; 4] = ["Unison", "Apple Music", "YouTube Music", "LrcLib"];

/// How long one source may take before its answer is given up on.
const SOURCE_TIMEOUT: Duration = Duration::from_secs(20);

/// The lyrics sources Android asks, in the order the desktop app prefers them.
///
/// The YouTube source reads the watch panel of the song itself. The other three are the
/// public lyrics services the desktop app uses. Kugou and NetEase stay out until Android
/// gains the lyrics settings that switch sources on and off.
pub(crate) fn providers() -> Vec<Arc<dyn LyricsProvider>> {
    let http = music::tls::client();
    vec![
        Arc::new(youtube::YouTubeLyrics::new()),
        Arc::new(lyric_sources::unison::Unison::new(http.clone())),
        Arc::new(lyric_sources::lrcred::LrcRed::new(http.clone())),
        Arc::new(lyric_sources::lrclib::LrcLib::new(http)),
    ]
}

/// The source names Android asks, in the order it prefers them.
pub(crate) fn priority() -> Vec<String> {
    PRIORITY.iter().map(|name| (*name).to_owned()).collect()
}

/// The question every source is asked about `track`.
///
/// `provider` is the slug of the provider the track came from, which lets a source that
/// knows the provider ask the song itself instead of searching for it.
pub(crate) fn query_for(track: &Track, provider: &'static str, id: &str) -> LyricsQuery {
    LyricsQuery {
        title: track.name.clone(),
        artist: track.artists.to_string(),
        album: (!track.album.is_empty()).then(|| track.album.to_string()),
        duration: track.duration,
        track: Some(music::TrackKey {
            provider,
            kind: provider,
            id: id.to_owned(),
        }),
    }
}

/// Asks every source at once and returns the sheets they answered with, best first.
///
/// A source that fails or takes too long costs the lookup its own answer only. The sheets
/// are ranked by the shared rules, so a synced sheet beats a plain one and the source the
/// listener prefers wins between two of a kind.
pub(crate) async fn lookup(track: &Track, provider: &'static str, id: &str) -> Vec<LyricsHit> {
    let query = query_for(track, provider, id);
    let sources: Vec<Arc<dyn LyricsProvider>> = providers()
        .into_iter()
        .map(|source| Arc::new(Timed { inner: source }) as Arc<dyn LyricsProvider>)
        .collect();
    let (sender, mut receiver) = tokio::sync::mpsc::unbounded_channel();
    let asked = query.clone();
    let gathered = tokio::spawn(async move { logic::lyrics::gather(sources, asked, sender).await });

    let mut hits = Vec::new();
    while let Some((_, found)) = receiver.recv().await {
        hits.extend(found);
    }
    // The gather finishes when every source has answered or given up, so its own result
    // only says which sources answered at all.
    let _ = gathered.await;

    logic::lyrics::ordered_with_romanizer(
        &query,
        hits,
        &priority(),
        true,
        &mut Romanizer::new(scripts()),
    )
}

/// The writing systems whose lyrics are given a romanization.
///
/// This is the desktop app's default: Japanese, Chinese, and Korean. The other scripts wait
/// for the Android lyrics settings that let the listener choose.
fn scripts() -> Scripts {
    [
        WritingSystem::Japanese,
        WritingSystem::Chinese,
        WritingSystem::Korean,
    ]
    .into_iter()
    .collect()
}

/// A source that gives up before the deadline, so one slow service cannot hold the lookup.
struct Timed {
    inner: Arc<dyn LyricsProvider>,
}

#[async_trait]
impl LyricsProvider for Timed {
    fn name(&self) -> &'static str {
        self.inner.name()
    }

    async fn search(&self, query: &LyricsQuery) -> Result<Vec<LyricsHit>> {
        match tokio::time::timeout(SOURCE_TIMEOUT, self.inner.search(query)).await {
            Ok(found) => found,
            Err(_) => Err(anyhow::anyhow!("the source took too long to answer")),
        }
    }
}
