//! The Tidal provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::{Arc, Mutex, PoisonError};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use provider_session::{CatalogSession, OpenedSession, SessionServices};
use tidal::{Credentials, Manifest, TidalClient};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto, TidalLinkDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// The id this provider is known by in the app and on the wire.
pub(crate) const PROVIDER: &str = "tidal";

/// The name the provider is shown by.
pub(crate) const NAME: &str = "Tidal";

/// The Tidal opener, which turns a kept credential into an open session.
pub(crate) struct TidalOpener {
    /// The credential the open session holds now, which a renewal replaces.
    ///
    /// The application keeps the credential encrypted, so the session hands the renewed one
    /// back and the application writes it.
    credential: Arc<Mutex<Option<String>>>,
}

impl TidalOpener {
    /// Builds the opener around the credential it hands back.
    pub(crate) fn new(credential: Arc<Mutex<Option<String>>>) -> Self {
        Self { credential }
    }

    /// Keeps the credential the session holds now.
    fn keep(&self, credential: String) {
        if let Ok(mut held) = self.credential.lock() {
            *held = Some(credential);
        }
    }
}

#[async_trait]
impl AccountOpener for TidalOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        Ok(AccountCredential::token(payload))
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json } = credential else {
            anyhow::bail!("a tidal account signs in with a device code")
        };
        let stored: Credentials =
            serde_json::from_str(json).context("the kept tidal credential does not read")?;
        let session = tidal::open(stored)
            .await
            .context("cannot open the Tidal account")?;
        // Tidal renews its session while it is open, so the renewed credential is handed back
        // and the application keeps it.
        let renewed = Arc::clone(&self.credential);
        let renewal: tidal::Renewal =
            Arc::new(
                move |credentials: &Credentials| match serde_json::to_string(credentials) {
                    Ok(json) => {
                        if let Ok(mut held) = renewed.lock() {
                            *held = Some(json);
                        }
                    }
                    Err(error) => {
                        log::warn!("tidal: cannot serialize the renewed credential: {error:#}")
                    }
                },
            );
        session.api.on_renewal(renewal);
        self.keep(json.clone());
        Ok(opened(session))
    }

    fn credential(&self) -> Option<String> {
        self.credential
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .clone()
    }
}

/// The Tidal sign-in in progress, waiting for the listener to approve the code.
///
/// The code and the address to approve it at are what the listener sees, and the sign-in polls
/// Tidal until the approval lands.
pub(crate) struct TidalSignIn {
    /// The sign-in itself, which holds the code and the poll.
    sign_in: tidal::DeviceSignIn,
    /// The credentials, once the listener has approved the code.
    ///
    /// The approval is handed out once, and moving it to the app client swaps the refresh
    /// token, so the credentials are kept here rather than asked for again.
    approved: Option<Credentials>,
}

impl TidalSignIn {
    /// Starts a sign-in: Tidal is asked for a code and the address it is approved at.
    pub(crate) async fn start() -> Result<(Self, TidalLinkDto)> {
        let sign_in = tidal::DeviceSignIn::start().await?;
        let dto = TidalLinkDto {
            code: sign_in.code.clone(),
            url: sign_in.url.clone(),
        };
        Ok((
            Self {
                sign_in,
                approved: None,
            },
            dto,
        ))
    }

    /// The code the listener approves, which the app shows while it waits.
    pub(crate) fn code(&self) -> &str {
        &self.sign_in.code
    }

    /// The address the listener approves the code at.
    ///
    /// The app opens it in a browser and offers it again while the sign-in waits, so it is
    /// answered with every poll.
    pub(crate) fn url(&self) -> &str {
        &self.sign_in.url
    }

    /// The credentials, once the listener has approved the code.
    ///
    /// It answers with nothing while the approval is still pending, and with the credentials
    /// once it has landed. The credentials are the same ones every time, so the app may ask
    /// again after it was away.
    pub(crate) async fn approved(&mut self) -> Result<Option<Credentials>> {
        if let Some(credentials) = &self.approved {
            return Ok(Some(credentials.clone()));
        }
        if self.sign_in.expired() {
            anyhow::bail!("the tidal sign-in code expired");
        }
        let Some(credentials) = self.sign_in.approved().await? else {
            return Ok(None);
        };
        // The device client is served AAC where it asks for FLAC, so the session is moved to
        // the app client whenever Tidal allows it.
        let credentials = tidal::upgrade(credentials).await;
        self.approved = Some(credentials.clone());
        Ok(Some(credentials))
    }
}

/// Builds the provider-neutral session one opened Tidal account serves.
pub(crate) fn opened(session: tidal::TidalSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(TidalSource {
        client: session.api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: tidal::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a Tidal account.
///
/// Tidal signs its stream addresses itself and asks for no header, so the player needs nothing
/// but the address. The address is made afresh for every song and is never kept.
struct TidalSource {
    client: Arc<TidalClient>,
}

#[async_trait]
impl SourceResolver for TidalSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let playback = self.client.playback(track_id, quality).await?;
        let playback = match &playback.manifest {
            // A hi-res track arrives as DASH segments, which the player cannot read as one
            // stream, so it is asked for again as the lossless file behind it.
            Manifest::Segments { .. } => {
                self.client
                    .playback(track_id, music::Quality::Lossless)
                    .await?
            }
            Manifest::File { .. } => playback,
        };
        let Manifest::File { url, codec } = playback.manifest else {
            anyhow::bail!("tidal served a track that is not one file");
        };
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url,
            headers: Default::default(),
            duration_ms: playback
                .duration
                .map(|duration| duration.as_millis() as u64),
            mime_type: None,
            codec,
            bitrate: 0,
            loudness: playback.loudness.map(Into::into),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The credential the app keeps is the provider's own, so it reads back the way Tidal wrote
    /// it.
    #[test]
    fn a_tidal_credential_is_read_as_the_providers_own_json() {
        let payload = r#"{
            "access_token": "access",
            "refresh_token": "refresh",
            "expires_at": 1767225600,
            "user_id": "42",
            "country_code": "US",
            "lane": "app"
        }"#;

        let credential = AccountCredential::token(payload);
        let AccountCredential::Token { json } = credential else {
            panic!("a tidal credential is a token");
        };
        let stored: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(stored.access_token, "access");
        assert_eq!(stored.refresh_token, "refresh");
        assert_eq!(stored.user_id, "42");
        assert_eq!(stored.country_code, "US");
        assert_eq!(stored.lane, tidal::Lane::App);
    }
}
