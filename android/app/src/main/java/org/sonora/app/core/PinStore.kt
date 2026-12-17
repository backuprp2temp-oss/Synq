package org.sonora.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.PinTarget
import org.sonora.app.core.model.ProviderScope

/**
 * The listener's own list of pinned rows.
 *
 * The pins live in Android's private preferences, so no other app can read them and they
 * leave with the app. Every provider account keeps a list of its own, so switching
 * accounts shows the pins of the account in use.
 *
 * A provider that keeps pins of its own is told about every change, and the rows it
 * pinned elsewhere join the list. A provider that turned a change away keeps the pin
 * here, since Sonora's own list has no limit.
 */
class PinStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE,
    )

    private val mutablePins = MutableStateFlow<List<Pin>>(emptyList())

    /** The pins of the provider account in view. */
    val pins: StateFlow<List<Pin>> = mutablePins.asStateFlow()

    /** The provider account whose pins are on screen. */
    private var scope: ProviderScope? = null

    /** The pinned rows of the provider account in view. */
    private var rows = PinnedRows()

    /**
     * Shows the pins kept for one provider account.
     *
     * The pins of another account stay where they are, so switching back to it finds
     * them as they were left.
     */
    fun show(scope: ProviderScope) {
        this.scope = scope
        rows = read(scope)
        mutablePins.value = rows.entries
    }

    /**
     * Whether the row of that kind and id is pinned now.
     *
     * The answer is about the provider account in view, since every account keeps a list
     * of its own.
     */
    fun holds(kind: String, id: String): Boolean = rows.holds(kind, id)

    /** Pins one row, or takes it down. */
    fun setPinned(pin: Pin, pinned: Boolean) {
        val scope = scope ?: return
        rows = rows.withPinned(pin, pinned)
        mutablePins.value = rows.entries
        write(scope, rows)
    }

    /**
     * Takes the provider's own pins into the list, and lets go of the ones it dropped.
     *
     * A row the provider pinned elsewhere joins the list, and a row it dropped elsewhere
     * leaves it. A row Sonora pinned itself stays put, since the provider never held it.
     */
    fun absorb(targets: List<PinTarget>) {
        val scope = scope ?: return
        val wanted = rows.withProviderPins(targets)
        if (wanted === rows) {
            return
        }
        rows = wanted
        mutablePins.value = rows.entries
        write(scope, rows)
    }

    /** The pins kept for one provider account. */
    private fun read(scope: ProviderScope): PinnedRows {
        val raw = preferences.getString(scopeKey(scope), null) ?: return PinnedRows()
        return try {
            val stored = CoreJson.json.decodeFromString(StoredPins.serializer(), raw)
            PinnedRows(pins = stored.pins, provider = stored.provider.toSet())
        } catch (error: Exception) {
            PinnedRows()
        }
    }

    /** Keeps the pins of one provider account. */
    private fun write(scope: ProviderScope, rows: PinnedRows) {
        val stored = StoredPins(pins = rows.entries, provider = rows.providerKeys.toList())
        val raw = CoreJson.json.encodeToString(StoredPins.serializer(), stored)
        preferences.edit().putString(scopeKey(scope), raw).apply()
    }

    /** The preferences key one provider account keeps its pins under. */
    private fun scopeKey(scope: ProviderScope): String =
        "$KEY_PREFIX${scope.provider}:${scope.account}:${scope.profile}"

    companion object {
        /** The preferences file the pins live in. */
        const val PREFERENCES = "sonora_pins"

        /** The prefix every provider account's pins are kept under. */
        const val KEY_PREFIX = "pins:"
    }
}

/** The pins kept for one provider account. */
@Serializable
private data class StoredPins(
    /** The rows the listener pinned. */
    val pins: List<Pin> = emptyList(),
    /** The rows the provider holds a pin of its own for, as `kind:id` keys. */
    val provider: List<String> = emptyList(),
)
