package org.sonora.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import org.sonora.app.R

/**
 * Unified Lucide stroke icon library generated from `assets/icons/lucide/`.
 *
 * Keeps navigation, transport, and row actions visually sharp and consistent instead of mixing
 * stock Material Rounded glyphs.
 */
object ResonanceIcons {
    val home @Composable get(): Painter = painterResource(R.drawable.ic_lucide_house)
    val search @Composable get(): Painter = painterResource(R.drawable.ic_lucide_search)
    val library @Composable get(): Painter = painterResource(R.drawable.ic_lucide_library_big)
    val settings @Composable get(): Painter = painterResource(R.drawable.ic_lucide_settings)

    val play @Composable get(): Painter = painterResource(R.drawable.ic_lucide_play_filled)
    val playOutline @Composable get(): Painter = painterResource(R.drawable.ic_lucide_play)
    val pause @Composable get(): Painter = painterResource(R.drawable.ic_lucide_pause_filled)
    val skipBack @Composable get(): Painter = painterResource(R.drawable.ic_lucide_skip_back)
    val skipForward @Composable get(): Painter = painterResource(R.drawable.ic_lucide_skip_forward)
    val shuffle @Composable get(): Painter = painterResource(R.drawable.ic_lucide_shuffle)
    val repeat @Composable get(): Painter = painterResource(R.drawable.ic_lucide_repeat)
    val repeatOne @Composable get(): Painter = painterResource(R.drawable.ic_lucide_repeat_one)

    val radio @Composable get(): Painter = painterResource(R.drawable.ic_lucide_radio)
    val queue @Composable get(): Painter = painterResource(R.drawable.ic_lucide_list_music)
    val lyrics @Composable get(): Painter = painterResource(R.drawable.ic_lucide_mic_vocal)
    val sleep @Composable get(): Painter = painterResource(R.drawable.ic_lucide_moon)

    val heart @Composable get(): Painter = painterResource(R.drawable.ic_lucide_heart)
    val heartFilled @Composable get(): Painter = painterResource(R.drawable.ic_lucide_heart_filled)
    val pin @Composable get(): Painter = painterResource(R.drawable.ic_lucide_pin)
    val download @Composable get(): Painter = painterResource(R.drawable.ic_lucide_download)
    val history @Composable get(): Painter = painterResource(R.drawable.ic_lucide_rotate_ccw_clock)
    val clock @Composable get(): Painter = painterResource(R.drawable.ic_lucide_clock)

    val more @Composable get(): Painter = painterResource(R.drawable.ic_lucide_ellipsis)
    val gripVertical @Composable get(): Painter = painterResource(R.drawable.ic_lucide_grip_vertical)
    val chevronDown @Composable get(): Painter = painterResource(R.drawable.ic_lucide_chevron_down)
    val chevronLeft @Composable get(): Painter = painterResource(R.drawable.ic_lucide_chevron_left)
    val chevronRight @Composable get(): Painter = painterResource(R.drawable.ic_lucide_chevron_right)
    val chevronUp @Composable get(): Painter = painterResource(R.drawable.ic_lucide_chevron_up)
    val expand @Composable get(): Painter = painterResource(R.drawable.ic_lucide_maximize)
    val collapse @Composable get(): Painter = painterResource(R.drawable.ic_lucide_minimize)
    val close @Composable get(): Painter = painterResource(R.drawable.ic_lucide_x)
    val plus @Composable get(): Painter = painterResource(R.drawable.ic_lucide_plus)
    val check @Composable get(): Painter = painterResource(R.drawable.ic_lucide_check)
    val trash @Composable get(): Painter = painterResource(R.drawable.ic_lucide_trash_2)
    val info @Composable get(): Painter = painterResource(R.drawable.ic_lucide_info)

    val listPlus @Composable get(): Painter = painterResource(R.drawable.ic_lucide_list_plus)
    val listStart @Composable get(): Painter = painterResource(R.drawable.ic_lucide_list_start)
    val listEnd @Composable get(): Painter = painterResource(R.drawable.ic_lucide_list_end)
    val folder @Composable get(): Painter = painterResource(R.drawable.ic_lucide_folder)
    val folderPlus @Composable get(): Painter = painterResource(R.drawable.ic_lucide_folder_plus)
    val disc @Composable get(): Painter = painterResource(R.drawable.ic_lucide_disc_3)
    val music @Composable get(): Painter = painterResource(R.drawable.ic_lucide_music_2)
    val user @Composable get(): Painter = painterResource(R.drawable.ic_lucide_user_round)
    val userCircle @Composable get(): Painter = painterResource(R.drawable.ic_lucide_circle_user_round)
    val sparkles @Composable get(): Painter = painterResource(R.drawable.ic_lucide_sparkles)
    val sliders @Composable get(): Painter = painterResource(R.drawable.ic_lucide_sliders_horizontal)
    val alert @Composable get(): Painter = painterResource(R.drawable.ic_lucide_circle_alert)
    val verified @Composable get(): Painter = painterResource(R.drawable.ic_lucide_circle_check)
    val audioLines @Composable get(): Painter = painterResource(R.drawable.ic_lucide_audio_lines)
    val speaker @Composable get(): Painter = painterResource(R.drawable.ic_lucide_monitor_speaker)
    val palette @Composable get(): Painter = painterResource(R.drawable.ic_lucide_palette)
    val lock @Composable get(): Painter = painterResource(R.drawable.ic_lucide_lock)
    val bell @Composable get(): Painter = painterResource(R.drawable.ic_lucide_bell)
    val logOut @Composable get(): Painter = painterResource(R.drawable.ic_lucide_log_out)
    val paste @Composable get(): Painter = painterResource(R.drawable.ic_lucide_clipboard_paste)
    val external @Composable get(): Painter = painterResource(R.drawable.ic_lucide_external_link)
    val headphones @Composable get(): Painter = painterResource(R.drawable.ic_lucide_headphones)
    val grid @Composable get(): Painter = painterResource(R.drawable.ic_lucide_layout_grid)
    val pencil @Composable get(): Painter = painterResource(R.drawable.ic_lucide_pencil)
    val refresh @Composable get(): Painter = painterResource(R.drawable.ic_lucide_refresh_cw)
    val message @Composable get(): Painter = painterResource(R.drawable.ic_lucide_message_circle)
    val scissors @Composable get(): Painter = painterResource(R.drawable.ic_lucide_scissors)
    val wifiOff @Composable get(): Painter = painterResource(R.drawable.ic_lucide_wifi_off)
    val blend @Composable get(): Painter = painterResource(R.drawable.ic_lucide_blend)
}
