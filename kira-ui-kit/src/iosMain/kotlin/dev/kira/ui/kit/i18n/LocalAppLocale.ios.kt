package dev.kira.ui.kit.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

actual object LocalAppLocale {
    private const val LANGUAGES_KEY = "AppleLanguages"
    private const val SYSTEM_DEFAULT_KEY = "KiraSystemDefaultLanguage"
    private val default: String = resolveSystemDefault()
    private val local = staticCompositionLocalOf { default }
    private var appliedOverride: String? =
        (NSUserDefaults.standardUserDefaults.objectForKey(LANGUAGES_KEY) as? List<*>)
            ?.firstOrNull() as? String

    private fun resolveSystemDefault(): String {
        val defaults = NSUserDefaults.standardUserDefaults
        if (defaults.objectForKey(LANGUAGES_KEY) != null) {
            defaults.stringForKey(SYSTEM_DEFAULT_KEY)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
    }

    actual val current: String
        @Composable get() = local.current

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        val tag = value ?: default
        var activeTag by remember { mutableStateOf(appliedOverride ?: default) }
        SideEffect {
            if (appliedOverride != value) {
                val defaults = NSUserDefaults.standardUserDefaults
                if (value == null) {
                    defaults.removeObjectForKey(LANGUAGES_KEY)
                } else {
                    if (defaults.stringForKey(SYSTEM_DEFAULT_KEY) == null) {
                        defaults.setObject(default, SYSTEM_DEFAULT_KEY)
                    }
                    defaults.setObject(listOf(value), LANGUAGES_KEY)
                }
                appliedOverride = value
            }
            if (activeTag != tag) {
                activeTag = tag
            }
        }
        return local.provides(activeTag)
    }
}
