use std::path::PathBuf;
use std::sync::Arc;

use anyhow::{Context as _, Result};
use music::{MusicApi, UserProfile};
use ytmusic::YtMusic;

use crate::YouTubeClient;
use crate::stream::{PoTokenMinter, StreamClient, StreamSource};

/// A YouTube Music session backed by one signed-in browser cookie header.
///
/// The cookie header stays in memory. Android encrypts its persisted copy in the Keystore and
/// passes it back only while restoring a session.
pub struct AuthenticatedClient {
    api: Arc<YouTubeClient>,
    streams: StreamClient,
}

impl AuthenticatedClient {
    /// Builds a signed-in client whose player cache lives below `cache_root`.
    pub fn new(
        cookies: &str,
        authuser: usize,
        page_id: Option<&str>,
        cache_root: impl Into<PathBuf>,
    ) -> Result<Self> {
        let cookies = crate::auth::header(cookies)?;
        let cache_root = cache_root.into();
        let player = cache_root.join("youtube").join("player.json");
        std::fs::create_dir_all(
            player
                .parent()
                .context("the YouTube cache has no parent directory")?,
        )
        .context("cannot create the YouTube cache directory")?;

        let api = YtMusic::with_cookies(&cookies).as_user(authuser);
        let api = match page_id {
            Some(page) => api.as_page(page),
            None => api,
        };
        let minter = Arc::new(PoTokenMinter::default());
        let ytmusic = Arc::new(api.cache_player(player).mint_po_tokens(minter.clone()));
        let api = Arc::new(YouTubeClient::new(ytmusic.clone()));
        Ok(Self {
            api,
            streams: StreamClient::new(ytmusic, minter),
        })
    }

    /// The provider client behind this signed-in session.
    pub fn api(&self) -> Arc<YouTubeClient> {
        self.api.clone()
    }

    /// Reads the profile Google reports for the selected account.
    pub async fn profile(&self) -> Result<UserProfile> {
        self.api.profile().await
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
