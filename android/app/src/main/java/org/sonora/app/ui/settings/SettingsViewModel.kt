package org.sonora.app.ui.settings

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AppSettingsState
import org.sonora.app.core.AppTheme
import org.sonora.app.core.SonoraCoreException
import org.sonora.app.core.StoredAccount
import org.sonora.app.core.model.LyricsPreferences
import org.sonora.app.core.model.LocalLibrary
import org.sonora.app.core.model.PlexSection
import org.sonora.app.core.model.PlexServer
import org.sonora.app.core.model.PlexSignIn
import org.sonora.app.core.model.Providers
import org.sonora.app.core.model.ScrobbleLinkKind
import org.sonora.app.core.model.ScrobbleLinkStatus
import org.sonora.app.core.model.ScrobbleSecret
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.TidalSignIn
import org.sonora.app.core.model.YouTubeAccount

/** The provider id of the Plex provider, which signs in through plex.tv. */
private const val PLEX = "plex"

/** The provider id of the Tidal provider, which signs in with a device code. */
private const val TIDAL = "tidal"

/** How often the Plex sign-in asks whether the listener has approved the code yet. */
private const val PLEX_POLL_MILLIS = 2_000L

/** How often the Tidal sign-in asks whether the listener has approved the code yet. */
private const val TIDAL_POLL_MILLIS = 3_000L

/** How often a browser-based scrobbling link asks whether the listener has approved it yet. */
private const val SCROBBLE_POLL_MILLIS = 2_000L

/** Where the profiles currently shown in Settings came from. */
enum class AccountProfileSource {
    /** A manually imported browser cookie session. */
    MANUAL_IMPORT,

    /** The one encrypted browser session already stored by the app. */
    STORED_SESSION,
}

/** The stable account failures the Settings screen can explain. */
enum class AccountError {
    /** The provider could not be reached, or was temporarily busy. */
    NETWORK,

    /** The provider rejected the browser session or profile. */
    REJECTED,

    /** Android could not store or remove the encrypted session. */
    STORAGE,

    /** The account operation failed for an unknown reason. */
    UNKNOWN,
}

/** The successful account actions the Settings screen can report. */
enum class AccountNotice {
    /** One profile was found in an imported browser session. */
    OneProfileFound,

    /** Several profiles were found in an imported browser session. */
    ProfilesFound,

    /** A profile was signed in. */
    SignedIn,

    /** The active profile was changed. */
    Switched,

    /** The provider returned to guest mode. */
    SignedOut,

    /** A provider account was signed in. */
    ProviderSignedIn,

    /** The provider account was signed out. */
    ProviderSignedOut,
}

/** The state of account sign-in and profile switching in Settings. */
data class AccountUiState(
    /** Whether an account operation is running. */
    val busy: Boolean = false,
    /** The profiles found in the browser session being imported. */
    val accounts: List<YouTubeAccount> = emptyList(),
    /** Where [accounts] came from. */
    val profileSource: AccountProfileSource? = null,
    /** The last account failure, when one happened. */
    val error: AccountError? = null,
    /** The last successful account action. */
    val notice: AccountNotice? = null,
    /** The provider families and account slots the native runtime knows about. */
    val providers: Providers = Providers(),
    /** The accounts kept on this device, by the provider that owns them. */
    val storedAccounts: Map<String, StoredAccount> = emptyMap(),
    /** The last failure of a provider account operation. */
    val providerError: AccountError? = null,
    /** The last successful provider account action. */
    val providerNotice: AccountNotice? = null,
)

/** Where a Plex sign-in stands in the Settings screen. */
sealed interface PlexSignInState {
    /** No Plex sign-in is running. */
    data object Idle : PlexSignInState

    /** The listener is asked to approve the code in a browser. */
    data class Waiting(val code: String, val url: String) : PlexSignInState

    /** The account has several servers, and the listener has to pick one. */
    data class ChooseServer(val servers: List<PlexServer>) : PlexSignInState

    /** The server has several music libraries, and the listener has to pick one. */
    data class ChooseSection(val sections: List<PlexSection>) : PlexSignInState
}

/** Where a Tidal sign-in stands in the Settings screen. */
sealed interface TidalSignInState {
    /** No Tidal sign-in is running. */
    data object Idle : TidalSignInState

