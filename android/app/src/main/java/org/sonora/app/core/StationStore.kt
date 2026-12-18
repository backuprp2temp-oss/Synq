package org.sonora.app.core

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.core.model.StationKeeper

/**
 * The stations the app keeps of its own.
 *
 * The stations live in Android's private preferences, so no other app can read them and they
 * leave with the app. A station of the app's own plays with any provider, so the list belongs
 * to the app rather than to a provider account.
 */
class StationStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE,
    )

    private val mutableStations = MutableStateFlow(read())

    /** The stations the app keeps, in the order the listener put them in. */
    val stations: StateFlow<List<Station>> = mutableStations.asStateFlow()

    /**
     * Adds a station the listener described.
     *
     * The station gets an id of the app's own, since the app is what keeps it.
     */
    fun add(draft: StationDraft) {
        val station = Station(
            id = UUID.randomUUID().toString(),
            name = draft.name,
            address = draft.address,
            homepage = draft.homepage,
            cover = draft.cover,
            keeper = StationKeeper.OWN,
        )
        write(mutableStations.value + station)
    }

    /** Changes a station the app keeps. */
    fun change(station: Station) {
        write(
            mutableStations.value.map { kept ->
                if (kept.id == station.id) station.copy(keeper = StationKeeper.OWN) else kept
            },
        )
    }

    /** Takes a station out of the app's list. */
    fun remove(id: String) {
        write(mutableStations.value.filterNot { station -> station.id == id })
    }

    /** Reads the stations the app kept. */
    private fun read(): List<Station> {
        val raw = preferences.getString(KEY_STATIONS, null) ?: return emptyList()
        return try {
            CoreJson.json.decodeFromString(StoredStations.serializer(), raw).stations
        } catch (error: Exception) {
            emptyList()
        }
    }

    /** Keeps the stations of the app. */
    private fun write(stations: List<Station>) {
        val raw = CoreJson.json.encodeToString(
            StoredStations.serializer(),
            StoredStations(stations = stations),
        )
        preferences.edit().putString(KEY_STATIONS, raw).apply()
        mutableStations.value = stations
    }

    companion object {
        /** The preferences file the stations live in. */
        const val PREFERENCES = "sonora_stations"

        /** The key the stations are kept under. */
        const val KEY_STATIONS = "stations"
    }
}

/** The stations the app keeps. */
@Serializable
private data class StoredStations(
    val stations: List<Station> = emptyList(),
)
