use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex, OnceLock, RwLock};
use std::time::Duration;

use anyhow::{Context as _, Result};
use async_trait::async_trait;
use music::{MusicApi, Shape, SignIn, SignInFailure, SignInProblem, UserProfile};
use provider_session::{
    AccountBackend, AccountDescriptor, AccountKey, AccountSlot, ActiveSession, OpenedSession,
    ProviderBackend, ProviderDescriptor, ProviderId, ProviderRegistry, SessionManager,
    SessionServices, SignInMethod,
};
use tokio::sync::{Mutex as AsyncMutex, OwnedRwLockReadGuard, RwLock as AsyncRwLock};
use youtube::{AuthenticatedClient, GuestClient, YouTubeAccount};

use crate::dto::{
    AccountDescriptorDto, ProfileDto, ProviderDescriptorDto, ProviderScopeDto, ProvidersDto,
    SessionDto, StreamSourceDto, YouTubeAccountDto, YouTubeAccountsDto, YouTubeSignInDto,
};

const PROFILE_VALIDATION_TIMEOUT: Duration = Duration::from_secs(15);

/// The native runtime's active provider session.
pub(crate) struct ProviderRuntime {
    manager: SessionManager,
    guest: Arc<YouTubeGuestAccount>,
    signed_in: Arc<YouTubeSignedInAccount>,
    /// The provider accounts, by the provider id that owns them.
    accounts: HashMap<String, Arc<crate::account::ProviderAccount>>,
    transition: Arc<AsyncRwLock<()>>,
    prepared: Mutex<Option<PreparedYouTubeSession>>,
    /// The account sessions waiting for Android's durable credential commit.
    prepared_accounts: Mutex<HashMap<String, PreparedAccountSession>>,
    /// How this installation is known to plex.tv, which the sign-in may name better.
    plex_identity: Arc<Mutex<crate::plex::PlexIdentity>>,
    /// The Plex sign-in in progress, waiting for the listener's approval and their choices.
    plex_link: AsyncMutex<Option<crate::plex::PlexLink>>,
    /// The Tidal sign-in in progress, waiting for the listener to approve the code.
    tidal_sign_in: AsyncMutex<Option<crate::tidal::TidalSignIn>>,
    /// The app's private data directory, where the runtime keeps what it owns.
    data_root: PathBuf,
    /// The listener's own music, as the platform's media index knows it.
    local: Mutex<Arc<local::catalogue::LocalCatalogue>>,
    /// The songs each artist page already showed, so the catalogue read can rank around them.
    artist_pages: Mutex<HashMap<String, Vec<music::Track>>>,
    /// The play log of the app, below its private data directory.
    play_log: Arc<crate::history::PlayLog>,
    /// The search history of the app, below its private data directory.
    search_history: Arc<crate::search::SearchHistory>,
    /// The provider's saved library, as the search ranks its answers against it.
    library: Mutex<Arc<LibrarySnapshot>>,
    /// The scrobbling accounts, the play in hand and the backlog.
    scrobbling: Arc<crate::scrobble::Scrobbling>,
}

/// The provider's saved library, as the search ranks its answers against it.
pub(crate) struct LibrarySnapshot {
    pub tracks: Vec<music::Track>,
    pub albums: Vec<music::Album>,
    pub playlists: Vec<music::Playlist>,
}

impl LibrarySnapshot {
    /// A library that holds nothing, before the app has read one.
    fn empty() -> Self {
        Self {
            tracks: Vec::new(),
            albums: Vec::new(),
            playlists: Vec::new(),
        }
    }
}

/// One validated signed-in session waiting for Android's durable credential commit.
struct PreparedYouTubeSession {
    account_id: String,
    session: SessionDto,
    opened: OpenedSession,
}

/// One validated account session waiting for Android's durable credential commit.
struct PreparedAccountSession {
    session: SessionDto,
    opened: OpenedSession,
}

/// Resolves one provider track to a source the Android media player can request.
#[async_trait]
pub(crate) trait SourceResolver: Send + Sync {
    /// Resolves `track_id` to its current playable source in the given provider scope.
    ///
    /// The source is the one the provider serves at `quality`, or the nearest level it has.
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto>;
}

