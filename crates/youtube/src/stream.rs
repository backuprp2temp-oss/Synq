use std::collections::BTreeMap;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use ytmusic::YtMusic;

/// How long a stream waits for Android's browser helper to mint a proof-of-origin token.
const POTOKEN_WAIT: Duration = Duration::from_secs(45);
/// How often a waiting stream checks for the minted token.
const POTOKEN_POLL: Duration = Duration::from_millis(100);

/// Resolves YouTube audio streams and waits for Android's proof-of-origin helper.
pub struct StreamClient {
    ytmusic: Arc<YtMusic>,
    minter: Arc<PoTokenMinter>,
    /// Keeps one stream resolution from inheriting another one's token request.
    streams: tokio::sync::Mutex<()>,
}

impl StreamClient {
    /// Creates a stream resolver over one YouTube client.
    pub fn new(ytmusic: Arc<YtMusic>, minter: Arc<PoTokenMinter>) -> Self {
        Self {
            ytmusic,
            minter,
            streams: tokio::sync::Mutex::new(()),
        }
    }

    /// Resolves `track_id` to a playable HTTP audio source.
    ///
    /// The headers include everything the stream host needs, notably its user agent. A URL
    /// returned here may expire and must be resolved again when playback asks for a fresh one.
    pub async fn source(&self, track_id: &str) -> Result<StreamSource> {
        self.source_within(track_id, None).await
    }

    /// Resolves `track_id` to a playable HTTP audio source at no more than `ceiling` bits per
    /// second. A track whose every stream is above the ceiling plays its lowest one.
    ///
    /// A ceiling of `None` takes the best stream there is.
    pub async fn source_within(
        &self,
        track_id: &str,
        ceiling: Option<u32>,
    ) -> Result<StreamSource> {
        let _resolution = self.streams.lock().await;
        self.minter.clear();
        let first = self.open_source(track_id, ceiling).await;
        let Some(binding) = self.minter.binding() else {
            return first;
        };

        if self.wait_for_token(&binding).await.is_some() {
            return self.open_source(track_id, ceiling).await;
        }
        first
    }

    /// Opens one stream and converts its request into the Android media player's shape.
    async fn open_source(&self, track_id: &str, ceiling: Option<u32>) -> Result<StreamSource> {
        let (format, audio) = self
            .ytmusic
            .open_audio_within(track_id, ceiling)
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
            loudness: format.loudness_db.map(|db| music::Loudness {
                lufs: REFERENCE_LUFS + db,
                peak: None,
            }),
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

/// Records the proof-of-origin binding requested by a YouTube client.
///
/// The Android browser helper mints the token outside the provider crate. Remembering the last
/// binding lets the session wait for that answer and resolve the stream again with it.
#[derive(Default)]
pub struct PoTokenMinter {
    binding: Mutex<Option<String>>,
}

impl PoTokenMinter {
    /// The binding for which the client last asked for a token.
    pub fn binding(&self) -> Option<String> {
        self.binding.lock().ok()?.clone()
    }

    /// Forgets the request left by an earlier stream resolution.
    pub fn clear(&self) {
        if let Ok(mut requested) = self.binding.lock() {
            *requested = None;
        }
    }
}

#[async_trait]
impl ytmusic::Minter for PoTokenMinter {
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
    /// How loud the track is, when YouTube says how loud it plays.
    pub loudness: Option<music::Loudness>,
}

/// The level the stream host measures `loudnessDb` against, in LUFS.
pub(crate) const REFERENCE_LUFS: f32 = -14.0;

#[cfg(test)]
mod tests {
    use super::*;
    use ytmusic::Minter as _;

    #[tokio::test]
    async fn a_pending_mint_records_only_its_own_binding() {
        let binding = "sonora-youtube-test-binding";
        let minter = PoTokenMinter::default();

        assert_eq!(minter.mint(binding).await, None);
        assert_eq!(minter.binding().as_deref(), Some(binding));
        assert_eq!(music::potoken::wanted().as_deref(), Some(binding));
    }

    #[tokio::test]
    async fn a_fresh_token_does_not_record_a_binding() {
        let binding = "sonora-youtube-test-fresh-binding";
        music::potoken::give(binding, "fresh-token".to_owned());
        let minter = PoTokenMinter::default();

        assert_eq!(minter.mint(binding).await.as_deref(), Some("fresh-token"));
        assert_eq!(minter.binding(), None);
    }
}