    /**
     * The listener is asked to approve the code in a browser.
     *
     * The browser is opened once, when the sign-in starts. A sign-in that was picked up again
     * after the app came back is already open in the listener's browser, so it is not opened
     * a second time.
     */
    data class Waiting(val code: String, val url: String, val opened: Boolean = false) :
        TidalSignInState
}

/** The state of the listener's own music in the Settings screen. */
data class LocalUiState(
    /** The songs the device holds, as the native core keeps them. */
    val library: LocalLibrary = LocalLibrary(),
    /** Whether a scan of the device is running. */
    val busy: Boolean = false,
    /** The last failure of a scan. */
    val error: String? = null,
)

/** The app's own settings, as the Settings screen shows them. */
data class AppearanceUiState(
    /** The theme the app draws itself in. */
    val theme: AppTheme = AppTheme.SYSTEM,
    /** Whether the app takes its colours from the wallpaper. */
    val dynamicColor: Boolean = true,
)

/**
 * The scrobbling settings, as the Settings screen shows them.
 *
 * The accounts live in the app's own encrypted store, and the native core holds the rules of a
 * listen, so this state only says which services are linked and where a link stands.
 */
data class ScrobbleUiState(
    /** The services the app offers, in the order the settings screen lists them. */
    val services: List<ScrobbleService> = emptyList(),
    /** Whether a link is running. */
    val busy: Boolean = false,
    /** The service whose browser link is waiting for the listener. */
    val waiting: String? = null,
    /** The address the waiting link is approved at. */
    val waitingUrl: String? = null,
    /** The last failure of a link. */
    val error: String? = null,
)

