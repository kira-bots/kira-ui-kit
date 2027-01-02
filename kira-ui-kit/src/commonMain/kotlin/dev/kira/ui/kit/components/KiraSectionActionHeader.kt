package dev.kira.ui.kit.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.kira.ui.kit.theme.Kira
import dev.kira.ui.kit.theme.KiraSpacing
import kotlin.math.roundToInt

/** Clean editorial section header with optional leading icon slot. */
@Composable
fun KiraSectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KiraSpacing.s),
        ) {
            leadingIcon?.invoke()
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = Kira.typography.title,
                color = Kira.colors.onSurface,
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                modifier = Modifier.fillMaxWidth(),
                style = Kira.typography.caption,
                color = Kira.colors.onSurfaceVariant,
            )
        }
    }
}

private object SectionActionHeaderMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val horizontalSpacingPx = KiraSpacing.m.roundToPx()
        val verticalSpacingPx = KiraSpacing.s.roundToPx()
        val actionPlaceable = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))

        val hasAction = actionPlaceable.width > 0 || actionPlaceable.height > 0
        if (!hasAction) {
            val headerPlaceable = measurables[0].measure(constraints.copy(minHeight = 0))
            val width = if (constraints.hasBoundedWidth) constraints.maxWidth else headerPlaceable.width
            val height = headerPlaceable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
            return layout(width, height) {
                headerPlaceable.placeRelative(0, 0)
            }
        }

        if (!constraints.hasBoundedWidth) {
            val headerPlaceable = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
            val width = headerPlaceable.width + horizontalSpacingPx + actionPlaceable.width
            val height = maxOf(headerPlaceable.height, actionPlaceable.height)
                .coerceIn(constraints.minHeight, constraints.maxHeight)
            return layout(width, height) {
                headerPlaceable.placeRelative(0, (height - headerPlaceable.height) / 2)
                actionPlaceable.placeRelative(
                    headerPlaceable.width + horizontalSpacingPx,
                    (height - actionPlaceable.height) / 2,
                )
            }
        }

        val maxWidth = constraints.maxWidth
        val minTitleWidthPx = maxOf((180.dp * fontScale).roundToPx(), (maxWidth * 0.45f).roundToInt())
        val availableTitleWidth = maxWidth - actionPlaceable.width - horizontalSpacingPx

        return if (availableTitleWidth >= minTitleWidthPx) {
            val headerPlaceable = measurables[0].measure(
                constraints.copy(
                    minWidth = availableTitleWidth,
                    maxWidth = availableTitleWidth,
                    minHeight = 0,
                ),
            )
            val height = maxOf(headerPlaceable.height, actionPlaceable.height)
                .coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(maxWidth, height) {
                headerPlaceable.placeRelative(0, (height - headerPlaceable.height) / 2)
                actionPlaceable.placeRelative(
                    maxWidth - actionPlaceable.width,
                    (height - actionPlaceable.height) / 2,
                )
            }
        } else {
            val stackedHeaderMaxHeight = if (constraints.hasBoundedHeight) {
                (constraints.maxHeight - actionPlaceable.height - verticalSpacingPx).coerceAtLeast(0)
            } else {
                constraints.maxHeight
            }
            val headerPlaceable = measurables[0].measure(
                constraints.copy(
                    minWidth = maxWidth,
                    maxWidth = maxWidth,
                    minHeight = 0,
                    maxHeight = stackedHeaderMaxHeight,
                ),
            )
            val height = (headerPlaceable.height + verticalSpacingPx + actionPlaceable.height)
                .coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(maxWidth, height) {
                headerPlaceable.placeRelative(0, 0)
                actionPlaceable.placeRelative(0, headerPlaceable.height + verticalSpacingPx)
            }
        }
    }
}

/** Keep both the section introduction and its action readable on compact or large-type screens. */
@Composable
fun KiraSectionActionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        measurePolicy = SectionActionHeaderMeasurePolicy,
        content = {
            KiraSectionHeading(title, subtitle = subtitle)
            Box { action() }
        },
    )
}
