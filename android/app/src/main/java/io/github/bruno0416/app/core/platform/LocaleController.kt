package io.github.bruno0416.app.core.platform

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Applies the in-app language override (`Preferences.locale`: BCP 47 tag or null to follow the
 * system). Supported languages: [SUPPORTED].
 *
 * Wiring in MainActivity (the only two touch points):
 * ```
 * override fun attachBaseContext(base: Context) = super.attachBaseContext(LocaleController.wrap(base))
 * // when the preference changes:
 * localeController.apply(activity, preferences.locale)
 * ```
 */
interface LocaleController {
    /** Persists and applies [tag] (null follows the system); recreates [activity] when needed. */
    fun apply(activity: Activity, tag: String?)

    /** Locale the app currently renders with. */
    fun effectiveLocale(context: Context): Locale

    companion object {
        val SUPPORTED = listOf("en", "es")

        /**
         * Maps any BCP 47 tag to a supported language tag, or null (follow the system) when the tag
         * is null, blank, malformed or unsupported.
         */
        fun normalize(tag: String?): String? {
            if (tag.isNullOrBlank()) return null
            val language = Locale.forLanguageTag(tag.trim()).language
            return language.takeIf { it in SUPPORTED }
        }

        /**
         * `attachBaseContext` hook. API 33+ the framework applies the override itself, so this is the
         * identity; API 29-32 it wraps the context in the persisted override configuration.
         */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
            val tag = normalize(base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_TAG, null))
                ?: return base
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = android.content.res.Configuration(base.resources.configuration)
            config.setLocales(LocaleList(locale))
            return base.createConfigurationContext(config)
        }

        internal const val PREFS_NAME = "locale_override"
        internal const val KEY_TAG = "tag"
    }
}

/**
 * API 33+: `LocaleManager.setApplicationLocales` (system per-app language, survives restarts, the
 * framework recreates the activity). API 29-32: the normalised tag is mirrored in private
 * preferences because `attachBaseContext` runs before the engine can be asked; [LocaleController.wrap]
 * reads it and [apply] recreates the activity. The Application context keeps the system locale on
 * 29-32, so user-visible strings must be resolved from the Activity context.
 */
class AndroidLocaleController(private val context: Context) : LocaleController {

    override fun apply(activity: Activity, tag: String?) {
        val normalized = LocaleController.normalize(tag)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java)
            val wanted = normalized?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
            if (manager.applicationLocales != wanted) manager.applicationLocales = wanted
            return
        }
        val prefs = context.getSharedPreferences(LocaleController.PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getString(LocaleController.KEY_TAG, null)
        if (previous == normalized) return
        prefs.edit().also { if (normalized == null) it.remove(LocaleController.KEY_TAG) else it.putString(LocaleController.KEY_TAG, normalized) }.commit()
        activity.recreate()
    }

    override fun effectiveLocale(context: Context): Locale =
        context.resources.configuration.locales[0]
}
