package com.apexdl.app.util

import android.content.Context
import android.content.res.Configuration
import com.apexdl.app.data.Prefs
import java.util.Locale

/** Applies the language chosen in Settings ("system" keeps the phone language). */
object LocaleHelper {
    fun wrap(base: Context): Context {
        val lang = Prefs.language(base)
        if (lang == "system") return base
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
