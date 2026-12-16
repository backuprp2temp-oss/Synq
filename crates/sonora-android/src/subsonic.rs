//! The Subsonic provider family, as Android sees it.
//!
//! This is the Android composition root's one place that names a concrete provider. Everything
//! above it speaks the provider-neutral session contract, so a second provider needs no change
//! to the bridge, the queue, or the screens.

use std::sync::Arc;
use std::time::Duration;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use music::SignIn;
use provider_session::{
    AccountBackend, AccountDescriptor, AccountKey, AccountSlot, OpenedSession, ProviderBackend,
    ProviderDescriptor, ProviderId, SignInMethod,
};
use subsonic::SubsonicClient;

use crate::dto::{ProviderScopeDto, StreamSourceDto};
use crate::runtime::{AndroidSourceResolver, SourceResolver, next_source_id};

/// The provider id the Subsonic family goes by.
const PROVIDER: &str = "subsonic";

/// How long the server has to answer the sign-in before it counts as unreachable.
const SIGN_IN_TIMEOUT: Duration = Duration::from_secs(30);

/// The stable identity of the one Subsonic account slot.
pub(crate) fn key() -> Result<AccountKey> {
    Ok(AccountKey::new(
        ProviderId::new(PROVIDER)?,
        AccountSlot::new(PROVIDER)?,
    ))
}

/// The registered Subsonic provider family.
pub(crate) struct SubsonicProviderBackend {
    account: Arc<SubsonicAccount>,
}

impl SubsonicProviderBackend {
    /// Builds the provider family around its one account slot.
    pub(crate) fn new(account: Arc<SubsonicAccount>) -> Self {
        Self { account }
    }
}

impl ProviderBackend for SubsonicProviderBackend {
    fn descriptor(&self) -> ProviderDescriptor {
        ProviderDescriptor {
            id: ProviderId::new(PROVIDER).expect("the Subsonic provider id is valid"),
            name: "Subsonic".to_owned(),
            sign_in_methods: vec![SignInMethod::Credentials],
            keeps_several_accounts: true,
            protected: false,
            public_artwork: false,
        }
    }

    fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
        vec![self.account.clone()]
    }
}

/// The one Subsonic account slot.
///
/// The credential belongs to the Android application, which keeps it encrypted and hands it
/// over when a session is opened. The slot therefore restores nothing on its own: the app asks
/// for the account it stored.
pub(crate) struct SubsonicAccount {
    pub(crate) key: AccountKey,
}

impl SubsonicAccount {
    /// Builds the account slot around its stable identity.
    pub(crate) fn new(key: AccountKey) -> Self {
        Self { key }
    }
}

#[async_trait]
impl AccountBackend for SubsonicAccount {
    fn key(&self) -> &AccountKey {
        &self.key
    }

    fn descriptor(&self) -> AccountDescriptor {
        AccountDescriptor {
            key: self.key.clone(),
            name: Some("Subsonic".to_owned()),
            detail: None,
            location: None,
            stored: false,
            guest: false,
        }
    }

    async fn restore(&self) -> Result<Option<OpenedSession>> {
        Ok(None)
    }

    async fn sign_in(
        &self,
        method: SignIn,
        _prompt: music::PromptSink,
        _input: music::InputSource,
    ) -> Result<OpenedSession> {
        let SignIn::Credentials {
            server,
            username,
            password,
        } = method
        else {
            anyhow::bail!("a Subsonic account signs in with a server, a username and a password")
        };
        let session = open(&server, &username, &password).await?;
        Ok(opened(session))
    }

    fn sign_out(&self) {}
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
    let mut services = provider_session::SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    OpenedSession {
        catalog: provider_session::CatalogSession {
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
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url,
            headers: Default::default(),
            duration_ms: None,
            mime_type: None,
            codec: String::new(),
            bitrate: 0,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_subsonic_account_keeps_its_stable_identity() {
        let key = key().unwrap();

        assert_eq!(key.provider.as_str(), "subsonic");
        assert_eq!(key.slot.as_str(), "subsonic");
    }

    #[test]
    fn the_subsonic_provider_signs_in_with_credentials() {
        let backend = SubsonicProviderBackend::new(Arc::new(SubsonicAccount::new(key().unwrap())));
        let descriptor = backend.descriptor();

        assert_eq!(descriptor.id.as_str(), "subsonic");
        assert_eq!(descriptor.sign_in_methods, vec![SignInMethod::Credentials]);
        assert_eq!(backend.accounts().len(), 1);
    }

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
