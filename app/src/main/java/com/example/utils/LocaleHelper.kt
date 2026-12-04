package com.example.utils

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    ENGLISH("en")
}

object LocaleHelper {
    fun resolveLocale(
        language: AppLanguage,
        deviceLocale: Locale = android.content.res.Resources.getSystem().configuration.locales[0]
    ): Locale {
        return when (language) {
            AppLanguage.SYSTEM -> if (deviceLocale.language == "ar") Locale("ar") else Locale("en")
            AppLanguage.ARABIC -> Locale("ar")
            AppLanguage.ENGLISH -> Locale("en")
        }
    }

    fun layoutDirectionFor(locale: Locale): LayoutDirection {
        return if (locale.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val targetLocale = resolveLocale(language)
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        config.setLayoutDirection(targetLocale)
        val configContext = base.createConfigurationContext(config)
        return object : android.content.ContextWrapper(base) {
            override fun getResources(): android.content.res.Resources = configContext.resources
            override fun getAssets(): android.content.res.AssetManager = configContext.assets
            override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
                configContext.createConfigurationContext(overrideConfiguration)
        }
    }
}
