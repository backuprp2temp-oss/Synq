use std::any::{Any, TypeId};
use std::collections::HashMap;
use std::sync::Arc;

/// Runtime-only services attached to an open provider account.
///
/// Desktop attaches its playback factory and Android attaches its source
/// resolver here. The map is never persisted and the shared session manager
/// never inspects what a service means.
#[derive(Clone, Default)]
pub struct SessionServices(HashMap<TypeId, Arc<dyn Any + Send + Sync>>);

impl SessionServices {
    /// Attaches one service under its concrete type.
    pub fn insert<T>(&mut self, service: Arc<T>)
    where
        T: Any + Send + Sync,
    {
        self.0.insert(TypeId::of::<T>(), service);
    }

    /// Returns the service attached under `T`, if there is one.
    pub fn get<T>(&self) -> Option<Arc<T>>
    where
        T: Any + Send + Sync,
    {
        self.0
            .get(&TypeId::of::<T>())
            .cloned()
            .and_then(|service| service.downcast::<T>().ok())
    }

    /// Whether a service is attached under `T`.
    pub fn has<T>(&self) -> bool
    where
        T: Any + Send + Sync,
    {
        self.0.contains_key(&TypeId::of::<T>())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[derive(Debug)]
    struct TestService;

    #[test]
    fn services_are_found_by_their_explicit_type() {
        let mut services = SessionServices::default();
        services.insert(Arc::new(TestService));

        assert!(services.has::<TestService>());
        assert!(services.get::<TestService>().is_some());
        assert!(!services.has::<String>());
    }
}
