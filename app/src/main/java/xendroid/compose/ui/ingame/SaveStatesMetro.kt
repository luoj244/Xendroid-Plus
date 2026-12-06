@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package xendroid.compose.ui.ingame

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import xendroid.compose.R
import xendroid.compose.savestate.SaveStateBanner
import xendroid.compose.savestate.SaveStateBusyKind
import xendroid.compose.savestate.SaveStateOpStatus
import xendroid.compose.savestate.SaveStateSlot
import xendroid.compose.savestate.SaveStateStatusMapper
import xendroid.compose.savestate.SaveStatesUiState
import xendroid.compose.ui.design.CHints
import xendroid.compose.ui.design.LocalSwapConfirm
import xendroid.compose.ui.design.Xd
import xendroid.compose.ui.design.XdHint
import xendroid.compose.ui.design.XdIcons
import xendroid.compose.ui.design.XdMetroPanelColors
import xendroid.compose.ui.design.XdText
import xendroid.compose.ui.design.part
import xendroid.compose.ui.design.xdHeading
import xendroid.compose.ui.design.xdRound
import xendroid.compose.ui.panel.GuestPanelOption

/**
 * The save states screen drawn as the Xbox 360 Experience's side bar ([InGameMenu]'s own layout): the same panel
 * from the left edge, the charcoal band with the game and its figures, the green rule, the white list at the left
 * (here the page and what it can do) and the grey pane with the slots as lighter boxes, the chosen one framed.
 * It shows [SaveStatesUiState] and calls the handlers [SaveStatesOverlay] does; the host drives it with the same
 * keys, and the slots are one column, so up and down move down the list.
 */
@Composable
internal fun SaveStatesMetro(
    state: SaveStatesUiState,
    menu: InGameMenuModel?,
    controller: Boolean,
    onSelectSlot: (Int) -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onUndo: () -> Unit,
    onAskDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onClose: () -> Unit,
    onColumnsChanged: (Int) -> Unit,
) {
    val model = menu ?: InGameMenuModel(gameName = state.gameName)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
            // A tap beside the panel closes it (not while a save, a load or a delete is under way).
            .pointerInput(state.isBusy) { detectTapGestures { if (!state.isBusy) onClose() } },
    ) {
        val portrait = maxHeight > maxWidth
        val short = maxHeight < 400.dp
        val roomy = maxHeight >= 460.dp
        val deleting = state.confirmDeleteSlot != null && !state.isBusy
        LaunchedEffect(Unit) { onColumnsChanged(1) }
        val scroll = remember(deleting) { ScrollState(0) }
        val selectedRow = remember { BringIntoViewRequester() }
        LaunchedEffect(state.selectedSlot, state.slots.size, deleting) {
            if (state.slots.isNotEmpty() && !deleting) {
                withFrameNanos { }
                selectedRow.bringIntoView()
            }
        }
        val placed = if (portrait) Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.8f)
        else Modifier.align(Alignment.CenterStart).width(minOf(maxWidth * 0.62f, if (controller) 540.dp else 520.dp)).fillMaxHeight()
        XdMetroPanelColors {
            val c = Xd.colors
            Column(
                placed.pointerInput(Unit) { detectTapGestures { } }
                    .shadow(22.dp, RectangleShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                    .background(MenuLight),
            ) {
                XdMetroPanelColors(grey = true) {
                    Column(
                        Modifier.fillMaxWidth().background(MenuBand)
                            .windowInsetsPadding(WindowInsets.safeDrawing.part(top = !portrait, start = true)),
                    ) {
                        MetroHead(model, controller, compactActions = false, short = short, onClose = onClose, onQuit = {}, onChanges = {})
                        if (model.status.isNotEmpty() && !deleting && roomy) MetroStatus(model.status)
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(c.acc))
                Column(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.part(bottom = true, start = true))) {
                    val body = Modifier.weight(1f).fillMaxWidth()
                    if (portrait) Column(body) {
                        MetroSaveTabs(state, deleting, onSave, onLoad, onUndo, onAskDelete)
                        MetroSavePane(state, deleting, short, scroll, selectedRow, Modifier.weight(1f).fillMaxWidth(),
                            onSelectSlot, onCancelDelete, onConfirmDelete)
                    } else Row(body) {
                        MetroSaveRail(state, deleting, short, onSave, onLoad, onUndo, onAskDelete)
                        MetroSavePane(state, deleting, short, scroll, selectedRow, Modifier.weight(1f).fillMaxHeight(),
                            onSelectSlot, onCancelDelete, onConfirmDelete)
                    }
                    if (controller) {
                        val swap = LocalSwapConfirm.current
                        val confirm = if (swap) "B" else "A"
                        val back = if (swap) "A" else "B"
                        val hints = buildList {
                            if (deleting) {
                                add(XdHint(confirm, stringResource(R.string.xd_hint_select)))
                                add(XdHint(back, stringResource(R.string.xd_hint_back), onCancelDelete))
                            } else {
                                when {
                                    state.canLoadSelected -> add(XdHint(confirm, stringResource(R.string.savestate_hint_load), onLoad))
                                    state.canSaveSelected -> add(XdHint(confirm, stringResource(R.string.savestate_hint_save), onSave))
                                }
                                // On an empty slot the confirm button already saves, so X would only say it twice.
                                if (state.canSaveSelected && state.canLoadSelected) add(XdHint("X", stringResource(R.string.savestate_hint_save), onSave))
                                if (state.canUndoNow) add(XdHint("Y", stringResource(R.string.savestate_hint_undo), onUndo))
                                if (state.canDeleteSelected) add(XdHint("RB", stringResource(R.string.savestate_hint_delete), onAskDelete))
                                add(XdHint(back, stringResource(R.string.xd_hint_back), onClose))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(MenuRule))
                        CHints(hints, Modifier.padding(horizontal = 14.dp), scrim = false, height = 30.dp)
                    }
                }
            }
        }
    }
}

