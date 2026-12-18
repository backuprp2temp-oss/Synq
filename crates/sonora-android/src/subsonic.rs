//! The Subsonic provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::Arc;
use std::time::Duration;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use provider_session::{CatalogSession, OpenedSession, SessionServices};
use subsonic::SubsonicClient;

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// How long the server has to answer the sign-in before it counts as unreachable.
const SIGN_IN_TIMEOUT: Duration = Duration::from_secs(30);

/// The Subsonic opener, which turns a credential into an open session.
pub(crate) struct SubsonicOpener;

#[async_trait]
impl AccountOpener for SubsonicOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        AccountCredential::password(payload)
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Password {
            server,
            username,
            password,
            ..
        } = credential
        else {
            anyhow::bail!("a subsonic account signs in with an address, a name and a password")
        };
        let session = open(server, username, password).await?;
        Ok(opened(session))
    }
}

/// Opens one Subsonic account and answers the catalogue it serves.
///
/// The credential is used to open the session and is not written anywhere: the Android
/// application keeps it in its own encrypted store.
pub(crate) async fn open(
    server: &str,
    username: &str,
    password: &str,
) -> Result<subsonic::SubsonicSession> {
    if username.trim().is_empty() {
        anyhow::bail!("the Subsonic username is empty");
    }
    if password.is_empty() {
        anyhow::bail!("the Subsonic password is empty");
    }
    // A server that never answers must not leave the listener waiting forever: the sign-in
    // fails as a network failure, which the app offers to retry.
    match tokio::time::timeout(SIGN_IN_TIMEOUT, subsonic::open(server, username, password)).await {
        Ok(result) => result.context("cannot open the Subsonic account"),
        Err(_) => Err(
            anyhow::Error::new(music::SignInFailure(music::SignInProblem::Network))
                .context("the Subsonic server did not answer in time"),
        ),
    }
}

/// Builds the provider-neutral session one opened Subsonic account serves.
pub(crate) fn opened(session: subsonic::SubsonicSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(SubsonicSource {
        client: session.api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: subsonic::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a Subsonic account.
///
/// The server signs the stream url itself, so the player needs no header and no credential of
/// its own. The url is made afresh for every song and is never kept.
struct SubsonicSource {
    client: Arc<SubsonicClient>,
}

#[async_trait]
impl SourceResolver for SubsonicSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        _quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let url = self
            .client
            .stream_url(track_id)
            .context("cannot resolve the Subsonic stream source")?;
        // The server may know the track's ReplayGain, which says how loud it plays.
        let details = self.client.details(track_id).await;
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url,
            headers: Default::default(),
            duration_ms: details.duration.map(|duration| duration.as_millis() as u64),
            mime_type: None,
            codec: String::new(),
            bitrate: 0,
            loudness: details.loudness.map(Into::into),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn an_empty_name_is_refused_before_the_server_is_asked() {
        let error = match open("https://music.example.com", "  ", "secret").await {
            Ok(_) => panic!("an empty name must not open an account"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("username is empty"));
    }

    #[tokio::test]
    async fn an_empty_password_is_refused_before_the_server_is_asked() {
        let error = match open("https://music.example.com", "listener", "").await {
            Ok(_) => panic!("an empty password must not open an account"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("password is empty"));
    }
}
