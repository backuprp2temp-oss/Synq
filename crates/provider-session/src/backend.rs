use std::sync::Arc;

use async_trait::async_trait;
use music::{
    CapabilityDescriptor, Features, InputSource, MusicApi, PromptSink, Shape, SignIn, UserProfile,
};

use crate::identity::{AccountKey, ProviderId};
use crate::services::SessionServices;

/// The provider information an application can show without opening an account.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct ProviderDescriptor {
    pub id: ProviderId,
    pub name: String,
    pub sign_in_methods: Vec<SignInMethod>,
    pub keeps_several_accounts: bool,
    pub protected: bool,
    pub public_artwork: bool,
}

/// One way a listener can open an account with a provider.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SignInMethod {
    Default,
    Anonymous,
    Secret,
    Path,
    Credentials,
    /// The cookies of a browser session, which the listener signs in with and hands over.
    Cookie,
}

/// The account information an application can show without opening the account.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct AccountDescriptor {
    pub key: AccountKey,
    pub name: Option<String>,
    pub detail: Option<String>,
    pub location: Option<String>,
    pub stored: bool,
    pub guest: bool,
}

/// The portable catalog half of an open provider account.
pub struct CatalogSession {
    pub profile: UserProfile,
    pub api: Arc<dyn MusicApi>,
    pub features: Features,
    pub shape: Shape,
    pub authenticated: bool,
}

impl CatalogSession {
    /// Returns the stable capability descriptor for this open account.
    pub fn capabilities(&self) -> CapabilityDescriptor {
        self.features.descriptor()
    }
}

/// The platform services attached to one open provider account.
pub struct OpenedSession {
    pub catalog: CatalogSession,
    pub services: SessionServices,
}

/// One provider family registered with the application.
pub trait ProviderBackend: Send + Sync {
    /// Returns the provider's stable description.
    fn descriptor(&self) -> ProviderDescriptor;

    /// Returns every account slot this provider currently exposes.
    fn accounts(&self) -> Vec<Arc<dyn AccountBackend>>;
}

/// One account slot that can be restored, opened, or signed out.
#[async_trait]
pub trait AccountBackend: Send + Sync {
    /// Returns the exact provider and slot this backend owns.
    fn key(&self) -> &AccountKey;

    /// Returns the account's display information.
    fn descriptor(&self) -> AccountDescriptor;

    /// Restores a stored account, or answers `None` when it has no stored sign-in.
    async fn restore(&self) -> anyhow::Result<Option<OpenedSession>>;

    /// Opens a new account and may ask the application for sign-in input.
    async fn sign_in(
        &self,
        method: SignIn,
        prompt: PromptSink,
        input: InputSource,
    ) -> anyhow::Result<OpenedSession>;

    /// Removes credentials and cached data owned by this backend.
    ///
    /// A platform-owned credential store is removed by the application root,
    /// which owns the platform encryption and transaction rules.
    fn sign_out(&self);
}
