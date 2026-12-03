package xendroid.compose.ui.x360

import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import xendroid.compose.R
import xendroid.compose.data.Game
import xendroid.compose.gamepad.NavRepeat
import xendroid.compose.ui.design.GameCover
import xendroid.compose.ui.design.LocalSwapConfirm
import xendroid.compose.ui.design.PadButton
import xendroid.compose.ui.design.padButtonOf
import xendroid.compose.ui.library.CoverArt
import xendroid.compose.ui.library.LibraryData
import xendroid.compose.ui.library.LibraryFilter
import xendroid.compose.ui.library.LibrarySort

/**
 * "my games & apps", as the console drilled into it: a big lowercase title, the filters down the
 * left (all games, pins, recent, each collection), the box art in two rows that scroll sideways
 * with each title under its cover, and the buttons' meaning along the bottom. Portrait puts the
 * filters in a row and the covers in three columns that scroll down.
 */
@Composable
internal fun X360GamesView(
    m: X360Metrics,
    data: LibraryData,
    art: (Game) -> CoverArt,
    filter: LibraryFilter,
    query: String,
    profileName: String,
    profileLine: String,
    onFilter: (LibraryFilter) -> Unit,
    onPlay: (Game) -> Unit,
    onDetails: (Game) -> Unit,
    onPin: (Game) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val filters = remember(data.collections) {
        listOf(LibraryFilter.All, LibraryFilter.Favorites, LibraryFilter.Recent) + data.collections.map { LibraryFilter.Collection(it.name) }
    }
    val games = remember(data, filter, query) {
        data.shown(filter, query).let { if (filter == LibraryFilter.All) data.sorted(it, LibrarySort.NAME_ASC) else it }
    }
    var index by rememberSaveable(filter.key, query) { mutableIntStateOf(0) }
    var inFilters by remember { mutableStateOf(false) }
    val focused = index.coerceIn(0, (games.size - 1).coerceAtLeast(0))
    val game = games.getOrNull(focused)
    val cross = if (m.portrait) 3 else 2
    val gridState = rememberLazyGridState()
    val focus = remember { FocusRequester() }
    val repeat = remember { NavRepeat() }
    val swap = LocalSwapConfirm.current
    val sound = LocalX360Sound.current

    fun shiftFilter(d: Int) {
        val i = filters.indexOf(filter).coerceAtLeast(0)
        val next = filters[(i + d).coerceIn(0, filters.lastIndex)]
        if (next != filter) {
            sound(X360Sound.MOVE)
            onFilter(next)
        } else sound(X360Sound.EDGE)
    }

    fun move(dir: X360Dir) {
        if (inFilters) {
            val prev = if (m.portrait) X360Dir.LEFT else X360Dir.UP
            val next = if (m.portrait) X360Dir.RIGHT else X360Dir.DOWN
            val enter = if (m.portrait) X360Dir.DOWN else X360Dir.RIGHT
            when (dir) {
                prev -> shiftFilter(-1)
                next -> shiftFilter(1)
                enter -> if (games.isNotEmpty()) {
                    sound(X360Sound.MOVE)
                    inFilters = false
                }
                else -> Unit
            }
            return
        }
        if (games.isEmpty()) {
            inFilters = true
            return
        }
        val target = X360Grid.lattice(focused, games.size, cross, horizontal = !m.portrait, dir)
        when {
            target != null -> {
                sound(X360Sound.MOVE)
                index = target
            }
            // Past the first column (the first row in portrait) the filters take the selection.
            (!m.portrait && dir == X360Dir.LEFT) || (m.portrait && dir == X360Dir.UP) -> {
                sound(X360Sound.MOVE)
                inFilters = true
            }
            else -> sound(X360Sound.EDGE)
        }
    }

    fun onKey(e: KeyEvent): Boolean {
        val code = e.nativeKeyEvent.keyCode
        val dir = when (code) {
            AndroidKeyEvent.KEYCODE_DPAD_LEFT -> X360Dir.LEFT
            AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> X360Dir.RIGHT
            AndroidKeyEvent.KEYCODE_DPAD_UP -> X360Dir.UP
            AndroidKeyEvent.KEYCODE_DPAD_DOWN -> X360Dir.DOWN
            else -> null
        }
        if (dir != null) {
            if (e.type == KeyEventType.KeyUp) repeat.release()
            else if (e.type == KeyEventType.KeyDown && repeat.press(dir.ordinal + 1, SystemClock.uptimeMillis())) move(dir)
            return true
        }
        if (code == AndroidKeyEvent.KEYCODE_DPAD_CENTER || code == AndroidKeyEvent.KEYCODE_ENTER || code == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                if (inFilters) {
                    if (games.isNotEmpty()) inFilters = false
                } else game?.let { sound(X360Sound.LAUNCH); onPlay(it) }
            }
            return true
        }
        return when (padButtonOf(e)) {
            PadButton.LB -> { shiftFilter(-1); true }
            PadButton.RB -> { shiftFilter(1); true }
            PadButton.X -> { game?.let { sound(X360Sound.OPEN); onDetails(it) }; true }
            PadButton.Y -> { game?.let(onPin); true }
            else -> false
        }
    }

    val title = when {
        query.isNotBlank() -> stringResource(R.string.x360_results_for, query)
        filter == LibraryFilter.Favorites -> stringResource(R.string.x360_pins)
        filter == LibraryFilter.Recent -> stringResource(R.string.x360_recent)
        filter is LibraryFilter.Collection -> filter.name
        else -> stringResource(R.string.x360_my_games)
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { onKey(it) }
            .focusable(),
    ) {
        Text(
            title, style = x360Style(m.titleSize, FontWeight.Light), color = X360Colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(m.canvasX + m.margin, m.canvasY + m.px(if (m.portrait) 56f else 34f))
                .width(m.canvasW - m.margin * 2 - m.px(if (m.portrait) 0f else 360f)),
        )
        // Portrait has no room beside the title for the player's corner.
        if (!m.portrait) X360Profile(
            m, profileName, profileLine, onClick = {},
            modifier = Modifier.align(Alignment.TopEnd).padding(end = m.canvasX + m.margin, top = m.canvasY + m.profileTop),
        )
        Text(
            pluralStringResource(R.plurals.x360_games, games.size, games.size),
            style = x360Style(m.subSize), color = X360Colors.textSoft,
            modifier = Modifier.offset(m.canvasX + m.margin + m.px(if (m.portrait) 0f else 230f), m.canvasY + m.px(if (m.portrait) 126f else 118f)),
        )

        val filterLabel: @Composable (LibraryFilter) -> String = { f ->
            when (f) {
                LibraryFilter.Favorites -> stringResource(R.string.x360_pins)
                LibraryFilter.Recent -> stringResource(R.string.x360_recent)
                is LibraryFilter.Collection -> f.name
                else -> stringResource(R.string.x360_all_games)
            }
        }
        if (m.portrait) {
            Row(
                Modifier.offset(m.canvasX + m.margin, m.canvasY + m.px(166f)).width(m.canvasW - m.margin * 2)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(m.px(10f)),
            ) {
                for (f in filters) FilterItem(m, filterLabel(f), f == filter, inFilters && f == filter) { inFilters = false; onFilter(f) }
            }
        } else {
            Column(
                Modifier.offset(m.canvasX + m.margin, m.canvasY + m.gridTop).width(m.px(210f)),
                verticalArrangement = Arrangement.spacedBy(m.px(4f)),
            ) {
                for (f in filters) FilterItem(m, filterLabel(f), f == filter, inFilters && f == filter) { inFilters = false; onFilter(f) }
            }
        }

        // The covers: in landscape from beside the filters to the screen's right edge.
        val gridX = m.canvasX + m.margin + if (m.portrait) m.px(0f) else m.px(230f)
        val gridY = m.canvasY + if (m.portrait) m.px(236f) else m.gridTop - m.px(10f)
        val itemW = if (m.portrait) (m.canvasW - m.margin * 2 - m.px(28f)) / 3 else m.px(150f)
        val coverH = itemW * (4f / 3f)
        val captionH = m.px(if (m.portrait) 56f else 40f)
        val spacing = m.px(14f)
        val gridMod = if (m.portrait) {
            Modifier.offset(gridX - m.px(14f), gridY).width(m.canvasW - m.margin * 2 + m.px(28f)).height(m.canvasH - m.px(236f + 96f))
        } else {
            // To the screen's own right edge, past the 16:9 picture, as the console's lists ran off it.
            Modifier.offset(gridX - m.px(14f), gridY).width(m.canvasX * 2 + m.canvasW - gridX + m.px(14f))
                .height((coverH + captionH) * 2 + spacing + m.px(28f))
        }
        if (games.isEmpty()) {
            Box(
                Modifier.offset(gridX, gridY).width(m.canvasW - m.margin - (gridX - m.canvasX)).height(coverH)
                    .background(X360Colors.panel),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.x360_nothing_here), style = x360Style(m.labelSize * 1.2f, FontWeight.Light), color = X360Colors.textSoft)
            }
        } else {
            val cover: @Composable (Int, Game) -> Unit = { i, g ->
                GameItem(m, g, art(g), data.favorite(g), focused = !inFilters && i == focused, coverH = coverH, captionH = captionH,
                    width = if (m.portrait) null else itemW,
                    onTap = {
                        inFilters = false
                        if (i == focused) {
                            sound(X360Sound.LAUNCH)
                            onPlay(g)
                        } else {
                            sound(X360Sound.MOVE)
                            index = i
                        }
                    },
                    onLongPress = { index = i; onDetails(g) })
            }
            if (m.portrait) {
                LazyVerticalGrid(
                    GridCells.Fixed(cross), gridMod, state = gridState,
                    contentPadding = PaddingValues(m.px(14f)),
                    verticalArrangement = Arrangement.spacedBy(spacing), horizontalArrangement = Arrangement.spacedBy(spacing),
                ) { itemsIndexed(games, key = { _, g -> g.stableId }) { i, g -> cover(i, g) } }
            } else {
                LazyHorizontalGrid(
                    GridCells.Fixed(cross), gridMod, state = gridState,
                    contentPadding = PaddingValues(m.px(14f)),
                    verticalArrangement = Arrangement.spacedBy(spacing), horizontalArrangement = Arrangement.spacedBy(spacing),
                ) { itemsIndexed(games, key = { _, g -> g.stableId }) { i, g -> cover(i, g) } }
            }
        }

        val pinned = game != null && data.favorite(game)
        X360Legend(
            m,
            listOf(
                Triple(if (swap) "B" else "A", stringResource(R.string.x360_play)) { game?.let(onPlay); Unit },
                Triple("X", stringResource(R.string.x360_details)) { game?.let(onDetails); Unit },
                Triple("Y", stringResource(if (pinned) R.string.x360_unpin else R.string.x360_pin)) { game?.let(onPin); Unit },
                Triple(if (swap) "A" else "B", stringResource(R.string.x360_back), onBack),
            ),
            Modifier.offset(m.canvasX + m.margin, m.canvasY + m.canvasH - m.px(if (m.portrait) 80f else 50f)),
        )
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Keep the selected cover in view, with a line of covers before it when there is one.
    LaunchedEffect(focused, games.size) { if (games.isNotEmpty()) keepInView(gridState, focused, cross, m.portrait) }
}

