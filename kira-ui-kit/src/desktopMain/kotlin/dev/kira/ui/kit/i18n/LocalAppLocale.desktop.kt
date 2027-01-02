package dev.kira.ui.kit.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

actual object LocalAppLocale {
    private val defaultLocale: Locale = Locale.getDefault()
    private val local = staticCompositionLocalOf { defaultLocale.toLanguageTag() }

    actual val current: String
        @Composable get() = local.current

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        val locale = remember(value) {
            value?.let(Locale::forLanguageTag) ?: defaultLocale
        }
        val tag = remember(locale) { locale.toLanguageTag() }
        var activeTag by remember { mutableStateOf(Locale.getDefault().toLanguageTag()) }
        SideEffect {
            if (Locale.getDefault() != locale) {
                Locale.setDefault(locale)
            }
            if (activeTag != tag) {
                activeTag = tag
            }
        }
        return local.provides(activeTag)
    }
}
