//! The SoundCloud provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::{Arc, Mutex, PoisonError};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use provider_session::{CatalogSession, OpenedSession, SessionServices};
use soundcloud::{Credentials, SoundCloudClient};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// The id this provider is known by in the app and on the wire.
pub(crate) const PROVIDER: &str = "soundcloud";

/// The name the provider is shown by.
pub(crate) const NAME: &str = "SoundCloud";

/// The SoundCloud opener, which turns a kept credential into an open session.
pub(crate) struct SoundCloudOpener {
    /// The credential the open session holds now, which a renewal replaces.
    ///
    /// The application keeps the credential encrypted, so the session hands the renewed one
    /// back and the application writes it.
    credential: Arc<Mutex<Option<String>>>,
}

impl SoundCloudOpener {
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
impl AccountOpener for SoundCloudOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        // The account is opened with the provider's own json once it is kept, while the first
        // sign-in brings the cookies of a browser session, which are read here.
        let credentials = if payload.trim_start().starts_with('{') {
            soundcloud::credentials_from(payload)?
        } else {
            Credentials {
                cookies: soundcloud::cookies(payload)?,
                user: None,
            }
        };
        let json = serde_json::to_string(&credentials)
            .context("cannot serialize the soundcloud credential")?;
        Ok(AccountCredential::token(&json))
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json } = credential else {
            anyhow::bail!("a soundcloud account signs in with browser cookies")
        };
        let stored: Credentials =
            serde_json::from_str(json).context("the kept soundcloud credential does not read")?;
        let session = soundcloud::open(stored)
            .await
            .context("cannot open the SoundCloud account")?;
        // The session fills the credential in as it goes, so the account's own id and every
        // cookie SoundCloud renewed are in the credential the app keeps.
        let json = soundcloud::credential(&session.api)
            .await
            .context("cannot read the soundcloud credential")?;
        // SoundCloud renews its access token and its anti-bot cookie as it goes, so the renewed
        // credential is handed back and the application keeps it.
        let renewed = Arc::clone(&self.credential);
        let renewal: soundcloud::Renewal =
            Arc::new(
                move |credentials: &Credentials| match serde_json::to_string(credentials) {
                    Ok(json) => {
                        if let Ok(mut held) = renewed.lock() {
                            *held = Some(json);
                        }
                    }
                    Err(error) => {
                        log::warn!("soundcloud: cannot serialize the renewed credential: {error:#}")
                    }
                },
            );
        session.api.on_renewal(renewal);
        self.keep(json);
        Ok(opened(session))
    }

    fn credential(&self) -> Option<String> {
        self.credential
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .clone()
    }
}

/// Builds the provider-neutral session one opened SoundCloud account serves.
pub(crate) fn opened(session: soundcloud::SoundCloudSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(SoundCloudSource {
        client: session.api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: soundcloud::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a SoundCloud account.
///
/// A track is a media playlist, which the Android player reads itself. SoundCloud signs the
/// playlist and lets it expire, so it is made afresh for every song and is never kept.
struct SoundCloudSource {
    client: Arc<SoundCloudClient>,
}

#[async_trait]
impl SourceResolver for SoundCloudSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let track = music::TrackId::from(track_id);
        let id = track
            .require_provider()
            .context("a soundcloud track is a provider's song")?;
        let stream = soundcloud::locate_stream(&self.client, id, quality)
            .await
            .context("cannot resolve the SoundCloud stream")?;
        Ok(StreamSourceDto::Hls {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url: stream.url,
            headers: Default::default(),
            duration_ms: stream.duration.map(|duration| duration.as_millis() as u64),
            mime_type: None,
            codec: codec(stream.encoding),
            bitrate: stream.kbps,
            // SoundCloud says nothing about how loud a track plays.
            loudness: None,
        })
    }
}

/// The name the encoding is shown by.
fn codec(encoding: music::Encoding) -> String {
    match encoding {
        music::Encoding::Aac { kbps } => format!("aac {kbps}k"),
        music::Encoding::Mp3 { kbps } => format!("mp3 {kbps}k"),
        music::Encoding::Flac { .. } => "flac".to_owned(),
        music::Encoding::Alac { .. } => "alac".to_owned(),
        music::Encoding::Opus { kbps } => format!("opus {kbps}k"),
        music::Encoding::Vorbis { kbps } => format!("vorbis {kbps}k"),
        music::Encoding::Pcm { .. } => "pcm".to_owned(),
        music::Encoding::Other => String::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The credential of a first sign-in is the browser's own cookie header, and it is read
    /// back as the provider's json.
    #[test]
    fn a_browser_cookie_header_is_read_as_the_providers_own_credential() {
        let opener = SoundCloudOpener::new(Arc::new(Mutex::new(None)));
        let credential = opener
            .read("oauth_token=2-123456-abcdefghijklmnopqrstuvwxyz")
            .unwrap();

        let AccountCredential::Token { json } = credential else {
            panic!("a soundcloud credential is a token");
        };
        let stored: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(
            stored.cookies.get("oauth_token").map(String::as_str),
            Some("2-123456-abcdefghijklmnopqrstuvwxyz")
        );
    }

    /// The credential the app keeps is the provider's own json, so it reads back the way
    /// SoundCloud wrote it.
    #[test]
    fn a_kept_credential_is_read_as_the_providers_own_json() {
        let opener = SoundCloudOpener::new(Arc::new(Mutex::new(None)));
        let payload =
            r#"{"cookies":{"oauth_token":"2-123456-abcdefghijklmnopqrstuvwxyz"},"user":"42"}"#;

        let credential = opener.read(payload).unwrap();

        let AccountCredential::Token { json } = credential else {
            panic!("a soundcloud credential is a token");
        };
        let stored: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(stored.user.as_deref(), Some("42"));
        assert_eq!(stored.cookies.len(), 1);
    }

    /// A track id is the provider's own, and the api wants it as it came.
    #[test]
    fn a_track_id_is_the_providers_own() {
        let id = music::TrackId::from("12345")
            .require_provider()
            .unwrap()
            .to_owned();

        assert_eq!(id, "12345");
    }
}
