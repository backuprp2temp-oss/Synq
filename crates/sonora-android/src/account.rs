//! The provider accounts, as Android sees them.
//!
//! An account is opened from a credential the Android application keeps encrypted: the address,
//! the name and the password of a self-hosted server, or the provider's own token after the
//! listener approves a sign-in in a browser. The native runtime never writes one itself, so
//! every provider shares this one flow, and a provider that comes later needs no change to the
//! bridge, the queue, or the screens.

use std::sync::Arc;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use music::SignIn;
use provider_session::{
    AccountBackend, AccountDescriptor, AccountKey, OpenedSession, ProviderBackend,
    ProviderDescriptor, ProviderId, SignInMethod,
};

/// The credential one account is opened with.
///
/// A provider either signs in with an address, a name and a password, or hands out a token
/// after the listener approves a sign-in in a browser. The credential is the provider's own, so
/// a provider that comes later needs no change to the bridge.
#[cfg_attr(
    not(test),
    expect(dead_code, reason = "kept for provider-neutral account contract")
)]
#[derive(Clone, Debug)]
pub(crate) enum AccountCredential {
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
    #[expect(dead_code, reason = "kept for provider-neutral account contract")]
    Token {
        /// The credential the provider wrote, read back the way that provider wrote it.
        json: String,
    },
}

impl AccountCredential {
    /// Reads the credential of one sign-in request.
    pub(crate) fn from_sign_in(method: SignIn) -> Result<Self> {
        let SignIn::Credentials {
            server,
            username,
            password,
        } = method
        else {
            anyhow::bail!("an account signs in with an address, a name and a password")
        };
        Ok(Self::Password {
            server,
            username,
            password,
            device_id: String::new(),
            device: String::new(),
        })
    }

    /// Reads the credential of a self-hosted server from the payload the app kept.
    ///
    /// The payload is the app's own shape, so the runtime reads it here and the provider never
    /// has to know how the app keeps it.
    #[cfg_attr(
        not(test),
        expect(dead_code, reason = "kept for provider-neutral account contract")
    )]
    pub(crate) fn password(payload: &str) -> Result<Self> {
        let request: crate::dto::PasswordCredential =
            serde_json::from_str(payload).context("cannot read the account credential")?;
        Ok(Self::Password {
            server: request.server,
            username: request.username,
            password: request.password,
            device_id: request.device_id,
            device: request.device,
        })
    }

    /// Reads the credential of a provider that signed in through a browser.
    ///
    /// The json is the provider's own, so the runtime reads it the way that provider writes it
    /// and the app never has to know what is inside it.
    #[expect(dead_code, reason = "kept for provider-neutral account contract")]
    pub(crate) fn token(payload: &str) -> Self {
        Self::Token {
            json: payload.to_owned(),
        }
    }
}

/// Opens one account from a credential.
#[async_trait]
pub(crate) trait AccountOpener: Send + Sync {
    /// Reads the credential of this provider from the payload the app kept.
    ///
    /// Each provider reads its own credential, so the app never has to know what a provider
    /// writes and a provider that comes later needs no change here.
    fn read(&self, payload: &str) -> Result<AccountCredential>;

    /// Opens the account the credential names.
    async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession>;

    /// The credential the open session holds now, when the provider renews one.
    ///
    /// A provider whose credential never changes has none to report, and the application keeps
    /// what it stored. A provider that renews its session replaces the credential, and the
    /// application asks for it here so it can keep the new one.
    fn credential(&self) -> Option<String> {
        None
    }
}

/// One account slot of a provider.
///
/// The credential belongs to the Android application, which keeps it encrypted and hands it
/// over when a session is opened. The slot therefore restores nothing on its own: the app asks
/// for the account it stored.
pub(crate) struct ProviderAccount {
    key: AccountKey,
    provider: ProviderId,
    name: String,
    opener: Arc<dyn AccountOpener>,
}

