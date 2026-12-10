package app.ammusic.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class ContinuousShape(val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = with(density) { radius.toPx() }
        if (corner <= 0f || size.width <= 0f || size.height <= 0f) return Outline.Rectangle(size.toRect())
        return Outline.Generic(continuousRoundRect(size, corner))
    }
}

private const val Reach = 1.52866483f

private val Curve = floatArrayOf(
    1.08849323f, 0f, 0.86840689f, 0.02104946f, 0.66993427f, 0.06549600f,
    0.36920697f, 0.15655810f, 0.15655810f, 0.36920697f, 0.06549600f, 0.66993427f,
    0.02104946f, 0.86840689f, 0f, 1.08849323f, 0f, Reach,
)

private inline fun Path.corner(point: (Float, Float) -> Offset) {
    var index = 0
    while (index < Curve.size) {
        val first = point(Curve[index], Curve[index + 1])
        val second = point(Curve[index + 2], Curve[index + 3])
        val end = point(Curve[index + 4], Curve[index + 5])
        cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
        index += 6
    }
}

fun continuousRoundRect(size: Size, radius: Float, origin: Offset = Offset.Zero): Path {
    val w = size.width
    val h = size.height
    val r = minOf(radius, minOf(w, h) / 2f / Reach)
    val x = origin.x
    val y = origin.y
    return Path().apply {
        moveTo(x + Reach * r, y)
        lineTo(x + w - Reach * r, y)
        corner { u, v -> Offset(x + w - u * r, y + v * r) }
        lineTo(x + w, y + h - Reach * r)
        corner { u, v -> Offset(x + w - v * r, y + h - u * r) }
        lineTo(x + Reach * r, y + h)
        corner { u, v -> Offset(x + u * r, y + h - v * r) }
        lineTo(x, y + Reach * r)
        corner { u, v -> Offset(x + v * r, y + u * r) }
        close()
    }
}
