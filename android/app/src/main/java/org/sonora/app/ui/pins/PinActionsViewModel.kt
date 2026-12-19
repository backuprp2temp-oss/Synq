package org.sonora.app.ui.pins

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.SessionSnapshot

/** What one pin change reported to the listener. */
sealed interface PinMessage {
    /** A row left the pinned list. */
    data class Unpinned(val name: String) : PinMessage

    /** The provider refused the change, so the pin went back the way it was. */
    data object Failed : PinMessage
}

/**
 * The listener's pinned rows, and the changes they can make.
 *
 * The list itself lives in the app's own store, so it survives the app and every screen
 * reads the same one. A provider that keeps pins of its own is told about every change,
 * and the rows it pinned elsewhere join the list.
 */
class PinActionsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val store = (application as SonoraApplication).pinStore
    private val mutableMessages = MutableSharedFlow<PinMessage>(extraBufferCapacity = 8)

    /** The pinned rows of the provider account in view. */
    val pins: StateFlow<List<Pin>> = store.pins

    /** What each pin change reported to the listener. */
    val messages: SharedFlow<PinMessage> = mutableMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            coreClient.session
                .filterNotNull()
                .distinctUntilChangedBy { session ->
                    "${session.scope.provider}:${session.scope.account}:${session.scope.profile}"
                }
                .collect { session ->
                    store.show(session.scope)
                    syncProviderPins(session)
                }
        }
    }

    /** Whether the row of that kind and id is pinned now. */
    fun holds(kind: String, id: String): Boolean = store.holds(kind, id)

    /**
     * Pins one row, or takes it down.
     *
     * The row joins Sonora's own list at once, since that list has no limit of its own.
     * A provider that keeps pins of its own is told about the change, and a provider that
     * refuses it puts the row back the way it was. A provider that turned the change
     * away for holding too many already, or for the row sitting outside its library,
     * keeps the pin here, which is what the desktop does.
     */
    fun setPinned(pin: Pin, pinned: Boolean) {
        val session = coreClient.session.value ?: return
        store.setPinned(pin, pinned)
        if (!mirrorsProvider(session, pin)) {
            if (!pinned) {
                mutableMessages.tryEmit(PinMessage.Unpinned(pin.name))
            }
            return
        }
        viewModelScope.launch {
            try {
                val outcome = coreClient.setPinned(pin.kind, pin.id, pinned)
                if (outcome.keptLocally) {
                    Log.d("pins", "The provider keeps the pin itself: ${outcome.outcome}")
                }
                if (!pinned) {
                    mutableMessages.emit(PinMessage.Unpinned(pin.name))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("pins", "Cannot change the provider's pin", error)
                store.setPinned(pin, !pinned)
                mutableMessages.emit(PinMessage.Failed)
            }
        }
    }

    /** Pins one row, or takes it down, whichever it is now. */
    fun toggle(pin: Pin) {
        setPinned(pin, !store.holds(pin.kind, pin.id))
    }

    /**
     * Whether the provider keeps a pin of this row of its own.
     *
     * A provider that keeps no pins is never asked, and a row no provider pins, such as a
     * song, stays in Sonora's own list alone.
     */
    private fun mirrorsProvider(session: SessionSnapshot, pin: Pin): Boolean =
        AndroidOperations.supports(session, AndroidOperation.PROVIDER_PINS) &&
            pin.kind != Pin.KIND_SONG

    /**
     * Reads the pins the provider keeps of its own, and lets them join the list.
     *
     * A provider that keeps no pins is never asked, and a failed read leaves the list as
     * it is.
     */
    private suspend fun syncProviderPins(session: SessionSnapshot) {
        if (!AndroidOperations.supports(session, AndroidOperation.PROVIDER_PINS)) {
            return
        }
        try {
            store.absorb(coreClient.pinTargets())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("pins", "Cannot read the provider's pins", error)
        }
    }
}
