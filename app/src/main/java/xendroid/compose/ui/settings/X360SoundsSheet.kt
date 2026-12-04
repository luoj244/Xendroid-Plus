package xendroid.compose.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import xendroid.compose.R
import xendroid.compose.ui.design.LocalXdToast
import xendroid.compose.ui.design.Xd
import xendroid.compose.ui.design.XdButton
import xendroid.compose.ui.design.XdButtonKind
import xendroid.compose.ui.design.XdButtonSize
import xendroid.compose.ui.design.XdIconButton
import xendroid.compose.ui.design.XdIcons
import xendroid.compose.ui.design.XdSheet
import xendroid.compose.ui.design.XdText
import xendroid.compose.ui.design.xdRound
import xendroid.compose.ui.x360.X360Custom
import xendroid.compose.ui.x360.X360Sound
import xendroid.compose.ui.x360.X360SoundPlayer

/** Each dashboard sound's name and when it plays, as the list shows them. */
private fun soundLabel(sound: X360Sound): Pair<Int, Int> = when (sound) {
    X360Sound.STARTUP -> R.string.x360_snd_startup to R.string.x360_snd_startup_sub
    X360Sound.MOVE -> R.string.x360_snd_move to R.string.x360_snd_move_sub
    X360Sound.HEADER -> R.string.x360_snd_header to R.string.x360_snd_header_sub
    X360Sound.EDGE -> R.string.x360_snd_edge to R.string.x360_snd_edge_sub
    X360Sound.CHANNEL_PREV -> R.string.x360_snd_page_left to R.string.x360_snd_page_left_sub
    X360Sound.CHANNEL_NEXT -> R.string.x360_snd_page_right to R.string.x360_snd_page_right_sub
    X360Sound.SELECT -> R.string.x360_snd_select to R.string.x360_snd_select_sub
    X360Sound.BACK -> R.string.x360_snd_back to R.string.x360_snd_back_sub
    X360Sound.OPEN -> R.string.x360_snd_open to R.string.x360_snd_open_sub
    X360Sound.CLOSE -> R.string.x360_snd_close to R.string.x360_snd_close_sub
    X360Sound.PIN -> R.string.x360_snd_pin to R.string.x360_snd_pin_sub
    X360Sound.UNPIN -> R.string.x360_snd_unpin to R.string.x360_snd_unpin_sub
    X360Sound.LAUNCH -> R.string.x360_snd_launch to R.string.x360_snd_launch_sub
    X360Sound.KEY -> R.string.x360_snd_key to R.string.x360_snd_key_sub
    X360Sound.TOGGLE -> R.string.x360_snd_toggle to R.string.x360_snd_toggle_sub
    X360Sound.NOTIFY -> R.string.x360_snd_notify to R.string.x360_snd_notify_sub
}

/** The order the list shows them in: the startup first, then the way a visit to the dashboard goes. */
private val listOrder = listOf(
    X360Sound.STARTUP, X360Sound.MOVE, X360Sound.HEADER, X360Sound.EDGE, X360Sound.CHANNEL_PREV,
    X360Sound.CHANNEL_NEXT, X360Sound.SELECT, X360Sound.BACK, X360Sound.OPEN, X360Sound.CLOSE,
    X360Sound.PIN, X360Sound.UNPIN, X360Sound.LAUNCH, X360Sound.KEY, X360Sound.TOGGLE, X360Sound.NOTIFY,
)

/**
 * Every Xbox 360 Experience sound in a numbered list: whether it is built in or the player's own,
 * a button to hear it, one to choose a file for that sound alone, and one to put the built-in
 * sound back. Opened from the sound pack option (Settings → Interface).
 */
@Composable
internal fun X360SoundsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalXdToast.current
    val scope = rememberCoroutineScope()
    val c = Xd.colors
    val revision = X360Custom.revision

    // A player for hearing them here, loaded again whenever a file changes.
    val player = remember(revision) { X360SoundPlayer(context.applicationContext) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player) { player.load() }

    var pending by remember { mutableStateOf<X360Sound?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val sound = pending
        pending = null
        if (uri == null || sound == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = X360Custom.importSound(context, sound, uri)
            val name = context.getString(soundLabel(sound).first)
            toast.show(when (result) {
                X360Custom.Result.OK -> context.getString(R.string.x360_custom_sound_done, name)
                X360Custom.Result.TOO_BIG -> context.getString(R.string.x360_custom_sound_too_big)
                X360Custom.Result.FAILED -> context.getString(R.string.x360_custom_sound_not_audio)
            })
        }
    }

    XdSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.x360_sounds_sheet_title),
        subtitle = stringResource(R.string.x360_sounds_sheet_sub),
        wide = true,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOrder.forEachIndexed { i, sound ->
                val (name, sub) = soundLabel(sound)
                val file = remember(revision, sound) { X360Custom.soundFile(context, sound) }
                val title = stringResource(name)
                Row(
                    Modifier.fillMaxWidth().background(if (i % 2 == 0) c.s1 else c.s2, xdRound(10.dp))
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${i + 1}.", style = XdText.labelSm, color = c.fg3, modifier = Modifier.width(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = XdText.label, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (file != null) stringResource(R.string.x360_sound_yours, file.name)
                            else stringResource(R.string.x360_sound_builtin, stringResource(sub)),
                            style = XdText.small, color = if (file != null) c.acc else c.fg3,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    XdIconButton(XdIcons.play, stringResource(R.string.x360_sound_play, title), { player.play(sound) })
                    if (file != null) XdIconButton(XdIcons.refresh, stringResource(R.string.x360_custom_reset), {
                        X360Custom.clearSound(context, sound)
                    })
                    XdButton(stringResource(R.string.x360_custom_choose), {
                        pending = sound
                        pick.launch(arrayOf("audio/*", "application/ogg", "application/octet-stream"))
                    }, kind = XdButtonKind.SECONDARY, size = XdButtonSize.SM)
                }
            }
        }
    }
}