/// Starts the default guest provider below the Android app's private directories.
pub(crate) fn initialize(cache_root: &str, data_root: &str) -> Result<()> {
    // reqwest is built without a crypto provider of its own, so a client made before this line
    // panics. The desktop app chooses one in its own entry point; Android chooses it here.
    music::tls::install_crypto_provider();
    std::fs::create_dir_all(data_root)
        .context("cannot create the Android app's private data directory")?;
    let guest = Arc::new(
        GuestClient::new(cache_root).context("cannot initialize the YouTube guest client")?,
    );
    let source: Arc<dyn SourceResolver> = Arc::new(YouTubeSource {
        client: YouTubeStreams::Guest(Arc::clone(&guest)),
    });
    let guest_account = Arc::new(YouTubeGuestAccount {
        key: guest_key()?,
        guest: Arc::clone(&guest),
        source: Arc::clone(&source),
    });
    let signed_in = Arc::new(YouTubeSignedInAccount {
        key: signed_in_key()?,
        cache_root: PathBuf::from(cache_root),
    });
    let mut registry = ProviderRegistry::new();
    registry
        .register(Arc::new(YouTubeProviderBackend {
            guest: Arc::clone(&guest_account),
            signed_in: Arc::clone(&signed_in),
        }))
        .context("cannot register the YouTube provider")?;
    let mut accounts: HashMap<String, Arc<crate::account::ProviderAccount>> = HashMap::new();
    for (provider, name, opener) in [
        (
            "subsonic",
            "Subsonic",
            Arc::new(crate::subsonic::SubsonicOpener) as Arc<dyn crate::account::AccountOpener>,
        ),
        (
            "jellyfin",
            "Jellyfin",
            Arc::new(crate::jellyfin::JellyfinOpener) as Arc<dyn crate::account::AccountOpener>,
        ),
    ] {
        let account = Arc::new(crate::account::ProviderAccount::new(
            crate::account::key(provider)?,
            ProviderId::new(provider)?,
            name.to_owned(),
            opener,
        ));
        registry
            .register(Arc::new(crate::account::AccountProviderBackend::new(
                Arc::clone(&account),
                SignInMethod::Credentials,
            )))
            .with_context(|| format!("cannot register the {name} provider"))?;
        accounts.insert(provider.to_owned(), account);
    }
    // Plex signs in through plex.tv, so the app drives its own approval and the runtime only
    // opens the account the app comes back with.
    let plex_identity = Arc::new(Mutex::new(crate::plex::read_identity(Path::new(
        data_root,
    ))?));
    let plex_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::plex::PROVIDER)?,
        ProviderId::new(crate::plex::PROVIDER)?,
        crate::plex::NAME.to_owned(),
        Arc::new(crate::plex::PlexOpener::new(Arc::clone(&plex_identity))),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&plex_account),
            SignInMethod::Default,
        )))
        .context("cannot register the Plex provider")?;
    accounts.insert(crate::plex::PROVIDER.to_owned(), plex_account);
    // Tidal signs in with a device code, so the app drives its own approval and the runtime
    // opens the account the app comes back with.
    let tidal_credential = Arc::new(Mutex::new(None));
    let tidal_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::tidal::PROVIDER)?,
        ProviderId::new(crate::tidal::PROVIDER)?,
        crate::tidal::NAME.to_owned(),
        Arc::new(crate::tidal::TidalOpener::new(Arc::clone(
            &tidal_credential,
        ))),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&tidal_account),
            SignInMethod::Default,
        )))
        .context("cannot register the Tidal provider")?;
    accounts.insert(crate::tidal::PROVIDER.to_owned(), tidal_account);
    // SoundCloud signs in with the cookies of a browser session, so the app hands them over
    // and the runtime opens the account they belong to.
    let soundcloud_credential = Arc::new(Mutex::new(None));
    let soundcloud_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::soundcloud::PROVIDER)?,
        ProviderId::new(crate::soundcloud::PROVIDER)?,
        crate::soundcloud::NAME.to_owned(),
        Arc::new(crate::soundcloud::SoundCloudOpener::new(Arc::clone(
            &soundcloud_credential,
        ))),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&soundcloud_account),
            SignInMethod::Cookie,
        )))
        .context("cannot register the SoundCloud provider")?;
    accounts.insert(crate::soundcloud::PROVIDER.to_owned(), soundcloud_account);
    // Deezer signs in with the cookies of a browser session too, so the app hands them over
    // and the runtime opens the account they belong to.
    let deezer_credential = Arc::new(Mutex::new(None));
    let deezer_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::deezer::PROVIDER)?,
        ProviderId::new(crate::deezer::PROVIDER)?,
        crate::deezer::NAME.to_owned(),
        Arc::new(crate::deezer::DeezerOpener::new(Arc::clone(
            &deezer_credential,
        ))),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&deezer_account),
            SignInMethod::Cookie,
        )))
        .context("cannot register the Deezer provider")?;
    accounts.insert(crate::deezer::PROVIDER.to_owned(), deezer_account);
    // Apple Music signs in with the `media-user-token` cookie and plays protected streams
    // through Android's built-in MediaDrm (Widevine).
    let apple_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::apple::PROVIDER)?,
        ProviderId::new(crate::apple::PROVIDER)?,
        crate::apple::NAME.to_owned(),
        Arc::new(crate::apple::AppleOpener),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&apple_account),
            SignInMethod::Cookie,
        )))
        .context("cannot register the Apple Music provider")?;
    accounts.insert(crate::apple::PROVIDER.to_owned(), apple_account);
    // Spotify signs in via OAuth credential JSON (never the Spotify Web API) and attaches
    // Connect + Jam through the shared provider-neutral RemoteHandle.
    let spotify_account = Arc::new(crate::account::ProviderAccount::new(
        crate::account::key(crate::spotify::PROVIDER)?,
        ProviderId::new(crate::spotify::PROVIDER)?,
        crate::spotify::NAME.to_owned(),
        Arc::new(crate::spotify::SpotifyOpener::new(
            PathBuf::from(data_root).join("spotify"),
        )),
    ));
    registry
        .register(Arc::new(crate::account::AccountProviderBackend::new(
            Arc::clone(&spotify_account),
            SignInMethod::Cookie,
        )))
        .context("cannot register the Spotify provider")?;
    accounts.insert(crate::spotify::PROVIDER.to_owned(), spotify_account);
    let manager = SessionManager::new(registry);
    manager
        .activate(
            guest_account.key.clone(),
            open_guest_session(guest_account.guest.clone(), guest_account.source.clone()),
        )
        .context("cannot activate the YouTube guest provider")?;

    let slot = RUNTIME.get_or_init(|| RwLock::new(None));
    let mut active = slot
        .write()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
    *active = Some(Arc::new(ProviderRuntime {
        manager,
        guest: guest_account,
        signed_in,
        accounts,
        transition: Arc::new(AsyncRwLock::new(())),
        prepared: Mutex::new(None),
        prepared_accounts: Mutex::new(HashMap::new()),
        plex_identity,
        plex_link: AsyncMutex::new(None),
        tidal_sign_in: AsyncMutex::new(None),
        data_root: PathBuf::from(data_root),
        local: Mutex::new(Arc::new(local::catalogue::LocalCatalogue::default())),
        artist_pages: Mutex::new(HashMap::new()),
        play_log: Arc::new(crate::history::PlayLog::at(
            PathBuf::from(data_root).join("history.sqlite"),
        )),
        search_history: Arc::new(crate::search::SearchHistory::at(
            PathBuf::from(data_root).join("search.sqlite"),
        )),
        library: Mutex::new(Arc::new(LibrarySnapshot::empty())),
        scrobbling: crate::scrobble::Scrobbling::new(
            scrobble::Backlog::new(storage::Database::scrobble_at(
                PathBuf::from(data_root).join("scrobble.sqlite"),
            )),
            crate::core::handle()?,
        ),
    }));
    Ok(())
}

/// The active provider session, whose catalog API and source resolver are replaced together.
pub(crate) fn active_session() -> Result<Arc<ActiveSession>> {
    runtime()?
        .manager
        .active()
        .context("the native provider has no active session")
}

/// Keeps the active provider session stable while an ordinary request runs.
///
/// Session changes take the write lock, so a request cannot finish against a
/// session that was replaced while its network work was in flight.
pub(crate) async fn provider_read_guard() -> Result<OwnedRwLockReadGuard<()>> {
    let active = runtime()?;
    Ok(active.transition.clone().read_owned().await)
}

/// The active provider's catalog and library API.
pub(crate) fn api() -> Result<Arc<dyn MusicApi>> {
    Ok(active_session()?.catalog.api.clone())
}

/// The shape of the active provider's catalogue.
///
/// A provider with a saved library answers the songs the listener kept, while one with a
/// fixed catalogue answers everything it serves.
pub(crate) fn shape() -> Result<Shape> {
    Ok(active_session()?.catalog.shape)
}

/// The play log of the app, which holds the plays made on this device.
pub(crate) fn play_log() -> Result<Arc<crate::history::PlayLog>> {
    Ok(Arc::clone(&runtime()?.play_log))
}

