use std::collections::{BTreeMap, BTreeSet};
use std::sync::Arc;

use crate::backend::{AccountBackend, ProviderBackend};
use crate::identity::{AccountKey, ProviderId};

/// The providers and account slots available to an application.
#[derive(Default)]
pub struct ProviderRegistry {
    providers: BTreeMap<ProviderId, Arc<dyn ProviderBackend>>,
    accounts: BTreeMap<AccountKey, Arc<dyn AccountBackend>>,
}

impl ProviderRegistry {
    /// Creates an empty registry.
    pub fn new() -> Self {
        Self::default()
    }

    /// Registers one provider and the account slots it exposes.
    ///
    /// The provider id and every account key must agree, and neither a
    /// provider id nor an account key may be registered twice.
    pub fn register(&mut self, provider: Arc<dyn ProviderBackend>) -> anyhow::Result<()> {
        let descriptor = provider.descriptor();
        anyhow::ensure!(
            !self.providers.contains_key(&descriptor.id),
            "the provider {} is already registered",
            descriptor.id,
        );

        let mut accounts = Vec::new();
        let mut account_keys = BTreeSet::new();
        for account in provider.accounts() {
            let key = account.key().clone();
            anyhow::ensure!(
                key.provider == descriptor.id,
                "the account {} belongs to {}, not {}",
                key.slot,
                key.provider,
                descriptor.id,
            );
            anyhow::ensure!(
                !self.accounts.contains_key(&key) && account_keys.insert(key.clone()),
                "the account {} is already registered",
                key,
            );
            accounts.push((key, account));
        }

        self.providers.insert(descriptor.id, provider);
        self.accounts.extend(accounts);
        Ok(())
    }

    /// Returns every registered provider in stable id order.
    pub fn providers(&self) -> Vec<Arc<dyn ProviderBackend>> {
        self.providers.values().cloned().collect()
    }

    /// Returns one provider by its exact id.
    pub fn provider(&self, id: &ProviderId) -> Option<Arc<dyn ProviderBackend>> {
        self.providers.get(id).cloned()
    }

    /// Returns every registered account in stable key order.
    pub fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
        self.accounts.values().cloned().collect()
    }

    /// Returns one account by its exact provider and slot.
    pub fn account(&self, key: &AccountKey) -> Option<Arc<dyn AccountBackend>> {
        self.accounts.get(key).cloned()
    }
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;

    use music::{InputSource, PromptSink, SignIn};

    use super::*;
    use crate::backend::{AccountDescriptor, OpenedSession, ProviderDescriptor};
    use crate::identity::AccountSlot;

    #[test]
    fn account_lookup_uses_the_exact_provider_and_slot() {
        let provider = ProviderId::new("subsonic").unwrap();
        let slot = AccountSlot::new("subsonic-19a3f2b1c4d").unwrap();
        let key = AccountKey::new(provider.clone(), slot);
        let mut registry = ProviderRegistry::new();
        registry
            .register(Arc::new(TestProvider {
                id: provider.clone(),
                accounts: vec![Arc::new(TestAccount { key: key.clone() })],
            }))
            .unwrap();

        assert!(registry.account(&key).is_some());
        assert!(
            registry
                .account(&AccountKey::new(
                    provider,
                    AccountSlot::new("other").unwrap()
                ))
                .is_none()
        );
    }

    #[test]
    fn duplicate_providers_and_account_keys_are_rejected() {
        let provider = ProviderId::new("youtube").unwrap();
        let key = AccountKey::new(provider.clone(), AccountSlot::new("youtube").unwrap());
        let backend = || {
            Arc::new(TestProvider {
                id: provider.clone(),
                accounts: vec![Arc::new(TestAccount { key: key.clone() })],
            }) as Arc<dyn ProviderBackend>
        };
        let mut registry = ProviderRegistry::new();
        registry.register(backend()).unwrap();

        assert!(registry.register(backend()).is_err());
    }

    #[test]
    fn one_provider_cannot_register_the_same_account_twice() {
        let provider = ProviderId::new("youtube").unwrap();
        let key = AccountKey::new(provider.clone(), AccountSlot::new("youtube").unwrap());
        let mut registry = ProviderRegistry::new();

        let error = registry
            .register(Arc::new(TestProvider {
                id: provider,
                accounts: vec![
                    Arc::new(TestAccount { key: key.clone() }),
                    Arc::new(TestAccount { key }),
                ],
            }))
            .unwrap_err();

        assert!(error.to_string().contains("already registered"));
    }

    #[test]
    fn an_account_cannot_belong_to_another_provider() {
        let provider = ProviderId::new("youtube").unwrap();
        let account_provider = ProviderId::new("spotify").unwrap();
        let mut registry = ProviderRegistry::new();

        let error = registry
            .register(Arc::new(TestProvider {
                id: provider,
                accounts: vec![Arc::new(TestAccount {
                    key: AccountKey::new(account_provider, AccountSlot::new("spotify").unwrap()),
                })],
            }))
            .unwrap_err();

        assert!(error.to_string().contains("belongs to"));
    }

    struct TestProvider {
        id: ProviderId,
        accounts: Vec<Arc<dyn AccountBackend>>,
    }

    impl ProviderBackend for TestProvider {
        fn descriptor(&self) -> ProviderDescriptor {
            ProviderDescriptor {
                id: self.id.clone(),
                name: "Test".to_owned(),
                sign_in_methods: Vec::new(),
                keeps_several_accounts: false,
                protected: false,
                public_artwork: false,
            }
        }

        fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
            self.accounts.clone()
        }
    }

    struct TestAccount {
        key: AccountKey,
    }

    #[async_trait::async_trait]
    impl AccountBackend for TestAccount {
        fn key(&self) -> &AccountKey {
            &self.key
        }

        fn descriptor(&self) -> AccountDescriptor {
            AccountDescriptor {
                key: self.key.clone(),
                name: None,
                detail: None,
                location: None,
                stored: false,
                guest: true,
            }
        }

        async fn restore(&self) -> anyhow::Result<Option<OpenedSession>> {
            Ok(None)
        }

        async fn sign_in(
            &self,
            _method: SignIn,
            _prompt: PromptSink,
            _input: InputSource,
        ) -> anyhow::Result<OpenedSession> {
            anyhow::bail!("the test account cannot sign in")
        }

        fn sign_out(&self) {}
    }
}
