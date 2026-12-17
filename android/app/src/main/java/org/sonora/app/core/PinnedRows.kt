package org.sonora.app.core

import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.PinTarget

/**
 * The rows one provider account has pinned.
 *
 * The rows Sonora pinned itself and the rows the provider holds a pin of its own for are
 * kept apart, since a row Sonora pinned itself stays put even when the provider never
 * listed it.
 */
class PinnedRows(
    private val pins: List<Pin> = emptyList(),
    private val provider: Set<String> = emptySet(),
) {
    /** The pinned rows, in the order the listener pinned them. */
    val entries: List<Pin>
        get() = pins

    /** The rows the provider holds a pin of its own for, as `kind:id` keys. */
    val providerKeys: Set<String>
        get() = provider

    /** Whether the row of that kind and id is pinned now. */
    fun holds(kind: String, id: String): Boolean =
        pins.any { it.kind == kind && it.id == id }

    /**
     * Pins one row, or takes it down.
     *
     * The row keeps the name and the picture it had when it was pinned, so a list that
     * names a row shows it as the listener last saw it. Pinning a row that is pinned
     * already changes nothing.
     */
    fun withPinned(pin: Pin, pinned: Boolean): PinnedRows = PinnedRows(
        pins = when (pinned) {
            true -> if (holds(pin.kind, pin.id)) pins else pins + pin
            false -> pins.filterNot { it.kind == pin.kind && it.id == pin.id }
        },
        provider = provider,
    )

    /**
     * Takes the provider's own pins into the list, and lets go of the ones it dropped.
     *
     * A row the provider pinned elsewhere joins the list, and a row it dropped elsewhere
     * leaves it. A row Sonora pinned itself stays put, since the provider never held it.
     */
    fun withProviderPins(targets: List<PinTarget>): PinnedRows {
        val now = targets.filter { it.pinned }.mapTo(mutableSetOf()) { key(it.kind, it.id) }
        if (now == provider) {
            return this
        }
        val arrived = targets.filter { it.pinned && key(it.kind, it.id) !in provider }
        val left = provider - now
        val wanted = pins
            .filterNot { pin -> key(pin.kind, pin.id) in left }
            .filterNot { pin -> arrived.any { it.kind == pin.kind && it.id == pin.id } }
            .plus(arrived.map { it.asPin() })
        return PinnedRows(pins = wanted, provider = now)
    }

    /** The rows the provider holds a pin of its own for, as `kind:id` keys. */
    private fun key(kind: String, id: String): String = "$kind:$id"
}
