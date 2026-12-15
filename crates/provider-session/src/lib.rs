//! Provider and account lifecycle shared by Sonora's application roots.
//!
//! The crate owns provider identity, registration, and the lifetime of the
//! open catalog session. It deliberately knows nothing about desktop playback,
//! Android Media3, credential storage, browser windows, or GPUI state.

mod backend;
mod identity;
mod manager;
mod registry;
mod services;

pub use backend::{
    AccountBackend, AccountDescriptor, CatalogSession, OpenedSession, ProviderBackend,
    ProviderDescriptor, SignInMethod,
};
pub use identity::{AccountKey, AccountSlot, ProviderId};
pub use manager::{ActiveSession, SessionManager, SessionOutcome, SessionStatus};
pub use registry::ProviderRegistry;
pub use services::SessionServices;
