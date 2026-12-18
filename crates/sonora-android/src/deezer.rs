//! The Deezer provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::{Arc, Mutex, PoisonError};

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use deezer::{Credentials, DeezerClient};
use provider_session::{CatalogSession, OpenedSession, SessionServices};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// The id this provider is known by in the app and on the wire.
pub(crate) const PROVIDER: &str = "deezer";

/// The name the provider is shown by.
pub(crate) const NAME: &str = "Deezer";

/// The cipher Deezer encrypts its streams in.
///
/// The body arrives in stripes, and only every third stripe is encrypted, so the Android player
/// needs the name of the scheme to open it.
pub(crate) const CIPHER: &str = "bf_cbc_stripe";

/// The Deezer opener, which turns a kept credential into an open session.
pub(crate) struct DeezerOpener {
    /// The credential the open session holds now, which a renewal replaces.
    ///
    /// The application keeps the credential encrypted, so the session hands the renewed one
    /// back and the application writes it.
    credential: Arc<Mutex<Option<String>>>,
}

impl DeezerOpener {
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
impl AccountOpener for DeezerOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        // The account is opened with the provider's own json once it is kept, while the first
        // sign-in brings the cookies of a browser session, which are read here.
        let credentials = if payload.trim_start().starts_with('{') {
            deezer::credentials_from(payload)?
        } else {
            Credentials {
                arl: deezer::arl(payload)?,
                profile: None,
            }
        };
        let json = serde_json::to_string(&credentials)
            .context("cannot serialize the deezer credential")?;
        Ok(AccountCredential::token(&json))
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json } = credential else {
            anyhow::bail!("a deezer account signs in with browser cookies")
        };
        let stored: Credentials =
            serde_json::from_str(json).context("the kept deezer credential does not read")?;
        let session = deezer::open(stored)
            .await
            .context("cannot open the Deezer account")?;
        // Deezer hands out a new session cookie as the account goes, so the renewed credential
        // is handed back and the application keeps it.
        let renewed = Arc::clone(&self.credential);
        let renewal: deezer::Renewal =
            Arc::new(
                move |credentials: &Credentials| match serde_json::to_string(credentials) {
                    Ok(json) => {
                        if let Ok(mut held) = renewed.lock() {
                            *held = Some(json);
                        }
                    }
                    Err(error) => {
                        log::warn!("deezer: cannot serialize the renewed credential: {error:#}")
                    }
                },
            );
        session.api.on_renewal(renewal);
        let current = session.api.credentials().await;
        let json =
            serde_json::to_string(&current).context("cannot serialize the deezer credential")?;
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

/// Builds the provider-neutral session one opened Deezer account serves.
pub(crate) fn opened(session: deezer::DeezerSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(DeezerSource {
        client: session.api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: deezer::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a Deezer account.
///
/// A track is a file the account's plan licenses, and the body arrives encrypted in Deezer's
/// stripes. The url is signed and lets expire, so it is made afresh for every song.
struct DeezerSource {
    client: Arc<DeezerClient>,
}

#[async_trait]
impl SourceResolver for DeezerSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let track = music::TrackId::from(track_id);
        let id = track
            .require_provider()
            .context("a deezer track is a provider's song")?;
        let stream = self
            .client
            .stream(id, quality)
            .await
            .context("cannot resolve the Deezer stream")?;
        Ok(StreamSourceDto::Encrypted {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url: stream.url,
            headers: Default::default(),
            cipher: CIPHER.to_owned(),
            key: hex(&stream.key),
            duration_ms: stream.duration.map(|duration| duration.as_millis() as u64),
            mime_type: mime_type(stream.format),
            codec: codec(stream.format),
            bitrate: bitrate(stream.format),
            loudness: stream.loudness.map(Into::into),
        })
    }
}

/// The key as the hex the Android player reads it in.
fn hex(key: &[u8; 16]) -> String {
    key.iter().map(|byte| format!("{byte:02x}")).collect()
}

/// The media type the format is played as.
fn mime_type(format: &str) -> Option<String> {
    match format {
        "FLAC" | "FLAC_24" => Some("audio/flac".to_owned()),
        _ => Some("audio/mpeg".to_owned()),
    }
}

/// The name the encoding is shown by.
fn codec(format: &str) -> String {
    match format {
        "FLAC" | "FLAC_24" => "flac".to_owned(),
        "MP3_320" => "mp3 320k".to_owned(),
        "MP3_128" => "mp3 128k".to_owned(),
        _ => "mp3".to_owned(),
    }
}

/// The bitrate the format is served at.
fn bitrate(format: &str) -> u32 {
    match format {
        "MP3_320" => 320,
        "MP3_128" => 128,
        _ => 0,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The credential of a first sign-in is the browser's own cookie header, and it is read
    /// back as the provider's json.
    #[test]
    fn a_browser_cookie_header_is_read_as_the_providers_own_credential() {
        let opener = DeezerOpener::new(Arc::new(Mutex::new(None)));
        let arl = "0123456789abcdef0123456789abcdef0123456789abcdef";
        let credential = opener.read(&format!("arl={arl}")).unwrap();

        let AccountCredential::Token { json } = credential else {
            panic!("a deezer credential is a token");
        };
        let stored: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(stored.arl, arl);
        assert_eq!(stored.profile, None);
    }

    /// The credential the app keeps is the provider's own json, so it reads back the way
    /// Deezer wrote it.
    #[test]
    fn a_kept_credential_is_read_as_the_providers_own_json() {
        let opener = DeezerOpener::new(Arc::new(Mutex::new(None)));
        let payload = r#"{"arl":"0123456789abcdef0123456789abcdef","profile":"42"}"#;

        let credential = opener.read(payload).unwrap();

        let AccountCredential::Token { json } = credential else {
            panic!("a deezer credential is a token");
        };
        let stored: Credentials = serde_json::from_str(&json).unwrap();

        assert_eq!(stored.profile.as_deref(), Some("42"));
    }

    /// Cookies without an arl are refused before the provider is asked.
    #[test]
    fn cookies_without_an_arl_are_refused() {
        let opener = DeezerOpener::new(Arc::new(Mutex::new(None)));

        let error = opener.read("datadome=abc").unwrap_err();

        assert!(error.to_string().contains("arl"));
    }

    /// The key the Android player decrypts the body with is read as hex.
    #[test]
    fn the_stream_key_is_read_as_hex() {
        let key = *b"0123456789abcdef";

        assert_eq!(hex(&key), "30313233343536373839616263646566");
    }
}