/// The scrobbling of the app, with the accounts it holds and the play in hand.
pub(crate) fn scrobbling() -> Result<Arc<crate::scrobble::Scrobbling>> {
    Ok(Arc::clone(&runtime()?.scrobbling))
}

/// The name the active provider is known by, as the app's own messages name it.
pub(crate) fn provider_name() -> Option<String> {
    let active = runtime().ok()?;
    let session = active_session().ok()?;
    let provider = session.account.provider.as_str();
    active
        .manager
        .registry()
        .providers()
        .iter()
        .find_map(|entry| {
            let descriptor = entry.descriptor();
            (descriptor.id.as_str() == provider).then_some(descriptor.name)
        })
}

/// The search history of the app, which holds the results the listener chose.
pub(crate) fn search_history() -> Result<Arc<crate::search::SearchHistory>> {
    Ok(Arc::clone(&runtime()?.search_history))
}

/// The provider's saved library, as the search ranks its answers against it.
pub(crate) fn library() -> Arc<LibrarySnapshot> {
    runtime()
        .ok()
        .and_then(|active| {
            active
                .library
                .lock()
                .ok()
                .map(|library| Arc::clone(&library))
        })
        .unwrap_or_else(|| Arc::new(LibrarySnapshot::empty()))
}

/// Remembers the provider's saved library, so the search ranks its answers against it.
pub(crate) fn remember_library(
    tracks: Vec<music::Track>,
    albums: Vec<music::Album>,
    playlists: Vec<music::Playlist>,
) {
    let Ok(active) = runtime() else {
        return;
    };
    let Ok(mut library) = active.library.lock() else {
        return;
    };
    *library = Arc::new(LibrarySnapshot {
        tracks,
        albums,
        playlists,
    });
}

/// Replaces the catalogue of the listener's own music.
///
/// The catalogue lives beside the provider session rather than inside it, so the files on
/// the device stay in the library whatever provider is signed in.
pub(crate) fn set_local_catalogue(catalogue: crate::local::Catalogue) -> Result<()> {
    let active = runtime()?;
    let mut held = active
        .local
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
    *held = catalogue;
    Ok(())
}

/// The catalogue of the listener's own music, empty before the platform's index is read.
pub(crate) fn local_catalogue() -> crate::local::Catalogue {
    runtime()
        .ok()
        .and_then(|active| {
            active
                .local
                .lock()
                .ok()
                .map(|catalogue| Arc::clone(&catalogue))
        })
        .unwrap_or_else(|| Arc::new(local::catalogue::LocalCatalogue::default()))
}

/// The static slug of the active provider, as the lyrics sources know it.
///
/// The provider id is a stored string, while the lyrics sources match a provider by its
/// slug, so the composition root maps one to the other.
pub(crate) fn provider_slug() -> Result<&'static str> {
    let active = active_session()?;
    match active.account.provider.as_str() {
        "youtube" => Ok("youtube"),
        "subsonic" => Ok("subsonic"),
        "jellyfin" => Ok("jellyfin"),
        // Plex keeps its own words beside the files, but the Android build has no source for
        // them, so a Plex song's lyrics come from the public sources like any other.
        "plex" => Ok("plex"),
        // Tidal's own catalogue has no lyrics of its own, so its songs are looked up by their
        // Tidal id, which the sources that know Tidal understand.
        "tidal" => Ok("tidal"),
        // SoundCloud's own catalogue has no lyrics of its own either, so its songs are looked up
        // by their SoundCloud id.
        "soundcloud" => Ok("soundcloud"),
        // Deezer's own catalogue has no lyrics of its own, so its songs are looked up by their
        // Deezer id.
        "deezer" => Ok("deezer"),
        other => Err(anyhow::anyhow!(
            "the provider {other} has no lyrics source yet"
        )),
    }
}

/// The active provider's playback source resolver and the scope that owns its ids.
pub(crate) fn source() -> Result<(ProviderScopeDto, Arc<dyn SourceResolver>)> {
    let active = active_session()?;
    let scope = ProviderScopeDto {
        provider: active.account.provider.as_str().to_owned(),
        account: active.account.slot.as_str().to_owned(),
        profile: active.catalog.profile.id.clone(),
    };
    let resolver = active
        .services
        .get::<AndroidSourceResolver>()
        .context("the active provider has no Android source resolver")?
        .0
        .clone();
    Ok((scope, resolver))
}

/// The active provider session shown to the Android application.
pub(crate) fn session() -> Result<SessionDto> {
    let active = runtime()?
        .manager
        .active()
        .context("the native provider has no active session")?;
    Ok(session_dto(&active.account, &active.catalog))
}

/// Builds the stable Android view of one provider catalog session.
fn session_dto(key: &AccountKey, catalog: &provider_session::CatalogSession) -> SessionDto {
    SessionDto {
        scope: ProviderScopeDto {
            provider: key.provider.as_str().to_owned(),
            account: key.slot.as_str().to_owned(),
            profile: catalog.profile.id.clone(),
        },
        profile: ProfileDto {
            id: catalog.profile.id.clone(),
            display_name: catalog.profile.display_name.clone(),
            avatar: catalog.profile.avatar.clone(),
        },
        authenticated: catalog.authenticated,
        shape: match catalog.shape {
            Shape::Saved => "saved",
            Shape::Catalog(music::Catalog::Fixed) => "catalog_fixed",
            Shape::Catalog(music::Catalog::Editable) => "catalog_editable",
        }
        .to_owned(),
        capabilities: catalog.capabilities(),
    }
}

/// Remembers the songs an artist page already showed.
///
/// A provider ranks an artist's catalogue around the songs the page already lists, so the
/// catalogue read needs those songs. The page is read again whenever the listener opens it,
/// so the memory holds one page per artist and is dropped when the session changes.
pub(crate) fn remember_artist_top_tracks(id: &str, tracks: Vec<music::Track>) {
    let active = match runtime() {
        Ok(active) => active,
        Err(_) => return,
    };
    if let Ok(mut pages) = active.artist_pages.lock() {
        pages.insert(id.to_owned(), tracks);
    }
}

/// The songs an artist page already showed in this session.
pub(crate) fn artist_top_tracks(id: &str) -> Vec<music::Track> {
    let active = match runtime() {
        Ok(active) => active,
        Err(_) => return Vec::new(),
    };
    active
        .artist_pages
        .lock()
        .ok()
        .and_then(|pages| pages.get(id).cloned())
        .unwrap_or_default()
}

/// Drops the artist pages and the library read under the session that is ending.
fn forget_artist_pages(active: &ProviderRuntime) {
    if let Ok(mut pages) = active.artist_pages.lock() {
        pages.clear();
    }
    if let Ok(mut library) = active.library.lock() {
        *library = Arc::new(LibrarySnapshot::empty());
    }
}

