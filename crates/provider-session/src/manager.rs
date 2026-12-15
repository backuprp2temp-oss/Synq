use std::sync::{Arc, Mutex};

use anyhow::Context as _;
use music::{InputSource, PromptSink, SignIn, SignInPrompt};

use crate::backend::{CatalogSession, OpenedSession};
use crate::identity::AccountKey;
use crate::registry::ProviderRegistry;
use crate::services::SessionServices;

/// The provider account currently open in an application.
pub struct ActiveSession {
    pub account: AccountKey,
    pub catalog: CatalogSession,
    pub services: SessionServices,
}

/// The state of the selected provider account.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum SessionStatus {
    Empty,
    Restoring(AccountKey),
    Authorizing(AccountKey, Option<SignInPrompt>),
    Active(AccountKey),
    Missing(AccountKey),
    Failed(AccountKey, String),
}

/// The result of one restore or sign-in operation.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SessionOutcome {
    Activated,
    Missing,
    Stale,
}

struct State {
    generation: u64,
    selected: Option<AccountKey>,
    status: SessionStatus,
    active: Option<Arc<ActiveSession>>,
}

/// Owns provider selection and the lifetime of the open provider account.
///
/// The manager does not persist the selection, run browser windows, or own
/// network tasks. The application root starts those tasks and persists the
/// selected key that the manager reports. A pending transition leaves no
/// active account, so a failed restore can never expose one account's catalog
/// under another account's selection.
pub struct SessionManager {
    registry: ProviderRegistry,
    state: Arc<Mutex<State>>,
}

impl SessionManager {
    /// Creates a manager over one registered provider set.
    pub fn new(registry: ProviderRegistry) -> Self {
        Self {
            registry,
            state: Arc::new(Mutex::new(State {
                generation: 0,
                selected: None,
                status: SessionStatus::Empty,
                active: None,
            })),
        }
    }

    /// Returns the registered providers and accounts.
    pub fn registry(&self) -> &ProviderRegistry {
        &self.registry
    }

    /// Returns the current lifecycle state.
    pub fn status(&self) -> SessionStatus {
        self.state().status.clone()
    }

    /// Returns the selected account key, even while restoration is in progress.
    pub fn selected(&self) -> Option<AccountKey> {
        self.state().selected.clone()
    }

    /// Returns the currently open account, when one is open.
    pub fn active(&self) -> Option<Arc<ActiveSession>> {
        self.state().active.clone()
    }

    /// Restores one stored account and opens it when it is available.
    pub async fn restore(&self, key: AccountKey) -> anyhow::Result<SessionOutcome> {
        let account = self
            .registry
            .account(&key)
            .with_context(|| format!("the account {key} is not registered"))?;
        let generation = self.begin(key.clone(), SessionStatus::Restoring(key.clone()));
        let restored = account.restore().await;
        if !self.is_current(generation) {
            return Ok(SessionOutcome::Stale);
        }

        match restored {
            Ok(Some(opened)) => {
                self.activate_current(generation, key, opened);
                Ok(SessionOutcome::Activated)
            }
            Ok(None) => {
                self.fail_current(
                    generation,
                    key.clone(),
                    SessionStatus::Missing(key),
                    "the account has no stored sign-in",
                );
                Ok(SessionOutcome::Missing)
            }
            Err(error) => {
                self.fail_current(
                    generation,
                    key.clone(),
                    SessionStatus::Failed(key, format!("{error:#}")),
                    "the account could not be restored",
                );
                Err(error)
            }
        }
    }

    /// Signs in one account and opens it when the provider accepts the sign-in.
    pub async fn sign_in(
        &self,
        key: AccountKey,
        method: SignIn,
        prompt: PromptSink,
        input: InputSource,
    ) -> anyhow::Result<SessionOutcome> {
        let account = self
            .registry
            .account(&key)
            .with_context(|| format!("the account {key} is not registered"))?;
        let generation = self.begin(key.clone(), SessionStatus::Authorizing(key.clone(), None));
        let prompt = self.prompt_sink(generation, key.clone(), prompt);
        let opened = account.sign_in(method, prompt, input).await;
        if !self.is_current(generation) {
            return Ok(SessionOutcome::Stale);
        }

        match opened {
            Ok(opened) => {
                self.activate_current(generation, key, opened);
                Ok(SessionOutcome::Activated)
            }
            Err(error) => {
                self.fail_current(
                    generation,
                    key.clone(),
                    SessionStatus::Failed(key, format!("{error:#}")),
                    "the account could not be signed in",
                );
                Err(error)
            }
        }
    }

    /// Opens an already prepared session under its exact account key.
    pub fn activate(&self, key: AccountKey, opened: OpenedSession) -> anyhow::Result<()> {
        self.registry
            .account(&key)
            .with_context(|| format!("the account {key} is not registered"))?;
        let generation = self.begin(key.clone(), SessionStatus::Restoring(key.clone()));
        self.activate_current(generation, key, opened);
        Ok(())
    }

