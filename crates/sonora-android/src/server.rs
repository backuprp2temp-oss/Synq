//! The self-hosted music server accounts, as Android sees them.
//!
//! A server account is opened from a credential the Android application keeps encrypted: the
//! address, the name and the password. The native runtime never writes one itself, so every
//! server provider shares this one flow, and a provider that comes later needs no change to
//! the bridge, the queue, or the screens.

use std::sync::Arc;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use music::SignIn;
use provider_session::{
    AccountBackend, AccountDescriptor, AccountKey, OpenedSession, ProviderBackend,
    ProviderDescriptor, ProviderId, SignInMethod,
};

/// The credential one server account is opened with.
///
/// A server either signs in with an address, a name and a password, or hands out a token after
/// the listener approves a sign-in in a browser. The credential is the provider's own, so a
/// provider that comes later needs no change to the bridge.
#[derive(Clone, Debug)]
pub(crate) enum ServerCredential {
    /// An account that signs in with an address, a name and a password.
    Password {
        /// The server's address, with the scheme the listener typed or the default one.
        server: String,
        /// The account's name on that server.
        username: String,
        /// The account's password.
        password: String,
        /// The id this installation signs in under, for a server that keeps one device per id.
        device_id: String,
        /// The name this installation goes by on the server's device list.
        device: String,
    },
    /// An account that a browser sign-in handed a token for, as the provider's own json.
    Token {
        /// The credential the provider wrote, read back the way that provider wrote it.
        json: String,
    },
}

impl ServerCredential {
    /// Reads the credential of one sign-in request.
    pub(crate) fn from_sign_in(method: SignIn) -> Result<Self> {
        let SignIn::Credentials {
            server,
            username,
            password,
        } = method
        else {
            anyhow::bail!("a server account signs in with an address, a name and a password")
        };
        Ok(Self::Password {
            server,
            username,
            password,
            device_id: String::new(),
            device: String::new(),
        })
    }

    /// Reads the credential of one provider from the json the app kept.
    ///
    /// The json is the provider's own, so the runtime reads it the way that provider writes it
    /// and the app never has to know what is inside it.
    pub(crate) fn read(provider: &str, payload: &str) -> Result<Self> {
        match provider {
            crate::plex::PROVIDER => Ok(Self::Token {
                json: payload.to_owned(),
            }),
            _ => {
                let request: crate::dto::PasswordCredential =
                    serde_json::from_str(payload).context("cannot read the server credential")?;
                Ok(Self::Password {
                    server: request.server,
                    username: request.username,
                    password: request.password,
                    device_id: request.device_id,
                    device: request.device,
                })
            }
        }
    }
}

/// Opens one server account from a credential.
#[async_trait]
pub(crate) trait ServerOpener: Send + Sync {
    /// Opens the account the credential names.
    async fn open(&self, credential: &ServerCredential) -> Result<OpenedSession>;
}

/// One self-hosted server account slot.
///
/// The credential belongs to the Android application, which keeps it encrypted and hands it
/// over when a session is opened. The slot therefore restores nothing on its own: the app asks
/// for the account it stored.
pub(crate) struct ServerAccount {
    key: AccountKey,
    provider: ProviderId,
    name: String,
    opener: Arc<dyn ServerOpener>,
}

impl ServerAccount {
    /// Builds the account slot around its stable identity.
    pub(crate) fn new(
        key: AccountKey,
        provider: ProviderId,
        name: String,
        opener: Arc<dyn ServerOpener>,
    ) -> Self {
        Self {
            key,
            provider,
            name,
            opener,
        }
    }

    /// The stable identity of this account slot.
    pub(crate) fn key(&self) -> &AccountKey {
        &self.key
    }

    /// Opens the account the credential names.
    pub(crate) async fn open(&self, credential: &ServerCredential) -> Result<OpenedSession> {
        self.opener.open(credential).await
    }
}

#[async_trait]
impl AccountBackend for ServerAccount {
    fn key(&self) -> &AccountKey {
        &self.key
    }

    fn descriptor(&self) -> AccountDescriptor {
        AccountDescriptor {
            key: self.key.clone(),
            name: Some(self.name.clone()),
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
        let credential = ServerCredential::from_sign_in(method).with_context(|| {
            format!(
                "the {} account does not sign in this way",
                self.provider.as_str()
            )
        })?;
        self.open(&credential).await
    }

    fn sign_out(&self) {}
}

/// The registered family of one self-hosted server provider.
pub(crate) struct ServerProviderBackend {
    account: Arc<ServerAccount>,
    method: SignInMethod,
}

impl ServerProviderBackend {
    /// Builds the provider family around its one account slot.
    ///
    /// The method is how the listener opens an account: an address and a password for a server
    /// that has them, and a browser for one that hands out a token.
    pub(crate) fn new(account: Arc<ServerAccount>, method: SignInMethod) -> Self {
        Self { account, method }
    }
}

impl ProviderBackend for ServerProviderBackend {
    fn descriptor(&self) -> ProviderDescriptor {
        ProviderDescriptor {
            id: self.account.provider.clone(),
            name: self.account.name.clone(),
            sign_in_methods: vec![self.method],
            keeps_several_accounts: true,
            protected: false,
            public_artwork: false,
        }
    }

    fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
        vec![self.account.clone()]
    }
}

/// The stable identity of one server account slot.
pub(crate) fn key(provider: &str) -> Result<AccountKey> {
    Ok(AccountKey::new(
        ProviderId::new(provider)?,
        provider_session::AccountSlot::new(provider)?,
    ))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_server_account_keeps_its_stable_identity() {
        let key = key("subsonic").unwrap();

        assert_eq!(key.provider.as_str(), "subsonic");
        assert_eq!(key.slot.as_str(), "subsonic");
    }

    #[test]
    fn a_server_account_signs_in_with_credentials() {
        let account = ServerAccount::new(
            key("subsonic").unwrap(),
            ProviderId::new("subsonic").unwrap(),
            "Subsonic".to_owned(),
            Arc::new(Refuses),
        );
        let backend = ServerProviderBackend::new(Arc::new(account), SignInMethod::Credentials);
        let descriptor = backend.descriptor();

        assert_eq!(descriptor.id.as_str(), "subsonic");
        assert_eq!(descriptor.sign_in_methods, vec![SignInMethod::Credentials]);
        assert_eq!(backend.accounts().len(), 1);
    }

    /// A provider that signs in through a browser says so, so the app knows to open one.
    #[test]
    fn a_browser_provider_says_how_it_signs_in() {
        let account = ServerAccount::new(
            key("plex").unwrap(),
            ProviderId::new("plex").unwrap(),
            "Plex".to_owned(),
            Arc::new(Refuses),
        );
        let backend = ServerProviderBackend::new(Arc::new(account), SignInMethod::Default);

        assert_eq!(
            backend.descriptor().sign_in_methods,
            vec![SignInMethod::Default]
        );
    }

    /// An opener that refuses every credential, for the shape of the family alone.
    struct Refuses;

    #[async_trait]
    impl ServerOpener for Refuses {
        async fn open(&self, _credential: &ServerCredential) -> Result<OpenedSession> {
            anyhow::bail!("this opener refuses every credential")
        }
    }
}
