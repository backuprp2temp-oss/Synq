package org.sonora.app.ui.smartplaylist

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
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.RuleCondition
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SmartPlaylist
import org.sonora.app.core.model.SmartPlaylistUpdate

/** What the editor of a smart playlist holds while it is open. */
data class SmartPlaylistUiState(
    /** Whether the rules are being read from the provider. */
    val loading: Boolean = false,
    /** Whether the rules are being written to the provider. */
    val saving: Boolean = false,
    /** The playlist being edited, or nothing when a new one is made. */
    val playlist: SmartPlaylist? = null,
    /** The fields and operators the provider's rules take. */
    val vocabulary: RuleVocabulary? = null,
    /** The name the listener gave the playlist. */
    val name: String = "",
    /** The rules, as the editor holds them. */
    val rules: SmartRulesEdit = SmartRulesEdit(),
    /** The last failure, when one happened. */
    val error: String? = null,
)

/** What one smart playlist edit reported to the listener. */
sealed interface SmartPlaylistMessage {
    /** The smart playlist was made. */
    data object Created : SmartPlaylistMessage

    /** The rules were written to the provider. */
    data object Saved : SmartPlaylistMessage

    /** The listener's request made no sense before it reached the provider. */
    data class Invalid(val resource: Int) : SmartPlaylistMessage

    /** The edit did not reach the provider. */
    data class Failed(val detail: String) : SmartPlaylistMessage
}

/** The string resource that reports one smart playlist edit to the listener. */
internal fun smartPlaylistMessageResource(message: SmartPlaylistMessage): Int = when (message) {
    SmartPlaylistMessage.Created -> R.string.smart_rules_created
    SmartPlaylistMessage.Saved -> R.string.smart_rules_saved
    is SmartPlaylistMessage.Invalid -> message.resource
    is SmartPlaylistMessage.Failed -> R.string.smart_rules_failed
}

/**
 * The editor of one smart playlist.
 *
 * The editor reads the rules and the vocabulary from the provider, keeps the listener's
 * changes while the page is open, and writes them back when the listener saves.
 */
class SmartPlaylistViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(SmartPlaylistUiState())
    private val mutableMessages = MutableSharedFlow<SmartPlaylistMessage>(extraBufferCapacity = 4)
    private var playlistId: String? = null

    /** What the editor holds now. */
    val state: StateFlow<SmartPlaylistUiState> = mutableState.asStateFlow()

    /** What each smart playlist edit reported to the listener. */
    val messages: SharedFlow<SmartPlaylistMessage> = mutableMessages.asSharedFlow()

    /**
     * Opens one playlist for editing, or a new one when no playlist is named.
     *
     * The vocabulary is read first, since the editor offers the fields the provider takes.
     */
    fun open(playlist: String?) {
        playlistId = playlist
        viewModelScope.launch {
            mutableState.value = SmartPlaylistUiState(loading = true)
            try {
                val vocabulary = coreClient.smartVocabulary()
                if (playlist == null) {
                    mutableState.value = SmartPlaylistUiState(
                        vocabulary = vocabulary,
                        rules = SmartRulesEdit(),
                    )
                    return@launch
                }
                val loaded = coreClient.smartPlaylist(playlist)
                mutableState.value = SmartPlaylistUiState(
                    playlist = loaded,
                    vocabulary = vocabulary,
                    name = loaded.name,
                    rules = smartRulesEdit(loaded.rules),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = SmartPlaylistUiState(
                    loading = false,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }

    /** Gives the playlist a new name. */
    fun setName(name: String) {
        mutableState.value = mutableState.value.copy(name = name)
    }

    /** Makes the rules match every condition, or any one of them. */
    fun setMode(mode: String) {
        mutableState.value = mutableState.value.copy(rules = mutableState.value.rules.copy(mode = mode))
    }

    /** Replaces the conditions the listener edited. */
    fun setConditions(conditions: List<RuleCondition>) {
        mutableState.value = mutableState.value.copy(
            rules = mutableState.value.rules.copy(conditions = conditions),
        )
    }

    /** Sets the field the matches sort by. */
    fun setSort(sort: String) {
        mutableState.value = mutableState.value.copy(rules = mutableState.value.rules.copy(sort = sort))
    }

    /** Sets the direction the matches sort in. */
    fun setOrder(order: String) {
        mutableState.value = mutableState.value.copy(rules = mutableState.value.rules.copy(order = order))
    }

    /** Sets the most tracks the playlist holds. */
    fun setLimit(limit: String) {
        mutableState.value = mutableState.value.copy(rules = mutableState.value.rules.copy(limit = limit))
    }

    /**
     * Writes the rules back to the provider.
     *
     * A new playlist is made with the rules the listener wrote, and an existing one keeps
     * every part of its tree the editor did not show.
     */
    fun save() {
        val current = mutableState.value
        val vocabulary = current.vocabulary
        if (vocabulary == null) {
            mutableMessages.tryEmit(
                SmartPlaylistMessage.Invalid(R.string.smart_rules_failed_no_provider),
            )
            return
        }
        val name = current.name.trim()
        if (name.isEmpty()) {
            mutableMessages.tryEmit(
                SmartPlaylistMessage.Invalid(R.string.smart_rules_failed_no_name),
            )
            return
        }
        val rules = current.rules.toRules()
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(saving = true)
            try {
                val id = playlistId
                if (id == null) {
                    val created = coreClient.createSmartPlaylist(name, rules)
                    // The playlist exists now, so a second save changes it rather than
                    // making another one.
                    playlistId = created
                    mutableState.value = mutableState.value.copy(
                        playlist = SmartPlaylist(id = created, name = name),
                    )
                    mutableMessages.emit(SmartPlaylistMessage.Created)
                } else {
                    val saved = coreClient.updateSmartPlaylist(
                        id,
                        SmartPlaylistUpdate(name = name, rules = rules),
                    )
                    mutableState.value = mutableState.value.copy(playlist = saved)
                    mutableMessages.emit(SmartPlaylistMessage.Saved)
                }
                mutableState.value = mutableState.value.copy(saving = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("smart-playlist", "The smart playlist could not be saved", error)
                mutableState.value = mutableState.value.copy(saving = false)
                mutableMessages.emit(
                    SmartPlaylistMessage.Failed(error.message ?: failureDetail(error)),
                )
            }
        }
    }

    private fun failureDetail(error: Exception): String =
        error.message?.takeIf { it.isNotBlank() }
            ?: getApplication<Application>().getString(R.string.library_failed_unknown)
}