/** Landscape: the page as the green tab, then what it can do on the chosen slot, as the side bar's list is laid out. */
@Composable
private fun MetroSaveRail(
    state: SaveStatesUiState,
    deleting: Boolean,
    short: Boolean,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onUndo: () -> Unit,
    onAskDelete: () -> Unit,
) {
    val c = Xd.colors
    Column(
        Modifier.width(if (short) 136.dp else 156.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(if (short) 38.dp else 44.dp).metroTabFill(true).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Icon(XdIcons.save, null, Modifier.size(20.dp), tint = c.onAcc)
            Text(xdHeading(stringResource(R.string.savestate_title)), style = XdText.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = c.onAcc, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).height(1.dp).background(MenuRule))
        MetroRailAction(XdIcons.save, stringResource(R.string.savestate_action_save), state.canSaveSelected && !deleting, false, short, onSave)
        MetroRailAction(XdIcons.play, stringResource(R.string.savestate_action_load), state.canLoadSelected && !deleting, false, short, onLoad)
        MetroRailAction(XdIcons.reset, stringResource(R.string.savestate_action_undo), state.canUndoNow && !deleting, false, short, onUndo)
        MetroRailAction(XdIcons.trash, stringResource(R.string.savestate_action_delete), state.canDeleteSelected && !deleting, true, short, onAskDelete)
    }
}

