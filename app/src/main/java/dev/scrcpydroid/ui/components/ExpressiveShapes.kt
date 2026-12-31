package dev.scrcpydroid.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import dev.scrcpydroid.ui.theme.AppTheme
import dev.scrcpydroid.ui.theme.LocalReducedMotion
import dev.scrcpydroid.ui.theme.MorphShape
import dev.scrcpydroid.ui.theme.PolygonShape

/** Semantic state encoded by [StatusShape]. */
enum class ExpressiveStatus { Idle, Running, Success, Warning, Error }

/**
 * Encodes status simultaneously via expressive polygon shape, fixed semantic color, and rounded icon.
 */
@Composable
fun StatusShape(
    status: ExpressiveStatus,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    description: String = status.name,
) {
    val colors = MaterialTheme.colorScheme
    val statusColors = AppTheme.status
    val semanticsModifier = modifier
        .size(size)
        .semantics {
            contentDescription = description
            role = Role.Image
        }

    when (status) {
        ExpressiveStatus.Idle -> Box(
            semanticsModifier
                .padding(size / 13)
                .border(2.dp, colors.outline, CircleShape)
        )
        ExpressiveStatus.Running -> if (LocalReducedMotion.current) {
            Box(
                semanticsModifier
                    .clip(PolygonShape(MaterialShapes.Cookie9Sided))
                    .background(colors.primary)
            )
        } else {
            LoadingIndicator(modifier = semanticsModifier, color = colors.primary)
        }
        ExpressiveStatus.Success -> StatusGlyph(
            modifier = semanticsModifier,
            shape = PolygonShape(MaterialShapes.Cookie12Sided),
            container = statusColors.successContainer,
            content = statusColors.onSuccessContainer,
            icon = Icons.Rounded.Check,
            iconSize = size * 0.6f,
        )
        ExpressiveStatus.Warning -> StatusGlyph(
            modifier = semanticsModifier,
            shape = PolygonShape(MaterialShapes.Triangle),
            container = statusColors.warningContainer,
            content = statusColors.onWarningContainer,
            icon = Icons.Rounded.PriorityHigh,
            iconSize = size * 0.56f,
        )
        ExpressiveStatus.Error -> StatusGlyph(
            modifier = semanticsModifier,
            shape = PolygonShape(MaterialShapes.Burst),
            container = colors.error,
            content = colors.onError,
            icon = Icons.Rounded.Close,
            iconSize = size * 0.58f,
        )
    }
}

@Composable
private fun StatusGlyph(
    modifier: Modifier,
    shape: Shape,
    container: Color,
    content: Color,
    icon: ImageVector,
    iconSize: Dp,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(iconSize))
    }
}

/**
 * Icon container that morphs from a soft rounded square when inactive into a Material 3 Expressive
 * polygon when active. Reserve distinct polygons for hero/header identity and top-level cards.
 */
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    activePolygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
    inactivePolygon: RoundedPolygon = MaterialShapes.Square,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    activeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val reducedMotion = LocalReducedMotion.current
    val morph = remember(inactivePolygon, activePolygon) { Morph(inactivePolygon, activePolygon) }
    val progress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "iconBadgeMorph",
    )
    val shape = remember(morph) { MorphShape(morph) { progress } }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (isActive) activeContainerColor else inactiveContainerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = if (isActive) activeContentColor else inactiveContentColor,
        )
    }
}
