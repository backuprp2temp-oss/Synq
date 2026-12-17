package org.sonora.app.core

import android.content.Context
import kotlinx.serialization.Serializable

/** The one provider account kept for this installation. */
data class StoredAccount(
    /** The provider that owns the account, such as `subsonic` or `tidal`. */
    val provider: String,
    /** The server's address, with the scheme the listener typed or the default one. */
    val server: String,
    /** The account's name on that server. */
    val username: String,
    /** The account's password. It is never written in plaintext. */
    val password: String,
    /** The id this installation signs in under, for a server that keeps one device per id. */
    val deviceId: String,
    /** The name this installation goes by on the server's device list. */
    val device: String,
    /**
     * The credential the provider itself wrote, for a provider that signs in through a browser.
     *
     * Only the provider can read it, so the app keeps it as it is and hands it back unchanged.
     */
    val credential: String = "",
) {
    /** Keeps the password and the provider's credential out of diagnostic output. */
    override fun toString(): String =
        "StoredAccount(provider=$provider, server=$server, username=$username, " +
            "password=<redacted>, credential=<redacted>)"
}

/** The durable state of the one encrypted account. */
sealed interface AccountCredentialState {
    /** No encrypted credential exists. */
    data object Absent : AccountCredentialState

    /** One encrypted credential is ready to restore. */
    data class Active(val account: StoredAccount) : AccountCredentialState

    /** A sign-out survived process death and must finish before any credential is restored. */
    data object SigningOut : AccountCredentialState

    /** Android could not read or clean the credential without destroying recoverable material. */
    data class Unavailable(val cause: Exception) : AccountCredentialState
}

/**
 * Stores one provider account encrypted by an Android Keystore key.
 *
 * The account is kept below the app's no-backup directory, so it leaves with the app and no
 * other app can read it. A durable marker records an in-flight sign-out, so process death
 * cannot silently turn that sign-out back into a sign-in.
 *
 * Every provider owns its own file and its own key, so one provider's sign-out never touches
 * another's account.
 */
class AccountCredentialStore internal constructor(
    context: Context,
    /** The provider that owns the account, such as `subsonic` or `jellyfin`. */
    val provider: String,
) {
    private val store = EncryptedCredentialStore(
        context = context,
        credentialFileName = credentialFile(provider),
        keyAlias = keyAlias(provider),
        signOutFileName = signOutFile(provider),
    )

    /** Reads the durable credential state without destroying transient read failures. */
    @Synchronized
    fun readState(): AccountCredentialState = when (val state = store.readState()) {
        is EncryptedCredentialState.Active -> readAccount(state.payload)
        EncryptedCredentialState.Absent -> AccountCredentialState.Absent
        EncryptedCredentialState.SigningOut -> AccountCredentialState.SigningOut
        is EncryptedCredentialState.Unavailable -> AccountCredentialState.Unavailable(state.cause)
    }

    /** Reads the stored account, or null when there is none or a sign-out is pending. */
    @Synchronized
    fun read(): StoredAccount? = when (val state = readState()) {
        is AccountCredentialState.Active -> state.account
        AccountCredentialState.Absent,
        AccountCredentialState.SigningOut,
        -> null
        is AccountCredentialState.Unavailable -> throw state.cause
    }

    /** Encrypts and replaces the stored account. */
    @Synchronized
    fun write(account: StoredAccount) {
        val payload = CoreJson.json.encodeToString(
            AccountCredentialPayload.serializer(),
            AccountCredentialPayload(
                server = account.server,
                username = account.username,
                password = account.password,
                deviceId = account.deviceId,
                device = account.device,
                credential = account.credential,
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
    private fun readAccount(payload: ByteArray): AccountCredentialState {
        val stored = try {
            CoreJson.json.decodeFromString(
                AccountCredentialPayload.serializer(),
                payload.decodeToString(),
            )
        } catch (failure: Exception) {
            val cleanup = store.clear()
            return if (cleanup.removed) {
                AccountCredentialState.Absent
            } else {
                AccountCredentialState.Unavailable(failure)
            }
        }
        return AccountCredentialState.Active(
            StoredAccount(
                provider = provider,
                server = stored.server,
                username = stored.username,
                password = stored.password,
                deviceId = stored.deviceId,
                device = stored.device,
                credential = stored.credential,
            ),
        )
    }

    internal companion object {
        const val ANDROID_KEY_STORE = EncryptedCredentialStore.ANDROID_KEY_STORE

        /**
         * The file one provider's encrypted account lives in.
         *
         * The provider id names the file, so each provider keeps its own account. The id comes
         * from the native runtime and is checked before it reaches the file system.
         */
        fun credentialFile(provider: String): String = "${safeProvider(provider)}-account.credentials"

        /** The Keystore key that encrypts one provider's account. */
        fun keyAlias(provider: String): String = "sonora.${safeProvider(provider)}.account.v1"

        /** The file that records one provider's in-flight sign-out. */
        fun signOutFile(provider: String): String = "${safeProvider(provider)}-account.signing-out"

        /** Keeps a provider id from reaching the file system as a path of its own. */
        private fun safeProvider(provider: String): String {
            require(provider.matches(PROVIDER_ID)) { "the provider id $provider is not a plain name" }
            return provider
        }

        /** The shape a provider id may take, so it can name a file safely. */
        private val PROVIDER_ID = Regex("[a-z0-9][a-z0-9_-]*")
    }
}

/** The plaintext shape encrypted before it enters private app storage. */
@Serializable
internal data class AccountCredentialPayload(
    val server: String,
    val username: String,
    val password: String,
    val deviceId: String = "",
    val device: String = "",
    /** The credential the provider itself wrote, for a provider that signs in through a browser. */
    val credential: String = "",
)