/// The YouTube profiles available in one browser cookie session.
pub(crate) async fn discover_youtube_accounts(cookie_header: &str) -> Result<YouTubeAccountsDto> {
    let accounts = runtime()?
        .signed_in
        .discover_accounts(cookie_header)
        .await?;
    Ok(YouTubeAccountsDto {
        accounts: accounts.iter().map(YouTubeAccountDto::from).collect(),
    })
}

/// Validates one selected YouTube profile without changing the active provider session.
pub(crate) async fn prepare_youtube_session(
    cookie_header: &str,
    account_id: &str,
) -> Result<YouTubeSignInDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    active
        .prepared
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .take();
    let (opened, account) = active
        .signed_in
        .open_session(cookie_header, account_id)
        .await?;
    let account = YouTubeAccountDto::from(&account);
    let session = session_dto(&active.signed_in.key, &opened.catalog);
    let prepared = PreparedYouTubeSession {
        account_id: account.id.clone(),
        session: session.clone(),
        opened,
    };
    *active
        .prepared
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))? = Some(prepared);
    Ok(YouTubeSignInDto { session, account })
}

/// Makes the prepared YouTube profile active after Android persists its credential.
pub(crate) async fn commit_prepared_youtube_session(account_id: &str) -> Result<SessionDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let prepared = {
        let mut pending = active
            .prepared
            .lock()
            .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
        match pending.as_ref() {
            Some(current) => {
                anyhow::ensure!(
                    current.account_id == account_id,
                    "the prepared YouTube session belongs to another profile"
                );
                Some(
                    pending
                        .take()
                        .context("the prepared YouTube session disappeared")?,
                )
            }
            None => None,
        }
    };
    if let Some(prepared) = prepared {
        active
            .manager
            .activate(active.signed_in.key.clone(), prepared.opened)
            .context("cannot activate the signed-in YouTube account")?;
        forget_artist_pages(&active);
        return Ok(prepared.session);
    }

    let current = active
        .manager
        .active()
        .context("there is no prepared YouTube session")?;
    anyhow::ensure!(
        current.account == active.signed_in.key && current.catalog.profile.id == account_id,
        "there is no prepared YouTube session"
    );
    Ok(session_dto(&current.account, &current.catalog))
}

/// Drops a prepared YouTube session without changing the active provider session.
pub(crate) async fn discard_prepared_youtube_session() -> Result<()> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    active
        .prepared
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .take();
    Ok(())
}

/// Signs out of YouTube and returns to the guest session.
pub(crate) async fn sign_out_youtube() -> Result<SessionDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    active
        .prepared
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .take();
    let guest = open_guest_session(active.guest.guest.clone(), active.guest.source.clone());
    let session = session_dto(&active.guest.key, &guest.catalog);
    active
        .manager
        .sign_out(&active.signed_in.key)
        .context("cannot sign out of the YouTube account")?;
    active
        .manager
        .activate(active.guest.key.clone(), guest)
        .context("cannot activate the YouTube guest account")?;
    forget_artist_pages(&active);
    Ok(session)
}

/// Every provider and account the app knows about.
pub(crate) fn providers() -> Result<ProvidersDto> {
    let active = runtime()?;
    let registry = active.manager.registry();
    Ok(ProvidersDto {
        providers: registry
            .providers()
            .iter()
            .map(|provider| {
                let descriptor = provider.descriptor();
                ProviderDescriptorDto {
                    id: descriptor.id.as_str().to_owned(),
                    name: descriptor.name,
                    sign_in_methods: descriptor
                        .sign_in_methods
                        .iter()
                        .map(|method| sign_in_method_name(*method).to_owned())
                        .collect(),
                    keeps_several_accounts: descriptor.keeps_several_accounts,
                    protected: descriptor.protected,
                    public_artwork: descriptor.public_artwork,
                }
            })
            .collect(),
        accounts: registry
            .accounts()
            .iter()
            .map(|account| {
                let descriptor = account.descriptor();
                AccountDescriptorDto {
                    provider: descriptor.key.provider.as_str().to_owned(),
                    slot: descriptor.key.slot.as_str().to_owned(),
                    name: descriptor.name,
                    detail: descriptor.detail,
                    location: descriptor.location,
                    stored: descriptor.stored,
                    guest: descriptor.guest,
                }
            })
            .collect(),
    })
}

/// The name one way of signing in goes by on the wire.
fn sign_in_method_name(method: SignInMethod) -> &'static str {
    match method {
        SignInMethod::Default => "default",
        SignInMethod::Anonymous => "anonymous",
        SignInMethod::Secret => "secret",
        SignInMethod::Path => "path",
        SignInMethod::Credentials => "credentials",
        SignInMethod::Cookie => "cookie",
    }
}

/// Validates one provider account without changing the active provider session.
///
/// The credential comes from the Android application, which keeps it encrypted, so the native
/// runtime never writes one itself. Each provider reads its own credential, so a provider that
/// signs in another way needs no change here.
pub(crate) async fn prepare_account_session(provider: &str, payload: &str) -> Result<SessionDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let account = provider_account(&active, provider)?;
    active
        .prepared_accounts
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .remove(provider);
    let credential = account.read(payload)?;
    let opened = account.open(&credential).await?;
    let session = session_dto(account.key(), &opened.catalog);
    active
        .prepared_accounts
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .insert(
            provider.to_owned(),
            PreparedAccountSession {
                session: session.clone(),
                opened,
            },
        );
    Ok(session)
}

/// Makes the prepared account active after Android persists its credential.
pub(crate) async fn commit_prepared_account_session(provider: &str) -> Result<SessionDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let account = provider_account(&active, provider)?;
    let prepared = {
        let mut pending = active
            .prepared_accounts
            .lock()
            .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
        pending.remove(provider)
    };
    if let Some(prepared) = prepared {
        active
            .manager
            .activate(account.key().clone(), prepared.opened)
            .with_context(|| format!("cannot activate the {provider} account"))?;
        forget_artist_pages(&active);
        return Ok(prepared.session);
    }

    let current = active
        .manager
        .active()
        .with_context(|| format!("there is no prepared {provider} session"))?;
    anyhow::ensure!(
        current.account == *account.key(),
        "there is no prepared {provider} session"
    );
    Ok(session_dto(&current.account, &current.catalog))
}

/// Drops a prepared account session without changing the active provider session.
pub(crate) async fn discard_prepared_account_session(provider: &str) -> Result<()> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    active
        .prepared_accounts
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .remove(provider);
    Ok(())
}

