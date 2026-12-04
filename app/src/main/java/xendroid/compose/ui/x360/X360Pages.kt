package xendroid.compose.ui.x360

import android.content.res.Resources
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import xendroid.compose.R
import xendroid.compose.data.Game
import xendroid.compose.sessions.formatPlayTime
import xendroid.compose.ui.design.XdIcons
import xendroid.compose.ui.library.CoverArt
import xendroid.compose.ui.library.LibraryData
import xendroid.compose.ui.library.LibraryFilter
import xendroid.compose.ui.library.LibrarySort
import xendroid.compose.ui.library.LibraryUiState
import xendroid.compose.ui.settings.SettingsSectionIds

/** What the tiles do, handed in by the dashboard. */
internal class X360PageActions(
    val play: (Game) -> Unit,
    val details: (Game) -> Unit,
    val pin: (Game) -> Unit,
    /** "my games & apps" (or my pins, recent, a collection), with a search when [String] is not blank. */
    val openView: (LibraryFilter, String) -> Unit,
    val search: () -> Unit,
    val addGames: () -> Unit,
    val retry: () -> Unit,
    val userData: () -> Unit,
    /** The dashboard's sounds: whether they play, and the switch on the settings channel. */
    val soundsOn: Boolean,
    val toggleSounds: () -> Unit,
    /** The settings channel's "turn off": the app closes, as the console's tile turned it off. */
    val turnOff: () -> Unit,
    val links: X360Links,
)

/** "42 games · 3 h 05 min played": the player's line, in the header and on the social channel. */
internal fun x360ProfileLine(res: Resources, data: LibraryData): String {
    val n = data.games.size
    val played = data.activity.values.sumOf { it.playedMs }
    return res.getString(R.string.x360_profile_line, res.getQuantityString(R.plurals.x360_games, n, n),
        res.getString(R.string.x360_played, formatPlayTime(played)))
}

/**
 * The channels and their tiles, laid on the 2012 grid of five columns by three rows: a large tile
 * at the left of the main channels, wide and square tiles beside it. The library fills the game
 * slots (last played first, then pins, then A–Z); the app's own screens fill the rest.
 */