@Composable
private fun MetroRailAction(icon: ImageVector, label: String, enabled: Boolean, danger: Boolean, short: Boolean, onClick: () -> Unit) {
    val c = Xd.colors
    val tint = if (danger) GuideDanger else c.fg3
    Row(
        // A long name ("undo last load") wraps to a second line instead of being cut off.
        Modifier.fillMaxWidth().heightIn(min = if (short) 38.dp else 44.dp).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Text(xdHeading(label), style = XdText.label.copy(fontSize = 15.sp), color = if (danger) GuideDanger else c.fg,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Portrait: the same as a row of square tabs along the top. */
@Composable
private fun MetroSaveTabs(
    state: SaveStatesUiState,
    deleting: Boolean,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onUndo: () -> Unit,
    onAskDelete: () -> Unit,
) {
    val c = Xd.colors
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.height(40.dp).metroTabFill(true).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(XdIcons.save, null, Modifier.size(18.dp), tint = c.onAcc)
            Text(xdHeading(stringResource(R.string.savestate_title)), style = XdText.label.copy(fontWeight = FontWeight.SemiBold), color = c.onAcc, maxLines = 1)
        }
        MetroTabAction(XdIcons.save, stringResource(R.string.savestate_action_save), state.canSaveSelected && !deleting, false, onSave)
        MetroTabAction(XdIcons.play, stringResource(R.string.savestate_action_load), state.canLoadSelected && !deleting, false, onLoad)
        MetroTabAction(XdIcons.reset, stringResource(R.string.savestate_action_undo), state.canUndoNow && !deleting, false, onUndo)
        MetroTabAction(XdIcons.trash, stringResource(R.string.savestate_action_delete), state.canDeleteSelected && !deleting, true, onAskDelete)
    }
}

@Composable
private fun MetroTabAction(icon: ImageVector, label: String, enabled: Boolean, danger: Boolean, onClick: () -> Unit) {
    val c = Xd.colors
    Row(
        Modifier.height(40.dp).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = if (danger) GuideDanger else c.fg3)
        Text(xdHeading(label), style = XdText.label, color = if (danger) GuideDanger else c.fg, maxLines = 1)
    }
}

