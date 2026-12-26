package dev.kira.ui.kit.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
actual fun systemReducesMotion(): Boolean = remember { UIAccessibilityIsReduceMotionEnabled() }