    /// Signs out one account and removes its stored credentials.
    pub fn sign_out(&self, key: &AccountKey) -> anyhow::Result<()> {
        let account = self
            .registry
            .account(key)
            .with_context(|| format!("the account {key} is not registered"))?;
        account.sign_out();

        let mut state = self.state();
        if state.selected.as_ref() == Some(key) {
            state.generation = state.generation.wrapping_add(1);
            state.selected = None;
            state.status = SessionStatus::Empty;
            state.active = None;
        }
        Ok(())
    }

    fn begin(&self, key: AccountKey, status: SessionStatus) -> u64 {
        let mut state = self.state();
        state.generation = state.generation.wrapping_add(1);
        state.selected = Some(key);
        state.status = status;
        // The selected account and the open session must never name different
        // scopes. A failed restore therefore leaves no active account rather
        // than exposing the previous one under the failed selection.
        state.active = None;
        state.generation
    }

    fn activate_current(&self, generation: u64, key: AccountKey, opened: OpenedSession) {
        let mut state = self.state();
        if state.generation != generation {
            return;
        }
        state.selected = Some(key.clone());
        state.status = SessionStatus::Active(key.clone());
        state.active = Some(Arc::new(ActiveSession {
            account: key,
            catalog: opened.catalog,
            services: opened.services,
        }));
    }

    fn fail_current(&self, generation: u64, key: AccountKey, status: SessionStatus, context: &str) {
        let mut state = self.state();
        if state.generation != generation {
            return;
        }
        state.selected = Some(key);
        state.status = status;
        // A failed transition must not leave the previous account open under the
        // failed selection. The selection and active session therefore never name
        // different account scopes.
        state.active = None;
        log::warn!("provider session: {context}");
    }

    fn is_current(&self, generation: u64) -> bool {
        self.state().generation == generation
    }

    fn prompt_sink(&self, generation: u64, key: AccountKey, fallback: PromptSink) -> PromptSink {
        let state = Arc::clone(&self.state);
        Arc::new(move |prompt| {
            fallback(prompt.clone());
            if let Ok(mut state) = state.lock()
                && state.generation == generation
            {
                state.status = SessionStatus::Authorizing(key.clone(), Some(prompt));
            }
        })
    }

    fn state(&self) -> std::sync::MutexGuard<'_, State> {
        self.state
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner)
    }
}

#[cfg(test)]
mod tests {
    use std::collections::HashMap;
    use std::sync::{Arc, Mutex};

    use anyhow::Result;
    use music::{
        Album, AlbumDetail, Artist, ArtistProfile, Credit, Features, InputSource, MediaKind,
        MusicApi, Playlist, PlaylistDetail, PromptSink, SavedArtist, Shape, SignIn, Track,
        UserProfile,
    };
    use tokio::sync::oneshot;

    use super::{SessionManager, SessionStatus};
    use crate::backend::{
        AccountBackend, AccountDescriptor, CatalogSession, OpenedSession, ProviderBackend,
        ProviderDescriptor,
    };
    use crate::identity::{AccountKey, AccountSlot, ProviderId};
    use crate::registry::ProviderRegistry;
    use crate::services::SessionServices;

    #[tokio::test]
    async fn a_pending_or_failed_transition_clears_the_previous_active_account() {
        let provider_id = ProviderId::new("test").unwrap();
        let first_key = AccountKey::new(provider_id.clone(), AccountSlot::new("first").unwrap());
        let second_key = AccountKey::new(provider_id.clone(), AccountSlot::new("second").unwrap());
        let (started_tx, started_rx) = oneshot::channel();
        let (release_tx, release_rx) = oneshot::channel();
        let first = Arc::new(TestAccount {
            key: first_key.clone(),
            restore: Mutex::new(Some(RestoreBehavior::Ready)),
        });
        let second = Arc::new(TestAccount {
            key: second_key.clone(),
            restore: Mutex::new(Some(RestoreBehavior::Pending {
                started: started_tx,
                release: release_rx,
            })),
        });
        let mut registry = ProviderRegistry::new();
        registry
            .register(Arc::new(TestProvider {
                id: provider_id,
                accounts: vec![first, second],
            }))
            .unwrap();
        let manager = Arc::new(SessionManager::new(registry));
        manager
            .activate(first_key.clone(), opened_session(&first_key))
            .unwrap();

        assert_eq!(manager.selected(), Some(first_key.clone()));
        assert_eq!(manager.active().unwrap().account, first_key);

        let restoring_manager = Arc::clone(&manager);
        let restoring_key = second_key.clone();
        let restore = tokio::spawn(async move { restoring_manager.restore(restoring_key).await });
        started_rx.await.unwrap();

        assert_eq!(manager.selected(), Some(second_key.clone()));
        assert_eq!(
            manager.status(),
            SessionStatus::Restoring(second_key.clone())
        );
        assert!(manager.active().is_none());

        release_tx.send(()).unwrap();
        assert!(restore.await.unwrap().is_err());

        assert_eq!(manager.selected(), Some(second_key.clone()));
        assert!(manager.active().is_none());
        assert!(matches!(
            manager.status(),
            SessionStatus::Failed(key, _) if key == second_key
        ));
    }