/** Coordinates the native YouTube session with Android's encrypted credential store. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val appSettings = (application as SonoraApplication).appSettings
    private val localLibrary = (application as SonoraApplication).localLibrary
    private val mutableState = MutableStateFlow(AccountUiState())
    private val mutablePendingCookie = MutableStateFlow("")
    private val mutablePlexState = MutableStateFlow<PlexSignInState>(PlexSignInState.Idle)
    private val mutableTidalState = MutableStateFlow<TidalSignInState>(TidalSignInState.Idle)
    private val mutableLocalState = MutableStateFlow(
        LocalUiState(library = localLibrary.state.value),
    )
    private val mutableScrobbleState = MutableStateFlow(ScrobbleUiState())
    private var plexPolling: Job? = null
    private var tidalPolling: Job? = null
    private var scrobblePolling: Job? = null

    /** The current account operation state. */
    val state: StateFlow<AccountUiState> = mutableState.asStateFlow()

    /** The pending manual cookie header. It stays in memory and is never saved in Android state. */
    val pendingCookie: StateFlow<String> = mutablePendingCookie.asStateFlow()

    /** Where the Plex sign-in stands. */
    val plexState: StateFlow<PlexSignInState> = mutablePlexState.asStateFlow()

    /** Where the Tidal sign-in stands. */
    val tidalState: StateFlow<TidalSignInState> = mutableTidalState.asStateFlow()

    /** The listener's own music, as the Settings screen shows it. */
    val localState: StateFlow<LocalUiState> = mutableLocalState.asStateFlow()

    /** The scrobbling services, as the Settings screen shows them. */
    val scrobbleState: StateFlow<ScrobbleUiState> = mutableScrobbleState.asStateFlow()

    /**
     * The app's own settings.
     *
     * They are kept below the app's private directory, so they leave with the app and no other
     * app can read them.
     */
    val settings: StateFlow<AppSettingsState> = appSettings.state

    init {
        // A scan made anywhere else — the app's own start, for one — is shown here as well,
        // so the card never counts the songs of an older scan.
        viewModelScope.launch {
            localLibrary.state.collect { library ->
                mutableLocalState.update { it.copy(library = library) }
            }
        }
    }

    /** Chooses the stream level the next source is resolved at. */
    fun setStreamQuality(quality: StreamQuality) {
        appSettings.setStreamQuality(quality)
    }

    /**
     * Reads the songs on the device and hands them to the native core.
     *
     * The scan is skipped when the app may not read the songs, so the listener grants the
     * permission first when they want their own music in the library.
     */
    fun scanLocalLibrary() {
        if (mutableLocalState.value.busy) return
        viewModelScope.launch {
            mutableLocalState.update { it.copy(busy = true, error = null) }
            try {
                val library = localLibrary.scan()
                mutableLocalState.update { it.copy(busy = false, library = library) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableLocalState.update {
                    it.copy(busy = false, error = error.message)
                }
            }
        }
    }

    /** Chooses whether the sections of a song that are not music are skipped. */
    fun setSponsorBlock(enabled: Boolean) {
        appSettings.setSponsorBlock(enabled)
    }

    /** Chooses whether the songs the provider marks as made by AI are left out of the queue. */
    fun setSkipAiMusic(enabled: Boolean) {
        appSettings.setSkipAiMusic(enabled)
    }

    /** Chooses whether similar tracks are queued automatically when the queue runs low. */
    fun setAutoplay(enabled: Boolean) {
        appSettings.setAutoplay(enabled)
    }

    /** Chooses whether the display stays on while the music plays. */
    fun setStayAwake(enabled: Boolean) {
        appSettings.setStayAwake(enabled)
    }

    /** Chooses whether every song plays at the same loudness. */
    fun setNormalise(enabled: Boolean) {
        appSettings.setNormalise(enabled)
    }

    /** Chooses whether the songs the listener plays are kept on the device. */
    fun setKeepTracks(enabled: Boolean) {
        appSettings.setKeepTracks(enabled)
    }

    /** Chooses how much space the songs that are kept may take. */
    fun setCacheSizeGb(gigabytes: Int) {
        appSettings.setCacheSizeGb(gigabytes)
    }

    /** Chooses the lyrics settings the next lookup is made with. */
    fun setLyrics(lyrics: LyricsPreferences) {
        appSettings.setLyrics(lyrics)
    }

    /** Chooses the theme the app draws itself in. */
    fun setTheme(theme: AppTheme) {
        appSettings.setTheme(theme)
    }

    /** Chooses whether the app takes its colours from the wallpaper. */
    fun setDynamicColor(enabled: Boolean) {
        appSettings.setDynamicColor(enabled)
    }

    /** Chooses the language the app draws itself in. */
    fun setLanguage(language: String?) {
        appSettings.setLanguage(language)
    }

    /**
     * Reads the scrobbling services the app offers and where their links stand.
     *
     * The accounts live in the app's own encrypted store, and the native core holds the rules
     * of a listen, so both are asked for here. A link that is still waiting for the listener is
     * picked up again, since the platform may take the screen away while they are in the
     * browser.
     */
    fun loadScrobbleServices() {
        viewModelScope.launch {
            try {
                val services = coreClient.scrobbleServices()
                mutableScrobbleState.update { it.copy(services = services, error = null) }
                resumeScrobbleLink(services)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The scrobbling services could not be read", error)
                mutableScrobbleState.update { it.copy(error = error.message) }
            }
        }
    }

    /**
     * Picks a browser-based link up again after the app came back from the browser.
     *
     * The listener leaves the app to approve the link, and the platform may take the screen
     * away while they are gone, so the link is kept by the native runtime and asked for again
     * when the app comes back.
     */
    fun resumeScrobbleLink() {
        viewModelScope.launch {
            try {
                val services = coreClient.scrobbleServices()
                mutableScrobbleState.update { it.copy(services = services, error = null) }
                resumeScrobbleLink(services)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The scrobbling services could not be read", error)
            }
        }
    }

    /**
     * Picks a browser-based link up again after the app came back from the browser.
     *
     * The listener leaves the app to approve the link, and the platform may take the screen
     * away while they are gone, so the link is kept by the native runtime and asked for again
     * when the Settings screen comes back.
     */
    private suspend fun resumeScrobbleLink(services: List<ScrobbleService>) {
        for (service in services) {
            val state = try {
                coreClient.scrobbleLinkStatus(service.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The $service scrobbling link could not be read", error)
                continue
            }
            when (state.state) {
                ScrobbleLinkStatus.WAITING -> {
                    mutableScrobbleState.update {
                        it.copy(busy = true, waiting = service.id, waitingUrl = state.url)
                    }
                    scrobblePolling?.cancel()
                    scrobblePolling = viewModelScope.launch { pollScrobbleLink(service.id) }
                    return
                }
                ScrobbleLinkStatus.READY -> {
                    // The browser came back while the app was away, so the services are read
                    // again and the account shows as linked.
                    val read = coreClient.scrobbleServices()
                    mutableScrobbleState.update {
                        it.copy(services = read, busy = false, error = null)
                    }
                    return
                }
                ScrobbleLinkStatus.FAILED -> {
                    mutableScrobbleState.update {
                        it.copy(busy = false, waiting = null, waitingUrl = null, error = state.error)
                    }
                    return
                }
                ScrobbleLinkStatus.IDLE -> Unit
            }
        }
    }

    /**
     * Links one scrobbling service with what the listener typed.
     *
     * A service that is approved in a browser opens the page and waits for the listener, while
     * a service that takes a token or a key is linked at once.
     */
    fun connectScrobble(service: ScrobbleService, first: String, second: String) {
        val secret = when (service.link) {
            ScrobbleLinkKind.BROWSER -> ScrobbleSecret.None
            ScrobbleLinkKind.KEYS -> ScrobbleSecret.Keys(first, second)
            ScrobbleLinkKind.TOKEN -> ScrobbleSecret.Token(first, second)
            ScrobbleLinkKind.SERVER -> ScrobbleSecret.Server(first, second)
            ScrobbleLinkKind.PASSWORD -> ScrobbleSecret.Password(first, second)
        }
        scrobblePolling?.cancel()
        scrobblePolling = viewModelScope.launch {
            mutableScrobbleState.update { it.copy(busy = true, error = null) }
            try {
                if (service.link.browsed) {
                    val link = coreClient.beginScrobbleLink(service.id, secret)
                    mutableScrobbleState.update {
                        it.copy(waiting = service.id, waitingUrl = link.url)
                    }
                    pollScrobbleLink(service.id)
                } else {
                    coreClient.connectScrobble(service.id, secret)
                    mutableScrobbleState.update { it.copy(busy = false) }
                    loadScrobbleServices()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The $service scrobbling account could not be linked", error)
                mutableScrobbleState.update {
                    it.copy(busy = false, waiting = null, waitingUrl = null, error = error.message)
                }
            }
        }
    }

    /**
     * Asks the native runtime where a browser-based link stands until it is done.
     *
     * The poll ends when the link is ready, when it failed, or when the listener gave it up.
     */
    private suspend fun pollScrobbleLink(service: String) {
        while (true) {
            delay(SCROBBLE_POLL_MILLIS)
            val state = try {
                coreClient.scrobbleLinkStatus(service)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The $service scrobbling link could not be read", error)
                mutableScrobbleState.update {
                    it.copy(busy = false, waiting = null, waitingUrl = null, error = error.message)
                }
                return
            }
            when (state.state) {
                ScrobbleLinkStatus.WAITING -> Unit
                ScrobbleLinkStatus.READY -> {
                    mutableScrobbleState.update {
                        it.copy(busy = false, waiting = null, waitingUrl = null, error = null)
                    }
                    loadScrobbleServices()
                    return
                }
                ScrobbleLinkStatus.FAILED -> {
                    mutableScrobbleState.update {
                        it.copy(
                            busy = false,
                            waiting = null,
                            waitingUrl = null,
                            error = state.error,
                        )
                    }
                    return
                }
                ScrobbleLinkStatus.IDLE -> {
                    mutableScrobbleState.update {
                        it.copy(busy = false, waiting = null, waitingUrl = null)
                    }
                    return
                }
            }
        }
    }

    /** Gives up a browser-based scrobbling link, so the port it waits on is freed. */
    fun cancelScrobbleLink() {
        val service = mutableScrobbleState.value.waiting ?: return
        scrobblePolling?.cancel()
        scrobblePolling = null
        mutableScrobbleState.update { it.copy(busy = false, waiting = null, waitingUrl = null) }
        viewModelScope.launch { coreClient.cancelScrobbleLink(service) }
    }

    /** Forgets one scrobbling service's account and the listens still waiting for it. */
    fun disconnectScrobble(service: String) {
        viewModelScope.launch {
            try {
                coreClient.forgetScrobbleAccount(service)
                loadScrobbleServices()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The $service scrobbling account could not be forgotten", error)
                mutableScrobbleState.update { it.copy(error = error.message) }
            }
        }
    }

    /** Turns the listens that go to one scrobbling service on or off. */
    fun setScrobbleEnabled(service: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                coreClient.setScrobblingEnabled(service, enabled)
                loadScrobbleServices()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("scrobble", "The $service scrobbling service could not be changed", error)
                mutableScrobbleState.update { it.copy(error = error.message) }
            }
        }
    }

    /** Chooses how much of a song has to play before it counts as a listen. */
    fun setScrobblePercent(percent: Int) {
        appSettings.setScrobblePercent(percent)
    }

    /** Chooses whether four minutes of listening count however long the song is. */
    fun setScrobbleFullPlay(enabled: Boolean) {
        appSettings.setScrobbleFullPlay(enabled)
    }

    /**
     * Chooses whether the plays of the provider in use go to the linked scrobbling services.
     *
     * A provider that scrobbles to Last.fm on its own would count every listen twice, so its
     * plays can be kept out of the linked services. The provider still hears about them.
     */
    fun setScrobbleProvider(provider: String, enabled: Boolean) {
        val skipped = appSettings.state.value.scrobbleSkipProviders
        val providers = if (enabled) {
            skipped - provider
        } else {
            skipped + provider
        }
        appSettings.setScrobbleSkipProviders(providers)
    }

    /** Keeps the manually imported browser header while the Settings screen is open. */
    fun updatePendingCookie(cookieHeader: String) {
        mutablePendingCookie.value = cookieHeader
        mutableState.update { it.copy(error = null) }
    }

    /** Finds the profiles in the pending manual browser cookie session. */
    fun findProfiles() {
        val cookieHeader = mutablePendingCookie.value
        if (cookieHeader.isBlank()) {
            mutableState.update {
                it.copy(
                    busy = false,
                    accounts = emptyList(),
                    profileSource = null,
                    error = AccountError.REJECTED,
                    notice = null,
                )
            }
            return
        }
        viewModelScope.launch {
            mutableState.update {
                it.copy(
                    busy = true,
                    accounts = emptyList(),
                    profileSource = null,
                    error = null,
                    notice = null,
                )
            }
            try {
                val accounts = coreClient.discoverYouTubeAccounts(cookieHeader).accounts
                mutableState.update {
                    it.copy(
                        busy = false,
                        accounts = accounts,
                        profileSource = AccountProfileSource.MANUAL_IMPORT,
                        error = null,
                        notice = if (accounts.size == 1) {
                            AccountNotice.OneProfileFound
                        } else {
                            AccountNotice.ProfilesFound
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutablePendingCookie.value = ""
                mutableState.update {
                    it.copy(
                        busy = false,
                        accounts = emptyList(),
                        profileSource = null,
                        error = error.accountError(),
                        notice = null,
                    )
                }
            }
        }
    }

    /** Finds the profiles in the stored browser session. */
    fun loadStoredAccounts() {
        viewModelScope.launch {
            mutableState.update {
                it.copy(
                    busy = true,
                    accounts = emptyList(),
                    profileSource = null,
                    error = null,
                    notice = null,
                )
            }
            try {
                val accounts = coreClient.storedYouTubeAccounts()
                mutableState.update {
                    it.copy(
                        busy = false,
                        accounts = accounts,
                        profileSource = AccountProfileSource.STORED_SESSION,
                        error = null,
                        notice = if (accounts.size == 1) {
                            AccountNotice.OneProfileFound
                        } else {
                            AccountNotice.ProfilesFound
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        busy = false,
                        accounts = emptyList(),
                        profileSource = null,
                        error = error.accountError(),
                        notice = null,
                    )
                }
            }
        }
    }

    /** Signs in with a manual profile or switches to a stored one. */
    fun selectProfile(accountId: String) {
        val source = mutableState.value.profileSource ?: return
        val cookieHeader = mutablePendingCookie.value
        viewModelScope.launch {
            mutableState.update {
                it.copy(
                    busy = true,
                    accounts = emptyList(),
                    profileSource = null,
                    error = null,
                    notice = null,
                )
            }
            try {
                when (source) {
                    AccountProfileSource.MANUAL_IMPORT -> {
                        coreClient.signInYouTube(cookieHeader, accountId)
                        mutablePendingCookie.value = ""
                        mutableState.update {
                            it.copy(
                                busy = false,
                                error = null,
                                notice = AccountNotice.SignedIn,
                            )
                        }
                    }
                    AccountProfileSource.STORED_SESSION -> {
                        coreClient.switchYouTubeAccount(accountId)
                        mutableState.update {
                            it.copy(
                                busy = false,
                                error = null,
                                notice = AccountNotice.Switched,
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutablePendingCookie.value = ""
                mutableState.update {
                    it.copy(
                        busy = false,
                        error = error.accountError(),
                        notice = null,
                    )
                }
            }
        }
    }

    /** Clears the pending profile picker and its manual cookie header. */
    fun dismissProfiles() {
        mutablePendingCookie.value = ""
        mutableState.update { it.copy(accounts = emptyList(), profileSource = null) }
    }

    /** Signs out and removes the encrypted browser session. */
    fun signOut() {
        viewModelScope.launch {
            mutableState.update {
                it.copy(
                    busy = true,
                    accounts = emptyList(),
                    profileSource = null,
                    error = null,
                    notice = null,
                )
            }
            try {
                coreClient.signOutYouTube()
                mutablePendingCookie.value = ""
                mutableState.update {
                    it.copy(
                        busy = false,
                        error = null,
                        notice = AccountNotice.SignedOut,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        busy = false,
                        error = error.accountError(),
                        notice = null,
                    )
                }
            }
        }
    }

    /** Clears a notice or failure after the screen has shown it. */
    fun clearMessage() {
        mutableState.update { it.copy(error = null, notice = null) }
    }

    /**
     * Reads the provider families and the accounts the app keeps.
     *
     * The native runtime owns the list of providers, while the app owns the encrypted
     * credential of each provider account, so both are read here.
     */
    fun loadProviders() {
        viewModelScope.launch {
            try {
                val providers = coreClient.providers()
                val stored = providers.providers
                    .filter { it.keepsDeviceAccount }
                    .mapNotNull { provider ->
                        coreClient.keepAccountCredential(provider.id)
                            ?.let { provider.id to it }
                    }
                    .toMap()
                mutableState.update {
                    it.copy(providers = providers, storedAccounts = stored)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(providerError = error.accountError()) }
            }
        }
        // The listener leaves the app to approve the code, so the sign-in is picked up again
        // when the screen comes back.
        resumeTidalSignIn()
    }

    /** Signs in one account with a password and keeps its credential encrypted. */
    fun signInPasswordAccount(provider: String, server: String, username: String, password: String) {
        viewModelScope.launch {
            mutableState.update {
                it.copy(busy = true, providerError = null, providerNotice = null)
            }
            try {
                coreClient.signInPasswordAccount(provider, server, username, password)
                val stored = coreClient.storedAccount(provider)
                mutableState.update {
                    it.copy(
                        busy = false,
                        storedAccounts = if (stored == null) {
                            it.storedAccounts
                        } else {
                            it.storedAccounts + (provider to stored)
                        },
                        providerNotice = AccountNotice.ProviderSignedIn,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The provider account could not be signed in", error)
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /**
     * Signs in one account with the cookies of a browser session and keeps its credential
     * encrypted.
     *
     * The provider validates the cookies before the account is opened, so a session that was
     * never signed in is refused rather than kept.
     */
    fun signInCookieAccount(provider: String, cookieHeader: String) {
        viewModelScope.launch {
            mutableState.update {
                it.copy(busy = true, providerError = null, providerNotice = null)
            }
            try {
                coreClient.signInCookieAccount(provider, cookieHeader)
                val stored = coreClient.storedAccount(provider)
                mutableState.update {
                    it.copy(
                        busy = false,
                        storedAccounts = if (stored == null) {
                            it.storedAccounts
                        } else {
                            it.storedAccounts + (provider to stored)
                        },
                        providerNotice = AccountNotice.ProviderSignedIn,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The provider account could not be signed in", error)
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** Signs out of one provider account and returns to the guest session. */
    fun signOutAccount(provider: String) {
        viewModelScope.launch {
            mutableState.update {
                it.copy(busy = true, providerError = null, providerNotice = null)
            }
            try {
                coreClient.signOutAccount(provider)
                mutableState.update {
                    it.copy(
                        busy = false,
                        storedAccounts = it.storedAccounts - provider,
                        providerNotice = AccountNotice.ProviderSignedOut,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** Makes one stored provider account the active provider session. */
    fun useStoredAccount(provider: String) {
        viewModelScope.launch {
            mutableState.update {
                it.copy(busy = true, providerError = null, providerNotice = null)
            }
            try {
                coreClient.activateStoredAccount(provider)
                mutableState.update {
                    it.copy(
                        busy = false,
                        providerNotice = AccountNotice.ProviderSignedIn,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** Maps a native or local account failure to a stable screen category. */
    private fun Exception.accountError(): AccountError = when (this) {
        is SonoraCoreException -> when {
            retryable || code == "network" || code == "network_blocked" || code == "rate_limited" -> {
                AccountError.NETWORK
            }
            code == "authentication" || code == "provider" -> AccountError.REJECTED
            code == "storage" -> AccountError.STORAGE
            else -> AccountError.UNKNOWN
        }
        else -> AccountError.UNKNOWN
    }

    /**
     * Starts the sign-in one provider asks for in a browser.
     *
     * A provider that signs in through a browser has a flow of its own, so the provider says
     * which one it is.
     */
    fun startBrowserSignIn(provider: String) {
        when (provider) {
            PLEX -> startPlexSignIn()
            TIDAL -> startTidalSignIn()
            else -> Log.w("account", "The provider $provider has no browser sign-in yet")
        }
    }

    /**
     * Starts a Tidal sign-in and asks the listener to approve the code in a browser.
     *
     * The sign-in waits in the browser, so the screen keeps asking the native runtime where it
     * stands until the listener has approved it.
     */
    fun startTidalSignIn() {
        tidalPolling?.cancel()
        mutableState.update { it.copy(busy = true, providerError = null, providerNotice = null) }
        tidalPolling = viewModelScope.launch {
            try {
                val link = coreClient.startTidalSignIn()
                mutableTidalState.value = TidalSignInState.Waiting(link.code, link.url)
                pollTidalSignIn()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The Tidal sign-in could not be continued", error)
                mutableTidalState.value = TidalSignInState.Idle
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /**
     * Picks a Tidal sign-in up again after the app came back from the browser.
     *
     * The listener leaves the app to approve the code, and the platform may take the screen
     * away while they are gone, so the sign-in is kept by the native runtime and asked for
     * again when the Settings screen comes back.
     */
    fun resumeTidalSignIn() {
        viewModelScope.launch {
            try {
                when (val state = coreClient.tidalSignInStatus()) {
                    is TidalSignIn.Idle -> return@launch
                    is TidalSignIn.Pending -> {
                        mutableTidalState.value =
                            TidalSignInState.Waiting(state.code, state.url, opened = true)
                        tidalPolling?.cancel()
                        tidalPolling = viewModelScope.launch { pollTidalSignIn() }
                    }
                    is TidalSignIn.Ready -> applyTidalSignIn(state)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The Tidal sign-in could not be picked up again", error)
            }
        }
    }

    /** Leaves the Tidal sign-in, which lets the code the listener never approved expire. */
    fun cancelTidalSignIn() {
        tidalPolling?.cancel()
        tidalPolling = null
        mutableTidalState.value = TidalSignInState.Idle
        mutableState.update { it.copy(busy = false) }
        viewModelScope.launch { coreClient.discardTidalSignIn() }
    }

    /**
     * Asks the native runtime where the Tidal sign-in stands until it is done.
     *
     * The poll ends when the sign-in is no longer waiting, which is when the account is open
     * or when the code has run out.
     */
    private suspend fun pollTidalSignIn() {
        while (true) {
            delay(TIDAL_POLL_MILLIS)
            applyTidalSignIn(coreClient.tidalSignInStatus())
            if (mutableTidalState.value !is TidalSignInState.Waiting) return
        }
    }

    /**
     * Moves the Tidal sign-in on and answers where it stands.
     *
     * An account that is open is kept encrypted before it is made the active session, so the
     * device and the native runtime never disagree about the account.
     */
    private suspend fun applyTidalSignIn(state: TidalSignIn) {
        when (state) {
            is TidalSignIn.Idle -> {
                mutableTidalState.value = TidalSignInState.Idle
                mutableState.update { it.copy(busy = false) }
            }
            is TidalSignIn.Pending -> {
                val opened =
                    (mutableTidalState.value as? TidalSignInState.Waiting)?.opened ?: false
                mutableTidalState.value =
                    TidalSignInState.Waiting(state.code, state.url, opened = opened)
            }
            is TidalSignIn.Ready -> {
                coreClient.signInTidal(state)
                val stored = coreClient.storedAccount(TIDAL)
                mutableTidalState.value = TidalSignInState.Idle
                mutableState.update {
                    it.copy(
                        busy = false,
                        storedAccounts = if (stored == null) {
                            it.storedAccounts
                        } else {
                            it.storedAccounts + (TIDAL to stored)
                        },
                        providerNotice = AccountNotice.ProviderSignedIn,
                    )
                }
            }
        }
    }

    /**
     * Starts a Plex sign-in and asks the listener to approve the code in a browser.
     *
     * The sign-in waits in the browser, so the screen keeps asking the native runtime where it
     * stands until the listener has approved it.
     */
    fun startPlexSignIn() {
        plexPolling?.cancel()
        mutableState.update { it.copy(busy = true, providerError = null, providerNotice = null) }
        plexPolling = viewModelScope.launch {
            try {
                val link = coreClient.startPlexSignIn(coreClient.deviceName())
                mutablePlexState.value = PlexSignInState.Waiting(link.code, link.url)
                while (true) {
                    delay(PLEX_POLL_MILLIS)
                    applyPlexSignIn(coreClient.plexSignInStatus())
                    if (mutablePlexState.value !is PlexSignInState.Waiting) return@launch
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The Plex sign-in could not be continued", error)
                mutablePlexState.value = PlexSignInState.Idle
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** The listener chose the server the Plex account is read from. */
    fun choosePlexServer(id: String) {
        viewModelScope.launch {
            try {
                applyPlexSignIn(coreClient.choosePlexServer(id))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The Plex server could not be chosen", error)
                mutablePlexState.value = PlexSignInState.Idle
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** The listener chose the music library the Plex account shows. */
    fun choosePlexSection(key: String) {
        viewModelScope.launch {
            try {
                applyPlexSignIn(coreClient.choosePlexSection(key))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("account", "The Plex library could not be chosen", error)
                mutablePlexState.value = PlexSignInState.Idle
                mutableState.update {
                    it.copy(busy = false, providerError = error.accountError())
                }
            }
        }
    }

    /** Leaves the Plex sign-in, which lets the pin the listener never approved expire. */
    fun cancelPlexSignIn() {
        plexPolling?.cancel()
        plexPolling = null
        mutablePlexState.value = PlexSignInState.Idle
        mutableState.update { it.copy(busy = false) }
    }

    /**
     * Moves the Plex sign-in on and answers where it stands.
     *
     * An account that is open is kept encrypted before it is made the active session, so the
     * device and the native runtime never disagree about the account.
     */
    private suspend fun applyPlexSignIn(state: PlexSignIn) {
        when (state) {
            is PlexSignIn.Pending -> {
                val url = (mutablePlexState.value as? PlexSignInState.Waiting)?.url.orEmpty()
                mutablePlexState.value = PlexSignInState.Waiting(state.code, url)
            }
            is PlexSignIn.ChooseServer -> {
                mutablePlexState.value = PlexSignInState.ChooseServer(state.servers)
            }
            is PlexSignIn.ChooseSection -> {
                mutablePlexState.value = PlexSignInState.ChooseSection(state.sections)
            }
            is PlexSignIn.Ready -> {
                coreClient.signInPlex(state)
                val stored = coreClient.storedAccount(PLEX)
                mutablePlexState.value = PlexSignInState.Idle
                mutableState.update {
                    it.copy(
                        busy = false,
                        storedAccounts = if (stored == null) {
                            it.storedAccounts
                        } else {
                            it.storedAccounts + (PLEX to stored)
                        },
                        providerNotice = AccountNotice.ProviderSignedIn,
                    )
                }
            }
        }
    }
}
