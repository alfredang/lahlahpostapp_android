package sg.com.tertiarycourses.lahlahpost

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

/** How the app looks. Light unless the user says otherwise, whatever the phone is set to. */
enum class ThemeChoice(val label: String, val night: Int) {
    LIGHT("Light", Configuration.UI_MODE_NIGHT_NO),
    DARK("Dark", Configuration.UI_MODE_NIGHT_YES),
    SYSTEM("System", Configuration.UI_MODE_NIGHT_UNDEFINED);

    /** What the activity's resources should follow; null leaves the phone's own setting. */
    val override get() = if (this == SYSTEM) null else Configuration().also { it.uiMode = night }

    /** Tells Android 12 and later, so the opening screen matches too. */
    fun tellSystem(context: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (this) { LIGHT -> UiModeManager.MODE_NIGHT_NO; DARK -> UiModeManager.MODE_NIGHT_YES; SYSTEM -> UiModeManager.MODE_NIGHT_AUTO })
    }

    fun use(activity: Activity) {
        prefs(activity).edit().putString("theme", name).apply()
        tellSystem(activity)
        activity.recreate()
    }

    companion object {
        // In a file of its own, because signing out clears the settings.
        private fun prefs(context: Context) = context.getSharedPreferences("look", Context.MODE_PRIVATE)
        fun saved(context: Context) = prefs(context).getString("theme", null).let { s -> entries.firstOrNull { it.name == s } } ?: LIGHT
    }
}
