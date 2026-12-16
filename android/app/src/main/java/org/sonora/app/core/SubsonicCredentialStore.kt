package org.sonora.app.core

import android.content.Context
import kotlinx.serialization.Serializable

/** The one self-hosted music server account kept for this installation. */
data class SubsonicStoredAccount(
    /** The server's address, with the scheme the listener typed or the default one. */
    val server: String,
    /** The account's name on that server. */
    val username: String,
    /** The account's password. It is never written in plaintext. */
    val password: String,
) {
    /** Keeps the password out of diagnostic output. */
    override fun toString(): String = "SubsonicStoredAccount(server=$server, username=$username, password=<redacted>)"
}

/** The durable state of the one encrypted self-hosted account. */
sealed interface SubsonicCredentialState {
    /** No encrypted credential exists. */
    data object Absent : SubsonicCredentialState

    /** One encrypted credential is ready to restore. */
    data class Active(val account: SubsonicStoredAccount) : SubsonicCredentialState

    /** A sign-out survived process death and must finish before any credential is restored. */
    data object SigningOut : SubsonicCredentialState

    /** Android could not read or clean the credential without destroying recoverable material. */
    data class Unavailable(val cause: Exception) : SubsonicCredentialState
}

/**
 * Stores one self-hosted music server account encrypted by an Android Keystore key.
 *
 * The account is kept below the app's no-backup directory, so it leaves with the app and no
 * other app can read it. A durable marker records an in-flight sign-out, so process death
 * cannot silently turn that sign-out back into a sign-in.
 */
class SubsonicCredentialStore internal constructor(context: Context) {
    private val store = EncryptedCredentialStore(
        context = context,
        credentialFileName = CREDENTIAL_FILE,
        keyAlias = KEY_ALIAS,
        signOutFileName = SIGN_OUT_FILE,
    )

    /** Reads the durable credential state without destroying transient read failures. */
    @Synchronized
    fun readState(): SubsonicCredentialState = when (val state = store.readState()) {
        is EncryptedCredentialState.Active -> readAccount(state.payload)
        EncryptedCredentialState.Absent -> SubsonicCredentialState.Absent
        EncryptedCredentialState.SigningOut -> SubsonicCredentialState.SigningOut
        is EncryptedCredentialState.Unavailable -> SubsonicCredentialState.Unavailable(state.cause)
    }

    /** Reads the stored account, or null when there is none or a sign-out is pending. */
    @Synchronized
    fun read(): SubsonicStoredAccount? = when (val state = readState()) {
        is SubsonicCredentialState.Active -> state.account
        SubsonicCredentialState.Absent,
        SubsonicCredentialState.SigningOut,
        -> null
        is SubsonicCredentialState.Unavailable -> throw state.cause
    }

    /** Encrypts and replaces the stored account. */
    @Synchronized
    fun write(account: SubsonicStoredAccount) {
        val payload = CoreJson.json.encodeToString(
            SubsonicCredentialPayload.serializer(),
            SubsonicCredentialPayload(
                server = account.server,
                username = account.username,
                password = account.password,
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

    /** Removes the encrypted account, its Keystore key, and any pending sign-out marker. */
    @Synchronized
    fun clear(): CredentialClearResult = store.clear()

    /** Reads the account the encrypted bytes hold, clearing it when it can never be read again. */
    private fun readAccount(payload: ByteArray): SubsonicCredentialState {
        val stored = try {
            CoreJson.json.decodeFromString(
                SubsonicCredentialPayload.serializer(),
                payload.decodeToString(),
            )
        } catch (failure: Exception) {
            val cleanup = store.clear()
            return if (cleanup.removed) {
                SubsonicCredentialState.Absent
            } else {
                SubsonicCredentialState.Unavailable(failure)
            }
        }
        return SubsonicCredentialState.Active(
            SubsonicStoredAccount(
                server = stored.server,
                username = stored.username,
                password = stored.password,
            ),
        )
    }

    internal companion object {
        const val ANDROID_KEY_STORE = EncryptedCredentialStore.ANDROID_KEY_STORE
        const val KEY_ALIAS = "sonora.subsonic.account.v1"
        const val CREDENTIAL_FILE = "subsonic-account.credentials"
        const val SIGN_OUT_FILE = "subsonic-account.signing-out"
    }
}

/** The plaintext shape encrypted before it enters private app storage. */
@Serializable
private data class SubsonicCredentialPayload(
    val server: String,
    val username: String,
    val password: String,
)
