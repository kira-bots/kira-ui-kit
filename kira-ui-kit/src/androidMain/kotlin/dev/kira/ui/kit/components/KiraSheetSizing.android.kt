package dev.kira.ui.kit.components

import androidx.compose.runtime.Composable

/** Material sheets wrap their content and must keep doing so. */
actual val sheetFillsPresentationSurface: Boolean = false

@Composable
actual fun ConfigureKiraSheetPresentation(preferHalfHeight: Boolean) = Unit

actual fun dismissPlatformKeyboard() = Unit