private suspend fun keepInView(state: LazyGridState, index: Int, cross: Int, vertical: Boolean) {
    if (index < 0) return
    val info = state.layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    val start = item?.let { if (vertical) it.offset.y else it.offset.x }
    val end = item?.let { (if (vertical) it.offset.y + it.size.height else it.offset.x + it.size.width) }
    if (item == null || start!! < info.viewportStartOffset || end!! > info.viewportEndOffset) {
        state.animateScrollToItem((index - cross).coerceAtLeast(0))
    }
}

@Composable
private fun FilterItem(m: X360Metrics, label: String, current: Boolean, focused: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (focused) X360Colors.green else Color.Transparent, tween(160), label = "x360-filter")
    val fg = when {
        focused -> Color.White
        current -> X360Colors.text
        else -> X360Colors.textSoft
    }
    Box(
        Modifier
            .background(bg)
            .pointerInput(onClick) { detectTapGestures { onClick() } }
            .semantics {
                role = Role.Tab
                selected = current
            }
            .padding(horizontal = m.px(10f), vertical = m.px(6f)),
    ) {
        Text(label, style = x360Style(m.labelSize * 1.15f, if (current) FontWeight.Normal else FontWeight.Light), color = fg,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One game in "my games & apps": its cover (the library's own cover, composed for icon-only games) and its title under it. */
@Composable
private fun GameItem(
    m: X360Metrics,
    game: Game,
    art: CoverArt,
    pinned: Boolean,
    focused: Boolean,
    coverH: Dp,
    captionH: Dp,
    width: Dp?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Column(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()) {
        X360FocusBox(focused, m, game.name, onTap, onLongPress, Modifier.fillMaxWidth().height(coverH)) {
            GameCover(art.model, game.name, art.smart, favorite = pinned, radius = m.px(0f))
        }
        Text(
            game.name, style = x360Style(m.captionSize, if (focused) FontWeight.SemiBold else FontWeight.Normal),
            color = if (focused) X360Colors.text else X360Colors.textSoft, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = m.px(6f)).height(captionH - m.px(6f)),
        )
    }
}