/// Signs out of one provider account and returns to the YouTube guest session.
pub(crate) async fn sign_out_account(provider: &str) -> Result<SessionDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let account = provider_account(&active, provider)?;
    active
        .prepared_accounts
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .remove(provider);
    let guest = open_guest_session(active.guest.guest.clone(), active.guest.source.clone());
    let session = session_dto(&active.guest.key, &guest.catalog);
    active
        .manager
        .sign_out(account.key())
        .with_context(|| format!("cannot sign out of the {provider} account"))?;
    active
        .manager
        .activate(active.guest.key.clone(), guest)
        .context("cannot activate the YouTube guest account")?;
    forget_artist_pages(&active);
    Ok(session)
}

/// The account slot of one provider.
fn provider_account(
    active: &Arc<ProviderRuntime>,
    provider: &str,
) -> Result<Arc<crate::account::ProviderAccount>> {
    active
        .accounts
        .get(provider)
        .cloned()
        .with_context(|| format!("the provider {provider} has no account"))
}

/// Starts a Plex sign-in and answers with the pin and the address it is approved at.
///
/// The sign-in is the listener's own browser, so the app opens the address and asks the runtime
/// again until the pin is approved.
pub(crate) async fn start_plex_sign_in(device: &str) -> Result<crate::dto::PlexLinkDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let identity = {
        let mut identity = active
            .plex_identity
            .lock()
            .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
        // The phone names itself, so the server's device list says what this installation is.
        if !device.trim().is_empty() && identity.device != device {
            identity.device = device.to_owned();
            crate::plex::write_identity(&active.data_root, &identity)?;
        }
        identity.clone()
    };
    let (link, dto) = crate::plex::PlexLink::start(&identity).await?;
    *active.plex_link.lock().await = Some(link);
    Ok(dto)
}

/// Where the Plex sign-in stands.
pub(crate) async fn plex_sign_in_status() -> Result<crate::dto::PlexSignInDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let mut pending = active.plex_link.lock().await;
    let link = pending
        .as_mut()
        .context("there is no plex sign-in in progress")?;
    advance_plex_link(&active, link).await
}

/// The listener chose the server the Plex account is read from.
pub(crate) async fn choose_plex_server(id: &str) -> Result<crate::dto::PlexSignInDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let mut pending = active.plex_link.lock().await;
    let link = pending
        .as_mut()
        .context("there is no plex sign-in in progress")?;
    link.choose_server(id)?;
    advance_plex_link(&active, link).await
}

/// The listener chose the music library the Plex account shows.
pub(crate) async fn choose_plex_section(key: &str) -> Result<crate::dto::PlexSignInDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let mut pending = active.plex_link.lock().await;
    let link = pending
        .as_mut()
        .context("there is no plex sign-in in progress")?;
    link.choose_section(key)?;
    advance_plex_link(&active, link).await
}

/// Moves the Plex sign-in on and answers where it stands.
///
/// An account that is open waits for the app to keep its credential before it is made active,
/// which is the same two-step the other servers go through.
async fn advance_plex_link(
    active: &Arc<ProviderRuntime>,
    link: &mut crate::plex::PlexLink,
) -> Result<crate::dto::PlexSignInDto> {
    let identity = active
        .plex_identity
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .clone();
    match link.status(&identity).await? {
        crate::plex::PlexState::Pending => Ok(crate::dto::PlexSignInDto::Pending {
            code: link.code().to_owned(),
        }),
        crate::plex::PlexState::ChooseServer(servers) => {
            Ok(crate::dto::PlexSignInDto::ChooseServer { servers })
        }
        crate::plex::PlexState::ChooseSection(sections) => {
            Ok(crate::dto::PlexSignInDto::ChooseSection { sections })
        }
        crate::plex::PlexState::Ready(claimed) => {
            let opened =
                crate::plex::opened(claimed.profile.clone(), Arc::new(claimed.client.clone()));
            let session = session_dto(
                &crate::account::key(crate::plex::PROVIDER)?,
                &opened.catalog,
            );
            active
                .prepared_accounts
                .lock()
                .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
                .insert(
                    crate::plex::PROVIDER.to_owned(),
                    PreparedAccountSession { session, opened },
                );
            let credential = serde_json::to_string(&claimed.credentials)
                .context("cannot serialize the plex credential")?;
            Ok(crate::dto::PlexSignInDto::Ready(Box::new(
                crate::dto::PlexReadyDto {
                    credential,
                    server: claimed.server,
                    account: claimed.account,
                },
            )))
        }
    }
}

/// Starts a Tidal sign-in and answers with the code and the address it is approved at.
///
/// The sign-in is the listener's own browser, so the app opens the address and asks the runtime
/// again until the code is approved.
pub(crate) async fn start_tidal_sign_in() -> Result<crate::dto::TidalLinkDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let (sign_in, dto) = crate::tidal::TidalSignIn::start().await?;
    *active.tidal_sign_in.lock().await = Some(sign_in);
    Ok(dto)
}

/// Where the Tidal sign-in stands.
///
/// The listener leaves the app to approve the code, so the sign-in outlives the screen that
/// started it. A sign-in that is no longer running answers with nothing to wait for, and the
/// app asks again whenever it comes back.
pub(crate) async fn tidal_sign_in_status() -> Result<crate::dto::TidalSignInDto> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    let mut pending = active.tidal_sign_in.lock().await;
    let Some(sign_in) = pending.as_mut() else {
        return Ok(crate::dto::TidalSignInDto::Idle);
    };
    let state = advance_tidal_sign_in(&active, sign_in).await?;
    // A sign-in that is ready is kept until the app makes the account active, so the
    // credential it holds is not lost while the app is away.
    Ok(state)
}

/// Leaves the Tidal sign-in, which lets the code the listener never approved expire.
pub(crate) async fn discard_tidal_sign_in() -> Result<()> {
    let active = runtime()?;
    let _transition = active.transition.write().await;
    *active.tidal_sign_in.lock().await = None;
    Ok(())
}

/// Moves the Tidal sign-in on and answers where it stands.
///
/// An account that is open waits for the app to keep its credential before it is made active,
/// which is the same two-step the other providers go through.
async fn advance_tidal_sign_in(
    active: &Arc<ProviderRuntime>,
    sign_in: &mut crate::tidal::TidalSignIn,
) -> Result<crate::dto::TidalSignInDto> {
    let Some(credentials) = sign_in.approved().await? else {
        return Ok(crate::dto::TidalSignInDto::Pending {
            code: sign_in.code().to_owned(),
            url: sign_in.url().to_owned(),
        });
    };
    let json =
        serde_json::to_string(&credentials).context("cannot serialize the tidal credential")?;
    let account = provider_account(active, crate::tidal::PROVIDER)?;
    let opened = account
        .open(&crate::account::AccountCredential::token(&json))
        .await?;
    let name = opened.catalog.profile.display_name.clone();
    let session = session_dto(account.key(), &opened.catalog);
    active
        .prepared_accounts
        .lock()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?
        .insert(
            crate::tidal::PROVIDER.to_owned(),
            PreparedAccountSession { session, opened },
        );
    Ok(crate::dto::TidalSignInDto::Ready(Box::new(
        crate::dto::TidalReadyDto {
            credential: json,
            account: name,
        },
    )))
}

