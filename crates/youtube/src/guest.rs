use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use ytmusic::YtMusic;

use crate::YouTubeClient;

/// How long a guest stream waits for Android's browser helper to mint a proof-of-origin token.
const POTOKEN_WAIT: Duration = Duration::from_secs(45);
/// How often a waiting guest stream checks for the minted token.
const POTOKEN_POLL: Duration = Duration::from_millis(100);

/// A YouTube Music session for a listener who has not signed in.
///
/// The client keeps its player response cache below `cache_root` and writes nothing outside
/// that directory. It is safe to share between concurrent callers.
pub struct GuestClient {
    api: Arc<YouTubeClient>,
    minter: Arc<GuestMinter>,
    ytmusic: Arc<YtMusic>,
    /// Keeps one stream resolution from inheriting another one's token request.
    streams: tokio::sync::Mutex<()>,
}

impl GuestClient {
    /// Builds a guest client whose cache lives below `cache_root`.
    pub fn new(cache_root: impl Into<PathBuf>) -> Result<Self> {
        let cache_root = cache_root.into();
        let player = cache_root.join("youtube").join("player.json");
        std::fs::create_dir_all(
            player
                .parent()
                .context("the YouTube cache has no parent directory")?,
        )
        .context("cannot create the YouTube cache directory")?;

        let minter = Arc::new(GuestMinter::default());
        let ytmusic = Arc::new(
            YtMusic::anonymous()
                .cache_player(player)
                .mint_po_tokens(minter.clone()),
        );
        let api = Arc::new(YouTubeClient::new(ytmusic.clone()));
        Ok(Self {
            api,
            minter,
            ytmusic,
            streams: tokio::sync::Mutex::new(()),
        })
    }

    /// The provider client behind this guest session.
    pub fn api(&self) -> Arc<YouTubeClient> {
        self.api.clone()
    }

    /// Resolves `track_id` to a playable HTTP audio source.
    ///
    /// The headers include everything the stream host needs, notably its user agent. A URL
    /// returned here may expire and must be resolved again when playback asks for a fresh one.
    pub async fn stream_source(&self, track_id: &str) -> Result<StreamSource> {
        let _resolution = self.streams.lock().await;
        self.minter.clear();
        let first = self.open_source(track_id).await;
        let Some(binding) = self.minter.binding() else {
            return first;
        };

        if self.wait_for_token(&binding).await.is_some() {
            return self.open_source(track_id).await;
        }
        first
    }

    /// Opens one stream and converts its request into the Android media player's shape.
    async fn open_source(&self, track_id: &str) -> Result<StreamSource> {
        let (format, audio) = self
            .ytmusic
            .open_audio_within(track_id, None)
            .await
            .context("cannot resolve the YouTube audio stream")?;
        let (url, headers) = audio.locator().request();
        let headers = headers
            .into_iter()
            .map(|(name, value)| (name.to_string(), value.to_string()))
            .collect();
        Ok(StreamSource {
            url,
            headers,
            duration_ms: format
                .duration
                .map(|duration| duration.as_millis().min(u64::MAX as u128) as u64),
            mime_type: (!format.mime.is_empty()).then_some(format.mime),
            codec: format.codec,
            bitrate: format.bitrate,
        })
    }

    /// Waits for Android's browser helper to mint the token bound to `binding`.
    async fn wait_for_token(&self, binding: &str) -> Option<String> {
        let deadline = Instant::now() + POTOKEN_WAIT;
        loop {
            if let Some(token) = music::potoken::minted(binding) {
                return Some(token);
            }
            if music::potoken::held() {
                return None;
            }
            if Instant::now() >= deadline {
                return None;
            }
            tokio::time::sleep(POTOKEN_POLL).await;
        }
    }
}

/// Records the proof-of-origin binding requested by the guest client.
///
/// The Android browser helper mints the token outside the provider crate. Remembering the last
/// binding lets the guest session wait for that answer and resolve the stream again with it.
#[derive(Default)]
struct GuestMinter {
    binding: Mutex<Option<String>>,
}

impl GuestMinter {
    /// The binding for which the guest client last asked for a token.
    fn binding(&self) -> Option<String> {
        self.binding.lock().ok()?.clone()
    }

    /// Forgets the request left by an earlier stream resolution.
    fn clear(&self) {
        if let Ok(mut requested) = self.binding.lock() {
            *requested = None;
        }
    }
}

#[async_trait]
impl ytmusic::Minter for GuestMinter {
    async fn mint(&self, binding: &str) -> Option<String> {
        match music::potoken::request(binding) {
            music::potoken::TokenRequest::Ready(token) => Some(token),
            music::potoken::TokenRequest::Pending => {
                if let Ok(mut requested) = self.binding.lock() {
                    *requested = Some(binding.to_owned());
                }
                None
            }
            music::potoken::TokenRequest::Held => None,
        }
    }
}

/// A playable YouTube audio stream and the headers needed to request it.
#[derive(Clone, Debug)]
pub struct StreamSource {
    /// The HTTP URL of the audio file.
    pub url: String,
    /// The headers a media player must send with every request for the file.
    pub headers: BTreeMap<String, String>,
    /// The stream's duration when YouTube reports one.
    pub duration_ms: Option<u64>,
    /// The MIME type YouTube reports for the stream, when it reports one.
    pub mime_type: Option<String>,
    /// The audio codec name, such as `mp4a.40.2` or `opus`.
    pub codec: String,
    /// The stream's bit rate in bits per second.
    pub bitrate: u32,
}

#[cfg(test)]
mod tests {
    use super::*;
    use ytmusic::Minter as _;

    #[tokio::test]
    async fn a_pending_mint_records_only_its_own_binding() {
        let binding = "sonora-youtube-test-binding";
        let minter = GuestMinter::default();

        assert_eq!(minter.mint(binding).await, None);
        assert_eq!(minter.binding().as_deref(), Some(binding));
        assert_eq!(music::potoken::wanted().as_deref(), Some(binding));
    }

    #[tokio::test]
    async fn a_fresh_token_does_not_record_a_binding() {
        let binding = "sonora-youtube-test-fresh-binding";
        music::potoken::give(binding, "fresh-token".to_owned());
        let minter = GuestMinter::default();

        assert_eq!(minter.mint(binding).await.as_deref(), Some("fresh-token"));
        assert_eq!(minter.binding(), None);
    }
}