    /// The restore behavior of one test account.
    enum RestoreBehavior {
        /// Opens a session immediately.
        Ready,
        /// Waits for the test to release it, then fails.
        Pending {
            started: oneshot::Sender<()>,
            release: oneshot::Receiver<()>,
        },
    }

    /// One provider account used by the session-manager regression test.
    struct TestAccount {
        key: AccountKey,
        restore: Mutex<Option<RestoreBehavior>>,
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
                stored: true,
                guest: false,
            }
        }

        async fn restore(&self) -> Result<Option<OpenedSession>> {
            let behavior = self.restore.lock().unwrap().take();
            match behavior {
                Some(RestoreBehavior::Ready) => Ok(Some(opened_session(&self.key))),
                Some(RestoreBehavior::Pending { started, release }) => {
                    let _ = started.send(());
                    let _ = release.await;
                    anyhow::bail!("the test account could not be restored")
                }
                None => Ok(None),
            }
        }

        async fn sign_in(
            &self,
            _method: SignIn,
            _prompt: PromptSink,
            _input: InputSource,
        ) -> Result<OpenedSession> {
            anyhow::bail!("the test account cannot sign in")
        }

        fn sign_out(&self) {}
    }

    /// The provider family used by the session-manager regression test.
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
                keeps_several_accounts: true,
                protected: false,
                public_artwork: false,
            }
        }

        fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
            self.accounts.clone()
        }
    }

    /// Builds one open test session for an account key.
    fn opened_session(key: &AccountKey) -> OpenedSession {
        OpenedSession {
            catalog: CatalogSession {
                profile: UserProfile {
                    id: key.slot.as_str().to_owned(),
                    display_name: key.slot.as_str().to_owned(),
                    avatar: None,
                },
                api: Arc::new(TestApi),
                features: Features::default(),
                shape: Shape::Saved,
                authenticated: true,
            },
            services: SessionServices::default(),
        }
    }

    /// A provider-neutral music API whose catalog methods are never called by this test.
    struct TestApi;

    #[async_trait::async_trait]
    impl MusicApi for TestApi {
        fn share_url(&self, _kind: MediaKind, _id: &str) -> Option<String> {
            None
        }

        async fn profile(&self) -> Result<UserProfile> {
            Ok(UserProfile::default())
        }

        async fn artist(&self, _artist_id: &str) -> Result<Artist> {
            Ok(Artist::default())
        }

        async fn artist_profile(&self, _artist_id: &str) -> Result<ArtistProfile> {
            Ok(ArtistProfile::default())
        }

        async fn artist_images(&self, _ids: Vec<String>) -> Result<HashMap<String, String>> {
            Ok(HashMap::new())
        }

        async fn saved_tracks(&self) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }

        async fn set_track_saved(&self, _track_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn track(&self, _track_id: &str) -> Result<Track> {
            Ok(Track::default())
        }

        async fn credits(&self, _track_id: &str) -> Result<Vec<Credit>> {
            Ok(Vec::new())
        }

        async fn playlists(&self) -> Result<Vec<Playlist>> {
            Ok(Vec::new())
        }

        async fn create_playlist(&self, _name: &str) -> Result<String> {
            Ok(String::new())
        }

        async fn rename_playlist(&self, _playlist_id: &str, _name: &str) -> Result<()> {
            Ok(())
        }

        async fn delete_playlist(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn remove_playlist_from_library(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn add_playlist_to_library(&self, _playlist_id: &str) -> Result<()> {
            Ok(())
        }

        async fn add_track_to_playlist(&self, _playlist_id: &str, _track_id: &str) -> Result<()> {
            Ok(())
        }

        async fn remove_track_from_playlist(
            &self,
            _playlist_id: &str,
            _track_id: &str,
        ) -> Result<()> {
            Ok(())
        }

        async fn saved_albums(&self) -> Result<Vec<Album>> {
            Ok(Vec::new())
        }

        async fn saved_artists(&self) -> Result<Vec<SavedArtist>> {
            Ok(Vec::new())
        }

        async fn set_artist_saved(&self, _artist_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn set_album_saved(&self, _album_id: &str, _saved: bool) -> Result<()> {
            Ok(())
        }

        async fn album(&self, _album_id: &str) -> Result<AlbumDetail> {
            Ok(AlbumDetail::default())
        }

        async fn album_tracks(&self, _album_id: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }

        async fn playlist(&self, _playlist_id: &str) -> Result<PlaylistDetail> {
            Ok(PlaylistDetail::default())
        }

        async fn playlist_tracks(&self, _playlist_id: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }

        async fn playlist_covers(&self, _playlist_id: &str, _wanted: usize) -> Result<Vec<String>> {
            Ok(Vec::new())
        }

        async fn search(&self, _query: &str) -> Result<Vec<Track>> {
            Ok(Vec::new())
        }
    }
}