/** The grey pane: the page's name big and light, what the save said, then the slots as lighter grey boxes. */
@Composable
private fun MetroSavePane(
    state: SaveStatesUiState,
    deleting: Boolean,
    short: Boolean,
    scroll: ScrollState,
    selectedRow: BringIntoViewRequester,
    modifier: Modifier,
    onSelectSlot: (Int) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    XdMetroPanelColors(grey = true) {
        val g = Xd.colors
        Box(
            modifier.background(MenuPane)
                // A slim scroll bar down the right edge when the slots run past the pane.
                .drawWithContent {
                    drawContent()
                    val max = scroll.maxValue
                    if (max in 1 until Int.MAX_VALUE) {
                        val h = size.height
                        val bar = (h * h / (h + max)).coerceAtLeast(24.dp.toPx())
                        val y = (h - bar) * (scroll.value.toFloat() / max)
                        drawRect(Color.White.copy(alpha = 0.3f), Offset(size.width - 4.dp.toPx(), y), Size(2.dp.toPx(), bar))
                    }
                },
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 6.dp)) {
                if (!short) Text(xdHeading(stringResource(R.string.savestate_title)), style = XdText.h2.copy(fontSize = 20.sp, fontWeight = FontWeight.Light),
                    color = g.fg, maxLines = 1, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
                if (!deleting) MetroSaveBanner(state)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (deleting) {
                        Text(stringResource(R.string.savestate_delete_title, slotLabel(state.confirmDeleteSlot ?: 0)), style = XdText.h2, color = g.fg,
                            modifier = Modifier.padding(top = 8.dp))
                        Text(stringResource(R.string.savestate_delete_body), style = XdText.bodySm, color = g.fg2)
                        GuestPanelOption(
                            label = stringResource(R.string.menu_cancel), selected = state.confirmDeleteButton == 0, onClick = onCancelDelete,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        GuestPanelOption(
                            label = stringResource(R.string.savestate_action_delete), selected = state.confirmDeleteButton == 1,
                            onClick = onConfirmDelete, danger = true,
                        )
                    } else {
                        state.slots.forEachIndexed { index, slot ->
                            val selected = index == state.selectedSlot
                            MetroSlotCard(
                                slot, selected, enabled = !state.isBusy,
                                modifier = if (selected) Modifier.bringIntoViewRequester(selectedRow) else Modifier,
                            ) { onSelectSlot(index) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            state.busy?.let { MetroSaveBusy(it.kind) }
        }
    }
}

/** What the save said (it did, or it could not), or why saving is not possible now, as a coloured band over the slots. */
@Composable
private fun MetroSaveBanner(state: SaveStatesUiState) {
    val guard = state.canSaveStatus != SaveStateOpStatus.OK && state.busy?.kind != SaveStateBusyKind.REFRESHING
    val banner: SaveStateBanner? = state.banner
    if (!guard && banner == null) return
    val c = Xd.colors
    val (color, icon, text) = when {
        banner != null -> Triple(
            if (banner.isError) GuideDanger else c.acc,
            if (banner.isError) XdIcons.alert else XdIcons.checkCircle,
            if (banner.arg != null) stringResource(banner.messageRes, banner.arg) else stringResource(banner.messageRes),
        )
        else -> Triple(SlotAmber, XdIcons.warn, stringResource(SaveStateStatusMapper.errorMessageRes(state.canSaveStatus)))
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(xdRound(8.dp)).background(color).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
        Text(text, style = XdText.small, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One slot as a box of the pane: its picture, its name and when it was made, how the file stands at the right; framed while chosen. */
@Composable
private fun MetroSlotCard(slot: SaveStateSlot, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Xd.colors
    val shape = xdRound(12.dp)
    // The highlight eases onto the slot the controller moves to (and off the one it leaves), as the menu's rows do.
    val pick by animateFloatAsState(if (selected) 1f else 0f, tween(durationMillis = 110), label = "slotCard")
    val lit = c.acc.copy(alpha = 0.4f).compositeOver(c.solid(c.s1))
    Row(
        modifier.fillMaxWidth().heightIn(min = 62.dp)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .clip(shape)
            .background(lerp(c.s1, lit, pick))
            .then(if (pick > 0.01f) Modifier.border(2.dp, c.fg.copy(alpha = pick), shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(82.dp, 46.dp).clip(xdRound(6.dp))
                .background(if (slot.exists) Color(0xFF1E2120) else Color.Black.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            if (slot.hasThumbnail) {
                val ctx = LocalContext.current
                val request = remember(slot.thumbnailFile.absolutePath, slot.thumbnailLastModifiedMs) {
                    ImageRequest.Builder(ctx)
                        .data(slot.thumbnailFile)
                        .memoryCacheKey("${slot.thumbnailFile.absolutePath}:${slot.thumbnailLastModifiedMs}")
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(XdIcons.image, null, Modifier.size(18.dp), tint = c.fg3)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(slotLabel(slot.index), style = XdText.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.fg,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(slotFooter(slot), style = XdText.small, color = c.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MetroSlotTag(slot)
    }
}

/** How the file stands (a damaged one, one for another game, one that loads from a cold start or only in the session), as a tag at the right. */
@Composable
private fun MetroSlotTag(slot: SaveStateSlot) {
    val meta = slot.metadata
    val (label, color) = when {
        slot.corruptHeader -> stringResource(R.string.savestate_badge_corrupt) to Color(0xFFFF7A6E)
        slot.titleMismatch -> stringResource(R.string.savestate_badge_wrong_game) to Color(0xFFFF7A6E)
        meta?.relocatableJitStacks == true -> stringResource(R.string.savestate_badge_cold_ok, meta.formatVersion) to MenuGreen
        meta != null -> stringResource(R.string.savestate_badge_session_only, meta.formatVersion) to Color(0xFFE6B13A)
        else -> return
    }
    Box(Modifier.clip(xdRound(6.dp)).background(Color.Black.copy(alpha = 0.28f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
        Text(label, style = XdText.labelSm, color = color, maxLines = 1)
    }
}

/** A box over the slots while a save, a load or a delete is under way. */
@Composable
private fun MetroSaveBusy(kind: SaveStateBusyKind) {
    val c = Xd.colors
    val label = when (kind) {
        SaveStateBusyKind.REFRESHING -> R.string.savestate_busy_refreshing
        SaveStateBusyKind.SAVING -> R.string.savestate_busy_saving
        SaveStateBusyKind.LOADING -> R.string.savestate_busy_loading
        SaveStateBusyKind.UNDOING -> R.string.savestate_busy_undoing
        SaveStateBusyKind.DELETING -> R.string.savestate_busy_deleting
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(xdRound(12.dp)).background(c.solid(c.s1)).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(22.dp), color = c.acc, strokeWidth = 3.dp)
            Text(stringResource(label), style = XdText.label.copy(fontSize = 15.sp), color = c.fg, maxLines = 1)
        }
    }
}
