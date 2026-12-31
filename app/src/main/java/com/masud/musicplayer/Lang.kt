package com.masud.musicplayer

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * v6.0.0 language helper. One setting (English / বাংলা) drives every new string through
 * [t]. Switching saves at once and recreates the current activity so the change is visible.
 */
object Lang {
    private const val PREFS = "app_language_v6"
    private const val KEY = "lang"

    fun code(context: Context): String {
        val raw = try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, LangStrings.EN) ?: LangStrings.EN
        } catch (_: Throwable) {
            LangStrings.EN
        }
        return if (raw == LangStrings.BN) LangStrings.BN else LangStrings.EN
    }

    fun isBangla(context: Context): Boolean = code(context) == LangStrings.BN

    fun set(context: Context, code: String) {
        val use = if (code == LangStrings.BN) LangStrings.BN else LangStrings.EN
        try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, use).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Saves the new language and applies it to [activity] at once. */
    fun applyTo(activity: Activity, code: String) {
        set(activity, code)
        try {
            val locale = if (code == LangStrings.BN) Locale("bn", "BD") else Locale.ENGLISH
            Locale.setDefault(locale)
            val cfg = Configuration(activity.resources.configuration)
            cfg.setLocale(locale)
            activity.resources.updateConfiguration(cfg, activity.resources.displayMetrics)
            activity.recreate()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    fun toggle(activity: Activity) {
        applyTo(activity, if (isBangla(activity)) LangStrings.EN else LangStrings.BN)
    }

    fun t(context: Context?, key: String): String {
        val c = context ?: return LangStrings.t(key, LangStrings.EN)
        return LangStrings.t(key, code(c))
    }

    fun error(context: Context?, key: String): String {
        val pair = V6Spec.errors[key] ?: return key
        return if (context != null && isBangla(context)) pair.second else pair.first
    }

    /** v7.0.0: English / Bangla Termux messages shared with sites.json. */
    fun termuxError(context: Context?, key: String): String {
        val pair = V7Spec.messages[key] ?: return t(context, key)
        return if (context != null && isBangla(context)) pair.second else pair.first
    }
}
