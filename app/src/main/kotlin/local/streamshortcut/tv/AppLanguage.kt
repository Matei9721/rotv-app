package local.streamshortcut.tv

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Applies one saved language to all native screens, including on Android 8. */
internal object AppLanguage {
    private const val PREFERENCES_NAME = "romanian-online-tv"
    private const val LANGUAGE_KEY = "language"

    fun selected(context: Context): String {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val code: String? = preferences.getString(LANGUAGE_KEY, "")

        // String? can contain null. The unsupported/null cases mean "ask on first launch".
        return if (code == "ro" || code == "en") code else ""
    }

    fun save(context: Context, code: String) {
        require(code == "ro" || code == "en") { "Unsupported app language: $code" }
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences.edit().putString(LANGUAGE_KEY, code).apply()
    }

    fun wrap(context: Context): Context {
        val savedCode = selected(context)
        val languageCode = if (savedCode.isEmpty()) "en" else savedCode

        // Copy the configuration; changing the shared device configuration would affect others.
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(languageCode))
        return context.createConfigurationContext(configuration)
    }
}
