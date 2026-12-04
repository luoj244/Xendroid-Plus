package xendroid.compose.ui.x360

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plays [X360Synth]'s sounds with little delay: each is rendered once into the app's cache as a
 * WAV (kept for the next start) and loaded into a [SoundPool] on the sonification stream, so they
 * follow the media volume and stay quiet under other sounds.
 */
internal class X360SoundPlayer(private val context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = HashMap<X360Sound, Int>()
    private val ready = HashSet<Int>()
    /** The built-in file of each sound, for a player's file that will not load. */
    private val builtIn = HashMap<X360Sound, File>()
    /** The player's own sounds (Settings → Interface), by the id they were loaded as. */
    private val custom = HashMap<Int, X360Sound>()

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) { synchronized(ready) { ready += id }; return@setOnLoadCompleteListener }
            // A file of the player's that SoundPool cannot read: the built-in sound plays instead.
            val sound = synchronized(custom) { custom.remove(id) } ?: return@setOnLoadCompleteListener
            val file = synchronized(builtIn) { builtIn[sound] } ?: return@setOnLoadCompleteListener
            val again = pool.load(file.path, 1)
            synchronized(ids) { ids[sound] = again }
        }
    }

    /** Renders what is missing from the cache and loads everything; off the main thread. */
    suspend fun load() = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "x360-sounds").apply { mkdirs() }
        for (sound in X360Sound.entries) {
            runCatching {
                val file = File(dir, "${sound.name.lowercase()}-$VERSION.wav")
                if (!file.isFile) {
                    val tmp = File(dir, file.name + ".tmp")
                    tmp.writeBytes(X360Synth.wav(X360Synth.render(sound)))
                    tmp.renameTo(file)
                }
                synchronized(builtIn) { builtIn[sound] = file }
                val own = X360Custom.soundFile(context, sound)
                val id = pool.load((own ?: file).path, 1)
                if (own != null) synchronized(custom) { custom[id] = sound }
                synchronized(ids) { ids[sound] = id }
            }.onFailure { Log.w("X360Sounds", "Preparing ${sound.name} failed", it) }
        }
    }

    /** Plays [sound]; false while it is not loaded yet. */
    fun play(sound: X360Sound): Boolean {
        val id = synchronized(ids) { ids[sound] } ?: return false
        if (!synchronized(ready) { id in ready }) return false
        // The player's own sounds play at their own level.
        val v = if (synchronized(custom) { id in custom }) 1f else volume(sound)
        return pool.play(id, v, v, 1, 0, 1f) != 0
    }

    fun release() = pool.release()

    private fun volume(sound: X360Sound): Float = when (sound) {
        X360Sound.MOVE, X360Sound.HEADER, X360Sound.KEY -> 0.8f
        X360Sound.EDGE -> 0.7f
        X360Sound.CHANNEL_NEXT, X360Sound.CHANNEL_PREV -> 0.6f
        X360Sound.SELECT, X360Sound.BACK, X360Sound.OPEN, X360Sound.CLOSE, X360Sound.TOGGLE -> 0.8f
        X360Sound.PIN, X360Sound.UNPIN, X360Sound.NOTIFY -> 0.75f
        X360Sound.LAUNCH, X360Sound.STARTUP -> 1f
    }

    private companion object {
        /** Bump when [X360Synth] changes a sound, so the cached WAVs are rendered again. */
        const val VERSION = "v3"
    }
}

/** What the dashboard's parts call to make a sound; silent outside the dashboard and with sounds off. */
internal val LocalX360Sound = staticCompositionLocalOf<(X360Sound) -> Boolean> { { false } }

/** The dashboard's sound player for as long as it is on screen, muted while [enabled] is false. */
@Composable
internal fun rememberX360SoundPlayer(enabled: Boolean): (X360Sound) -> Boolean {
    val context = LocalContext.current
    // Made again when the player's own sounds change.
    val player = remember(X360Custom.revision) { X360SoundPlayer(context.applicationContext) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player) { player.load() }
    val on = rememberUpdatedState(enabled)
    return remember(player) { { sound: X360Sound -> on.value && player.play(sound) } }
}
