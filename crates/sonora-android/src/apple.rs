//! The Apple Music provider, as Android sees it.
//!
//! Encrypted catalog streams are handed to Media3 as `StreamSourceDto::Protected` with the
//! Widevine license endpoint and headers, so Android's built-in `MediaDrm` decrypts them without
//! shipping any Widevine CDM binary.

use std::collections::BTreeMap;
use std::sync::Arc;
use std::time::Duration;

use anyhow::{Context as _, Result};
use apple::AppleClient;
use async_trait::async_trait;
use provider_session::{CatalogSession, OpenedSession, SessionServices};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// How long Apple Music has to answer sign-in before it counts as unreachable.
const SIGN_IN_TIMEOUT: Duration = Duration::from_secs(30);

/// Provider slug and display name for Apple Music.
pub(crate) const PROVIDER: &str = "apple";
pub(crate) const NAME: &str = "Apple Music";

/// The Apple Music opener, which turns a cookie header into an open session.
pub(crate) struct AppleOpener;

#[async_trait]
impl AccountOpener for AppleOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        let token = payload.trim();
        let extracted = apple::user_token(token).unwrap_or_else(|_| token.to_owned());
        Ok(AccountCredential::Token { json: extracted })
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Token { json: token } = credential else {
            anyhow::bail!("apple music signs in with a media-user-token cookie")
        };
        let session = match tokio::time::timeout(SIGN_IN_TIMEOUT, apple::open(token)).await {
            Ok(result) => result.context("cannot open the Apple Music account")?,
            Err(_) => {
                return Err(anyhow::Error::new(music::SignInFailure(
                    music::SignInProblem::Network,
                ))
                .context("Apple Music did not answer in time"));
            }
        };
        Ok(opened(session))
    }
}

/// Builds the provider-neutral session for an opened Apple Music account.
pub(crate) fn opened(session: apple::AppleSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(AppleSource {
        client: session.api.clone(),
        user_token: session.user_token,
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: apple::SHAPE,
            authenticated: true,
        },
        services,
    }
}

struct AppleSource {
    client: Arc<AppleClient>,
    user_token: String,
}

#[async_trait]
impl SourceResolver for AppleSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let bearer = apple::bearer(self.client.http())
            .await
            .context("cannot read Apple Music web token")?;
        let resolved = apple::resolve_stream(
            self.client.http(),
            track_id,
            &bearer,
            &self.user_token,
            quality,
        )
        .await
        .context("cannot resolve the Apple Music track")?;
        let duration_ms = resolved.duration.map(|d| d.as_millis() as u64);
        let bitrate = match quality.within(apple::QUALITIES) {
            music::Quality::Low => 64,
            _ => 256,
        };
        let codec = format!("aac {bitrate}k");
        let source_id = next_source_id();

        if resolved.key.is_some() {
            let mut license_headers = BTreeMap::new();
            license_headers.insert("Authorization".to_owned(), format!("Bearer {bearer}"));
            license_headers.insert("Media-User-Token".to_owned(), self.user_token.clone());
            license_headers.insert("Origin".to_owned(), "https://music.apple.com".to_owned());
            Ok(StreamSourceDto::Protected {
                scope,
                source_id,
                track_id: track_id.to_owned(),
                url: resolved.asset,
                headers: BTreeMap::new(),
                license_url: apple::LICENSE.to_owned(),
                license_headers,
                drm_scheme: "widevine".to_owned(),
                duration_ms,
                mime_type: Some("video/mp4".to_owned()),
                codec,
                bitrate,
                loudness: None,
            })
        } else {
            let mut headers = BTreeMap::new();
            headers.insert("Media-User-Token".to_owned(), self.user_token.clone());
            Ok(StreamSourceDto::Http {
                scope,
                source_id,
                track_id: track_id.to_owned(),
                url: resolved.asset,
                headers,
                duration_ms,
                mime_type: Some("audio/mp4".to_owned()),
                codec,
                bitrate,
                loudness: None,
            })
        }
    }
}
