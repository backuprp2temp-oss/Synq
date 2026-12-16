package org.sonora.app.core

import android.content.Context
import kotlinx.serialization.Serializable

/** The one YouTube browser session kept for this installation. */
data class YouTubeStoredSession(
    /** The signed-in browser cookie header. It is never written in plaintext. */
    val cookieHeader: String,
    /** The selected YouTube profile id. */
    val accountId: String,
    /** The browser session index that owns the profile. */
    val authuser: Int,
    /** The YouTube profile page id, when the account has one. */
    val pageId: String?,
) {
    /** Keeps the browser credential out of diagnostic output. */
    override fun toString(): String = "YouTubeStoredSession(cookieHeader=<redacted>)"
}

/** The durable state of the one encrypted YouTube browser session. */
sealed interface YouTubeCredentialState {
    /** No encrypted credential exists. */
    data object Absent : YouTubeCredentialState

    /** One encrypted credential is ready to restore. */
    data class Active(val session: YouTubeStoredSession) : YouTubeCredentialState

    /** A sign-out survived process death and must finish before any credential is restored. */
    data object SigningOut : YouTubeCredentialState

    /** Android could not read or clean the credential without destroying recoverable material. */
    data class Unavailable(val cause: Exception) : YouTubeCredentialState
}

/**
 * Stores one YouTube browser session encrypted by an Android Keystore key.
 *
 * The encrypted bytes and their nonce live in one atomic file below the app's no-backup
 * directory. The key itself stays non-exportable in the Android Keystore, so restoring the
 * app's files does not reveal the cookie header. A separate durable marker records an in-flight
 * sign-out, so process death cannot silently turn that sign-out back into a sign-in.
 */
class YouTubeCredentialStore internal constructor(context: Context) {
    private val store = EncryptedCredentialStore(
        context = context,
        credentialFileName = CREDENTIAL_FILE,
        keyAlias = KEY_ALIAS,
        signOutFileName = SIGN_OUT_FILE,
    )

    /** Reads the durable credential state without destroying transient read failures. */
    @Synchronized
    fun readState(): YouTubeCredentialState = when (val state = store.readState()) {
        is EncryptedCredentialState.Active -> readSession(state.payload)
        EncryptedCredentialState.Absent -> YouTubeCredentialState.Absent
        EncryptedCredentialState.SigningOut -> YouTubeCredentialState.SigningOut
        is EncryptedCredentialState.Unavailable -> YouTubeCredentialState.Unavailable(state.cause)
    }

    /** Reads the stored session, or null when there is none or a sign-out is pending. */
    @Synchronized
    fun read(): YouTubeStoredSession? = when (val state = readState()) {
        is YouTubeCredentialState.Active -> state.session
        YouTubeCredentialState.Absent,
        YouTubeCredentialState.SigningOut,
        -> null
        is YouTubeCredentialState.Unavailable -> throw state.cause
    }

    /** Encrypts and replaces the stored browser session. */
    @Synchronized
    fun write(session: YouTubeStoredSession) {
        val payload = CoreJson.json.encodeToString(
            YouTubeCredentialPayload.serializer(),
            YouTubeCredentialPayload(
                cookieHeader = session.cookieHeader,
                accountId = session.accountId,
                authuser = session.authuser,
                pageId = session.pageId,
            ),
        )
        store.write(payload.toByteArray(Charsets.UTF_8))
    }

    /** Durably records that the listener asked to sign out. */
    @Synchronized
    fun beginSignOut() {
        store.beginSignOut()
    }

    /** Removes the encrypted credential, its key, and the durable sign-out marker. */
    @Synchronized
    fun completeSignOut(): CredentialClearResult = store.completeSignOut()

    /** Removes the encrypted session, its Keystore key, and any pending sign-out marker. */
    @Synchronized
    fun clear(): CredentialClearResult = store.clear()

    /** Reads the session the encrypted bytes hold, clearing it when it can never be read again. */
    private fun readSession(payload: ByteArray): YouTubeCredentialState {
        val stored = try {
            CoreJson.json.decodeFromString(
                YouTubeCredentialPayload.serializer(),
                payload.decodeToString(),
            )
        } catch (failure: Exception) {
            val cleanup = store.clear()
            return if (cleanup.removed) {
                YouTubeCredentialState.Absent
            } else {
                YouTubeCredentialState.Unavailable(failure)
            }
        }
        return YouTubeCredentialState.Active(
            YouTubeStoredSession(
                cookieHeader = stored.cookieHeader,
                accountId = stored.accountId,
                authuser = stored.authuser,
                pageId = stored.pageId,
            ),
        )
    }

    internal companion object {
        const val ANDROID_KEY_STORE = EncryptedCredentialStore.ANDROID_KEY_STORE
        const val KEY_ALIAS = "sonora.youtube.session.v1"
        const val CREDENTIAL_FILE = "youtube-session.credentials"
        const val SIGN_OUT_FILE = "youtube-session.signing-out"
    }
}

/** The plaintext shape encrypted before it enters private app storage. */
@Serializable
private data class YouTubeCredentialPayload(
    val cookieHeader: String,
    val accountId: String,
    val authuser: Int,
    val pageId: String? = null,
)