/// The credential one provider's session holds now.
///
/// A provider whose credential never changes has none to report, and the application keeps
/// what it stored. A provider that renews its session replaces the credential, and the
/// application asks for it here so it can keep the new one.
pub(crate) fn account_credential(provider: &str) -> Result<crate::dto::AccountCredentialDto> {
    let active = runtime()?;
    let account = provider_account(&active, provider)?;
    let credential = account
        .credential()
        .with_context(|| format!("the provider {provider} holds no credential"))?;
    Ok(crate::dto::AccountCredentialDto { credential })
}

/// The initialized provider runtime.
fn runtime() -> Result<Arc<ProviderRuntime>> {
    let slot = RUNTIME.get_or_init(|| RwLock::new(None));
    let active = slot
        .read()
        .map_err(|_| anyhow::anyhow!("the native provider lock is poisoned"))?;
    active
        .clone()
        .context("the native provider has not been initialized")
}

/// The stable identity of the built-in YouTube guest account.
fn guest_key() -> Result<AccountKey> {
    Ok(AccountKey::new(
        ProviderId::new("youtube")?,
        AccountSlot::new("youtube-guest")?,
    ))
}

/// The stable identity of the one stored YouTube browser session.
fn signed_in_key() -> Result<AccountKey> {
    Ok(AccountKey::new(
        ProviderId::new("youtube")?,
        AccountSlot::new("youtube")?,
    ))
}

/// The YouTube client used by either the guest or signed-in source resolver.
#[derive(Clone)]
enum YouTubeStreams {
    Guest(Arc<GuestClient>),
    Signed(Arc<AuthenticatedClient>),
}

/// The YouTube stream resolver used by the Android provider sessions.
struct YouTubeSource {
    client: YouTubeStreams,
}

#[async_trait]
impl SourceResolver for YouTubeSource {
    async fn resolve(
        &self,
        track_id: &str,
        scope: ProviderScopeDto,
        quality: music::Quality,
    ) -> Result<StreamSourceDto> {
        let source = match &self.client {
            YouTubeStreams::Guest(guest) => guest.stream_source_within(track_id, quality).await,
            YouTubeStreams::Signed(signed_in) => {
                signed_in.stream_source_within(track_id, quality).await
            }
        }
        .context("cannot resolve the YouTube stream source")?;
        Ok(StreamSourceDto::Http {
            scope,
            source_id: next_source_id(),
            track_id: track_id.to_owned(),
            url: source.url,
            headers: source.headers,
            duration_ms: source.duration_ms,
            mime_type: source.mime_type,
            codec: source.codec,
            bitrate: source.bitrate,
            loudness: source.loudness.map(Into::into),
        })
    }
}

/// The Android-only playback service attached to an active provider session.
pub(crate) struct AndroidSourceResolver(pub(crate) Arc<dyn SourceResolver>);

/// The registered YouTube provider family.
struct YouTubeProviderBackend {
    guest: Arc<YouTubeGuestAccount>,
    signed_in: Arc<YouTubeSignedInAccount>,
}

impl ProviderBackend for YouTubeProviderBackend {
    fn descriptor(&self) -> ProviderDescriptor {
        ProviderDescriptor {
            id: ProviderId::new("youtube").expect("the YouTube provider id is valid"),
            name: "YouTube Music".to_owned(),
            sign_in_methods: vec![SignInMethod::Anonymous, SignInMethod::Secret],
            keeps_several_accounts: false,
            protected: false,
            public_artwork: true,
        }
    }

    fn accounts(&self) -> Vec<Arc<dyn AccountBackend>> {
        vec![self.guest.clone(), self.signed_in.clone()]
    }
}

/// The built-in anonymous YouTube Music account.
struct YouTubeGuestAccount {
    key: AccountKey,
    guest: Arc<GuestClient>,
    source: Arc<dyn SourceResolver>,
}

#[async_trait]
impl AccountBackend for YouTubeGuestAccount {
    fn key(&self) -> &AccountKey {
        &self.key
    }

    fn descriptor(&self) -> AccountDescriptor {
        AccountDescriptor {
            key: self.key.clone(),
            name: Some("Guest".to_owned()),
            detail: None,
            location: None,
            stored: false,
            guest: true,
        }
    }

    async fn restore(&self) -> Result<Option<OpenedSession>> {
        Ok(Some(open_guest_session(
            self.guest.clone(),
            self.source.clone(),
        )))
    }

    async fn sign_in(
        &self,
        method: SignIn,
        _prompt: music::PromptSink,
        _input: music::InputSource,
    ) -> Result<OpenedSession> {
        anyhow::ensure!(
            method == SignIn::Anonymous,
            "the Android YouTube guest account cannot sign in another way"
        );
        Ok(open_guest_session(self.guest.clone(), self.source.clone()))
    }

    fn sign_out(&self) {}
}

/// The one stored signed-in YouTube Music browser session.
struct YouTubeSignedInAccount {
    key: AccountKey,
    cache_root: PathBuf,
}

impl YouTubeSignedInAccount {
    /// Finds every profile accepted by one browser cookie session.
    async fn discover_accounts(&self, cookie_header: &str) -> Result<Vec<YouTubeAccount>> {
        let cookies = youtube::normalize_cookie_header(cookie_header)?;
        let accounts = youtube::discover_accounts(&cookies)
            .await
            .context("cannot discover the YouTube profiles")?;
        Ok(accounts)
    }

