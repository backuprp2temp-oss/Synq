package org.sonora.app.core

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantReadWriteLock
import org.sonora.app.core.model.AccountCredential
import org.sonora.app.core.model.AiMarkRequest
import org.sonora.app.core.model.AlbumCatalogue
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.ArtistCatalogue
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.CommentPost
import org.sonora.app.core.model.CoverQuery
import org.sonora.app.core.model.GenreDetail
import org.sonora.app.core.model.History
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.HomeSection
import org.sonora.app.core.model.InitializeSnapshot
import org.sonora.app.core.model.Library
import org.sonora.app.core.model.LocalLibrary
import org.sonora.app.core.model.LocalSong
import org.sonora.app.core.model.LyricsRequest
import org.sonora.app.core.model.LyricsSheet
import org.sonora.app.core.model.MusicGenre
import org.sonora.app.core.model.NewReleases
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.PinOutcome
import org.sonora.app.core.model.PinTarget
import org.sonora.app.core.model.PlaylistAppearance
import org.sonora.app.core.model.PlaylistDetail
import org.sonora.app.core.model.PlaylistOrderRequest
import org.sonora.app.core.model.PlayedTrackRequest
import org.sonora.app.core.model.PlexLink
import org.sonora.app.core.model.PlexSignIn
import org.sonora.app.core.model.Providers
import org.sonora.app.core.model.PublicCover
import org.sonora.app.core.model.RadioRequest
import org.sonora.app.core.model.RadioStation
import org.sonora.app.core.model.ListeningSession
import org.sonora.app.core.model.RemoteStatus
import org.sonora.app.core.model.ResolvedLink
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SessionPlayback
import org.sonora.app.core.model.ScrobbleEvent
import org.sonora.app.core.model.ScrobbleLink
import org.sonora.app.core.model.ScrobbleLinkState
import org.sonora.app.core.model.ScrobbleLinkStatus
import org.sonora.app.core.model.ScrobbleSecret
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.core.model.SearchHit
import org.sonora.app.core.model.SearchHitRequest
import org.sonora.app.core.model.SearchHistory
import org.sonora.app.core.model.SearchResults
import org.sonora.app.core.model.SearchSuggestions
import org.sonora.app.core.model.PasswordSignInRequest
import org.sonora.app.core.model.SkipSegment
import org.sonora.app.core.model.SmartPlaylist
import org.sonora.app.core.model.SmartPlaylistUpdate
import org.sonora.app.core.model.SmartRules
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.SongComments
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.TidalLink
import org.sonora.app.core.model.TidalSignIn
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.TrackDetail
import org.sonora.app.core.model.UserDetail
import org.sonora.app.core.model.YouTubeAccount
import org.sonora.app.core.model.YouTubeAccounts
import org.sonora.app.core.model.YouTubeSignIn
import org.sonora.app.core.model.asAiMarkRequest
import org.sonora.app.core.model.asSearchHitRequest

/** The provider id of the Plex provider, which signs in through plex.tv. */
private const val PLEX = "plex"

/** The provider id of the Tidal provider, which signs in with a device code. */
private const val TIDAL = "tidal"

/** The lifecycle of the native Rust core. */
sealed interface CoreState {
    data object NotStarted : CoreState
    data object Initializing : CoreState
    data object Ready : CoreState
    data class Failed(val message: String) : CoreState
}

/** A non-fatal failure recorded while the native core remains available. */
data class CoreFailure(
    /** The stable machine-readable failure category. */
    val code: String,
    /** The failure detail shown to the user or recorded in diagnostics. */
    val message: String,
)

/** A snapshot of native-core readiness for the settings screen. */
data class CoreStatus(
    val state: CoreState = CoreState.NotStarted,
    val detail: String? = null,
    /** The latest failure recorded alongside the current core state. */
    val failure: CoreFailure? = null,
)

/** What Android should do with a stored session after restore fails. */
internal enum class StoredSessionDisposition {
    /** Keep the encrypted session because the failure does not reject its credential. */
    KEEP,

    /** Remove the encrypted session because the provider explicitly rejected it. */
    REMOVE,
}

/** Keeps a stored credential unless the provider explicitly rejects it. */
internal fun storedSessionDisposition(error: SonoraCoreException): StoredSessionDisposition =
    if (error.code == "authentication") {
        StoredSessionDisposition.REMOVE
    } else {
        StoredSessionDisposition.KEEP
    }

/** The provider-session facts that prove one native mutation reached its commit point. */
internal data class SessionExpectation(
    /** The expected provider family. */
    val provider: String? = null,
    /** The expected account slot. */
    val account: String? = null,
    /** The expected stable profile id. */
    val profileId: String? = null,
    /** The expected authentication state. */
    val authenticated: Boolean? = null,
) {
    /** Whether one native session satisfies this expectation. */
    fun matches(session: SessionSnapshot): Boolean =
        (provider == null || provider == session.scope.provider) &&
            (account == null || account == session.scope.account) &&
            (profileId == null || profileId == session.scope.profile) &&
            (authenticated == null || authenticated == session.authenticated)

    companion object {
        /** Requires an exact provider, account, profile, and authentication state. */
        fun exact(session: SessionSnapshot): SessionExpectation = SessionExpectation(
            provider = session.scope.provider,
            account = session.scope.account,
            profileId = session.scope.profile,
            authenticated = session.authenticated,
        )
    }
}

/** The result of one commit-safe native session mutation. */
internal sealed interface SessionCommitOutcome {
    /** The native runtime now owns the expected session. */
    data class Committed(val session: SessionSnapshot) : SessionCommitOutcome

    /** The mutation failed, and Android knows whether its commit point was uncertain. */
    data class Failed(
        val error: SonoraCoreException,
        val uncertain: Boolean,
    ) : SessionCommitOutcome
}

/** The observable reconciliation failures that can follow a native mutation. */
internal enum class SessionReconciliationFailure {
    /** The native runtime owns a different session. */
    DIFFERENT,

    /** Android could not read the native session. */
    UNAVAILABLE,
}

/**
 * Classifies one native failure without treating an unreadable session as a stable rejection.
 */
internal fun failedSessionCommit(
    error: SonoraCoreException,
    reconciliation: SessionReconciliationFailure,
): SessionCommitOutcome.Failed = SessionCommitOutcome.Failed(
    error = error,
    uncertain = reconciliation == SessionReconciliationFailure.UNAVAILABLE,
)

/** The safety rules that apply after one native sign-out attempt. */
internal data class SignOutPolicy(
    /** Whether a native failure must leave the durable sign-out marker in place. */
    val retainTombstoneAfterFailure: Boolean,
    /** Whether the idempotent native sign-out may be attempted again. */
    val retryNativeSignOut: Boolean,
    /** Whether Android must publish the guest session after the request. */
    val publishGuestSession: Boolean,
)

/**
 * Keeps a failed sign-out durable while still allowing the idempotent native operation to retry.
 *
 * A reported native failure is not proof that the provider session stayed signed in, and a failed
 * reconciliation read is not proof that it did. Neither outcome may cancel the durable marker.
 */
internal fun signOutPolicy(outcome: SessionCommitOutcome): SignOutPolicy = when (outcome) {
    is SessionCommitOutcome.Committed -> SignOutPolicy(
        retainTombstoneAfterFailure = false,
        retryNativeSignOut = false,
        publishGuestSession = true,
    )
    is SessionCommitOutcome.Failed -> SignOutPolicy(
        retainTombstoneAfterFailure = true,
        retryNativeSignOut = true,
        publishGuestSession = true,
    )
}

/** One attempt to read and decode a native session mutation. */
private sealed interface NativeSessionAttempt {
    /** The native runtime acknowledged the expected session. */
    data class Success(val session: SessionSnapshot) : NativeSessionAttempt

    /** The native runtime reported a stable failure. */
    data class Reported(val error: SonoraCoreException) : NativeSessionAttempt

    /** Android could not tell whether the native mutation reached its commit point. */
    data class Uncertain(
        val error: Exception,
        val acknowledged: Boolean,
    ) : NativeSessionAttempt
}

/** The result of observing the native session after a mutation. */
private sealed interface NativeSessionObservation {
    /** The native runtime owns the expected session. */
    data class Matching(val session: SessionSnapshot) : NativeSessionObservation

    /** The native runtime owns a different, observable session. */
    data object Different : NativeSessionObservation

    /** Android could not observe the native session after the mutation. */
    data class Unavailable(val error: Exception) : NativeSessionObservation
}

/** The guest session and any incomplete cleanup found while restoring stored state. */
private data class StoredProviderRestore(
    /** The native session Android may publish after restore. */
    val session: SessionSnapshot?,
    /** The cleanup failure that must remain visible to the caller. */
    val failure: CoreFailure? = null,
)

/**
 * Converts one granular credential cleanup result into a reportable storage failure.
 *
 * The individual removal results stay in the message so a caller can tell which cleanup step
 * remains incomplete. A fully successful cleanup returns no failure.
 */
internal fun credentialCleanupFailure(
    result: CredentialClearResult,
    subject: String = "YouTube",
): CoreFailure? = if (result.removed) {
    null
} else {
    CoreFailure(
        code = "storage",
        message = "The $subject credential cleanup was incomplete " +
            "(fileRemoved=${result.fileRemoved}, keyRemoved=${result.keyRemoved}, " +
            "signOutRemoved=${result.signOutRemoved})",
    )
}

/**
 * The Kotlin boundary around the native bridge.
 *
 * Every native call runs on [ioDispatcher], and every response is decoded from the stable JSON
 * envelope before it reaches the UI.
 */
