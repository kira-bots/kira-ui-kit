package dev.kira.ui.kit.i18n

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

actual object LocalAppLocale {
    private var default: Locale? = null

    actual val current: String
        @Composable get() {
            val locales = LocalConfiguration.current.locales
            return if (!locales.isEmpty) {
                locales[0].toLanguageTag()
            } else {
                Locale.getDefault().toLanguageTag()
            }
        }

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        val baseConfig = LocalConfiguration.current
        val defaultLocale = remember { default ?: Locale.getDefault().also { default = it } }
        val locale = remember(value, defaultLocale) {
            value?.let(Locale::forLanguageTag) ?: defaultLocale
        }
        val configuration = remember(baseConfig, locale) {
            Configuration(baseConfig).apply { setLocale(locale) }
        }
        val resources = LocalContext.current.resources
        SideEffect {
            if (Locale.getDefault() != locale) {
                Locale.setDefault(locale)
            }
            val currentLocales = resources.configuration.locales
            val currentLocale = if (!currentLocales.isEmpty) currentLocales[0] else null
            if (currentLocale != locale) {
                @Suppress("DEPRECATION")
                resources.updateConfiguration(configuration, resources.displayMetrics)
            }
        }
        return LocalConfiguration.provides(configuration)
    }
}
