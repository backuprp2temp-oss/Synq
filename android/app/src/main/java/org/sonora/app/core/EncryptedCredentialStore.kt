package org.sonora.app.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** The exact parts of a credential cleanup that Android completed. */
data class CredentialClearResult(
    /** Whether the encrypted credential file and its temporary artifacts are gone. */
    val fileRemoved: Boolean,
    /** Whether the non-exportable Keystore key is gone. */
    val keyRemoved: Boolean,
    /** Whether the durable sign-out cleanup completed and its marker is gone. */
    val signOutRemoved: Boolean = true,
) {
    /** Whether the credential, encryption key, and sign-out marker were all removed. */
    val removed: Boolean
        get() = fileRemoved && keyRemoved && signOutRemoved
}

/** The durable state of one encrypted credential. */
internal sealed interface EncryptedCredentialState {
    /** No encrypted credential exists. */
    data object Absent : EncryptedCredentialState

    /** One encrypted credential is ready to read. */
    data class Active(val payload: ByteArray) : EncryptedCredentialState

    /** A sign-out survived process death and must finish before any credential is restored. */
    data object SigningOut : EncryptedCredentialState

    /** Android could not read or clean the credential without destroying recoverable material. */
    data class Unavailable(val cause: Exception) : EncryptedCredentialState
}

/**
 * Stores one credential encrypted by an Android Keystore key.
 *
 * The encrypted bytes and their nonce live in one atomic file below the app's no-backup
 * directory. The key itself stays non-exportable in the Android Keystore, so restoring the
 * app's files does not reveal what the credential says. A separate durable marker records an
 * in-flight sign-out, so process death cannot silently turn that sign-out back into a sign-in.
 *
 * The payload is opaque here: what it means belongs to the store that owns it.
 */
