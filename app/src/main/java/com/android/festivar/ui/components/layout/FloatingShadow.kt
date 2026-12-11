// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** The blur radius of the floating shadow. */
private val FloatingShadowRadius = 24.dp

/** How far the floating shadow falls below what casts it. */
private val FloatingShadowOffsetY = 8.dp

/** The opacity of the floating shadow. */
private const val FLOATING_SHADOW_ALPHA = 0.14f

/**
 * The soft floating shadow of the design, drawn around a floating button or sheet instead of the
 * Material elevation. Give it a zero elevation so the two do not add up.
 *
 * @param color The colour of the shadow, the theme's `onSurface` in the design.
 * @param shape The shape of what casts the shadow.
 */
fun Modifier.floatingShadow(color: Color, shape: Shape = CircleShape): Modifier =
    dropShadow(
        shape = shape,
        shadow =
            Shadow(
                radius = FloatingShadowRadius,
                color = color,
                offset = DpOffset(0.dp, FloatingShadowOffsetY),
                alpha = FLOATING_SHADOW_ALPHA,
            ),
    )