@Composable
internal fun x360Pages(
    data: LibraryData,
    state: LibraryUiState,
    art: (Game) -> CoverArt,
    gamertag: String?,
    query: String,
    a: X360PageActions,
): List<X360Page> {
    val res = LocalContext.current.resources
    val now = System.currentTimeMillis()
    fun s(id: Int) = res.getString(id)
    fun count(n: Int) = res.getQuantityString(R.plurals.x360_games, n, n)
    fun gameLine(g: Game): String = data.played(g)?.let {
        res.getString(R.string.x360_last_played,
            DateUtils.getRelativeTimeSpanString(it.lastPlayedAt, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString())
    } ?: s(R.string.x360_not_played)

    fun game(key: String, g: Game, cell: X360Cell, big: Boolean = false, line: String? = gameLine(g)) = X360TileSpec(
        key, cell, X360Look.GameArt(g, art(g), g.name, line, big),
        onActivate = { a.play(g) }, onDetails = { a.details(g) }, onPin = { a.pin(g) }, selectFirst = true,
        sound = X360Sound.LAUNCH,
    )

    fun action(
        key: String, cell: X360Cell, label: String, icon: ImageVector, detail: String? = null,
        thumbs: List<Any> = emptyList(), sound: X360Sound = X360Sound.SELECT, go: () -> Unit,
    ) = X360TileSpec(key, cell, X360Look.Action(label, icon, detail, thumbs), onActivate = go, sound = sound)

    /** A tile that drills into "my games & apps" (or pins, recent, a collection, results). */
    fun panel(key: String, cell: X360Cell, label: String, icon: ImageVector, detail: String? = null,
              thumbs: List<Any> = emptyList(), go: () -> Unit) = action(key, cell, label, icon, detail, thumbs, X360Sound.OPEN, go)

    /** No game for the big tile yet: still looking, a failed scan, or no folder chosen. */
    fun stateTile(key: String, cell: X360Cell): X360TileSpec = when (state) {
        LibraryUiState.Loading -> X360TileSpec(key, cell, X360Look.Note(s(R.string.x360_looking)), onActivate = {})
        is LibraryUiState.Error -> action(key, cell, s(R.string.x360_retry), XdIcons.refresh, detail = state.message) { a.retry() }
        else -> action(key, cell, s(R.string.x360_add_games), XdIcons.plus, detail = s(R.string.x360_add_games_sub)) { a.addGames() }
    }

    val recent = data.shown(LibraryFilter.Recent, "")
    val pins = data.shown(LibraryFilter.Favorites, "")
    val byName = data.sorted(data.games, LibrarySort.NAME_ASC)
    val featured = (recent + pins + byName).distinctBy { it.stableId }
    val myGames = s(R.string.x360_my_games)
    val pinsLabel = s(R.string.x360_pins)
    val recentLabel = s(R.string.x360_recent)
    val folders = s(R.string.x360_game_folders)
    val content = s(R.string.x360_content)
    val install = s(R.string.x360_install)
    val drivers = s(R.string.x360_drivers)
    val controls = s(R.string.x360_controls)
    val about = s(R.string.x360_about)

    // ---- search: the box across the whole width, as Bing's was; under it, once something is
    // typed, what matches. Nothing else before.
    val search = buildList {
        add(X360TileSpec(SEARCH_BOX, X360Cell(0, 0, 5, 1), X360Look.Search(query, s(R.string.x360_search_hint)),
            onActivate = { a.search() }, sound = X360Sound.OPEN))
        val results = if (query.isBlank()) emptyList() else data.shown(LibraryFilter.All, query)
        if (query.isNotBlank() && results.isEmpty()) {
            add(X360TileSpec("search:none", X360Cell(0, 1, 5, 1), X360Look.Note(s(R.string.x360_no_match)), onActivate = {}))
        }
        val overflow = results.size > SEARCH_SLOTS.size
        val shown = if (overflow) results.take(SEARCH_SLOTS.size - 1) else results
        shown.forEachIndexed { i, g -> add(game("search:$i", g, SEARCH_SLOTS[i])) }
        if (overflow) add(panel("search:all", SEARCH_SLOTS.last(), s(R.string.x360_see_all), XdIcons.grid, detail = count(results.size)) {
            a.openView(LibraryFilter.All, query)
        })
    }

    // ---- home, as the 2012 home laid it out on its bigger grid of four by three: three green
    // tiles down the left (continue in the disc tray's place, my pins, recent), the game you were playing big
    // in the middle, two more games under it, and three down the right where the console showed
    // its picks. A short library leaves the app's own tiles in the game slots.
    val home = buildList {
        // Continue: straight back into the game played last (my games & apps before anything is played).
        val last = recent.firstOrNull()
        add(
            if (last != null) action("home:continue", X360Cell(0, 0), s(R.string.x360_continue), XdIcons.disc, detail = last.name,
                sound = X360Sound.LAUNCH) { a.play(last) }
            else action("home:continue", X360Cell(0, 0), s(R.string.x360_continue), XdIcons.disc, detail = s(R.string.x360_continue_none),
                sound = X360Sound.OPEN) { a.openView(LibraryFilter.All, "") },
        )
        add(action("home:pins", X360Cell(0, 1), pinsLabel, XdIcons.pin, sound = X360Sound.OPEN) { a.openView(LibraryFilter.Favorites, "") })
        add(action("home:recent", X360Cell(0, 2), recentLabel, XdIcons.clock, sound = X360Sound.OPEN) { a.openView(LibraryFilter.Recent, "") })
        val hero = featured.getOrNull(0)
        add(if (hero != null) game("home:hero", hero, X360Cell(1, 0, 2, 2), big = true) else stateTile("home:hero", X360Cell(1, 0, 2, 2)))
        // One of your games picked for the day first, then the ones you played and pinned.
        val pool = byName.filter { it.stableId != hero?.stableId }
        val daily = pool.getOrNull(((now / DateUtils.DAY_IN_MILLIS) % pool.size.coerceAtLeast(1)).toInt())
        val more = (listOfNotNull(daily) + recent + pins + byName).distinctBy { it.stableId }.filter { it.stableId != hero?.stableId }
        val fillers = listOf<(X360Cell) -> X360TileSpec>(
            { cell -> panel("home:mine", cell, myGames, XdIcons.grid, detail = count(data.games.size)) { a.openView(LibraryFilter.All, "") } },
            { cell -> action("home:install", cell, install, XdIcons.download) { a.links.onOpenInstallContent() } },
            { cell -> action("home:test", cell, s(R.string.x360_controller_test), XdIcons.gamepad) { a.links.onOpenControllerTest() } },
            { cell -> action("home:content", cell, content, XdIcons.box) { a.links.onOpenContent() } },
            { cell -> action("home:phone", cell, s(R.string.x360_phone), XdIcons.phone) { a.links.onOpenPhoneController() } },
        )
        listOf(X360Cell(3, 0), X360Cell(3, 1), X360Cell(3, 2), X360Cell(1, 2), X360Cell(2, 2)).forEachIndexed { i, cell ->
            val g = more.getOrNull(i)
            add(if (g != null) game("home:g$i", g, cell, line = if (i == 0 && g == daily) s(R.string.x360_spotlight) else gameLine(g)) else fillers[i](cell))
        }
    }

    // ---- social: who plays (profiles), and the ways to play with others' hardware.
    val social = listOf(
        X360TileSpec("social:me", X360Cell(0, 0, 2, 3),
            X360Look.Avatar(gamertag ?: s(R.string.x360_player), x360ProfileLine(res, data)), onActivate = { a.links.onOpenProfiles() }),
        action("social:profiles", X360Cell(2, 0, 2, 1), s(R.string.x360_profiles), XdIcons.user, detail = s(R.string.x360_profiles_sub)) {
            a.links.onOpenProfiles()
        },
        action("social:phone", X360Cell(2, 1), s(R.string.x360_phone), XdIcons.phone) { a.links.onOpenPhoneController() },
        action("social:test", X360Cell(3, 1), s(R.string.x360_controller_test), XdIcons.gamepad) { a.links.onOpenControllerTest() },
        action("social:controls", X360Cell(2, 2, 2, 1), controls, XdIcons.dpad) { a.links.onOpenControls() },
        // The fifth column, where the console showed friends: your time played, your most played
        // game, and the touch controls you play with.
        action("social:time", X360Cell(4, 0), s(R.string.x360_time_played), XdIcons.clock,
            detail = formatPlayTime(data.activity.values.sumOf { it.playedMs })) { a.openView(LibraryFilter.Recent, "") },
        data.games.filter { data.played(it) != null }.maxByOrNull { data.played(it)?.playedMs ?: 0L }?.let { top ->
            game("social:top", top, X360Cell(4, 1), line = res.getString(R.string.x360_most_played, formatPlayTime(data.played(top)?.playedMs ?: 0L)))
        } ?: action("social:folders", X360Cell(4, 1), folders, XdIcons.folder) { a.links.onOpenGameFolders() },
        action("social:touch", X360Cell(4, 2), s(R.string.x360_touch), XdIcons.hand) { a.links.onOpenTouchEditor() },
    )

    // ---- games: the most played game, the ways into the whole library, and more games.
    val games = buildList {
        val mostPlayed = data.games.filter { data.played(it) != null }.maxByOrNull { data.played(it)?.playedMs ?: 0L }
        val hero = mostPlayed ?: byName.firstOrNull()
        if (hero != null) {
            val line = mostPlayed?.let { res.getString(R.string.x360_most_played, formatPlayTime(data.played(it)?.playedMs ?: 0L)) } ?: gameLine(hero)
            add(game("games:hero", hero, X360Cell(0, 0, 2, 2), big = true, line = line))
        } else add(stateTile("games:hero", X360Cell(0, 0, 2, 2)))
        add(action("games:search", X360Cell(0, 2, 2, 1), s(R.string.x360_search_games), XdIcons.search, sound = X360Sound.OPEN) { a.search() })
        add(panel("games:mine", X360Cell(2, 0), myGames, XdIcons.grid, detail = count(data.games.size)) { a.openView(LibraryFilter.All, "") })
        add(panel("games:pins", X360Cell(3, 0), pinsLabel, XdIcons.pin, detail = pins.size.takeIf { it > 0 }?.toString()) {
            a.openView(LibraryFilter.Favorites, "")
        })
        add(panel("games:recent", X360Cell(2, 1), recentLabel, XdIcons.clock) { a.openView(LibraryFilter.Recent, "") })
        val collection = data.collections.firstOrNull()
        if (collection != null) {
            add(panel("games:collection", X360Cell(3, 1), collection.name, XdIcons.layers, detail = count(collection.members.size)) {
                a.openView(LibraryFilter.Collection(collection.name), "")
            })
        } else add(action("games:folders", X360Cell(3, 1), folders, XdIcons.folder) { a.links.onOpenGameFolders() })
        add(action("games:install", X360Cell(2, 2), install, XdIcons.download) { a.links.onOpenInstallContent() })
        add(action("games:content", X360Cell(3, 2), content, XdIcons.box) { a.links.onOpenContent() })
        (pins + recent + byName).distinctBy { it.stableId }.filter { it.stableId != hero?.stableId }.take(3)
            .forEachIndexed { i, g -> add(game("games:g$i", g, X360Cell(4, i))) }
    }

    // ---- apps: the app's tools, as the console listed its apps.
    val apps = listOf(
        action("apps:content", X360Cell(0, 0, 2, 1), content, XdIcons.box) { a.links.onOpenContent() },
        action("apps:install", X360Cell(2, 0), install, XdIcons.download) { a.links.onOpenInstallContent() },
        action("apps:drivers", X360Cell(3, 0), drivers, XdIcons.chip) { a.links.onOpenDrivers() },
        action("apps:controls", X360Cell(0, 1), controls, XdIcons.gamepad) { a.links.onOpenControls() },
        action("apps:touch", X360Cell(1, 1), s(R.string.x360_touch), XdIcons.hand) { a.links.onOpenTouchEditor() },
        action("apps:diagnostics", X360Cell(2, 1, 2, 1), s(R.string.x360_diagnostics), XdIcons.bug) { a.links.onOpenDiagnostics() },
        action("apps:compare", X360Cell(0, 2), s(R.string.x360_compare), XdIcons.ab) { a.links.onOpenBenchmark() },
        action("apps:data", X360Cell(1, 2), s(R.string.x360_user_data), XdIcons.folder) { a.userData() },
        action("apps:updates", X360Cell(2, 2), s(R.string.x360_app_updates), XdIcons.refresh) { a.links.onOpenUpdates() },
        action("apps:about", X360Cell(3, 2), about, XdIcons.info) { a.links.onOpenAbout() },
        action("apps:folders", X360Cell(4, 0), folders, XdIcons.folder) { a.links.onOpenGameFolders() },
        action("apps:phone", X360Cell(4, 1), s(R.string.x360_phone), XdIcons.phone) { a.links.onOpenPhoneController() },
        action("apps:test", X360Cell(4, 2), s(R.string.x360_controller_test), XdIcons.gamepad) { a.links.onOpenControllerTest() },
    )

    // ---- settings: system, preferences, profile… and the way back to the standard interface.
    val settings = listOf(
        action("settings:system", X360Cell(0, 0, 2, 1), s(R.string.x360_system), XdIcons.gear, detail = s(R.string.x360_system_sub)) {
            a.links.onOpenSettings()
        },
        action("settings:preferences", X360Cell(2, 0), s(R.string.x360_preferences), XdIcons.sliders) {
            a.links.onOpenSettingsSection(SettingsSectionIds.INTERFACE)
        },
        action("settings:profile", X360Cell(3, 0), s(R.string.x360_profile), XdIcons.user) { a.links.onOpenProfiles() },
        action("settings:language", X360Cell(0, 1), s(R.string.x360_language), XdIcons.globe) {
            a.links.onOpenSettingsSection(SettingsSectionIds.LANGUAGE)
        },
        action("settings:data", X360Cell(1, 1), s(R.string.x360_data), XdIcons.save) { a.links.onOpenSettingsSection(SettingsSectionIds.DATA) },
        action("settings:folders", X360Cell(2, 1), folders, XdIcons.folder) { a.links.onOpenGameFolders() },
        action("settings:drivers", X360Cell(3, 1), drivers, XdIcons.chip) { a.links.onOpenDrivers() },
        action("settings:standard", X360Cell(0, 2, 2, 1), s(R.string.x360_standard), XdIcons.exit, detail = s(R.string.x360_standard_sub),
            sound = X360Sound.CLOSE) {
            a.links.onExitExperience()
        },
        action("settings:about", X360Cell(2, 2), about, XdIcons.info) { a.links.onOpenAbout() },
        action("settings:sounds", X360Cell(3, 2), s(if (a.soundsOn) R.string.x360_sounds_on else R.string.x360_sounds_off),
            if (a.soundsOn) XdIcons.speaker else XdIcons.mute, sound = X360Sound.TOGGLE) { a.toggleSounds() },
        action("settings:updates", X360Cell(4, 0), s(R.string.x360_app_updates), XdIcons.refresh) { a.links.onOpenUpdates() },
        action("settings:controls", X360Cell(4, 1), controls, XdIcons.gamepad) { a.links.onOpenControls() },
        // The console's own tile for switching it off: here, the app closes.
        action("settings:off", X360Cell(4, 2), s(R.string.x360_turn_off), XdIcons.power, sound = X360Sound.CLOSE) { a.turnOff() },
    )

    return listOf(
        X360Page(X360Channel.SEARCH, search),
        X360Page(X360Channel.HOME, home, wide = true),
        X360Page(X360Channel.SOCIAL, social),
        X360Page(X360Channel.GAMES, games),
        X360Page(X360Channel.APPS, apps),
        X360Page(X360Channel.SETTINGS, settings),
    )
}

/** The search box's key: the search tile and "search games" select it. */
internal const val SEARCH_BOX = "search:box"

/** Where results go under the search box, in reading order. */
private val SEARCH_SLOTS = listOf(
    X360Cell(0, 1), X360Cell(1, 1), X360Cell(2, 1), X360Cell(3, 1), X360Cell(4, 1),
    X360Cell(0, 2), X360Cell(1, 2), X360Cell(2, 2), X360Cell(3, 2), X360Cell(4, 2),
)