    /// Opens one selected profile after validating it with YouTube.
    async fn open_session(
        &self,
        cookie_header: &str,
        account_id: &str,
    ) -> Result<(OpenedSession, YouTubeAccount)> {
        let cookies = youtube::normalize_cookie_header(cookie_header)?;
        let accounts = youtube::discover_accounts(&cookies)
            .await
            .context("cannot discover the YouTube profiles")?;
        let account = selected_youtube_account(&accounts, account_id)?;
        let client = Arc::new(
            AuthenticatedClient::new(&cookies, account.index, account.page_id(), &self.cache_root)
                .context("cannot initialize the signed-in YouTube client")?,
        );
        let profile = tokio::time::timeout(PROFILE_VALIDATION_TIMEOUT, client.profile())
            .await
            .map_err(|_| anyhow::anyhow!("YouTube profile validation timed out"))?
            .map_err(|error| {
                youtube_validation_error(
                    error,
                    "the signed-in YouTube account could not be verified",
                )
            })?;
        if !account.matches_profile(&profile) {
            return Err(youtube_profile_mismatch());
        }
        let source: Arc<dyn SourceResolver> = Arc::new(YouTubeSource {
            client: YouTubeStreams::Signed(Arc::clone(&client)),
        });
        let opened = open_signed_session(client, profile, source, account.id());
        Ok((opened, account))
    }
}

#[async_trait]
impl AccountBackend for YouTubeSignedInAccount {
    fn key(&self) -> &AccountKey {
        &self.key
    }

