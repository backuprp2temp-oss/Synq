package org.sonora.app.core

import android.content.Context
import kotlinx.serialization.Serializable

/**
 * Keeps the linked scrobbling accounts encrypted by an Android Keystore key.
 *
 * The accounts live below the app's no-backup directory, so they leave with the app and no
 * other app can read them. Every service's account is kept in the one encrypted file, since
 * the scrobbling services are one family and are linked together.
 *
 * What an account says belongs to the service that issued it, so the body is kept exactly as
 * the native core wrote it and is handed back unchanged.
 */
class ScrobbleCredentialStore internal constructor(context: Context) {
    private val store = EncryptedCredentialStore(
        context = context,
        credentialFileName = CREDENTIAL_FILE,
        keyAlias = KEY_ALIAS,
        signOutFileName = SIGN_OUT_FILE,
    )

    /** The accounts kept for the scrobbling services, by service id. */
    @Synchronized
    fun read(): Map<String, String>? = when (val state = store.readState()) {
        is EncryptedCredentialState.Active -> readAccounts(state.payload)
        EncryptedCredentialState.Absent,
        EncryptedCredentialState.SigningOut,
        -> null
        is EncryptedCredentialState.Unavailable -> throw state.cause
    }

    /** Encrypts and replaces the accounts kept, adding or replacing one service's account. */
    @Synchronized
    fun write(accounts: Map<String, String>) {
        val payload = CoreJson.json.encodeToString(
            ScrobbleCredentialPayload.serializer(),
            ScrobbleCredentialPayload(accounts = accounts),
        )
        store.write(payload.toByteArray(Charsets.UTF_8))
    }

    /** Removes the encrypted accounts, their Keystore key, and any pending sign-out marker. */
    @Synchronized
    fun clear(): CredentialClearResult = store.clear()

    /** Reads the accounts the encrypted bytes hold, clearing them when they cannot be read. */
    private fun readAccounts(payload: ByteArray): Map<String, String>? {
        val stored = try {
            CoreJson.json.decodeFromString(
                ScrobbleCredentialPayload.serializer(),
                payload.decodeToString(),
            )
        } catch (failure: Exception) {
            val cleanup = store.clear()
            return if (cleanup.removed) {
                null
            } else {
                throw failure
            }
        }
        return stored.accounts
    }

    internal companion object {
        /** The file the encrypted accounts live in. */
        const val CREDENTIAL_FILE = "scrobble.credentials"

        /** The Keystore key that encrypts the accounts. */
        const val KEY_ALIAS = "sonora.scrobble.accounts.v1"

        /** The file that records an in-flight sign-out. */
        const val SIGN_OUT_FILE = "scrobble.signing-out"
    }
}

/** The plaintext shape encrypted before it enters private app storage. */
@Serializable
internal data class ScrobbleCredentialPayload(
    /** The account each service was linked with, as the native core wrote it. */
    val accounts: Map<String, String> = emptyMap(),
)
