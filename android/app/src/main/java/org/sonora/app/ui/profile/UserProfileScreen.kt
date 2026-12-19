package org.sonora.app.ui.profile

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.UserDetail
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.sonoraHeading

/** UI state for a listener's public profile page. */
data class UserProfileUiState(
    val loading: Boolean = false,
    val profile: UserDetail? = null,
    val error: String? = null,
)

/** Loads a user's public profile and public playlists from the active provider. */
class UserProfileViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient

    private val _state = MutableStateFlow(UserProfileUiState())
    val state: StateFlow<UserProfileUiState> = _state.asStateFlow()

    fun load(userId: String) {
        _state.value = UserProfileUiState(loading = true)
        viewModelScope.launch {
            try {
                _state.value = UserProfileUiState(profile = coreClient.userProfile(userId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("profile", "Cannot load user profile $userId", error)
                _state.value = UserProfileUiState(
                    error = error.message ?: "Unable to load profile",
                )
            }
        }
    }
}

/** Displays a listener's public profile and their shared playlists. */
@Composable
fun UserProfileScreen(
    state: UserProfileUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
            Text(
                text = state.profile?.name?.ifBlank {
                    stringResource(R.string.user_profile_title)
                } ?: stringResource(R.string.user_profile_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.sonoraHeading(),
            )
        }
        when {
            state.loading -> LoadingState(Modifier.fillMaxSize())
            state.error != null -> ErrorState(
                message = state.error,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            state.profile == null -> EmptyState(
                message = stringResource(R.string.user_profile_empty),
            )
            else -> {
                val profile = state.profile
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Artwork(
                                url = profile.avatar,
                                contentDescription = profile.name,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            val stats = buildList {
                                profile.followers?.let {
                                    add(stringResource(R.string.user_profile_followers, it))
                                }
                                profile.following?.let {
                                    add(stringResource(R.string.user_profile_following, it))
                                }
                            }.joinToString(" · ")
                            if (stats.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stats,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (profile.playlists.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.user_profile_playlists),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .sonoraHeading(),
                            )
                        }
                        itemsIndexed(
                profile.playlists,
                key = { index, playlist -> "${index}:${playlist.id ?: playlist.name}" },
            ) { index, playlist ->
                            CatalogRow(
                                name = playlist.name,
                                detail = playlist.owner,
                                cover = playlist.cover,
                                tag = stringResource(R.string.user_profile_playlists),
                                position = RowPosition(index + 1, profile.playlists.size),
                                onClick = { playlist.id?.let(onOpenPlaylist) },
                            )
                        }
                    }
                }
            }
        }
    }
}
