package dev.scrcpydroid.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.LocalReducedMotion

/** Widest single-pane content column on tablets and unfolded foldables. */
val SinglePaneMaxWidth: Dp = AppSpacing.SinglePaneMaxWidth

/**
 * Connected vertical list container following `my-designs/android.md` § 8.2.
 * Uses pure tonal separation with [AppSpacing.ConnectedGap] gaps and zero outer borders.
 */
@Composable
fun ConnectedGroup(
    modifier: Modifier = Modifier,
    gap: Dp = AppSpacing.ConnectedGap,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/**
 * Tonal surface card without borders. Active cards elevate to `surfaceContainerHigh`.
 */
@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = if (isActive) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    },
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
            content = content,
        )
    }
}

/**
 * Uniform leading icon well for list and toggle rows (`40.dp`, `22.dp` glyph).
 * Morphs corner radius smoothly from `14.dp` inactive to `CircleShape` when active.
 */
@Composable
fun IconWell(
    icon: ImageVector,
    active: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val corner by animateDpAsState(
        targetValue = if (active) AppSpacing.IconWellSize / 2 else AppSpacing.IconWellCornerInactive,
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "iconWellCorner",
    )
    val bg by animateColorAsState(
        targetValue = containerColor ?: if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "iconWellContainer",
    )
    val fg by animateColorAsState(
        targetValue = contentColor ?: if (active) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "iconWellContent",
    )
    val contentAlpha = if (enabled) 1f else 0.38f

    Surface(
        modifier = modifier.size(AppSpacing.IconWellSize),
        shape = RoundedCornerShape(corner),
        color = bg,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(AppSpacing.IconWellGlyph),
                tint = fg.copy(alpha = contentAlpha),
            )
        }
    }
}

/** Titled section header optically aligned with `24.dp` card corners. */
@Composable
fun SettingsCategory(
    title: String,
    modifier: Modifier = Modifier,
    isFirst: Boolean = false,
) {
    Text(
        text = title,
        modifier = modifier.padding(
            start = AppSpacing.SectionHeaderPaddingStart,
            top = if (isFirst) AppSpacing.HeroToContent else AppSpacing.SectionGap,
            bottom = AppSpacing.SectionHeaderPaddingBottom,
        ),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmallEmphasized,
    )
}

/** Actionable tonal row for use standalone or inside a [ConnectedGroup]. */
@Composable
fun SettingsItem(
    title: String,
    icon: ImageVector? = null,
    summary: String? = null,
    enabled: Boolean = true,
    isActive: Boolean = false,
    shape: Shape = MaterialTheme.shapes.large,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    SettingsRow(
        title = title,
        icon = icon,
        summary = summary,
        enabled = enabled,
        isActive = isActive,
        shape = shape,
        modifier = modifier,
        interactionModifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        trailing = trailing,
    )
}

/**
 * Toggle row for use standalone or inside a [ConnectedGroup].
 * The entire row acts as a single accessible switch target.
 */
@Composable
fun SettingsSwitch(
    title: String,
    icon: ImageVector? = null,
    checked: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingsRow(
        title = title,
        icon = icon,
        summary = summary,
        enabled = enabled,
        isActive = checked,
        shape = shape,
        modifier = modifier,
        interactionModifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SettingsRow(
    title: String,
    icon: ImageVector?,
    summary: String?,
    enabled: Boolean,
    isActive: Boolean,
    shape: Shape,
    modifier: Modifier,
    interactionModifier: Modifier,
    trailing: @Composable (() -> Unit)?,
) {
    val contentAlpha = if (enabled) 1f else 0.38f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(interactionModifier),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSpacing.RowMinHeight)
                .padding(
                    horizontal = AppSpacing.RowPaddingHorizontal,
                    vertical = AppSpacing.RowPaddingVertical,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            if (icon != null) {
                IconWell(icon = icon, active = isActive, enabled = enabled)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                summary?.takeIf { it.isNotEmpty() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

/** Single-choice Expressive dialog for theme, resolution, FPS, and codec pickers. */
@Composable
fun ChoiceDialog(
    title: String,
    choices: List<String>,
    selected: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title, style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.ConnectedGap),
            ) {
                choices.forEachIndexed { index, choice ->
                    val isSelected = index == selected
                    val rowShape = MaterialTheme.shapes.medium
                    Surface(
                        shape = rowShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .clickable {
                                onSelect(index)
                                onDismiss()
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppSpacing.TouchTargetMin)
                                .padding(horizontal = AppSpacing.ItemGap, vertical = AppSpacing.ItemGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Spacer(Modifier.width(AppSpacing.ItemGap))
                            Text(
                                text = choice,
                                style = if (isSelected) {
                                    MaterialTheme.typography.bodyLargeEmphasized
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        },
    )
}