impl ProviderAccount {
    /// Builds the account slot around its stable identity.
    #[cfg_attr(
        not(test),
        expect(dead_code, reason = "kept for provider-neutral account contract")
    )]
    pub(crate) fn new(
        key: AccountKey,
        provider: ProviderId,
        name: String,
        opener: Arc<dyn AccountOpener>,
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

    /// Reads the credential of this provider from the payload the app kept.
    pub(crate) fn read(&self, payload: &str) -> Result<AccountCredential> {
        self.opener.read(payload)
    }

    /// Opens the account the credential names.
    pub(crate) async fn open(&self, credential: &AccountCredential) -> Result<OpenedSession> {
        self.opener.open(credential).await
    }

    /// The credential the open session holds now, when the provider renews one.
    pub(crate) fn credential(&self) -> Option<String> {
        self.opener.credential()
    }
}

#[async_trait]
impl AccountBackend for ProviderAccount {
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
        let credential = AccountCredential::from_sign_in(method).with_context(|| {
            format!(
                "the {} account does not sign in this way",
                self.provider.as_str()
            )
        })?;
        self.open(&credential).await
    }

    fn sign_out(&self) {}
}

/// The registered family of one provider.
#[cfg_attr(
    not(test),
    expect(dead_code, reason = "kept for provider-neutral account contract")
)]
pub(crate) struct AccountProviderBackend {
    account: Arc<ProviderAccount>,
    method: SignInMethod,
}

impl AccountProviderBackend {
    /// Builds the provider family around its one account slot.
    ///
    /// The method is how the listener opens an account: an address and a password for a server
    /// that has them, and a browser for one that hands out a token.
    #[cfg_attr(
        not(test),
        expect(dead_code, reason = "kept for provider-neutral account contract")
    )]
    pub(crate) fn new(account: Arc<ProviderAccount>, method: SignInMethod) -> Self {
        Self { account, method }
    }
}

impl ProviderBackend for AccountProviderBackend {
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

/// The stable identity of one provider account slot.
#[cfg_attr(
    not(test),
    expect(dead_code, reason = "kept for provider-neutral account contract")
)]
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
    fn a_provider_account_keeps_its_stable_identity() {
        let key = key("subsonic").unwrap();

        assert_eq!(key.provider.as_str(), "subsonic");
        assert_eq!(key.slot.as_str(), "subsonic");
    }

    #[test]
    fn a_provider_account_signs_in_with_credentials() {
        let account = ProviderAccount::new(
            key("subsonic").unwrap(),
            ProviderId::new("subsonic").unwrap(),
            "Subsonic".to_owned(),
            Arc::new(Refuses),
        );
        let backend = AccountProviderBackend::new(Arc::new(account), SignInMethod::Credentials);
        let descriptor = backend.descriptor();

        assert_eq!(descriptor.id.as_str(), "subsonic");
        assert_eq!(descriptor.sign_in_methods, vec![SignInMethod::Credentials]);
        assert_eq!(backend.accounts().len(), 1);
    }

    /// A provider that signs in through a browser says so, so the app knows to open one.
    #[test]
    fn a_browser_provider_says_how_it_signs_in() {
        let account = ProviderAccount::new(
            key("plex").unwrap(),
            ProviderId::new("plex").unwrap(),
            "Plex".to_owned(),
            Arc::new(Refuses),
        );
        let backend = AccountProviderBackend::new(Arc::new(account), SignInMethod::Default);

        assert_eq!(
            backend.descriptor().sign_in_methods,
            vec![SignInMethod::Default]
        );
    }

    /// An opener that refuses every credential, for the shape of the family alone.
    struct Refuses;

    #[async_trait]
    impl AccountOpener for Refuses {
        fn read(&self, _payload: &str) -> Result<AccountCredential> {
            anyhow::bail!("this opener reads no credential")
        }

        async fn open(&self, _credential: &AccountCredential) -> Result<OpenedSession> {
            anyhow::bail!("this opener refuses every credential")
        }
    }
}
