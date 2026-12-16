use std::path::PathBuf;
use std::sync::Arc;

use anyhow::{Context as _, Result};
use ytmusic::YtMusic;

use crate::YouTubeClient;
use crate::stream::{PoTokenMinter, StreamClient, StreamSource};

/// A YouTube Music session for a listener who has not signed in.
///
/// The client keeps its player response cache below `cache_root` and writes nothing outside
/// that directory. It is safe to share between concurrent callers.
pub struct GuestClient {
    api: Arc<YouTubeClient>,
    streams: StreamClient,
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

        let minter = Arc::new(PoTokenMinter::default());
        let ytmusic = Arc::new(
            YtMusic::anonymous()
                .cache_player(player)
                .mint_po_tokens(minter.clone()),
        );
        let api = Arc::new(YouTubeClient::new(ytmusic.clone()));
        Ok(Self {
            api,
            streams: StreamClient::new(ytmusic, minter),
        })
    }

    /// The provider client behind this guest session.
    pub fn api(&self) -> Arc<YouTubeClient> {
        self.api.clone()
    }

    /// Resolves `track_id` to a playable HTTP audio source.
    pub async fn stream_source(&self, track_id: &str) -> Result<StreamSource> {
        self.streams.source(track_id).await
    }

    /// Resolves `track_id` to a playable HTTP audio source at no more than `quality`.
    ///
    /// The level is the one the listener chose, and the service plays the nearest level it
    /// serves when it has none at that one.
    pub async fn stream_source_within(
        &self,
        track_id: &str,
        quality: music::Quality,
    ) -> Result<StreamSource> {
        self.streams
            .source_within(track_id, crate::quality::ceiling(quality))
            .await
    }
}
