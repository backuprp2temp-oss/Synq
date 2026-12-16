package org.sonora.app.core

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * The language the app draws itself in.
 *
 * The listener may pick a language of their own, or leave the app in the language of the
 * device. Android has no per-app language of its own before version 13, so the app wraps
 * its own context with the language the listener chose.
 */
object AppLocale {
    /** The tag that means the language of the device. */
    const val SYSTEM = "system"

    /**
     * The context the app draws itself in, in the language the listener chose.
     *
     * The device's own language is used when the listener has not chosen one, or when the
     * one they chose is not one the device knows.
     */
    fun wrap(base: Context, language: String?): Context {
        if (language.isNullOrBlank() || language == SYSTEM) return base
        val locale = Locale.forLanguageTag(language)
        if (locale.language.isEmpty()) return base
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }

    /** The language the listener chose, read from the settings the app keeps. */
    fun chosen(context: Context): String? = context
        .getSharedPreferences(AppSettings.PREFERENCES, Context.MODE_PRIVATE)
        .getString(AppSettings.KEY_LANGUAGE, null)

    /**
     * The name of a language, said in the language the app draws itself in.
     *
     * The names come from Android's own language list, so they are said in the language
     * the listener is looking at.
     */
    fun nameOf(tag: String, inLocale: Locale): String =
        Locale.forLanguageTag(tag).getDisplayName(inLocale)
}
