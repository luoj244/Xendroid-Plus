package xendroid.compose.ui.x360

import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import xendroid.compose.R
import xendroid.compose.ui.library.LibraryData
import xendroid.compose.ui.library.LibraryFilter
import xendroid.compose.ui.library.playedAgo
import xendroid.compose.ui.settings.SettingsSectionIds
import xendroid.compose.gamepad.NavRepeat
import xendroid.compose.ui.design.PadButton
import xendroid.compose.ui.design.XdIcons
import xendroid.compose.ui.design.padButtonOf

/** One line of the Guide: what it says, its glyph, and what it does (the Guide closes first). */
internal class X360GuideItem(
    val label: String,
    val icon: ImageVector,
    val detail: String? = null,
    val sound: X360Sound = X360Sound.SELECT,
    /** Stays open after (a switch flipped in place). */
    val keepOpen: Boolean = false,
    val onActivate: () -> Unit,
)

/** A tab of the Guide: its name and its lines. */
internal class X360GuideTab(val label: String, val items: List<X360GuideItem>)

/**
 * The Guide, opened from anywhere on the dashboard with Back + Start (or the Xbox / Home button,
 * where the controller sends it, or a tap on the player in the corner): a panel over the
 * dimmed dashboard with the player at its head, tabs across it and a list under each. Left and
 * right (or LB / RB) change tab, up and down move, A chooses, B or Back + Start again closes it.
 * An original recreation of the console's guide, after DashX360's by ZivvoZ.
 */
