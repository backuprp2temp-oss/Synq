//! The Spotify provider, as Android sees it.
//!
//! Uses Sonora's `spotify` crate built on `spotifyapis` (never the Spotify Web API).
//! Registers the provider's catalogue, library, link parsing, Spotify Connect, and Spotify Jam
//! via the shared provider-neutral `RemoteHandle`.

use std::collections::BTreeMap;
use std::sync::Arc;
use std::time::Duration;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use provider_session::{CatalogSession, OpenedSession, SessionServices};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// Provider slug and display name for Spotify.
pub(crate) const PROVIDER: &str = "spotify";
pub(crate) const NAME: &str = "Spotify";

/// How long Spotify has to restore an OAuth session before timing out.
const SIGN_IN_TIMEOUT: Duration = Duration::from_secs(30);

/// The Spotify opener, which turns stored OAuth JSON into an open session.
pub(crate) struct SpotifyOpener {
    cache_dir: std::path::PathBuf,
}

impl SpotifyOpener {
    pub(crate) fn new(cache_dir: std::path::PathBuf) -> Self {
        Self { cache_dir }
    }
}

#[async_trait]
impl AccountOpener for SpotifyOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        let trimmed = payload.trim();
        anyhow::ensure!(!trimmed.is_empty(), "spotify oauth credential is empty");
        Ok(AccountCredential::Token {
            json: trimmed.to_owned(),
        })
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json } = credential else {
            anyhow::bail!("spotify signs in with an oauth credential")
        };
        std::fs::create_dir_all(&self.cache_dir)
            .context("cannot create spotify cache directory")?;
        let oauth_path = self.cache_dir.join("spotify-oauth.json");
        std::fs::write(&oauth_path, json.as_bytes())
            .context("cannot stage spotify oauth credential")?;
        let session = match tokio::time::timeout(
            SIGN_IN_TIMEOUT,
            spotify::open_stored(self.cache_dir.clone()),
        )
        .await
        {
            Ok(result) => result
                .context("cannot open the Spotify account")?
                .context("stored Spotify session was not accepted")?,
            Err(_) => {
                return Err(anyhow::Error::new(music::SignInFailure(
                    music::SignInProblem::Network,
                ))
                .context("Spotify did not answer in time"));
            }
        };
        Ok(opened(session))
    }
}

/// Builds the provider-neutral session for an opened Spotify account, including Connect and Jam.
pub(crate) fn opened(session: spotify::SpotifySession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(SpotifySource {
        session: session.session,
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    services.insert(Arc::new(crate::remote::RemoteHandle(session.connect)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: spotify::SHAPE,
            authenticated: true,
        },
        services,
    }
}

struct SpotifySource {
    session: spotify::Session,
}

#[async_trait]
impl SourceResolver for SpotifySource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let track = spotify::resolve_encrypted(&self.session, track_id, quality)
            .await
            .context("cannot resolve the Spotify track")?;
        Ok(StreamSourceDto::Encrypted {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url: track.url,
            headers: BTreeMap::new(),
            cipher: "aes_128_ctr_vorbis".to_owned(),
            key: track.key_hex,
            duration_ms: track.duration_ms,
            mime_type: Some("audio/ogg".to_owned()),
            codec: track.codec,
            bitrate: track.bitrate,
            loudness: None,
        })
    }
}
