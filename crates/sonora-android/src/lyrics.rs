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
/// The order matches the desktop app's default, minus the sources a provider of its own
/// serves, which Android does not carry yet. A source missing from the list ranks after the
/// ones in it.
const PRIORITY: [&str; 6] = [
    "Unison",
    "Apple Music",
    "YouTube Music",
    "LrcLib",
    "Kugou",
    "NetEase",
];

/// How long one source may take before its answer is given up on.
const SOURCE_TIMEOUT: Duration = Duration::from_secs(20);

/// The lyrics settings the listener chose.
///
/// The settings are the listener's own, so they are carried in with the question rather than
/// kept by the core.
pub(crate) struct LyricsSettings {
    /// Whether lyrics are looked up at all.
    pub enabled: bool,
    /// Whether a sheet with word-level timing wins over one with line-level timing.
    pub word_synced_first: bool,
    /// Whether the sheets are given a romanization.
    pub romanized: bool,
    /// The writing systems whose lyrics are given a romanization.
    pub scripts: Scripts,
    /// The sources to ask, in the order the listener prefers them.
    pub sources: Vec<String>,
}

impl Default for LyricsSettings {
    fn default() -> Self {
        Self {
            enabled: true,
            word_synced_first: true,
            romanized: false,
            scripts: default_scripts(),
            sources: priority(),
        }
    }
}

impl LyricsSettings {
    /// Reads the settings the listener chose.
    ///
    /// The sources the app named are the ones it wants, in the order it wants them. A request
    /// that names no source at all means the app did not choose any, so every source is asked
    /// in the default order. A request that names an empty list means the listener turned every
    /// source off, so none is asked.
    pub(crate) fn from_request(request: &crate::dto::LyricsRequest) -> Self {
        let sources = match &request.sources {
            Some(named) => named.clone(),
            None => priority(),
        };
        Self {
            enabled: request.enabled,
            word_synced_first: request.word_synced_first,
            romanized: request.romanized,
            scripts: scripts_of(&request.scripts),
            sources,
        }
    }
}

/// The writing systems the app named, as the romanizer knows them.
///
/// A writing system the app does not name is left out, and a name the app does not know is
/// ignored, so a newer app can name one the core has not heard of without breaking a lookup.
fn scripts_of(names: &[String]) -> Scripts {
    names
        .iter()
        .filter_map(|name| match name.as_str() {
            "japanese" => Some(WritingSystem::Japanese),
            "chinese" => Some(WritingSystem::Chinese),
            "korean" => Some(WritingSystem::Korean),
            "cyrillic" => Some(WritingSystem::Cyrillic),
            "greek" => Some(WritingSystem::Greek),
            "arabic" => Some(WritingSystem::Arabic),
            "other" => Some(WritingSystem::Other),
            _ => None,
        })
        .collect()
}

/// The lyrics sources Android asks, in the order the desktop app prefers them.
///
/// The YouTube source reads the watch panel of the song itself. The other five are the
/// public lyrics services the desktop app uses. Kugou and NetEase are asked last and start
/// switched off, the way they do on the desktop.
pub(crate) fn providers() -> Vec<Arc<dyn LyricsProvider>> {
    let http = music::tls::client();
    vec![
        Arc::new(youtube::YouTubeLyrics::new()),
        Arc::new(lyric_sources::unison::Unison::new(http.clone())),
        Arc::new(lyric_sources::lrcred::LrcRed::new(http.clone())),
        Arc::new(lyric_sources::lrclib::LrcLib::new(http.clone())),
        Arc::new(lyric_sources::kugou::Kugou::new(http.clone())),
        Arc::new(lyric_sources::netease::NetEase::new(http)),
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
pub(crate) async fn lookup(
    track: &Track,
    provider: &'static str,
    id: &str,
    settings: &LyricsSettings,
) -> Vec<LyricsHit> {
    if !settings.enabled {
        return Vec::new();
    }
    let query = query_for(track, provider, id);
    let sources: Vec<Arc<dyn LyricsProvider>> = providers()
        .into_iter()
        .filter(|source| settings.sources.iter().any(|name| name == source.name()))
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

    let scripts = if settings.romanized {
        settings.scripts
    } else {
        Scripts::NONE
    };
    logic::lyrics::ordered_with_romanizer(
        &query,
        hits,
        &settings.sources,
        settings.word_synced_first,
        &mut Romanizer::new(scripts),
    )
}

/// The writing systems whose lyrics are given a romanization.
///
/// This is the desktop app's default: Japanese, Chinese, and Korean.
fn default_scripts() -> Scripts {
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