internal class EncryptedCredentialStore(
    context: Context,
    private val credentialFileName: String,
    private val keyAlias: String,
    private val signOutFileName: String,
) {
    private val noBackupDirectory = context.applicationContext.noBackupFilesDir
    private val baseFile = File(noBackupDirectory, credentialFileName)
    private val backupFile = File("${baseFile.path}.bak")
    private val newFile = File("${baseFile.path}.new")
    private val file = AtomicFile(baseFile)
    private val signOutBaseFile = File(noBackupDirectory, signOutFileName)
    private val signOutBackupFile = File("${signOutBaseFile.path}.bak")
    private val signOutNewFile = File("${signOutBaseFile.path}.new")
    private val signOutFile = AtomicFile(signOutBaseFile)

    /** Reads the durable credential state without destroying transient read failures. */
    @Synchronized
    fun readState(): EncryptedCredentialState {
        if (signOutArtifacts().any(File::exists)) return EncryptedCredentialState.SigningOut
        return readCredential()
    }

    /** Encrypts and replaces the stored credential. */
    @Synchronized
    fun write(payload: ByteArray) {
        check(signOutArtifacts().none(File::exists)) {
            "A sign-out is still pending"
        }
        val encrypted = CredentialCipher.encrypt(
            plaintext = payload,
            key = loadOrCreateKey(),
        )
        val envelope = CredentialEnvelope(
            version = CREDENTIAL_VERSION,
            iv = Base64.getEncoder().encodeToString(encrypted.iv),
            ciphertext = Base64.getEncoder().encodeToString(encrypted.ciphertext),
        )
        val output = file.startWrite()
        try {
            val encoded = CoreJson.json.encodeToString(
                CredentialEnvelope.serializer(),
                envelope,
            ).toByteArray(Charsets.UTF_8)
            output.write(encoded)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    /** Durably records that the listener asked to sign out. */
    @Synchronized
    fun beginSignOut() {
        check(ensureSignOutMarker()) {
            "Android did not persist the sign-out marker"
        }
    }

    /** Removes the encrypted credential, its key, and the durable sign-out marker. */
    @Synchronized
    fun completeSignOut(): CredentialClearResult = removeCredentialAndKey()

    /** Removes the encrypted credential, its Keystore key, and any pending sign-out marker. */
    @Synchronized
    fun clear(): CredentialClearResult = removeCredentialAndKey()

    /**
     * Removes recoverable credential material without dropping its tombstone before cleanup ends.
     *
     * The marker is written first and removed only after both the encrypted file and its key are
     * gone. Every incomplete step therefore leaves a durable sign-out that blocks restoration.
     */
    private fun removeCredentialAndKey(): CredentialClearResult {
        if (!ensureSignOutMarker()) {
            return CredentialClearResult(
                fileRemoved = credentialArtifacts().none(File::exists),
                keyRemoved = keyIsAbsent(),
                signOutRemoved = false,
            )
        }
        val credentialRemoved = deleteArtifacts(file, credentialArtifacts())
        if (!credentialRemoved) {
            return CredentialClearResult(
                fileRemoved = false,
                keyRemoved = keyIsAbsent(),
                signOutRemoved = false,
            )
        }
        val keyRemoved = runCatching { deleteKey() }.getOrDefault(false)
        if (!keyRemoved) {
            return CredentialClearResult(
                fileRemoved = true,
                keyRemoved = false,
                signOutRemoved = false,
            )
        }
        val signOutRemoved = deleteArtifacts(signOutFile, signOutArtifacts())
        return CredentialClearResult(
            fileRemoved = true,
            keyRemoved = true,
            signOutRemoved = signOutRemoved,
        )
    }

    /** Reads one credential without treating a transient platform failure as corruption. */
    private fun readCredential(): EncryptedCredentialState {
        val input = try {
            file.openRead()
        } catch (failure: FileNotFoundException) {
            val artifactsAbsent = credentialArtifactsAreAbsent(
                baseFile.exists(),
                backupFile.exists(),
                newFile.exists(),
            )
            if (!artifactsAbsent) {
                return EncryptedCredentialState.Unavailable(failure)
            }
            runCatching { deleteKey() }
            return EncryptedCredentialState.Absent
        } catch (failure: Exception) {
            return EncryptedCredentialState.Unavailable(failure)
        }
        val envelope = try {
            input.bufferedReader().use { reader ->
                CoreJson.json.decodeFromString(CredentialEnvelope.serializer(), reader.readText())
            }
        } catch (failure: Exception) {
            return failedRead(failure)
        }
        if (envelope.version != CREDENTIAL_VERSION) {
            return failedRead(PermanentCredentialException("unsupported credential version"))
        }
        val key = try {
            loadExistingKey()
        } catch (failure: Exception) {
            if (isInvalidatedKey(failure)) {
                return failedRead(failure, permanent = true)
            }
            return EncryptedCredentialState.Unavailable(failure)
        } ?: return failedRead(
            PermanentCredentialException("the Android Keystore key is missing"),
            permanent = true,
        )
        val plaintext = try {
            CredentialCipher.decrypt(
                ciphertext = Base64.getDecoder().decode(envelope.ciphertext),
                iv = Base64.getDecoder().decode(envelope.iv),
                key = key,
            )
        } catch (failure: Exception) {
            return failedRead(failure)
        }
        return EncryptedCredentialState.Active(plaintext)
    }

    /** Clears permanent corruption while retaining every transient failure and its material. */
    private fun failedRead(failure: Exception, permanent: Boolean = false): EncryptedCredentialState {
        if (!permanent && credentialFailureIsTransient(failure)) {
            return EncryptedCredentialState.Unavailable(failure)
        }
        val cleanup = clear()
        return if (cleanup.removed) {
            EncryptedCredentialState.Absent
        } else {
            EncryptedCredentialState.Unavailable(failure)
        }
    }

    /** Removes the non-exportable key, keeping the encrypted file when Android refuses. */
    private fun deleteKey(): Boolean {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (!keyStore.containsAlias(keyAlias)) return true
        keyStore.deleteEntry(keyAlias)
        return !keyStore.containsAlias(keyAlias)
    }

    /** Whether the non-exportable key is known to be absent. */
    private fun keyIsAbsent(): Boolean = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        !keyStore.containsAlias(keyAlias)
    }.getOrDefault(false)

    /** Loads the existing app Keystore key without creating a replacement. */
    private fun loadExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
    }

    /** Loads the app's Keystore key, creating it when this is the first stored credential. */
    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    /** Writes the durable sign-out marker when it is not already present. */
    private fun ensureSignOutMarker(): Boolean {
        if (signOutArtifacts().any(File::exists)) return true
        val output = try {
            signOutFile.startWrite()
        } catch (_: Exception) {
            return false
        }
        return try {
            output.write(SIGN_OUT_MARKER)
            signOutFile.finishWrite(output)
            signOutArtifacts().any(File::exists)
        } catch (_: Exception) {
            signOutFile.failWrite(output)
            false
        }
    }

    /** Every file Android may leave behind while replacing one atomic credential. */
    private fun credentialArtifacts(): List<File> = listOf(baseFile, backupFile, newFile)

    /** Every file Android may leave behind while replacing the sign-out marker. */
    private fun signOutArtifacts(): List<File> = listOf(
        signOutBaseFile,
        signOutBackupFile,
        signOutNewFile,
    )

    /** Deletes every atomic-file artifact without deleting an unexpected directory. */
    private fun deleteArtifacts(atomicFile: AtomicFile, artifacts: List<File>): Boolean {
        runCatching { atomicFile.delete() }
        artifacts.forEach { artifact ->
            if (artifact.isFile) runCatching { artifact.delete() }
        }
        return artifacts.none(File::exists)
    }

    internal companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val CREDENTIAL_VERSION = 1
        private val SIGN_OUT_MARKER = byteArrayOf(1)
    }
}

