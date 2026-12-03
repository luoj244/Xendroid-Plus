package xendroid.compose.ui.x360

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

/**
 * Whether the Xbox 360 Experience is on (Settings → Interface): the library shown as the console's
 * 2012 dashboard. Off by default; kept with the app's other looks (interface mode, size) in
 * "ui_look", so the choice holds from one session to the next.
 */
object X360ExperienceStore {
    private const val PREFS = "ui_look"
    private const val KEY = "x360_experience"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY, false)
    fun setEnabled(context: Context, enabled: Boolean) = prefs(context).edit { putBoolean(KEY, enabled) }
    fun isKey(key: String?): Boolean = key == KEY
}

/** The choice, followed as it changes (turned on in Settings, off from the dashboard's own tile). */
@Composable
fun rememberX360Experience(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(X360ExperienceStore.enabled(context)) }
    DisposableEffect(context) {
        val prefs = X360ExperienceStore.prefs(context)
        // Held here: SharedPreferences keeps only a weak reference to its listeners.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // A null key: the whole file was cleared.
            if (key == null || X360ExperienceStore.isKey(key)) enabled = X360ExperienceStore.enabled(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        enabled = X360ExperienceStore.enabled(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}
