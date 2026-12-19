package org.sonora.app.ui.stations

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.core.model.StationKeeper

/** The state of the page of radio stations. */
data class StationsUiState(
    /** Whether the stations are being read. */
    val loading: Boolean = false,
    /** The stations the page lists, the app's own first. */
    val stations: List<Station> = emptyList(),
    /** The last failure, when one happened. */
    val error: String? = null,
)

/** What one station change reported to the listener. */
sealed interface StationMessage {
    /** The stations of a list another player wrote were added. */
    data class Imported(val count: Int) : StationMessage

    /** The list held no stations. */
    data object NoneFound : StationMessage

    /** The list could not be read. */
    data object NotImported : StationMessage

    /** A station could not be saved. */
    data object NotSaved : StationMessage

    /** A station could not be removed. */
    data object NotRemoved : StationMessage
}

/**
 * The internet radio stations the listener can tune in to.
 *
 * The stations of the app's own live in the app's store, so they play with any provider, and
 * the stations a provider's server keeps are read from that provider. A new station goes to
 * the server when the provider keeps stations and to the app otherwise, which is what the
 * desktop does.
 */
class StationsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val store = (application as SonoraApplication).stationStore
    private val mutableState = MutableStateFlow(StationsUiState())
    private val mutableMessages = MutableSharedFlow<StationMessage>(extraBufferCapacity = 8)

    /** The current state of the page. */
    val state: StateFlow<StationsUiState> = mutableState.asStateFlow()

    /** What each station change reported to the listener. */
    val messages: SharedFlow<StationMessage> = mutableMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            coreClient.session
                .filterNotNull()
                .distinctUntilChangedBy { session -> session.scope.provider }
                .collect { refresh() }
        }
    }

    /** Reads the stations again, keeping what is on screen until the new ones land. */
    fun refresh() {
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = null)
            val own = store.stations.value
            val session = coreClient.session.value
            if (session == null || !keepsStations(session)) {
                mutableState.value = StationsUiState(stations = own)
                return@launch
            }
            try {
                val provider = coreClient.radioStations()
                    .map { station -> station.copy(keeper = StationKeeper.PROVIDER) }
                mutableState.value = StationsUiState(stations = own + provider)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("stations", "Cannot read the provider's stations", error)
                mutableState.value = StationsUiState(
                    stations = own,
                    error = getApplication<Application>().getString(R.string.stations_not_loaded),
                )
            }
        }
    }

    /**
     * Adds a station where new ones go.
     *
     * The station goes to the provider when the provider keeps stations, and to the app
     * otherwise, since a station of the app's own plays with any provider.
     */
    fun add(draft: StationDraft) {
        val session = coreClient.session.value
        if (session != null && keepsStations(session)) {
            viewModelScope.launch {
                try {
                    coreClient.addRadioStation(draft)
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("stations", "Cannot add the radio station", error)
                    mutableMessages.emit(StationMessage.NotSaved)
                }
            }
            return
        }
        store.add(draft)
        refresh()
    }

    /** Changes a station, where it is kept. */
    fun edit(station: Station, draft: StationDraft) {
        if (station.keeper == StationKeeper.PROVIDER) {
            viewModelScope.launch {
                try {
                    coreClient.editRadioStation(station.id, draft)
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("stations", "Cannot change the radio station", error)
                    mutableMessages.emit(StationMessage.NotSaved)
                }
            }
            return
        }
        store.change(
            station.copy(
                name = draft.name,
                address = draft.address,
                homepage = draft.homepage,
                cover = draft.cover,
            ),
        )
        refresh()
    }

    /** Takes a station out, where it is kept. */
    fun remove(station: Station) {
        if (station.keeper == StationKeeper.PROVIDER) {
            viewModelScope.launch {
                try {
                    coreClient.removeRadioStation(station.id)
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("stations", "Cannot remove the radio station", error)
                    mutableMessages.emit(StationMessage.NotRemoved)
                }
            }
            return
        }
        store.remove(station.id)
        refresh()
    }

    /**
     * Adds every station of a list another player wrote.
     *
     * The list is an `.m3u` or a `.pls` file, and the parser is the one the desktop reads those
     * with, so a list written for another player lists the same stations here.
     */
    fun import(text: String) {
        viewModelScope.launch {
            val drafts = try {
                coreClient.stationList(text)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("stations", "Cannot read the station list", error)
                mutableMessages.emit(StationMessage.NotImported)
                return@launch
            }
            if (drafts.isEmpty()) {
                mutableMessages.emit(StationMessage.NoneFound)
                return@launch
            }
            val session = coreClient.session.value
            if (session != null && keepsStations(session)) {
                try {
                    for (draft in drafts) {
                        coreClient.addRadioStation(draft)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("stations", "Cannot import the radio stations", error)
                    mutableMessages.emit(StationMessage.NotImported)
                    refresh()
                    return@launch
                }
            } else {
                for (draft in drafts) {
                    store.add(draft)
                }
            }
            mutableMessages.emit(StationMessage.Imported(drafts.size))
            refresh()
        }
    }

    /**
     * Reports a list of stations the app could not read.
     *
     * The file may be something else entirely, or the device may have taken the permission
     * away, and either way the listener hears that the list did not come in.
     */
    fun reportUnreadableList() {
        viewModelScope.launch {
            mutableMessages.emit(StationMessage.NotImported)
        }
    }

    /**
     * Whether the provider of the account in use keeps radio stations of its own.
     *
     * A provider that keeps none is never asked, so its stations never reach the page.
     */
    private fun keepsStations(session: SessionSnapshot): Boolean =
        AndroidOperations.supports(session, AndroidOperation.RADIO_STATIONS)
}