/** Whether the base credential and both atomic replacement artifacts are absent. */
internal fun credentialArtifactsAreAbsent(
    baseExists: Boolean,
    backupExists: Boolean,
    newExists: Boolean,
): Boolean = !baseExists && !backupExists && !newExists

/** Whether one credential read failure must retain its encrypted file and key. */
internal fun credentialFailureIsTransient(failure: Throwable): Boolean = when (failure) {
    is SerializationException,
    is AEADBadTagException,
    is IllegalArgumentException,
    is PermanentCredentialException,
    -> false
    is FileNotFoundException,
    is IOException,
    -> true
    else -> !isInvalidatedKey(failure)
}

/** Whether Android invalidated the non-exportable credential key. */
private fun isInvalidatedKey(failure: Throwable): Boolean {
    var current: Throwable? = failure
    while (current != null) {
        if (
            current is KeyPermanentlyInvalidatedException ||
            current is UnrecoverableKeyException
        ) {
            return true
        }
        current = current.cause
    }
    return false
}

/** One credential envelope that can never become valid again. */
internal class PermanentCredentialException(message: String) : Exception(message)

/** The encrypted file envelope kept below the app's no-backup directory. */
@Serializable
internal data class CredentialEnvelope(
    val version: Int,
    val iv: String,
    val ciphertext: String,
)

/** The encrypted bytes and nonce used by the credential store. */
internal data class EncryptedCredential(
    val ciphertext: ByteArray,
    val iv: ByteArray,
)

/** AES-GCM encryption kept separate from Android storage so it can be tested on the JVM. */
internal object CredentialCipher {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    /** Encrypts plaintext with a fresh nonce. */
    fun encrypt(plaintext: ByteArray, key: SecretKey): EncryptedCredential {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, SecureRandom())
        return EncryptedCredential(
            ciphertext = cipher.doFinal(plaintext),
            iv = cipher.iv,
        )
    }

    /** Decrypts and authenticates bytes encrypted by [encrypt]. */
    fun decrypt(ciphertext: ByteArray, iv: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}
