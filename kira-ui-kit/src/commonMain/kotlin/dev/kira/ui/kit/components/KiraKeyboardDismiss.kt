package dev.kira.ui.kit.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private class ScrollDismissLatch {
    var dismissedInCurrentDrag: Boolean = false
    var accumulatedDownwardPx: Float = 0f

    fun reset() {
        dismissedInCurrentDrag = false
        accumulatedDownwardPx = 0f
    }
}

/**
 * Dismisses the software keyboard cleanly when the user taps non-interactive empty space (or
 * scrolls downward) inside a bottom sheet, modal, or dialog without intercepting buttons,
 * text fields, scrolling, or sheet drag-to-dismiss gestures.
 *
 * Uses [PointerEventPass.Final] so child clickables, text fields, switches, and scrollables
 * always consume their gestures first; only an unconsumed tap (with minimal pointer travel)
 * clears focus and invokes [dismissPlatformKeyboard].
 *
 * Scroll-down dismissal uses a density-scaled 8dp threshold and fires at most once per drag
 * gesture (resetting on new pointer-down or fling end) so iOS `resignFirstResponder` is never
 * spammed at 60–120Hz during scrolling.
 */
@Composable
fun Modifier.kiraDismissKeyboardOnEmptyTap(
    dismissOnScrollDown: Boolean = true,
    onDismissKeyboard: (() -> Unit)? = null,
): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val scrollDismissThresholdPx = remember(density) { with(density) { 8.dp.toPx() } }
    val currentOnDismissKeyboard = rememberUpdatedState(onDismissKeyboard)
    val dismissAction = remember(focusManager, keyboardController) {
        {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            dismissPlatformKeyboard()
            currentOnDismissKeyboard.value?.invoke()
        }
    }
    val dragLatch = remember(focusManager, dismissOnScrollDown) { ScrollDismissLatch() }
    val scrollConnection = remember(dismissAction, dismissOnScrollDown, scrollDismissThresholdPx, dragLatch) {
        if (!dismissOnScrollDown) {
            null
        } else {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput) {
                        if (available.y > 0f) {
                            if (!dragLatch.dismissedInCurrentDrag) {
                                dragLatch.accumulatedDownwardPx += available.y
                                if (dragLatch.accumulatedDownwardPx >= scrollDismissThresholdPx) {
                                    dragLatch.dismissedInCurrentDrag = true
                                    dismissAction()
                                }
                            }
                        } else if (available.y < 0f) {
                            dragLatch.accumulatedDownwardPx = 0f
                        }
                    }
                    return Offset.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    dragLatch.reset()
                    return Velocity.Zero
                }
            }
        }
    }
    val tapModifier = this.pointerInput(dismissAction, dragLatch) {
        val maxSlopPx = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            dragLatch.reset()
            if (!down.isConsumed) {
                val up = waitForUpOrCancellation(pass = PointerEventPass.Final)
                if (up != null && !up.isConsumed) {
                    val dx = abs(up.position.x - down.position.x)
                    val dy = abs(up.position.y - down.position.y)
                    if (dx <= maxSlopPx && dy <= maxSlopPx) {
                        dismissAction()
                    }
                }
            }
        }
    }
    return if (scrollConnection != null) tapModifier.nestedScroll(scrollConnection) else tapModifier
}
