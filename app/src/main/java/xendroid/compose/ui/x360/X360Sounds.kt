package xendroid.compose.ui.x360

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plays [X360Synth]'s sounds with little delay: each is rendered once into the app's cache as a
 * WAV (kept for the next start) and loaded into a [SoundPool] on the game (media) stream, so they
 * follow the volume buttons like the startup does. (As sonification they played on the system
 * stream, which the buttons do not change: turned all the way down they were still loud.)
 */
internal class X360SoundPlayer(private val context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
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
        for (sound in X360Sound.entries) {
            // The startup has a player of its own ([X360StartupAudio]).
            if (sound == X360Sound.STARTUP) continue
            runCatching {
                val file = builtInFile(context, sound)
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

    companion object {
        /** Bump when [X360Synth] changes a sound, so the cached WAVs are rendered again. */
        private const val VERSION = "v3"

        /** The built-in [sound] as a WAV in the cache, rendered the first time. Blocking. */
        fun builtInFile(context: Context, sound: X360Sound): File {
            val dir = File(context.cacheDir, "x360-sounds").apply { mkdirs() }
            val file = File(dir, "${sound.name.lowercase()}-$VERSION.wav")
            if (!file.isFile) {
                val tmp = File(dir, file.name + ".tmp")
                tmp.writeBytes(X360Synth.wav(X360Synth.render(sound)))
                tmp.renameTo(file)
            }
            return file
        }
    }
}

/**
 * The startup's sound, on a MediaPlayer of its own and the media volume like the startup video:
 * the player's own startup sound when there is one, else the built-in chord. In the dashboard's
 * SoundPool it was the last of the sixteen to load and the startup waited half a second for it, so
 * it mostly started silent; SoundPool also cuts a sound longer than a few seconds. It plays to its
 * end even once the dashboard is up, and releases itself then.
 */
internal class X360StartupAudio private constructor(private val player: MediaPlayer, private val enhancer: LoudnessEnhancer?) {
    private var released = false
    private var started = false

    fun start() {
        if (released || started) return
        started = true
        runCatching { player.start() }
    }

    /** Its level, 0 to 1 (a fade as the startup is skipped). */
    fun volume(v: Float) {
        if (!released) runCatching { player.setVolume(v, v) }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { enhancer?.release() }
        runCatching { player.release() }
    }

    /** Released if it never played; one that plays goes on to its end. */
    fun releaseUnlessPlaying() {
        if (!started) release()
    }

    companion object {
        /**
         * Ready to play: the player's startup sound, or the built-in chord when there is none or it
         * will not play. [boostDb] makes it louder (the startup video's setting, when it plays over
         * the video). Null if neither plays. Off the main thread.
         */
        suspend fun prepare(context: Context, boostDb: Int = 0): X360StartupAudio? = withContext(Dispatchers.IO) {
            val own = X360Custom.soundFile(context, X360Sound.STARTUP)
            val files = listOfNotNull(own) + listOfNotNull(runCatching { X360SoundPlayer.builtInFile(context, X360Sound.STARTUP) }.getOrNull())
            for (file in files) {
                val player = MediaPlayer()
                val ok = runCatching {
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    player.setDataSource(file.path)
                    player.prepare()
                }.isSuccess
                if (!ok) {
                    Log.w("X360Sounds", "The startup sound ${file.name} will not play")
                    player.release()
                    continue
                }
                // Given up on meanwhile (the startup did not wait): not kept.
                if (!isActive) { player.release(); return@withContext null }
                val enhancer = if (boostDb > 0) runCatching {
                    LoudnessEnhancer(player.audioSessionId).apply {
                        setTargetGain(boostDb * 100)
                        setEnabled(true)
                    }
                }.getOrNull() else null
                val audio = X360StartupAudio(player, enhancer)
                player.setOnCompletionListener { audio.release() }
                return@withContext audio
            }
            null
        }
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