class SonoraCoreClient(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val appContext = context.applicationContext
    private val credentialStore = YouTubeCredentialStore(appContext)
    private val scrobbleStore = ScrobbleCredentialStore(appContext)
    private val accountCredentialStores = mutableMapOf<String, AccountCredentialStore>()
    private val initializeMutex = Mutex()
    private val sessionMutex = Mutex()
    private val sessionStateLock = ReentrantReadWriteLock()
    private val mutableStatus = MutableStateFlow(CoreStatus())
    private val mutableSession = MutableStateFlow<SessionSnapshot?>(null)
    private var guestSession: SessionSnapshot? = null
    private var sessionEpoch = 0L
    private val sessionTransition = AtomicLong(0L)

    /** The current native-core status. */
    val status: StateFlow<CoreStatus> = mutableStatus.asStateFlow()

    /** The provider session selected by the native runtime. */
    val session: StateFlow<SessionSnapshot?> = mutableSession.asStateFlow()

    /** Initializes the Rust core once, using the app's private files directory. */
    suspend fun initialize(): CoreStatus = initializeMutex.withLock {
        when (val current = mutableStatus.value.state) {
            CoreState.Ready -> return@withLock mutableStatus.value
            CoreState.Initializing -> return@withLock mutableStatus.value
            is CoreState.Failed -> Unit
            CoreState.NotStarted -> Unit
        }

        mutableStatus.value = CoreStatus(CoreState.Initializing)
        try {
            val browserCleanupFailure = try {
                BrowserSessionCleaner.clear()
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Log.w("session", "The browser session could not be cleared at startup", failure)
                failure
            }
            SonoraCore.requireNativeLibrary()
            val raw = withContext(ioDispatcher) {
                SonoraCore.nativeInitialize(
                    appContext.cacheDir.absolutePath,
                    appContext.filesDir.absolutePath,
                    appContext,
                )
            }
            val value = CoreJson.envelopeValue(raw)
            val snapshot = CoreJson.json.decodeFromJsonElement(
                InitializeSnapshot.serializer(),
                value,
            )
            guestSession = snapshot.session
            val restored = withContext(NonCancellable) {
                val youtube = restoreStoredYouTube(snapshot.session, browserCleanupFailure)
                if (youtube.session != null) {
                    youtube
                } else {
                    restoreStoredAccounts(youtube)
                }
            }
            val published = restored.session?.let(::publishSession)
            // The scrobbling accounts the app kept are handed to the core, so a service that
            // was linked in an earlier session keeps working without being linked again.
            restoreScrobbleAccounts()
            val detail = published?.let { session ->
                "${session.scope.provider} · ${session.scope.account}"
            }
            mutableStatus.value = CoreStatus(
                state = CoreState.Ready,
                detail = detail,
                failure = restored.failure,
            )
        } catch (cancelled: CancellationException) {
            mutableStatus.value = CoreStatus(CoreState.NotStarted)
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "The native bridge could not be initialized"
            val failure = CoreFailure(
                code = (error as? SonoraCoreException)?.code ?: "unknown",
                message = message,
            )
            mutableStatus.value = CoreStatus(
                state = CoreState.Failed(message),
                failure = failure,
            )
        }
        mutableStatus.value
    }

    /** Finds the YouTube profiles available in one browser cookie session. */
    suspend fun discoverYouTubeAccounts(cookieHeader: String): YouTubeAccounts = call(
        nativeCall = { SonoraCore.nativeDiscoverYouTubeAccounts(cookieHeader) },
        serializer = YouTubeAccounts.serializer(),
        fallback = null,
    )

    /** Signs in one selected YouTube profile and stores its browser session encrypted. */
    suspend fun signInYouTube(cookieHeader: String, accountId: String): YouTubeSignIn {
        initialize()
        return sessionMutex.withLock {
            activateAndStoreYouTube(cookieHeader, accountId)
        }
    }

    /** Finds the profiles in the stored browser session without exposing its cookie header. */
    suspend fun storedYouTubeAccounts(): List<YouTubeAccount> {
        initialize()
        return sessionMutex.withLock {
            val stored = readStoredYouTubeSession()
            nativeValue(
                nativeCall = { SonoraCore.nativeDiscoverYouTubeAccounts(stored.cookieHeader) },
                serializer = YouTubeAccounts.serializer(),
            ).accounts
        }
    }

    /** Switches to another profile in the stored YouTube browser session. */
    suspend fun switchYouTubeAccount(accountId: String): YouTubeSignIn {
        initialize()
        return sessionMutex.withLock {
            val stored = readStoredYouTubeSession()
            activateAndStoreYouTube(stored.cookieHeader, accountId)
        }
    }

    /** Signs out of YouTube, removes its encrypted session, and returns to the guest session. */
    suspend fun signOutYouTube(): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            withContext(NonCancellable) {
                try {
                    withContext(ioDispatcher) { credentialStore.beginSignOut() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    throw SonoraCoreException(
                        message = "The YouTube sign-out could not be recorded securely",
                        cause = failure,
                        code = "storage",
                    )
                }
                discardPreparedYouTubeSession()
                val expected = guestSession?.let { guest ->
                    SessionExpectation.exact(guest)
                } ?: SessionExpectation(authenticated = false)
                val outcome = nativeSignOutOutcome(expected) {
                    SonoraCore.nativeSignOutYouTube()
                }
                val policy = signOutPolicy(outcome)
                val guest = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        guestSession
                            ?: withCurrentSession { current ->
                                current?.takeIf { !it.authenticated }
                            }
                            ?: throw nativeSignOutException(outcome)
                    }
                }
                if (policy.publishGuestSession) {
                    markSessionTransition()
                    publishSession(guest)
                }

                val browserFailure = try {
                    BrowserSessionCleaner.clear()
                    null
                } catch (failure: Throwable) {
                    Log.w("session", "The browser session could not be cleared", failure)
                    failure
                }
                if (browserFailure != null) {
                    val failure = browserCleanupStorageException(browserFailure)
                    if (outcome is SessionCommitOutcome.Failed) {
                        failure.addSuppressed(nativeSignOutException(outcome))
                    }
                    throw failure
                }
                if (outcome is SessionCommitOutcome.Failed) {
                    // The durable marker stays in place, so a retained credential cannot be restored.
                    throw nativeSignOutException(outcome)
                }

                val cleanup = try {
                    withContext(ioDispatcher) { credentialStore.completeSignOut() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    throw SonoraCoreException(
                        message = "The YouTube credential cleanup could not be completed",
                        cause = failure,
                        code = "storage",
                    )
                }
                credentialCleanupFailure(cleanup)?.let { failure ->
                    throw SonoraCoreException(
                        message = failure.message,
                        code = failure.code,
                    )
                }
                guest
            }
        }
    }

    /** Returns every provider and account the app knows about. */
    suspend fun providers(): Providers = call(
        nativeCall = { SonoraCore.nativeProviders() },
        serializer = Providers.serializer(),
        fallback = null,
    )

    /**
     * Signs in one account with a password and stores its credential encrypted.
     *
     * The provider names the family the account belongs to, so every provider account shares
     * this one flow and a provider that comes later needs no change here.
     */
    suspend fun signInPasswordAccount(
        provider: String,
        server: String,
        username: String,
        password: String,
    ): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val store = accountStore(provider)
            // The device id and name are worked out before the server is asked, so the session
            // that is opened and the credential that is kept name the same device.
            val deviceId = deviceId(provider)
            val device = deviceName()
            val account = StoredAccount(
                provider = provider,
                server = server,
                username = username,
                password = password,
                deviceId = deviceId,
                device = device,
            )
            // The network validation stays cancellable: a dismissed sign-in must not persist a
            // credential the listener never finished choosing.
            val prepared = nativeValue(
                nativeCall = {
                    SonoraCore.nativePrepareAccountSession(provider, accountPayload(account))
                },
                serializer = SessionSnapshot.serializer(),
            )
            currentCoroutineContext().ensureActive()
            // Once the durable transition starts, it finishes even if the caller goes away, so the
            // encrypted credential and the native session can never disagree.
            withContext(NonCancellable) {
                try {
                    withContext(ioDispatcher) {
                        store.write(account)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    discardPreparedAccountSession(provider)
                    throw SonoraCoreException(
                        message = "The signed-in account could not be stored",
                        cause = error,
                        code = "storage",
                    )
                }
                val outcome = nativeSessionCommitOutcome(
                    nativeCall = { SonoraCore.nativeCommitAccountSession(provider) },
                    expected = SessionExpectation.exact(prepared),
                )
                val session = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(provider)
                        throw outcome.error
                    }
                }
                markSessionTransition()
                publishSession(session)
            }
        }
    }

    /**
     * Signs in one account with the cookies of a browser session and stores its credential
     * encrypted.
     *
     * The provider validates the cookies before the account is opened, so a session that was
     * never signed in fails here rather than being kept. What the provider holds afterwards is
     * its own credential, which is what the app keeps.
     */
    suspend fun signInCookieAccount(
        provider: String,
        cookieHeader: String,
    ): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val store = accountStore(provider)
            val prepared = nativeValue(
                nativeCall = { SonoraCore.nativePrepareAccountSession(provider, cookieHeader) },
                serializer = SessionSnapshot.serializer(),
            )
            currentCoroutineContext().ensureActive()
            withContext(NonCancellable) {
                try {
                    val credential = accountCredential(provider)?.credential.orEmpty()
                    val account = StoredAccount(
                        provider = provider,
                        server = "",
                        username = prepared.profile.displayName.ifBlank { providerName(provider) },
                        password = "",
                        deviceId = "",
                        device = "",
                        credential = credential,
                    )
                    withContext(ioDispatcher) {
                        store.write(account)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    discardPreparedAccountSession(provider)
                    throw SonoraCoreException(
                        message = "The signed-in account could not be stored",
                        cause = error,
                        code = "storage",
                    )
                }
                val outcome = nativeSessionCommitOutcome(
                    nativeCall = { SonoraCore.nativeCommitAccountSession(provider) },
                    expected = SessionExpectation.exact(prepared),
                )
                val session = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(provider)
                        throw outcome.error
                    }
                }
                markSessionTransition()
                publishSession(session)
            }
        }
    }

    /**
     * Starts a Tidal sign-in and answers with the code and the address it is approved at.
     *
     * The listener approves the code in a browser, so the app opens the address and asks the
     * native runtime again until the account is claimed.
     */
    suspend fun startTidalSignIn(): TidalLink = call(
        nativeCall = { SonoraCore.nativeStartTidalSignIn() },
        serializer = TidalLink.serializer(),
        fallback = null,
    )

    /** Answers where the Tidal sign-in stands. */
    suspend fun tidalSignInStatus(): TidalSignIn = call(
        nativeCall = { SonoraCore.nativeTidalSignInStatus() },
        serializer = TidalSignIn.serializer(),
        fallback = null,
    )

    /**
     * Leaves the Tidal sign-in, which lets the code the listener never approved expire.
     *
     * The listener may close the sign-in without approving the code, and the runtime keeps the
     * sign-in so the app can come back to it. Closing it says the listener is done with it.
     */
    suspend fun discardTidalSignIn() {
        try {
            withContext(ioDispatcher) {
                CoreJson.envelopeValue(SonoraCore.nativeDiscardTidalSignIn())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("account", "The Tidal sign-in could not be left", failure)
        }
    }

    /**
     * Keeps the Tidal credential encrypted and makes the account the active session.
     *
     * The native runtime has already opened the account, so the credential only has to be kept
     * before the session is made active.
     */
    suspend fun signInTidal(ready: TidalSignIn.Ready): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val store = accountStore(TIDAL)
            val account = StoredAccount(
                provider = TIDAL,
                server = "",
                username = ready.account,
                password = "",
                deviceId = "",
                device = "",
                credential = ready.credential,
            )
            withContext(NonCancellable) {
                try {
                    withContext(ioDispatcher) {
                        store.write(account)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    discardPreparedAccountSession(TIDAL)
                    throw SonoraCoreException(
                        message = "The signed-in Tidal account could not be stored",
                        cause = error,
                        code = "storage",
                    )
                }
                val outcome = nativeSessionCommitOutcome(
                    nativeCall = { SonoraCore.nativeCommitAccountSession(TIDAL) },
                    expected = SessionExpectation(
                        provider = TIDAL,
                        account = TIDAL,
                        authenticated = true,
                    ),
                )
                val session = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(TIDAL)
                        throw outcome.error
                    }
                }
                markSessionTransition()
                publishSession(session)
            }
        }
    }

    /**
     * The credential one provider's session holds now.
     *
     * A provider whose credential never changes has none to report, and the app keeps what it
     * stored. A provider that renews its session replaces the credential, and the app writes
     * the new one here.
     */
    suspend fun accountCredential(provider: String): AccountCredential? {
        initialize()
        return try {
            val raw = withContext(ioDispatcher) { SonoraCore.nativeAccountCredential(provider) }
            val value = CoreJson.envelopeValue(raw)
            CoreJson.json.decodeFromJsonElement(AccountCredential.serializer(), value)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // A provider that holds no credential is not a failure: the app simply keeps what
            // it stored.
            Log.d("account", "The provider $provider holds no credential")
            null
        }
    }

    /**
     * Starts a Plex sign-in and answers with the pin and the address it is approved at.
     *
     * The listener approves the pin in a browser, so the app opens the address and asks the
     * native runtime again until the account is claimed.
     */
    suspend fun startPlexSignIn(device: String): PlexLink = call(
        nativeCall = { SonoraCore.nativeStartPlexSignIn(device) },
        serializer = PlexLink.serializer(),
        fallback = null,
    )

    /** Answers where the Plex sign-in stands. */
    suspend fun plexSignInStatus(): PlexSignIn = call(
        nativeCall = { SonoraCore.nativePlexSignInStatus() },
        serializer = PlexSignIn.serializer(),
        fallback = null,
    )

    /** Chooses the server the Plex account is read from. */
    suspend fun choosePlexServer(id: String): PlexSignIn = call(
        nativeCall = { SonoraCore.nativeChoosePlexServer(id) },
        serializer = PlexSignIn.serializer(),
        fallback = null,
    )

    /** Chooses the music library the Plex account shows. */
    suspend fun choosePlexSection(key: String): PlexSignIn = call(
        nativeCall = { SonoraCore.nativeChoosePlexSection(key) },
        serializer = PlexSignIn.serializer(),
        fallback = null,
    )

    /**
     * Keeps the Plex credential encrypted and makes the account the active session.
     *
     * The native runtime has already opened the account, so the credential only has to be kept
     * before the session is made active.
     */
    suspend fun signInPlex(ready: PlexSignIn.Ready): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val store = accountStore(PLEX)
            val account = StoredAccount(
                provider = PLEX,
                server = ready.server,
                username = ready.account,
                password = "",
                deviceId = "",
                device = "",
                credential = ready.credential,
            )
            withContext(NonCancellable) {
                try {
                    withContext(ioDispatcher) {
                        store.write(account)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    discardPreparedAccountSession(PLEX)
                    throw SonoraCoreException(
                        message = "The signed-in Plex account could not be stored",
                        cause = error,
                        code = "storage",
                    )
                }
                val outcome = nativeSessionCommitOutcome(
                    nativeCall = { SonoraCore.nativeCommitAccountSession(PLEX) },
                    expected = SessionExpectation(
                        provider = PLEX,
                        account = PLEX,
                        authenticated = true,
                    ),
                )
                val session = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(PLEX)
                        throw outcome.error
                    }
                }
                markSessionTransition()
                publishSession(session)
            }
        }
    }

    /**
     * Keeps the credential one provider's session holds now.
     *
     * A provider that renews its session replaces the credential, so the app writes the new one
     * here. A provider that holds no credential, or one whose credential has not changed,
     * leaves the stored one alone.
     */
    suspend fun keepAccountCredential(provider: String): StoredAccount? {
        val stored = withContext(ioDispatcher) { accountStore(provider).read() } ?: return null
        val current = accountCredential(provider) ?: return stored
        if (stored.credential == current.credential) return stored
        val account = stored.copy(credential = current.credential)
        withContext(ioDispatcher) { accountStore(provider).write(account) }
        return account
    }

    /** The account kept for one provider, when there is one. */
    suspend fun storedAccount(provider: String): StoredAccount? = withContext(ioDispatcher) {
        accountStore(provider).read()
    }

    /**
     * Makes the stored account the active provider session.
     *
     * The credential is already encrypted on the device, so only the provider is asked whether it
     * still works. A provider that refuses it leaves the stored account in place, since the
     * failure may be a temporary outage rather than a rejected password.
     */
    suspend fun activateStoredAccount(provider: String): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val stored = withContext(ioDispatcher) { accountStore(provider).read() }
                ?: throw SonoraCoreException(
                    message = "There is no stored account",
                    code = "provider",
                )
            val prepared = nativeValue(
                nativeCall = {
                    SonoraCore.nativePrepareAccountSession(provider, accountPayload(stored))
                },
                serializer = SessionSnapshot.serializer(),
            )
            withContext(NonCancellable) {
                val outcome = nativeSessionCommitOutcome(
                    nativeCall = { SonoraCore.nativeCommitAccountSession(provider) },
                    expected = SessionExpectation.exact(prepared),
                )
                val session = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(provider)
                        throw outcome.error
                    }
                }
                markSessionTransition()
                publishSession(session)
            }
        }
    }

    /**
     * Signs out of the provider account, removes its encrypted credential, and returns to the
     * guest session.
     */
    suspend fun signOutAccount(provider: String): SessionSnapshot {
        initialize()
        return sessionMutex.withLock {
            val store = accountStore(provider)
            withContext(NonCancellable) {
                try {
                    withContext(ioDispatcher) { store.beginSignOut() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    throw SonoraCoreException(
                        message = "The account sign-out could not be recorded securely",
                        cause = failure,
                        code = "storage",
                    )
                }
                discardPreparedAccountSession(provider)
                val expected = guestSession?.let { guest ->
                    SessionExpectation.exact(guest)
                } ?: SessionExpectation(authenticated = false)
                val outcome = nativeSignOutOutcome(expected) {
                    SonoraCore.nativeSignOutAccount(provider)
                }
                val policy = signOutPolicy(outcome)
                val guest = when (outcome) {
                    is SessionCommitOutcome.Committed -> outcome.session
                    is SessionCommitOutcome.Failed -> {
                        guestSession
                            ?: withCurrentSession { current ->
                                current?.takeIf { !it.authenticated }
                            }
                            ?: throw nativeSignOutException(outcome)
                    }
                }
                if (policy.publishGuestSession) {
                    markSessionTransition()
                    publishSession(guest)
                }
                if (outcome is SessionCommitOutcome.Failed) {
                    // The durable marker stays in place, so a retained credential cannot be restored.
                    throw nativeSignOutException(outcome)
                }

                val cleanup = try {
                    withContext(ioDispatcher) { store.completeSignOut() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    throw SonoraCoreException(
                        message = "The account credential cleanup could not be completed",
                        cause = failure,
                        code = "storage",
                    )
                }
                credentialCleanupFailure(cleanup, providerName(provider))?.let { failure ->
                    throw SonoraCoreException(
                        message = failure.message,
                        code = failure.code,
                    )
                }
                guest
            }
        }
    }

    /** Drops a prepared native session after Android could not complete its durable commit. */
    private suspend fun discardPreparedAccountSession(provider: String) {
        try {
            withContext(ioDispatcher) {
                CoreJson.envelopeValue(SonoraCore.nativeDiscardPreparedAccountSession(provider))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("session", "The prepared account session could not be discarded", failure)
        }
    }

    /** The encrypted store of one provider's account. */
    private fun accountStore(provider: String): AccountCredentialStore = synchronized(accountCredentialStores) {
        accountCredentialStores.getOrPut(provider) { AccountCredentialStore(appContext, provider) }
    }

    /**
     * The credential one stored account is opened with, in the provider's own shape.
     *
     * A server that has a password is opened with its address, its name and its password, while
     * a provider that handed out a token in a browser is opened with that token, which only the
     * provider itself can read.
     */
    private fun accountPayload(account: StoredAccount): String =
        if (account.credential.isNotEmpty()) {
            account.credential
        } else {
            CoreJson.requestJson.encodeToString(
                PasswordSignInRequest.serializer(),
                PasswordSignInRequest(
                    server = account.server,
                    username = account.username,
                    password = account.password,
                    deviceId = account.deviceId,
                    device = account.device,
                ),
            )
        }

    /**
     * The id this installation signs in to a server under.
     *
     * A server that keeps one token per device needs the same id every time, so the id is
     * kept with the credential and only changes when the account is signed out of. A kept
     * credential that cannot be read is no reason to refuse a sign-in, so a fresh id is made.
     */
    private suspend fun deviceId(provider: String): String {
        val stored = try {
            withContext(ioDispatcher) { accountStore(provider).read() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("session", "The stored account could not be read", failure)
            null
        }
        return stored?.deviceId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
    }

    /** The name this installation goes by on a server's device list. */
    fun deviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val name = listOf(manufacturer, model)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return name.ifEmpty { "Sonora" }
    }

    /** The name one provider is known by in the app's own messages. */
    private fun providerName(provider: String): String = when (provider) {
        "subsonic" -> "Subsonic"
        "jellyfin" -> "Jellyfin"
        "plex" -> "Plex"
        "tidal" -> "Tidal"
        "soundcloud" -> "SoundCloud"
        "deezer" -> "Deezer"
        else -> provider
    }

    /** Prepares, stores, and only then activates one YouTube profile. */
    private suspend fun activateAndStoreYouTube(
        cookieHeader: String,
        accountId: String,
    ): YouTubeSignIn {
        // The network validation stays cancellable: a dismissed sign-in must not persist a
        // credential the listener never finished choosing.
        val prepared = nativeValue(
            nativeCall = { SonoraCore.nativePrepareYouTubeSession(cookieHeader, accountId) },
            serializer = YouTubeSignIn.serializer(),
        )
        currentCoroutineContext().ensureActive()
        // Once the durable transition starts, it finishes even if the caller goes away, so the
        // encrypted credential and the native session can never disagree.
        return withContext(NonCancellable) {
            try {
                withContext(ioDispatcher) {
                    credentialStore.write(
                        YouTubeStoredSession(
                            cookieHeader = cookieHeader,
                            accountId = prepared.account.id,
                            authuser = prepared.account.authuser,
                            pageId = prepared.account.pageId,
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                discardPreparedYouTubeSession()
                val retired = retireFailedYouTubeTransition()
                throw SonoraCoreException(
                    message = if (retired) {
                        "The signed-in YouTube session could not be stored"
                    } else {
                        "The signed-in YouTube session could not be stored or retired"
                    },
                    cause = error,
                    code = "storage",
                )
            }
            val outcome = nativeSessionCommitOutcome(
                nativeCall = { SonoraCore.nativeCommitYouTubeSession(prepared.account.id) },
                expected = SessionExpectation.exact(prepared.session),
            )
            val session = when (outcome) {
                is SessionCommitOutcome.Committed -> outcome.session
                is SessionCommitOutcome.Failed -> {
                    discardPreparedYouTubeSession()
                    val retired = retireFailedYouTubeTransition()
                    val failure = if (outcome.uncertain) {
                        SonoraCoreException(
                            message = "The YouTube profile change could not be confirmed",
                            cause = outcome.error,
                            code = "provider",
                            retryable = true,
                        )
                    } else {
                        outcome.error
                    }
                    if (!retired) {
                        failure.addSuppressed(
                            SonoraCoreException(
                                message = "The failed YouTube profile change could not be fully retired",
                                code = "storage",
                            ),
                        )
                    }
                    throw failure
                }
            }
            markSessionTransition()
            val published = publishSession(session)
            prepared.copy(session = published)
        }
    }

    /** Retires every encrypted profile and returns the native runtime to guest mode. */
    private suspend fun retireFailedYouTubeTransition(): Boolean {
        val markerReady = try {
            withContext(ioDispatcher) { credentialStore.beginSignOut() }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        val expected = guestSession?.let { guest ->
            SessionExpectation.exact(guest)
        } ?: SessionExpectation(authenticated = false)
        val outcome = nativeSignOutOutcome(expected) {
            SonoraCore.nativeSignOutYouTube()
        }
        val guest = when (outcome) {
            is SessionCommitOutcome.Committed -> outcome.session
            is SessionCommitOutcome.Failed -> {
                guestSession
                    ?: withCurrentSession { current ->
                        current?.takeIf { !it.authenticated }
                    }
                    ?: return false
            }
        }
        markSessionTransition()
        publishSession(guest)
        if (outcome !is SessionCommitOutcome.Committed || !markerReady) {
            // A failed native sign-out keeps the tombstone, so the credential cannot be restored.
            return false
        }
        val cleanup = try {
            withContext(ioDispatcher) { credentialStore.completeSignOut() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        }
        return cleanup.removed
    }

    /** Reads the encrypted credential that owns the current YouTube profile. */
    private suspend fun readStoredYouTubeSession(): YouTubeStoredSession {
        return when (val state = withContext(ioDispatcher) { credentialStore.readState() }) {
            is YouTubeCredentialState.Active -> state.session
            YouTubeCredentialState.Absent -> {
                throw SonoraCoreException("There is no stored YouTube browser session")
            }
            YouTubeCredentialState.SigningOut -> {
                val cleanup = withContext(ioDispatcher) { credentialStore.completeSignOut() }
                credentialCleanupFailure(cleanup)?.let { failure ->
                    throw SonoraCoreException(
                        message = failure.message,
                        code = failure.code,
                    )
                }
                throw SonoraCoreException("There is no stored YouTube browser session")
            }
            is YouTubeCredentialState.Unavailable -> {
                throw SonoraCoreException(
                    message = "The stored YouTube browser session could not be read",
                    cause = state.cause,
                    code = "storage",
                )
            }
        }
    }

    /** Drops a prepared native session after Android could not complete its durable commit. */
    private suspend fun discardPreparedYouTubeSession() {
        try {
            withContext(ioDispatcher) {
                CoreJson.envelopeValue(SonoraCore.nativeDiscardPreparedYouTubeSession())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("session", "The prepared YouTube session could not be discarded", failure)
        }
    }

    /** Runs one block while the published provider session cannot change. */
    internal fun <T> withCurrentSession(block: (SessionSnapshot?) -> T): T {
        val lock = sessionStateLock.readLock()
        lock.lock()
        return try {
            block(mutableSession.value)
        } finally {
            lock.unlock()
        }
    }

    /** Marks a committed native provider transition. */
    private fun markSessionTransition(): Long = sessionTransition.incrementAndGet()

    /** Publishes one provider session with a fresh Android-local epoch. */
    private fun publishSession(session: SessionSnapshot): SessionSnapshot {
        val lock = sessionStateLock.writeLock()
        lock.lock()
        return try {
            sessionEpoch += 1L
            val published = session.copy(sessionEpoch = sessionEpoch)
            mutableSession.value = published
            published
        } finally {
            lock.unlock()
        }
    }

    /** Searches the selected provider and returns every result category. */
    suspend fun search(query: String): SearchResults = call(
        nativeCall = { SonoraCore.nativeSearch(query) },
        serializer = SearchResults.serializer(),
        fallback = { value ->
            if (value is JsonArray) {
                SearchResults(
                    tracks = CoreJson.json.decodeFromJsonElement(
                        ListSerializer(Track.serializer()),
                        value,
                    ),
                )
            } else {
                null
            }
        },
    )

    /**
     * Reads the sections of one track that are not music, such as a sponsor read.
     *
     * A provider that knows no sections answers with an empty list, so the player has nothing
     * to seek over.
     */
    suspend fun skipSegments(trackId: String): List<SkipSegment> = call(
        nativeCall = { SonoraCore.nativeSkipSegments(trackId) },
        serializer = ListSerializer(SkipSegment.serializer()),
        fallback = null,
    )

    /**
     * Asks the provider which of the given songs it marks as made by AI.
     *
     * A provider that marks none answers with an empty list, so the queue is left as it is.
     */
    suspend fun aiMarkedTracks(tracks: List<Track>): Set<String> = call(
        nativeCall = {
            SonoraCore.nativeAiMarkedTracks(
                CoreJson.requestJson.encodeToString(
                    ListSerializer(AiMarkRequest.serializer()),
                    tracks.map { track -> track.asAiMarkRequest() },
                ),
            )
        },
        serializer = ListSerializer(String.serializer()),
        fallback = null,
    ).toSet()

    /** Asks the selected provider what it suggests for a typed query. */
    suspend fun suggest(query: String): SearchSuggestions = call(
        nativeCall = { SonoraCore.nativeSuggest(query) },
        serializer = SearchSuggestions.serializer(),
        fallback = null,
    )

    /** Reads the hits the listener chose out of earlier searches. */
    suspend fun searchHistory(): SearchHistory = call(
        nativeCall = { SonoraCore.nativeSearchHistory() },
        serializer = SearchHistory.serializer(),
        fallback = null,
    )

    /** Files a chosen search hit at the top of the search history. */
    suspend fun rememberSearchHit(hit: SearchHit) = mutate {
        SonoraCore.nativeRememberSearchHit(
            CoreJson.requestJson.encodeToString(SearchHitRequest.serializer(), hit.asSearchHitRequest()),
        )
    }

    /** Drops a search hit from the search history, and says whether the history held it. */
    suspend fun forgetSearchHit(key: String): Boolean = call(
        nativeCall = { SonoraCore.nativeForgetSearchHit(key) },
        serializer = Boolean.serializer(),
        fallback = null,
    )

    /** Loads the selected provider's home feed. */
    suspend fun home(): HomeFeed = call(
        nativeCall = { SonoraCore.nativeHome() },
        serializer = HomeFeed.serializer(),
        fallback = { value ->
            if (value is JsonArray) {
                HomeFeed(
                    sections = CoreJson.json.decodeFromJsonElement(
                        ListSerializer(HomeSection.serializer()),
                        value,
                    ),
                )
            } else {
                null
            }
        },
    )

    /** Loads the selected provider's saved library. */
    suspend fun library(): Library = call(
        nativeCall = { SonoraCore.nativeLibrary() },
        serializer = Library.serializer(),
        fallback = null,
    )

    /**
     * Takes the listener's own music from the platform's media index.
     *
     * The songs are shaped into Sonora tracks, releases and artists, and kept beside the
     * provider session, so the library, the search and the player all read the same rows.
     */
    suspend fun setLocalLibrary(songs: List<LocalSong>): LocalLibrary = call(
        nativeCall = {
            SonoraCore.nativeSetLocalLibrary(
                CoreJson.requestJson.encodeToString(ListSerializer(LocalSong.serializer()), songs),
            )
        },
        serializer = LocalLibrary.serializer(),
        fallback = null,
    )

    /** Loads the provider's browse categories. */
    suspend fun genres(): List<MusicGenre> = call(
        nativeCall = { SonoraCore.nativeGenres() },
        serializer = ListSerializer(MusicGenre.serializer()),
        fallback = null,
    )

    /** Loads one browse category and its shelves. */
    suspend fun genre(id: String): GenreDetail = call(
        nativeCall = { SonoraCore.nativeGenre(id) },
        serializer = GenreDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.id == null) detail.copy(id = id) else detail
    }

    /** Loads one shelf of the provider's home feed in full. */
    suspend fun shelf(name: String): GenreDetail = call(
        nativeCall = { SonoraCore.nativeShelf(name) },
        serializer = GenreDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.id == null) detail.copy(id = name) else detail
    }

    /** Loads the page of what the provider's editors picked as new. */
    suspend fun editorsPicks(): GenreDetail = call(
        nativeCall = { SonoraCore.nativeEditorsPicks() },
        serializer = GenreDetail.serializer(),
        fallback = null,
    )

    /** Loads a playlist page. */
    suspend fun playlist(id: String): PlaylistDetail = call(
        nativeCall = { SonoraCore.nativePlaylist(id) },
        serializer = PlaylistDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.playlist.id == null) detail.copy(playlist = detail.playlist.copy(id = id)) else detail
    }

    /** Loads an album page. */
    suspend fun album(id: String): AlbumDetail = call(
        nativeCall = { SonoraCore.nativeAlbum(id) },
        serializer = AlbumDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.album.id == null) detail.copy(album = detail.album.copy(id = id)) else detail
    }

    /** Loads the releases a page lists as related, and the artists similar to the one on it. */
    suspend fun albumCatalogue(id: String, artistId: String? = null): AlbumCatalogue = call(
        nativeCall = { SonoraCore.nativeAlbumCatalogue(id, artistId.orEmpty()) },
        serializer = AlbumCatalogue.serializer(),
        fallback = null,
    )

    /** Loads an artist page. */
    suspend fun artist(id: String): ArtistDetail = call(
        nativeCall = { SonoraCore.nativeArtist(id) },
        serializer = ArtistDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.id == null) detail.copy(id = id) else detail
    }

    /** Loads the rest of an artist page: releases, songs, appearances and playlists. */
    suspend fun artistCatalogue(id: String): ArtistCatalogue = call(
        nativeCall = { SonoraCore.nativeArtistCatalogue(id) },
        serializer = ArtistCatalogue.serializer(),
        fallback = null,
    )

    /** Loads one song with its description, counts and credits. */
    suspend fun track(id: String): TrackDetail = call(
        nativeCall = { SonoraCore.nativeTrack(id) },
        serializer = TrackDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.track.id == null) {
            detail.copy(track = detail.track.copy(id = id))
        } else {
            detail
        }
    }

    /**
     * Reads the comments listeners left on one song.
     *
     * The comments come from the provider's own capability, so a provider that keeps none
     * answers with an empty list and says that it keeps none.
     */
    suspend fun songComments(id: String): SongComments = call(
        nativeCall = { SonoraCore.nativeSongComments(id) },
        serializer = SongComments.serializer(),
        fallback = null,
    )

    /**
     * Likes a comment on one song, or takes the like back.
     *
     * The comments come from the provider's own capability, so a provider that keeps none of
     * them is told that it cannot.
     */
    suspend fun setCommentLiked(trackId: String, commentId: String, liked: Boolean) = mutate {
        SonoraCore.nativeSetCommentLiked(trackId, commentId, liked)
    }

    /**
     * Writes a comment on one song, or answers another one.
     *
     * The comment comes back as the song now lists it, so the app puts it where it belongs
     * without reading the listing again.
     */
    suspend fun postComment(trackId: String, post: CommentPost): Comment {
        val body = CoreJson.requestJson.encodeToString(
            CommentPost.serializer(),
            post,
        )
        return call(
            nativeCall = { SonoraCore.nativePostComment(trackId, body) },
            serializer = Comment.serializer(),
            fallback = null,
        )
    }

    /** Deletes a comment the listener wrote on one song. */
    suspend fun deleteComment(trackId: String, commentId: String) = mutate {
        SonoraCore.nativeDeleteComment(trackId, commentId)
    }

    /**
     * Looks up a public cover for one song by name.
     *
     * The names of the song cross the boundary, since a song of the listener's own files is
     * no provider's song and the core cannot ask one about it. A song no catalogue has a
     * cover for answers with nothing rather than with an error.
     */
    suspend fun findPublicCover(query: CoverQuery): PublicCover {
        val body = CoreJson.requestJson.encodeToString(
            CoverQuery.serializer(),
            query,
        )
        return call(
            nativeCall = { SonoraCore.nativeFindPublicCover(body) },
            serializer = PublicCover.serializer(),
            fallback = null,
        )
    }

    /**
     * Uploads a picture to the cover server and answers the public address it is kept at.
     *
     * The picture is a file of the app's own, since Android reads a picked picture into the
     * app's private directory before the core sees it. An empty server is Sonora's own.
     */
    suspend fun uploadPublicCover(path: String, server: String = ""): String = call(
        nativeCall = { SonoraCore.nativeUploadPublicCover(path, server) },
        serializer = String.serializer(),
        fallback = null,
    )

    /** Loads the lyrics of one song from every source that answers. */
    suspend fun lyrics(id: String, request: LyricsRequest = LyricsRequest()): LyricsSheet {
        val body = CoreJson.requestJson.encodeToString(
            LyricsRequest.serializer(),
            request,
        )
        return call(
            nativeCall = { SonoraCore.nativeLyrics(id, body) },
            serializer = LyricsSheet.serializer(),
            fallback = null,
        )
    }

    /** Loads the radio of one song, from its start or from the continuation it gave. */
    suspend fun trackRadio(
        trackId: String,
        request: RadioRequest = RadioRequest(),
    ): RadioStation {
        val body = CoreJson.requestJson.encodeToString(
            RadioRequest.serializer(),
            request,
        )
        return call(
            nativeCall = { SonoraCore.nativeTrackRadio(trackId, body) },
            serializer = RadioStation.serializer(),
            fallback = null,
        )
    }

    /** Loads the radio of one collection, from its start or from the continuation it gave. */
    suspend fun collectionRadio(
        seed: String,
        id: String,
        request: RadioRequest = RadioRequest(),
    ): RadioStation {
        val body = CoreJson.requestJson.encodeToString(
            RadioRequest.serializer(),
            request,
        )
        return call(
            nativeCall = { SonoraCore.nativeCollectionRadio(seed, id, body) },
            serializer = RadioStation.serializer(),
            fallback = null,
        )
    }

    /** Saves or unsaves one song in the provider's library. */
    suspend fun setTrackSaved(trackId: String, saved: Boolean) = mutate {
        SonoraCore.nativeSetTrackSaved(trackId, saved)
    }

    /** Saves or unsaves one release in the provider's library. */
    suspend fun setAlbumSaved(albumId: String, saved: Boolean) = mutate {
        SonoraCore.nativeSetAlbumSaved(albumId, saved)
    }

    /** Saves or unsaves one artist in the provider's library. */
    suspend fun setArtistSaved(artistId: String, saved: Boolean) = mutate {
        SonoraCore.nativeSetArtistSaved(artistId, saved)
    }

    /** Creates a playlist in the provider's library and answers its id. */
    suspend fun createPlaylist(name: String): String = call(
        nativeCall = { SonoraCore.nativeCreatePlaylist(name) },
        serializer = String.serializer(),
        fallback = null,
    )

    /** Renames a playlist in the provider's library. */
    suspend fun renamePlaylist(playlistId: String, name: String) = mutate {
        SonoraCore.nativeRenamePlaylist(playlistId, name)
    }

    /** Deletes a playlist from the provider's library. */
    suspend fun deletePlaylist(playlistId: String) = mutate {
        SonoraCore.nativeDeletePlaylist(playlistId)
    }

    /** Saves or unsaves a playlist in the provider's library. */
    suspend fun setPlaylistSaved(playlistId: String, saved: Boolean) = mutate {
        SonoraCore.nativeSetPlaylistSaved(playlistId, saved)
    }

    /** Adds one song to a playlist in the provider's library. */
    suspend fun addTrackToPlaylist(playlistId: String, trackId: String) = mutate {
        SonoraCore.nativeAddTrackToPlaylist(playlistId, trackId)
    }

    /** Removes one song from a playlist in the provider's library. */
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) = mutate {
        SonoraCore.nativeRemoveTrackFromPlaylist(playlistId, trackId)
    }

    /** Puts a playlist's songs in the order the listener chose. */
    suspend fun reorderPlaylist(request: PlaylistOrderRequest) = mutate {
        SonoraCore.nativeReorderPlaylist(
            CoreJson.requestJson.encodeToString(PlaylistOrderRequest.serializer(), request),
        )
    }

    /** Makes a playlist public or private. */
    suspend fun setPlaylistPublic(playlistId: String, public: Boolean) = mutate {
        SonoraCore.nativeSetPlaylistPublic(playlistId, public)
    }

    /**
     * Changes the cover of a playlist, and renames it when a name is given.
     *
     * The picture is the bytes of a file in any format the provider reads; no picture asks
     * the provider to put its own cover back.
     */
    suspend fun editPlaylistAppearance(
        playlistId: String,
        name: String? = null,
        image: ByteArray? = null,
    ): PlaylistAppearance = call(
        nativeCall = { SonoraCore.nativeEditPlaylistAppearance(playlistId, name, image) },
        serializer = PlaylistAppearance.serializer(),
        fallback = null,
    )

    /** Reads the songs the listener played recently. */
    suspend fun recentlyPlayed(): List<Track> = call(
        nativeCall = { SonoraCore.nativeRecentlyPlayed() },
        serializer = ListSerializer(Track.serializer()),
        fallback = null,
    )

    /** Reads the folders the listener files playlists into, and the playlists in them. */
    suspend fun playlistOutline(): List<OutlineEntry> = call(
        nativeCall = { SonoraCore.nativePlaylistOutline() },
        serializer = ListSerializer(OutlineEntry.serializer()),
        fallback = null,
    )

    /**
     * Makes an empty playlist folder, and answers its id.
     *
     * The folder goes inside the parent the app names, or at the top level when there is none.
     */
    suspend fun createPlaylistFolder(name: String, parent: String? = null): String = call(
        nativeCall = { SonoraCore.nativeCreatePlaylistFolder(name, parent) },
        serializer = String.serializer(),
        fallback = null,
    )

    /** Renames a playlist folder. */
    suspend fun renamePlaylistFolder(folder: String, name: String) = mutate {
        SonoraCore.nativeRenamePlaylistFolder(folder, name)
    }

    /** Deletes a playlist folder. */
    suspend fun deletePlaylistFolder(folder: String) = mutate {
        SonoraCore.nativeDeletePlaylistFolder(folder)
    }

    /**
     * Moves a playlist or a folder into a folder, or back to the top level.
     *
     * The kind says what moves, since a playlist and a folder are told apart by the provider.
     */
    suspend fun moveToFolder(kind: String, entry: String, folder: String? = null) = mutate {
        SonoraCore.nativeMoveToFolder(kind, entry, folder)
    }

    /**
     * Reads the internet radio stations the provider keeps.
     *
     * A provider that keeps no stations answers with an empty list, so the app never asks one
     * that has none.
     */
    suspend fun radioStations(): List<Station> = call(
        nativeCall = { SonoraCore.nativeRadioStations() },
        serializer = ListSerializer(Station.serializer()),
        fallback = null,
    )

    /** Adds a station to the provider's own list. */
    suspend fun addRadioStation(draft: StationDraft) = mutate {
        SonoraCore.nativeAddRadioStation(
            CoreJson.requestJson.encodeToString(StationDraft.serializer(), draft),
        )
    }

    /** Changes a station the provider keeps. */
    suspend fun editRadioStation(id: String, draft: StationDraft) = mutate {
        SonoraCore.nativeEditRadioStation(
            id,
            CoreJson.requestJson.encodeToString(StationDraft.serializer(), draft),
        )
    }

    /** Takes a station out of the provider's own list. */
    suspend fun removeRadioStation(id: String) = mutate {
        SonoraCore.nativeRemoveRadioStation(id)
    }

    /**
     * Reads the stations of a list another player wrote.
     *
     * The list is an `.m3u` or a `.pls` file, and the parser is the one the desktop reads those
     * with, so a list written for another player lists the same stations here.
     */
    suspend fun stationList(text: String): List<StationDraft> = call(
        nativeCall = { SonoraCore.nativeStationList(text) },
        serializer = ListSerializer(StationDraft.serializer()),
        fallback = null,
    )

    /** Reads one playlist's smart rules and the bookkeeping the editor needs. */
    suspend fun smartPlaylist(playlistId: String): SmartPlaylist = call(
        nativeCall = { SonoraCore.nativeSmartPlaylist(playlistId) },
        serializer = SmartPlaylist.serializer(),
        fallback = null,
    )

    /** Creates a smart playlist from the rules the app wrote, and answers its id. */
    suspend fun createSmartPlaylist(name: String, rules: SmartRules): String = call(
        nativeCall = {
            SonoraCore.nativeCreateSmartPlaylist(
                name,
                CoreJson.requestJson.encodeToString(SmartRules.serializer(), rules),
            )
        },
        serializer = String.serializer(),
        fallback = null,
    )

    /** Saves the fields of an owned smart playlist, and answers how it reads afterwards. */
    suspend fun updateSmartPlaylist(
        playlistId: String,
        update: SmartPlaylistUpdate,
    ): SmartPlaylist = call(
        nativeCall = {
            SonoraCore.nativeUpdateSmartPlaylist(
                playlistId,
                CoreJson.requestJson.encodeToString(SmartPlaylistUpdate.serializer(), update),
            )
        },
        serializer = SmartPlaylist.serializer(),
        fallback = null,
    )

    /** Returns every track id the listener reposted on the active provider. */
    suspend fun repostedTracks(): List<String> = call(
        nativeCall = { SonoraCore.nativeRepostedTracks() },
        serializer = ListSerializer(String.serializer()),
        fallback = null,
    )

    /** Reposts a track to the listener's followers, or takes the repost back. */
    suspend fun setReposted(trackId: String, reposted: Boolean) = mutate {
        SonoraCore.nativeSetReposted(trackId, reposted)
    }

    /** Finds every song on the active provider matching an ISRC code. */
    suspend fun tracksByIsrc(isrc: String): List<Track> = call(
        nativeCall = { SonoraCore.nativeTracksByIsrc(isrc) },
        serializer = ListSerializer(Track.serializer()),
        fallback = null,
    )

    /** Reads a user's public profile and playlists from the active provider. */
    suspend fun userProfile(userId: String): UserDetail = call(
        nativeCall = { SonoraCore.nativeUserProfile(userId) },
        serializer = UserDetail.serializer(),
        fallback = null,
    )

    /** Reads recent releases from followed artists on the active provider. */
    suspend fun newReleases(days: Long = 30, appearances: Boolean = false): NewReleases = call(
        nativeCall = { SonoraCore.nativeNewReleases(days, appearances) },
        serializer = NewReleases.serializer(),
        fallback = null,
    )

    /** Resolves a shared or deep link to a provider destination. */
    suspend fun resolveLink(link: String): ResolvedLink? = call(
        nativeCall = { SonoraCore.nativeResolveLink(link) },
        serializer = ResolvedLink.serializer().nullable,
        fallback = null,
    )

    /** Returns the active Sonora Session snapshot. */
    suspend fun sessionStatus(): ListeningSession = call(
        nativeCall = { SonoraCore.nativeSessionStatus() },
        serializer = ListeningSession.serializer(),
        fallback = null,
    )

    /** Opens a new Sonora Session as host. */
    suspend fun createListeningSession(
        server: String,
        name: String,
        provider: String,
    ): ListeningSession = call(
        nativeCall = { SonoraCore.nativeSessionCreate(server, name, provider) },
        serializer = ListeningSession.serializer(),
        fallback = null,
    )

    /** Joins an existing Sonora Session by room code. */
    suspend fun joinListeningSession(
        server: String,
        code: String,
        name: String,
        provider: String,
    ): ListeningSession = call(
        nativeCall = { SonoraCore.nativeSessionJoin(server, code, name, provider) },
        serializer = ListeningSession.serializer(),
        fallback = null,
    )

    /** Leaves the active Sonora Session. */
    suspend fun leaveListeningSession(): ListeningSession = call(
        nativeCall = { SonoraCore.nativeSessionLeave() },
        serializer = ListeningSession.serializer(),
        fallback = null,
    )

    /** Removes a member from the hosted Sonora Session. */
    suspend fun kickListeningMember(memberId: String) = mutate {
        SonoraCore.nativeSessionKick(memberId)
    }

    /** Publishes playback state and queue attribution to the active Sonora Session. */
    suspend fun publishListeningState(state: SessionPlayback) = mutate {
        SonoraCore.nativeSessionPublish(
            CoreJson.requestJson.encodeToString(SessionPlayback.serializer(), state),
        )
    }

    /** Returns remote-control status and discovered devices for the active provider. */
    suspend fun remoteStatus(): RemoteStatus = call(
        nativeCall = { SonoraCore.nativeRemoteStatus() },
        serializer = RemoteStatus.serializer(),
        fallback = null,
    )

    /** Enables or disables remote-control discovery on the active provider. */
    suspend fun setRemoteEnabled(enabled: Boolean): RemoteStatus = call(
        nativeCall = { SonoraCore.nativeRemoteSetEnabled(enabled) },
        serializer = RemoteStatus.serializer(),
        fallback = null,
    )

    /** Transfers playback to another controllable device on the active provider. */
    suspend fun transferRemote(deviceId: String) = mutate {
        SonoraCore.nativeRemoteTransfer(deviceId)
    }

    /** Sends a transport control command to another controllable device. */
    suspend fun controlRemote(deviceId: String, action: String, value: Double = Double.NaN) = mutate {
        SonoraCore.nativeRemoteControl(deviceId, action, value)
    }

    /** Starts a provider-native Jam (e.g. Spotify Jam). */
    suspend fun startRemoteJam() = mutate {
        SonoraCore.nativeRemoteStartJam()
    }

    /** Joins a provider-native Jam by invite link. */
    suspend fun joinRemoteJam(link: String) = mutate {
        SonoraCore.nativeRemoteJoinJam(link)
    }

    /** Leaves or ends the active provider-native Jam. */
    suspend fun leaveRemoteJam() = mutate {
        SonoraCore.nativeRemoteLeaveJam()
    }

    /** Removes a member from a hosted provider-native Jam. */
    suspend fun kickRemoteJam(memberId: String) = mutate {
        SonoraCore.nativeRemoteKickJam(memberId)
    }

    /** The fields and operators the provider's smart playlists take. */
    suspend fun smartVocabulary(): RuleVocabulary = call(
        nativeCall = { SonoraCore.nativeSmartVocabulary() },
        serializer = RuleVocabulary.serializer(),
        fallback = null,
    )

    /** Reads the rows the provider keeps pins of its own for. */
    suspend fun pinTargets(): List<PinTarget> = call(
        nativeCall = { SonoraCore.nativePinTargets() },
        serializer = ListSerializer(PinTarget.serializer()),
        fallback = null,
    )
    /**
     * Changes one pin in the provider's own list.
     *
     * The kind says what is pinned, since a playlist and an album are told apart by the
     * provider. A provider that turned the change away answers how, and Sonora's own
     * list keeps the pin either way.
     */
    suspend fun setPinned(kind: String, id: String, pinned: Boolean): PinOutcome = call(
        nativeCall = { SonoraCore.nativeSetPinned(kind, id, pinned) },
        serializer = PinOutcome.serializer(),
        fallback = null,
    )

    /** Reads the listening history: the plays made here and the provider's own plays. */
    suspend fun history(): History = call(
        nativeCall = { SonoraCore.nativeHistory() },
        serializer = History.serializer(),
        fallback = null,
    )

    /** Records a play made on this device, so it outlives the app. */
    suspend fun recordPlay(track: PlayedTrackRequest) = mutate {
        SonoraCore.nativeRecordPlay(
            CoreJson.requestJson.encodeToString(PlayedTrackRequest.serializer(), track),
        )
    }

    /**
     * Removes one play from the listening history.
     *
     * Answers the name the undo goes by, or nothing when the log held no such play.
     */
    suspend fun removePlay(trackId: String, playedAt: Long): String? = call(
        nativeCall = { SonoraCore.nativeRemovePlay(trackId, playedAt) },
        serializer = String.serializer().nullable,
        fallback = null,
    )

    /** Puts a removed play back into the listening history. */
    suspend fun restorePlay(token: String): Boolean = call(
        nativeCall = { SonoraCore.nativeRestorePlay(token) },
        serializer = Boolean.serializer(),
        fallback = null,
    )

    /** Deletes every play of the account. */
    suspend fun clearHistory() = mutate {
        SonoraCore.nativeClearHistory()
    }

    /**
     * Every scrobbling service the app offers, with the account it holds.
     *
     * The accounts themselves live in the app's own encrypted store, and the core is told about
     * them when the app starts, so the list only says which services are linked.
     */
    suspend fun scrobbleServices(): List<ScrobbleService> {
        initialize()
        return nativeValue(
            nativeCall = { SonoraCore.nativeScrobbleServices() },
            serializer = ListSerializer(ScrobbleService.serializer()),
        )
    }

    /**
     * Links one scrobbling service with what the listener typed.
     *
     * The secret is the service's own, so it crosses the boundary once and is never kept in
     * plain text. The account that comes back is kept encrypted beside the app's own settings.
     */
    suspend fun connectScrobble(service: String, secret: ScrobbleSecret): String {
        initialize()
        val body = CoreJson.requestJson.encodeToString(ScrobbleSecret.serializer(), secret)
        val account = nativeValue(
            nativeCall = { SonoraCore.nativeConnectScrobble(service, body) },
            serializer = String.serializer(),
        )
        keepScrobbleAccount(service, account)
        return account
    }

    /** Starts a browser-based scrobbling link and answers with the address to open. */
    suspend fun beginScrobbleLink(service: String, secret: ScrobbleSecret): ScrobbleLink {
        initialize()
        val body = CoreJson.requestJson.encodeToString(ScrobbleSecret.serializer(), secret)
        return nativeValue(
            nativeCall = { SonoraCore.nativeBeginScrobbleLink(service, body) },
            serializer = ScrobbleLink.serializer(),
        )
    }

    /**
     * Answers where a browser-based scrobbling link stands.
     *
     * The account comes back with the answer that says the link is ready, and is kept
     * encrypted beside the app's own settings.
     */
    suspend fun scrobbleLinkStatus(service: String): ScrobbleLinkState {
        initialize()
        val state = nativeValue(
            nativeCall = { SonoraCore.nativeScrobbleLinkStatus(service) },
            serializer = ScrobbleLinkState.serializer(),
        )
        val account = state.account
        if (state.state == ScrobbleLinkStatus.READY && account != null) {
            keepScrobbleAccount(service, account)
        }
        return state
    }

    /** Gives up a browser-based scrobbling link, so the port it waits on is freed. */
    suspend fun cancelScrobbleLink(service: String) {
        initialize()
        nativeElement { SonoraCore.nativeCancelScrobbleLink(service) }
    }

    /** Takes an account the app kept and starts serving the service with it. */
    suspend fun setScrobbleAccount(service: String, account: String) {
        initialize()
        nativeElement { SonoraCore.nativeSetScrobbleAccount(service, account) }
    }

    /**
     * Forgets one scrobbling service's account and the listens still waiting for it.
     *
     * The account is taken out of the encrypted store as well, so the next launch does not
     * bring it back.
     */
    suspend fun forgetScrobbleAccount(service: String) {
        initialize()
        nativeElement { SonoraCore.nativeForgetScrobbleAccount(service) }
        val stored = withContext(ioDispatcher) { scrobbleStore.read() }.orEmpty()
        withContext(ioDispatcher) { scrobbleStore.write(stored - service) }
    }

    /** Turns submissions to one scrobbling service on or off. */
    suspend fun setScrobblingEnabled(service: String, enabled: Boolean) {
        initialize()
        nativeElement { SonoraCore.nativeSetScrobblingEnabled(service, enabled) }
    }

    /** Chooses how much of a song has to play before it counts as a listen. */
    suspend fun setScrobbleThreshold(percent: Int, fullPlay: Boolean) {
        initialize()
        nativeElement { SonoraCore.nativeSetScrobbleThreshold(percent, fullPlay) }
    }

    /** Applies what the player says about the song in hand. */
    suspend fun scrobbleEvent(event: ScrobbleEvent) {
        initialize()
        val body = CoreJson.requestJson.encodeToString(ScrobbleEvent.serializer(), event)
        nativeElement { SonoraCore.nativeScrobbleEvent(body) }
    }

    /**
     * Hands the stored scrobbling accounts to the core, so it serves them from the start.
     *
     * The accounts are kept encrypted by the app and only the core knows what they mean, so a
     * service that was linked in an earlier session keeps working without being linked again.
     */
    private suspend fun restoreScrobbleAccounts() {
        val stored = try {
            withContext(ioDispatcher) { scrobbleStore.read() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("scrobble", "The stored scrobbling accounts could not be read", failure)
            null
        } ?: return
        stored.forEach { (service, account) ->
            try {
                nativeElement { SonoraCore.nativeSetScrobbleAccount(service, account) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("scrobble", "The $service scrobbling account could not be restored", failure)
            }
        }
    }

    /** Keeps one service's scrobbling account encrypted on the device. */
    private suspend fun keepScrobbleAccount(service: String, account: String) {
        val stored = withContext(ioDispatcher) { scrobbleStore.read() }.orEmpty()
        withContext(ioDispatcher) { scrobbleStore.write(stored + (service to account)) }
    }

    /** Resolves the network source and request headers for one track. */
    suspend fun streamSource(trackId: String, quality: StreamQuality): StreamSource {
        initialize()
        val transition = sessionTransition.get()
        val owner = withCurrentSession { session ->
            session ?: throw SonoraCoreException("The provider session is not ready")
        }
        val source = call(
            nativeCall = { SonoraCore.nativeStreamSource(trackId, quality.id) },
            serializer = StreamSource.serializer(),
            fallback = null,
            expectedTransition = transition,
        )
        val current = withCurrentSession { session ->
            session ?: throw SonoraCoreException("The provider session is not ready")
        }
        if (
            owner.sessionEpoch != current.sessionEpoch ||
            owner.scope != source.scope
        ) {
            throw SonoraCoreException(
                message = "The provider session changed while the source was resolving",
                code = "provider",
            )
        }
        return source.copy(sessionEpoch = owner.sessionEpoch)
    }

    /**
     * The gain a track of this loudness plays at.
     *
     * The rule is the one the desktop follows, so a song plays at the same loudness in either.
     * A track whose loudness is unknown plays as it is, and so does every track while
     * normalisation is off.
     */
    fun loudnessGain(lufs: Float, peak: Float?, normalise: Boolean): Float {
        if (!normalise) return 1f
        return try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeLoudnessGain(
                lufs.toDouble(),
                (peak ?: 0.0).toDouble(),
                normalise,
            ).toFloat()
        } catch (error: Exception) {
            Log.w("playback", "Cannot work out the gain of a track", error)
            1f
        }
    }

    /** Takes a proof-of-origin binding, if native playback is waiting for one. */
    suspend fun takePoTokenRequest(): String? = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeTakePoTokenRequest()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot read a proof-of-origin request")
        }
    }

    /** Gives a proof-of-origin token to native playback. */
    suspend fun givePoToken(binding: String, token: String) = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeGivePoToken(binding, token)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot give a proof-of-origin token")
        }
    }

    /** Reports a failed proof-of-origin mint to native playback. */
    suspend fun reportPoTokenFailed() = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativePoTokenFailed()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot report a failed proof-of-origin token")
        }
    }

    /** Whether native playback already has a token for a binding. */
    suspend fun hasPoToken(binding: String): Boolean = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeHasPoToken(binding)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot check a proof-of-origin token")
        }
    }

    /**
     * Runs one native mutation whose result carries no value.
     *
     * The mutation still refuses to finish when the provider session changed underneath it,
     * so a stale write never lands in a different account's library.
     */
    private suspend fun mutate(nativeCall: () -> String) {
        initialize()
        val state = mutableStatus.value.state
        if (state !is CoreState.Ready) {
            val detail = (state as? CoreState.Failed)?.message
                ?: "The native bridge is not ready"
            throw SonoraCoreException(detail)
        }
        val transition = sessionTransition.get()
        nativeElement(nativeCall)
        if (sessionTransition.get() != transition) {
            throw SonoraCoreException(
                message = "The provider session changed while the request was running",
                code = "provider",
            )
        }
    }

    private suspend fun <T> call(
        nativeCall: () -> String,
        serializer: DeserializationStrategy<T>,
        fallback: ((kotlinx.serialization.json.JsonElement) -> T?)? = null,
        expectedTransition: Long? = null,
    ): T {
        initialize()
        val state = mutableStatus.value.state
        if (state !is CoreState.Ready) {
            val detail = (state as? CoreState.Failed)?.message
                ?: "The native bridge is not ready"
            throw SonoraCoreException(detail)
        }
        val transition = expectedTransition ?: sessionTransition.get()
        val result = nativeValue(nativeCall, serializer, fallback)
        if (sessionTransition.get() != transition) {
            throw SonoraCoreException(
                message = "The provider session changed while the request was running",
                code = "provider",
            )
        }
        return result
    }

    /** Runs and decodes one native call after the runtime is ready. */
    private suspend fun <T> nativeValue(
        nativeCall: () -> String,
        serializer: DeserializationStrategy<T>,
        fallback: ((JsonElement) -> T?)? = null,
    ): T {
        val value = nativeElement(nativeCall)
        return fallback?.invoke(value) ?: CoreJson.json.decodeFromJsonElement(serializer, value)
    }

    /** Runs one native call and returns the value from its successful envelope. */
    private suspend fun nativeElement(nativeCall: () -> String): JsonElement {
        return try {
            val raw = withContext(ioDispatcher) { nativeCall() }
            CoreJson.envelopeValue(raw)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("The native bridge call failed")
        }
    }

    /** Signs out natively and retries once because the operation is idempotent. */
    private suspend fun nativeSignOutOutcome(
        expected: SessionExpectation,
        nativeCall: () -> String,
    ): SessionCommitOutcome {
        val first = nativeSessionCommitOutcome(
            nativeCall = nativeCall,
            expected = expected,
        )
        if (first !is SessionCommitOutcome.Failed) return first
        val policy = signOutPolicy(first)
        if (!policy.retryNativeSignOut) return first
        return nativeSessionCommitOutcome(
            nativeCall = nativeCall,
            expected = expected,
        )
    }

    /** Converts a failed native sign-out into the failure shown to the account UI. */
    private fun nativeSignOutException(
        outcome: SessionCommitOutcome.Failed,
    ): SonoraCoreException = SonoraCoreException(
        message = if (outcome.uncertain) {
            "The sign-out could not be confirmed"
        } else {
            "The sign-out could not be completed"
        },
        cause = outcome.error,
        code = "provider",
        retryable = true,
    )

    /** Converts a failed browser cleanup into a local security failure. */
    private fun browserCleanupStorageException(failure: Throwable): SonoraCoreException =
        SonoraCoreException(
            message = "The browser session could not be cleared after the YouTube sign-out",
            cause = failure,
            code = "storage",
        )

    /** Records a failed browser cleanup while leaving the native core available. */
    private fun browserCleanupCoreFailure(failure: Throwable): CoreFailure = CoreFailure(
        code = "storage",
        message = "The browser session could not be cleared completely: " +
            (failure.message ?: failure::class.java.simpleName),
    )

    /** Commits one native session and reconciles every acknowledgement that follows the commit. */
    private suspend fun nativeSessionCommitOutcome(
        nativeCall: () -> String,
        expected: SessionExpectation,
    ): SessionCommitOutcome {
        val first = runNativeSessionAttempt(nativeCall)
        return when (first) {
            is NativeSessionAttempt.Success -> {
                if (expected.matches(first.session)) {
                    SessionCommitOutcome.Committed(first.session)
                } else {
                    when (val observation = observeCurrentSession(expected)) {
                        is NativeSessionObservation.Matching -> {
                            SessionCommitOutcome.Committed(observation.session)
                        }
                        is NativeSessionObservation.Unavailable -> {
                            SessionCommitOutcome.Failed(
                                error = SonoraCoreException(
                                    message = "The native runtime acknowledged a different provider session",
                                    code = "provider",
                                ),
                                uncertain = true,
                            )
                        }
                        NativeSessionObservation.Different -> {
                            SessionCommitOutcome.Failed(
                                error = SonoraCoreException(
                                    message = "The native runtime acknowledged a different provider session",
                                    code = "provider",
                                ),
                                uncertain = true,
                            )
                        }
                    }
                }
            }
            is NativeSessionAttempt.Reported -> {
                when (val observation = observeCurrentSession(expected)) {
                    is NativeSessionObservation.Matching -> {
                        SessionCommitOutcome.Committed(observation.session)
                    }
                    is NativeSessionObservation.Unavailable -> {
                        failedSessionCommit(
                            error = first.error,
                            reconciliation = SessionReconciliationFailure.UNAVAILABLE,
                        )
                    }
                    NativeSessionObservation.Different -> {
                        failedSessionCommit(
                            error = first.error,
                            reconciliation = SessionReconciliationFailure.DIFFERENT,
                        )
                    }
                }
            }
            is NativeSessionAttempt.Uncertain -> {
                when (val observation = observeCurrentSession(expected)) {
                    is NativeSessionObservation.Matching -> {
                        SessionCommitOutcome.Committed(observation.session)
                    }
                    is NativeSessionObservation.Unavailable -> {
                        if (first.acknowledged) {
                            SessionCommitOutcome.Failed(
                                error = first.error.asCoreException(
                                    "The native session acknowledgement could not be decoded",
                                ),
                                uncertain = true,
                            )
                        } else {
                            reconcileUncertainSessionAttempt(nativeCall, expected, first.error)
                        }
                    }
                    NativeSessionObservation.Different -> {
                        if (first.acknowledged) {
                            SessionCommitOutcome.Failed(
                                error = first.error.asCoreException(
                                    "The native session acknowledgement could not be decoded",
                                ),
                                uncertain = true,
                            )
                        } else {
                            reconcileUncertainSessionAttempt(nativeCall, expected, first.error)
                        }
                    }
                }
            }
        }
    }

    /** Retries one uncertain native mutation and checks the native session around it. */
    private suspend fun reconcileUncertainSessionAttempt(
        nativeCall: () -> String,
        expected: SessionExpectation,
        originalError: Exception,
    ): SessionCommitOutcome {
        return when (val retry = runNativeSessionAttempt(nativeCall)) {
            is NativeSessionAttempt.Success -> {
                if (expected.matches(retry.session)) {
                    SessionCommitOutcome.Committed(retry.session)
                } else {
                    when (val observation = observeCurrentSession(expected)) {
                        is NativeSessionObservation.Matching -> {
                            SessionCommitOutcome.Committed(observation.session)
                        }
                        is NativeSessionObservation.Unavailable -> {
                            SessionCommitOutcome.Failed(
                                error = SonoraCoreException(
                                    message = "The native runtime acknowledged a different provider session",
                                    code = "provider",
                                ),
                                uncertain = true,
                            )
                        }
                        NativeSessionObservation.Different -> {
                            SessionCommitOutcome.Failed(
                                error = SonoraCoreException(
                                    message = "The native runtime acknowledged a different provider session",
                                    code = "provider",
                                ),
                                uncertain = true,
                            )
                        }
                    }
                }
            }
            is NativeSessionAttempt.Reported -> {
                when (val observation = observeCurrentSession(expected)) {
                    is NativeSessionObservation.Matching -> {
                        SessionCommitOutcome.Committed(observation.session)
                    }
                    is NativeSessionObservation.Unavailable -> {
                        failedSessionCommit(
                            error = retry.error,
                            reconciliation = SessionReconciliationFailure.UNAVAILABLE,
                        )
                    }
                    NativeSessionObservation.Different -> {
                        failedSessionCommit(
                            error = retry.error,
                            reconciliation = SessionReconciliationFailure.DIFFERENT,
                        )
                    }
                }
            }
            is NativeSessionAttempt.Uncertain -> {
                when (val observation = observeCurrentSession(expected)) {
                    is NativeSessionObservation.Matching -> {
                        SessionCommitOutcome.Committed(observation.session)
                    }
                    is NativeSessionObservation.Unavailable,
                    NativeSessionObservation.Different,
                    -> SessionCommitOutcome.Failed(
                        error = originalError.asCoreException(
                            "The native session mutation could not be confirmed",
                        ),
                        uncertain = true,
                    )
                }
            }
        }
    }

    /** Runs and decodes one native session mutation without losing its commit state. */
    private suspend fun runNativeSessionAttempt(
        nativeCall: () -> String,
    ): NativeSessionAttempt {
        val raw = try {
            withContext(ioDispatcher) { nativeCall() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return NativeSessionAttempt.Uncertain(error, acknowledged = false)
        }
        val envelope = try {
            CoreJson.decodeEnvelope(raw)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return NativeSessionAttempt.Uncertain(error, acknowledged = false)
        }
        return when (envelope) {
            is NativeEnvelope.Failure -> NativeSessionAttempt.Reported(envelope.error)
            is NativeEnvelope.Success -> try {
                NativeSessionAttempt.Success(
                    CoreJson.json.decodeFromJsonElement(
                        SessionSnapshot.serializer(),
                        envelope.value,
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                NativeSessionAttempt.Uncertain(error, acknowledged = true)
            }
        }
    }

    /** Reads the native provider session after an uncertain session mutation. */
    private suspend fun currentNativeSession(): SessionSnapshot = nativeValue(
        nativeCall = { SonoraCore.nativeCurrentSession() },
        serializer = SessionSnapshot.serializer(),
    )

    /** Observes the native provider session without hiding a reconciliation read failure. */
    private suspend fun observeCurrentSession(
        expected: SessionExpectation,
    ): NativeSessionObservation {
        return try {
            val session = currentNativeSession()
            if (expected.matches(session)) {
                NativeSessionObservation.Matching(session)
            } else {
                NativeSessionObservation.Different
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            NativeSessionObservation.Unavailable(failure)
        }
    }

    /** Restores the encrypted YouTube session when one was stored by an earlier sign-in. */
    private suspend fun restoreStoredYouTube(
        guest: SessionSnapshot?,
        startupBrowserFailure: Throwable?,
    ): StoredProviderRestore = sessionMutex.withLock {
        val state = withContext(ioDispatcher) { credentialStore.readState() }
        when (state) {
            YouTubeCredentialState.Absent -> StoredProviderRestore(guest)
            YouTubeCredentialState.SigningOut -> {
                if (startupBrowserFailure != null) {
                    Log.w(
                        "session",
                        "A pending YouTube sign-out kept its credential because browser cleanup failed",
                        startupBrowserFailure,
                    )
                    return@withLock StoredProviderRestore(
                        session = guest,
                        failure = browserCleanupCoreFailure(startupBrowserFailure),
                    )
                }
                val cleanup = withContext(ioDispatcher) { credentialStore.completeSignOut() }
                val failure = credentialCleanupFailure(cleanup)
                if (failure != null) {
                    Log.w(
                        "session",
                        "A pending YouTube sign-out could not be cleaned up completely",
                    )
                }
                StoredProviderRestore(guest, failure)
            }
            is YouTubeCredentialState.Unavailable -> {
                Log.w("session", "The stored YouTube session is temporarily unavailable", state.cause)
                StoredProviderRestore(
                    session = guest,
                    failure = CoreFailure(
                        code = "storage",
                        message = "The stored YouTube session could not be read: " +
                            (state.cause.message ?: state.cause::class.java.simpleName),
                    ),
                )
            }
            is YouTubeCredentialState.Active -> {
                val stored = state.session
                val prepared = try {
                    nativeValue(
                        nativeCall = {
                            SonoraCore.nativePrepareYouTubeSession(
                                stored.cookieHeader,
                                stored.accountId,
                            )
                        },
                        serializer = YouTubeSignIn.serializer(),
                    )
                } catch (error: SonoraCoreException) {
                    if (storedSessionDisposition(error) == StoredSessionDisposition.REMOVE) {
                        val cleanup = try {
                            withContext(ioDispatcher) { credentialStore.clear() }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            Log.w(
                                "session",
                                "YouTube rejected the stored session, but its cleanup failed",
                                failure,
                            )
                            return@withLock StoredProviderRestore(
                                session = guest,
                                failure = CoreFailure(
                                    code = "storage",
                                    message = "The rejected YouTube credential could not be cleaned up: " +
                                        (failure.message ?: failure::class.java.simpleName),
                                ),
                            )
                        }
                        val failure = credentialCleanupFailure(cleanup)
                        if (failure != null) {
                            Log.w(
                                "session",
                                "YouTube rejected the stored session, but its cleanup will be retried",
                            )
                        }
                        return@withLock StoredProviderRestore(guest, failure)
                    } else {
                        Log.w("session", "The stored YouTube session could not be restored", error)
                        return@withLock StoredProviderRestore(guest)
                    }
                }
                when (
                    val outcome = nativeSessionCommitOutcome(
                        nativeCall = {
                            SonoraCore.nativeCommitYouTubeSession(prepared.account.id)
                        },
                        expected = SessionExpectation.exact(prepared.session),
                    )
                ) {
                    is SessionCommitOutcome.Committed -> {
                        markSessionTransition()
                        StoredProviderRestore(outcome.session)
                    }
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedYouTubeSession()
                        Log.w(
                            "session",
                            "The stored YouTube session could not be activated",
                            outcome.error,
                        )
                        StoredProviderRestore(guest)
                    }
                }
            }
        }
    }

    /**
     * Restores the encrypted account when one was stored by an earlier sign-in.
     *
     * The account is only restored when no YouTube session was, so one stored account owns the
     * app at a time and the listener never has two providers signed in at once.
     */
    /**
     * Restores the account the device keeps, when there is one.
     *
     * Every provider owns its own encrypted account, so the first one that comes back
     * is the one that is used. A provider with no stored account changes nothing.
     */
    private suspend fun restoreStoredAccounts(
        fallback: StoredProviderRestore,
    ): StoredProviderRestore {
        val providers = try {
            nativeValue(
                nativeCall = { SonoraCore.nativeProviders() },
                serializer = Providers.serializer(),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("session", "The provider list could not be read", failure)
            return fallback
        }
        var restored = fallback
        for (provider in providers.providers.filter { it.keepsDeviceAccount }) {
            if (restored.session != null) break
            restored = restoreStoredAccount(provider.id, restored)
        }
        return restored
    }

    /** Restores one provider's stored account. */
    private suspend fun restoreStoredAccount(
        provider: String,
        fallback: StoredProviderRestore,
    ): StoredProviderRestore = sessionMutex.withLock {
        val store = accountStore(provider)
        val state = withContext(ioDispatcher) { store.readState() }
        when (state) {
            AccountCredentialState.Absent -> fallback
            AccountCredentialState.SigningOut -> {
                val cleanup = withContext(ioDispatcher) { store.completeSignOut() }
                val failure = credentialCleanupFailure(cleanup, providerName(provider))
                if (failure != null) {
                    Log.w(
                        "session",
                        "A pending account sign-out could not be cleaned up completely",
                    )
                }
                StoredProviderRestore(fallback.session, failure)
            }
            is AccountCredentialState.Unavailable -> {
                Log.w("session", "The stored account is temporarily unavailable", state.cause)
                StoredProviderRestore(
                    session = fallback.session,
                    failure = CoreFailure(
                        code = "storage",
                        message = "The stored account could not be read: " +
                            (state.cause.message ?: state.cause::class.java.simpleName),
                    ),
                )
            }
            is AccountCredentialState.Active -> {
                val stored = state.account
                val prepared = try {
                    nativeValue(
                        nativeCall = {
                            SonoraCore.nativePrepareAccountSession(provider, accountPayload(stored))
                        },
                        serializer = SessionSnapshot.serializer(),
                    )
                } catch (error: SonoraCoreException) {
                    if (storedSessionDisposition(error) == StoredSessionDisposition.REMOVE) {
                        val cleanup = try {
                            withContext(ioDispatcher) { store.clear() }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            Log.w(
                                "session",
                                "The provider refused the stored account, but its cleanup failed",
                                failure,
                            )
                            return@withLock StoredProviderRestore(
                                session = fallback.session,
                                failure = CoreFailure(
                                    code = "storage",
                                    message = "The rejected account credential could not be cleaned up: " +
                                        (failure.message ?: failure::class.java.simpleName),
                                ),
                            )
                        }
                        val failure = credentialCleanupFailure(cleanup, providerName(provider))
                        if (failure != null) {
                            Log.w(
                                "session",
                                "The provider refused the stored account, but its cleanup will be retried",
                            )
                        }
                        return@withLock StoredProviderRestore(fallback.session, failure)
                    } else {
                        Log.w("session", "The stored account could not be restored", error)
                        return@withLock StoredProviderRestore(fallback.session)
                    }
                }
                when (
                    val outcome = nativeSessionCommitOutcome(
                        nativeCall = { SonoraCore.nativeCommitAccountSession(provider) },
                        expected = SessionExpectation.exact(prepared),
                    )
                ) {
                    is SessionCommitOutcome.Committed -> {
                        markSessionTransition()
                        StoredProviderRestore(outcome.session)
                    }
                    is SessionCommitOutcome.Failed -> {
                        discardPreparedAccountSession(provider)
                        Log.w(
                            "session",
                            "The stored account could not be activated",
                            outcome.error,
                        )
                        StoredProviderRestore(fallback.session)
                    }
                }
            }
        }
    }

    private fun Exception.asCoreException(context: String): SonoraCoreException = when (this) {
        is SonoraCoreException -> this
        else -> SonoraCoreException("$context: ${message ?: this::class.java.simpleName}", this)
    }
}
