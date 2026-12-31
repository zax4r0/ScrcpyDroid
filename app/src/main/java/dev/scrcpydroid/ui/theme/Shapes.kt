package dev.scrcpydroid.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.toPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * Canonical Material 3 Expressive corner radius scale for ScrcpyDroid.
 * Pills, buttons, tabs, and badges use `CircleShape`.
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),   // ConnectedGroup inner corners
    small = RoundedCornerShape(14.dp),       // Icon wells (inactive), code blocks, pressed pill
    medium = RoundedCornerShape(20.dp),      // Standalone compact cards, bottom-sheet option rows
    large = RoundedCornerShape(24.dp),       // ConnectedGroup outer corners, feature/bento cards
    extraLarge = RoundedCornerShape(28.dp),  // AlertDialog, ModalBottomSheet top corners
)

/**
 * Corner geometry for a row inside a vertical connected group:
 * `24.dp` outer corners and `6.dp` inner corners.
 */
fun connectedItemShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 24.dp
    val inner = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

/**
 * A [Shape] backed by an `androidx.graphics.shapes.Morph` between two Material shapes.
 * Reads [progress] during outline creation so animating morphs never triggers recomposition.
 */
class MorphShape(
    private val morph: Morph,
    private val progress: () -> Float,
) : Shape {
    private val path = Path()
    private val matrix = Matrix()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        path.rewind()
        morph.toPath(progress().coerceIn(0f, 1f), path)
        matrix.reset()
        matrix.scale(size.width, size.height)
        val scaled = Path()
        scaled.addPath(path)
        scaled.transform(matrix)
        return Outline.Generic(scaled)
    }
}

/** Static Material 3 Expressive polygon as a Compose [Shape]. */
fun PolygonShape(polygon: RoundedPolygon): Shape = MorphShape(Morph(polygon, polygon)) { 0f }