@Composable
internal fun X360Guide(
    m: X360Metrics,
    profileName: String,
    profileLine: String,
    tabs: List<X360GuideTab>,
    onClose: () -> Unit,
) {
    if (tabs.isEmpty()) return
    val sound = LocalX360Sound.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val repeat = remember { NavRepeat() }
    var tab by remember { mutableIntStateOf(0) }
    var item by remember { mutableIntStateOf(0) }
    val slide = remember { Animatable(0f) }
    val items = tabs[tab].items

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        slide.animateTo(1f, tween(260, easing = X360Ease))
    }

    fun close() {
        sound(X360Sound.CLOSE)
        scope.launch {
            slide.animateTo(0f, tween(160))
            onClose()
        }
    }

    fun choose(i: Int) {
        val it = items.getOrNull(i) ?: return
        item = i
        sound(it.sound)
        if (it.keepOpen) it.onActivate()
        else {
            onClose()
            it.onActivate()
        }
    }

    fun toTab(t: Int) {
        if (t !in tabs.indices) { sound(X360Sound.EDGE); return }
        sound(if (t > tab) X360Sound.CHANNEL_NEXT else X360Sound.CHANNEL_PREV)
        tab = t
        item = 0
    }

    BackHandler { close() }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = slide.value }
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { close() } }
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                // Back (B) goes through to the BackHandler, down and up.
                if (code == AndroidKeyEvent.KEYCODE_BACK) return@onPreviewKeyEvent false
                val dir = when (code) {
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> 1
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> 2
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> 3
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> 4
                    else -> 0
                }
                if (dir != 0) {
                    if (e.type == KeyEventType.KeyUp) repeat.release()
                    else if (e.type == KeyEventType.KeyDown && repeat.press(dir, SystemClock.uptimeMillis())) when (dir) {
                        1 -> toTab(tab - 1)
                        2 -> toTab(tab + 1)
                        3 -> if (item > 0) { sound(X360Sound.MOVE); item-- } else sound(X360Sound.EDGE)
                        4 -> if (item < items.lastIndex) { sound(X360Sound.MOVE); item++ } else sound(X360Sound.EDGE)
                    }
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown || e.nativeKeyEvent.repeatCount != 0) return@onPreviewKeyEvent true
                when {
                    code == AndroidKeyEvent.KEYCODE_DPAD_CENTER || code == AndroidKeyEvent.KEYCODE_ENTER -> choose(item)
                    code == AndroidKeyEvent.KEYCODE_BUTTON_MODE -> close()
                    else -> when (padButtonOf(e)) {
                        PadButton.LB -> toTab(tab - 1)
                        PadButton.RB -> toTab(tab + 1)
                        else -> {}
                    }
                }
                // The Guide keeps every other key while it is open.
                true
            }
            .focusable(),
    ) {
        Column(
            Modifier
                .offset(m.canvasX + m.px(if (m.portrait) 40f else 110f), m.canvasY + m.px(if (m.portrait) 160f else 70f))
                .width(m.px(if (m.portrait) 640f else 600f))
                .graphicsLayer { translationX = (1f - slide.value) * -m.px(60f).toPx() }
                .background(Brush.verticalGradient(listOf(Color(0xF52E3231), Color(0xF51A1C1B))))
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            // The green rim of the guide's top edge.
            Box(Modifier.fillMaxWidth().height(m.px(5f)).background(X360Colors.green))
            // The player.
            Row(
                Modifier.fillMaxWidth().padding(m.px(20f)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(m.px(16f)),
            ) {
                Box(Modifier.size(m.px(64f)).background(X360Colors.green), contentAlignment = Alignment.Center) {
                    Icon(XdIcons.user, null, Modifier.size(m.px(38f)), tint = Color.White)
                }
                Column {
                    Text(profileName, style = x360Style(m.px(26f), FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(profileLine, style = x360Style(m.px(15f)), color = X360Colors.textSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // The tabs.
            Row(Modifier.fillMaxWidth().padding(horizontal = m.px(20f)), horizontalArrangement = Arrangement.spacedBy(m.px(24f))) {
                tabs.forEachIndexed { i, t ->
                    Text(
                        t.label, style = x360Style(m.px(22f), if (i == tab) FontWeight.SemiBold else FontWeight.Light),
                        color = if (i == tab) Color.White else X360Colors.channelIdle, maxLines = 1,
                        modifier = Modifier.pointerInput(i) { detectTapGestures { if (i != tab) toTab(i) } },
                    )
                }
            }
            Box(Modifier.height(m.px(12f)))
            // The lines.
            Column(Modifier.fillMaxWidth().padding(start = m.px(12f), end = m.px(12f), bottom = m.px(16f))) {
                items.forEachIndexed { i, it ->
                    val on = i == item
                    Row(
                        Modifier.fillMaxWidth().height(m.px(50f))
                            .background(if (on) X360Colors.green else Color.Transparent)
                            .pointerInput(tab, i) { detectTapGestures { choose(i) } }
                            .padding(horizontal = m.px(12f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(m.px(14f)),
                    ) {
                        Icon(it.icon, null, Modifier.size(m.px(24f)), tint = Color.White)
                        Text(
                            it.label, style = x360Style(m.px(19f), if (on) FontWeight.SemiBold else FontWeight.Normal),
                            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        it.detail?.let { d ->
                            Text(d, style = x360Style(m.px(15f)), color = Color.White.copy(alpha = if (on) 0.9f else 0.6f), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The Guide's tabs: games & apps (your last five games, then the way into all of them, your pins
 * and home), profile (who plays and the controllers), settings (the app's settings, preferences,
 * the sounds, leaving the experience, turning off).
 */
@Composable
internal fun x360GuideTabs(
    data: LibraryData,
    soundsOn: Boolean,
    actions: X360PageActions,
    home: () -> Unit,
    /** Box art for every game, looked up online. */
    findAllArt: () -> Unit,
): List<X360GuideTab> {
    val context = LocalContext.current
    val links = actions.links
    val recent = data.shown(LibraryFilter.Recent, "").take(5)
    return listOf(
        X360GuideTab(stringResource(R.string.x360_guide_games), buildList {
            for (g in recent) add(X360GuideItem(g.name, XdIcons.play, playedAgo(data.played(g)), X360Sound.LAUNCH) { actions.play(g) })
            add(X360GuideItem(stringResource(R.string.x360_my_games), XdIcons.grid, sound = X360Sound.OPEN) { actions.openView(LibraryFilter.All, "") })
            add(X360GuideItem(stringResource(R.string.x360_pins), XdIcons.pin, sound = X360Sound.OPEN) { actions.openView(LibraryFilter.Favorites, "") })
            add(X360GuideItem(stringResource(R.string.x360_boxart_all), XdIcons.image, stringResource(R.string.x360_boxart_all_sub)) { findAllArt() })
            add(X360GuideItem(stringResource(R.string.x360_tab_home), XdIcons.home, sound = X360Sound.BACK) { home() })
        }),
        X360GuideTab(stringResource(R.string.x360_profile), listOf(
            X360GuideItem(stringResource(R.string.x360_profiles), XdIcons.user, stringResource(R.string.x360_profiles_sub)) { links.onOpenProfiles() },
            X360GuideItem(stringResource(R.string.x360_phone), XdIcons.phone) { links.onOpenPhoneController() },
            X360GuideItem(stringResource(R.string.x360_controller_test), XdIcons.gamepad) { links.onOpenControllerTest() },
            X360GuideItem(stringResource(R.string.x360_controls), XdIcons.dpad) { links.onOpenControls() },
            X360GuideItem(stringResource(R.string.x360_touch), XdIcons.hand) { links.onOpenTouchEditor() },
        )),
        X360GuideTab(stringResource(R.string.x360_tab_settings), listOf(
            X360GuideItem(stringResource(R.string.x360_system), XdIcons.gear) { links.onOpenSettings() },
            X360GuideItem(stringResource(R.string.x360_preferences), XdIcons.sliders) { links.onOpenSettingsSection(SettingsSectionIds.INTERFACE) },
            X360GuideItem(
                stringResource(if (soundsOn) R.string.x360_sounds_on else R.string.x360_sounds_off),
                if (soundsOn) XdIcons.speaker else XdIcons.mute, sound = X360Sound.TOGGLE, keepOpen = true,
            ) { X360ExperienceStore.setSoundsEnabled(context, !soundsOn) },
            X360GuideItem(stringResource(R.string.x360_standard), XdIcons.exit, stringResource(R.string.x360_standard_sub), X360Sound.CLOSE) { links.onExitExperience() },
            X360GuideItem(stringResource(R.string.x360_turn_off), XdIcons.power, sound = X360Sound.CLOSE) { actions.turnOff() },
        )),
    )
}
