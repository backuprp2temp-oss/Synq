//! The Jellyfin provider, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::Arc;
use std::time::Duration;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use jellyfin::JellyfinClient;
use provider_session::{CatalogSession, OpenedSession, SessionServices};

use crate::account::{AccountCredential, AccountOpener};
use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// How long the server has to answer the sign-in before it counts as unreachable.
const SIGN_IN_TIMEOUT: Duration = Duration::from_secs(30);

/// The Jellyfin opener, which turns a credential into an open session.
pub(crate) struct JellyfinOpener;

#[async_trait]
impl AccountOpener for JellyfinOpener {
    fn read(&self, payload: &str) -> Result<AccountCredential> {
        AccountCredential::password(payload)
    }

    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        let AccountCredential::Password {
            server,
            username,
            password,
            device,
            device_id,
        } = credential
        else {
            anyhow::bail!("a jellyfin account signs in with an address, a name and a password")
        };
        let session = open(server, username, password, device, device_id).await?;
        Ok(opened(session))
    }
}

/// Opens one Jellyfin account and answers the catalogue it serves.
///
/// The credential is used to open the session and is not written anywhere: the Android
/// application keeps it in its own encrypted store.
pub(crate) async fn open(
    server: &str,
    username: &str,
    password: &str,
    device: &str,
    device_id: &str,
) -> Result<jellyfin::JellyfinSession> {
    if username.trim().is_empty() {
        anyhow::bail!("the Jellyfin username is empty");
    }
    if password.is_empty() {
        anyhow::bail!("the Jellyfin password is empty");
    }
    // The server keeps one token per device id, so the id has to be the same one the app keeps.
    let device_id = match device_id.trim() {
        "" => jellyfin::auth::device_id(),
        known => known.to_owned(),
    };
    // A server that never answers must not leave the listener waiting forever: the sign-in
    // fails as a network failure, which the app offers to retry.
    match tokio::time::timeout(
        SIGN_IN_TIMEOUT,
        jellyfin::open(server, username, password, device, &device_id),
    )
    .await
    {
        Ok(result) => result.context("cannot open the Jellyfin account"),
        Err(_) => Err(
            anyhow::Error::new(music::SignInFailure(music::SignInProblem::Network))
                .context("the Jellyfin server did not answer in time"),
        ),
    }
}

/// Builds the provider-neutral session one opened Jellyfin account serves.
pub(crate) fn opened(session: jellyfin::JellyfinSession) -> OpenedSession {
    let api = session.api.clone();
    let source: Arc<dyn SourceResolver> = Arc::new(JellyfinSource {
        client: session.api.clone(),
    });
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    services.insert(Arc::new(crate::remote::RemoteHandle(
        jellyfin::start_remote((*session.api).clone()),
    )));
    OpenedSession {
        catalog: CatalogSession {
            profile: session.profile,
            features: session.features,
            api,
            shape: jellyfin::SHAPE,
            authenticated: true,
        },
        services,
    }
}

/// The playback source of a Jellyfin account.
///
/// The server keeps the access token out of the stream url, so the player needs the header
/// that carries it. The header is made afresh for every song and is never kept.
struct JellyfinSource {
    client: Arc<JellyfinClient>,
}

#[async_trait]
impl SourceResolver for JellyfinSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        _quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let url = self
            .client
            .stream_url(track_id, music::Transcode::default());
        // The server may know the track's normalisation gain, which says how loud it plays.
        let details = self.client.details(track_id).await;
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url,
            headers: [(
                "Authorization".to_owned(),
                self.client.authorization().to_owned(),
            )]
            .into_iter()
            .collect(),
            duration_ms: details.duration.map(|duration| duration.as_millis() as u64),
            mime_type: None,
            codec: String::new(),
            bitrate: 0,
            loudness: details
                .gain_db
                .map(|gain_db| music::Loudness::replay_gain(gain_db, None))
                .map(Into::into),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn an_empty_name_is_refused_before_the_server_is_asked() {
        let error = match open(
            "https://media.example.com",
            "  ",
            "secret",
            "phone",
            "sonora-phone",
        )
        .await
        {
            Ok(_) => panic!("an empty name must not open an account"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("username is empty"));
    }

    #[tokio::test]
    async fn an_empty_password_is_refused_before_the_server_is_asked() {
        let error = match open(
            "https://media.example.com",
            "listener",
            "",
            "phone",
            "sonora-phone",
        )
        .await
        {
            Ok(_) => panic!("an empty password must not open an account"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("password is empty"));
    }
}