    fn descriptor(&self) -> AccountDescriptor {
        AccountDescriptor {
            key: self.key.clone(),
            name: Some("YouTube Music".to_owned()),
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
        mut input: music::InputSource,
    ) -> Result<OpenedSession> {
        anyhow::ensure!(
            method == SignIn::Secret,
            "the Android YouTube account signs in with a cookie header"
        );
        let cookie_header = input
            .recv()
            .await
            .context("the YouTube sign-in was cancelled")?;
        let account_id = input
            .recv()
            .await
            .context("the YouTube sign-in was cancelled")?;
        let (opened, _) = self.open_session(&cookie_header, &account_id).await?;
        Ok(opened)
    }

    fn sign_out(&self) {}
}

/// Opens the catalog and Android source service for the guest account.
fn open_guest_session(guest: Arc<GuestClient>, source: Arc<dyn SourceResolver>) -> OpenedSession {
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    if let Ok(handle) = crate::core::handle() {
        let _entered = handle.enter();
        services.insert(Arc::new(crate::remote::RemoteHandle(youtube::start_cast(
            "sonora-android".to_owned(),
        ))));
    }
    OpenedSession {
        catalog: guest_catalog(&guest),
        services,
    }
}

/// Opens the catalog and Android source service for a signed-in account.
fn open_signed_session(
    client: Arc<AuthenticatedClient>,
    profile: UserProfile,
    source: Arc<dyn SourceResolver>,
    profile_id: String,
) -> OpenedSession {
    let api = client.api();
    let mut services = SessionServices::default();
    services.insert(Arc::new(AndroidSourceResolver(source)));
    if let Ok(handle) = crate::core::handle() {
        let _entered = handle.enter();
        services.insert(Arc::new(crate::remote::RemoteHandle(youtube::start_cast(
            "sonora-android".to_owned(),
        ))));
    }
    OpenedSession {
        catalog: provider_session::CatalogSession {
            profile: UserProfile {
                id: profile_id,
                ..profile
            },
            features: youtube::authenticated_features(&api),
            api,
            shape: Shape::Saved,
            authenticated: true,
        },
        services,
    }
}

/// Opens the catalog half of the built-in YouTube guest account.
pub(crate) fn guest_catalog(guest: &Arc<GuestClient>) -> provider_session::CatalogSession {
    let api = guest.api();
    provider_session::CatalogSession {
        profile: UserProfile {
            id: "guest".to_owned(),
            display_name: "YouTube Music guest".to_owned(),
            avatar: None,
        },
        features: youtube::catalog_features(&api),
        api,
        shape: Shape::Saved,
        authenticated: false,
    }
}

/// Finds the exact YouTube profile selected by the listener.
///
/// A profile that is no longer present is an ordinary provider failure. It does not
/// prove that the stored credential was rejected, so Android must not retire it as
/// an authentication failure.
fn selected_youtube_account(
    accounts: &[YouTubeAccount],
    account_id: &str,
) -> Result<YouTubeAccount> {
    youtube::account_by_id(accounts, account_id)
        .cloned()
        .ok_or_else(|| anyhow::anyhow!("that YouTube account is no longer signed in"))
}

/// Builds the explicit credential rejection for a live profile that names another account.
///
/// The provider did answer with a signed-in profile, and that profile differs from the
/// one selected for this browser-session slot. This is stronger evidence than a
/// missing selected id and may retire the stored credential.
fn youtube_profile_mismatch() -> anyhow::Error {
    anyhow::Error::new(SignInFailure(SignInProblem::Credentials))
        .context("YouTube opened a different profile than the one selected")
}

/// Adds context to a failed YouTube account validation without changing its kind.
///
/// An invalid browser session is represented explicitly by `SignInFailure`.
/// Provider and transport failures keep their own category so Android never
/// mistakes a temporary outage for a credential that must be deleted.
fn youtube_validation_error(error: anyhow::Error, context: &'static str) -> anyhow::Error {
    if youtube::is_credential_rejection(&error) {
        anyhow::Error::new(music::SignInFailure(music::SignInProblem::Credentials)).context(context)
    } else {
        error.context(context)
    }
}

static RUNTIME: OnceLock<RwLock<Option<Arc<ProviderRuntime>>>> = OnceLock::new();
static SOURCE_SEQUENCE: AtomicU64 = AtomicU64::new(0);

/// Returns an opaque identifier for one source in this native process.
pub(crate) fn next_source_id() -> String {
    let sequence = SOURCE_SEQUENCE.fetch_add(1, Ordering::Relaxed);
    format!("source-{sequence}")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn an_explicit_youtube_rejection_becomes_an_authentication_failure() {
        let error = youtube_validation_error(
            anyhow::anyhow!("account/account_menu failed with status 401"),
            "the account could not be verified",
        );

        assert!(
            error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
    }

    #[test]
    fn a_missing_selected_youtube_profile_stays_a_provider_failure() {
        let error = match selected_youtube_account(&[], "ytp1-missing") {
            Ok(_) => panic!("the missing profile must not be selected"),
            Err(error) => error,
        };

        assert!(
            !error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
    }

    #[test]
    fn a_different_live_youtube_profile_is_an_explicit_credential_rejection() {
        let error = youtube_profile_mismatch();

        assert!(
            error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
    }

    #[test]
    fn a_youtube_transport_failure_keeps_its_own_kind() {
        let error = youtube_validation_error(
            anyhow::anyhow!("error sending request"),
            "the account could not be verified",
        );

        assert!(
            !error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
    }

    #[test]
    fn the_provider_list_names_every_registered_family() {
        let root = tempfile::tempdir().unwrap();
        let cache = root.path().join("cache");
        let data = root.path().join("data");
        initialize(cache.to_str().unwrap(), data.to_str().unwrap()).unwrap();

        let listed = providers().unwrap();

        let ids: Vec<&str> = listed.providers.iter().map(|p| p.id.as_str()).collect();
        assert_eq!(
            ids,
            vec![
                "apple",
                "deezer",
                "jellyfin",
                "plex",
                "soundcloud",
                "spotify",
                "subsonic",
                "tidal",
                "youtube"
            ]
        );
        let subsonic = listed
            .providers
            .iter()
            .find(|provider| provider.id == "subsonic")
            .unwrap();
        assert_eq!(subsonic.sign_in_methods, vec!["credentials"]);
        assert!(!subsonic.protected);
        let jellyfin = listed
            .providers
            .iter()
            .find(|provider| provider.id == "jellyfin")
            .unwrap();
        assert_eq!(jellyfin.sign_in_methods, vec!["credentials"]);
        assert!(!jellyfin.protected);
        // Plex signs in through plex.tv, so the app opens a browser for it.
        let plex = listed
            .providers
            .iter()
            .find(|provider| provider.id == "plex")
            .unwrap();
        assert_eq!(plex.sign_in_methods, vec!["default"]);
        assert!(!plex.protected);
        // Tidal signs in with a device code, so the app opens a browser for it too.
        let tidal = listed
            .providers
            .iter()
            .find(|provider| provider.id == "tidal")
            .unwrap();
        assert_eq!(tidal.sign_in_methods, vec!["default"]);
        assert!(!tidal.protected);
        // SoundCloud signs in with the cookies of a browser session, which the listener pastes.
        let soundcloud = listed
            .providers
            .iter()
            .find(|provider| provider.id == "soundcloud")
            .unwrap();
        assert_eq!(soundcloud.sign_in_methods, vec!["cookie"]);
        assert!(!soundcloud.protected);
        // Deezer signs in with the cookies of a browser session too, which the listener pastes.
        let deezer = listed
            .providers
            .iter()
            .find(|provider| provider.id == "deezer")
            .unwrap();
        assert_eq!(deezer.sign_in_methods, vec!["cookie"]);
        assert!(!deezer.protected);
    }

    #[test]
    fn every_registered_account_slot_is_listed() {
        let root = tempfile::tempdir().unwrap();
        let cache = root.path().join("cache");
        let data = root.path().join("data");
        initialize(cache.to_str().unwrap(), data.to_str().unwrap()).unwrap();

        let listed = providers().unwrap();

        let slots: Vec<(String, String)> = listed
            .accounts
            .iter()
            .map(|account| (account.provider.clone(), account.slot.clone()))
            .collect();
        assert_eq!(
            slots,
            vec![
                ("apple".to_owned(), "apple".to_owned()),
                ("deezer".to_owned(), "deezer".to_owned()),
                ("jellyfin".to_owned(), "jellyfin".to_owned()),
                ("plex".to_owned(), "plex".to_owned()),
                ("soundcloud".to_owned(), "soundcloud".to_owned()),
                ("spotify".to_owned(), "spotify".to_owned()),
                ("subsonic".to_owned(), "subsonic".to_owned()),
                ("tidal".to_owned(), "tidal".to_owned()),
                ("youtube".to_owned(), "youtube".to_owned()),
                ("youtube".to_owned(), "youtube-guest".to_owned()),
            ]
        );
        let guest = listed
            .accounts
            .iter()
            .find(|account| account.slot == "youtube-guest")
            .unwrap();
        assert!(guest.guest);
    }

    /// Starts the runtime below a fresh directory, so a test never reads another's state.
    fn started() -> tempfile::TempDir {
        let root = tempfile::tempdir().unwrap();
        let cache = root.path().join("cache");
        let data = root.path().join("data");
        initialize(cache.to_str().unwrap(), data.to_str().unwrap()).unwrap();
        root
    }

    /// The credential one unreachable server is asked with.
    fn unreachable() -> String {
        serde_json::json!({
            "provider": "subsonic",
            "server": "http://127.0.0.1:9",
            "username": "listener",
            "password": "secret",
        })
        .to_string()
    }

    #[tokio::test]
    async fn a_server_that_cannot_be_reached_leaves_the_guest_session_active() {
        let _root = started();

        let error = match prepare_account_session("subsonic", &unreachable()).await {
            Ok(_) => panic!("a server that cannot be reached must not open a session"),
            Err(error) => error,
        };

        assert!(
            error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
        let session = session().unwrap();
        assert_eq!(session.scope.provider, "youtube");
        assert_eq!(session.scope.account, "youtube-guest");
    }

    #[tokio::test]
    async fn a_jellyfin_server_that_cannot_be_reached_leaves_the_guest_session_active() {
        let _root = started();

        let error = match prepare_account_session("jellyfin", &unreachable()).await {
            Ok(_) => panic!("a server that cannot be reached must not open a session"),
            Err(error) => error,
        };

        assert!(
            error
                .chain()
                .any(|cause| cause.downcast_ref::<music::SignInFailure>().is_some())
        );
        let session = session().unwrap();
        assert_eq!(session.scope.account, "youtube-guest");
    }

    #[tokio::test]
    async fn a_provider_without_an_account_cannot_be_signed_in_to() {
        let _root = started();

        let error = match prepare_account_session("youtube", &unreachable()).await {
            Ok(_) => panic!("a provider without an account must not open a session"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("has no account"));
    }

    #[tokio::test]
    async fn committing_an_account_session_that_was_never_prepared_fails() {
        let _root = started();

        let error = match commit_prepared_account_session("subsonic").await {
            Ok(_) => panic!("a session that was never prepared must not be committed"),
            Err(error) => error,
        };

        assert!(error.to_string().contains("no prepared subsonic session"));
        let session = session().unwrap();
        assert_eq!(session.scope.account, "youtube-guest");
    }

    #[tokio::test]
    async fn discarding_an_account_session_leaves_the_active_session_alone() {
        let _root = started();

        discard_prepared_account_session("subsonic").await.unwrap();

        let session = session().unwrap();
        assert_eq!(session.scope.provider, "youtube");
        assert_eq!(session.scope.account, "youtube-guest");
    }

    #[tokio::test]
    async fn signing_out_of_the_account_returns_to_the_guest_session() {
        let _root = started();

        let session = sign_out_account("subsonic").await.unwrap();

        assert_eq!(session.scope.provider, "youtube");
        assert_eq!(session.scope.account, "youtube-guest");
    }

    #[tokio::test]
    async fn signing_out_of_the_jellyfin_account_returns_to_the_guest_session() {
        let _root = started();

        let session = sign_out_account("jellyfin").await.unwrap();

        assert_eq!(session.scope.provider, "youtube");
        assert_eq!(session.scope.account, "youtube-guest");
    }
}
