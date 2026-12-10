package app.ammusic.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.ammusic.platform.WindowStyle
import kotlin.math.PI

object AmMotion {
    val reduced: Boolean = !WindowStyle.animationsEnabled

    val Out = CubicBezierEasing(0f, 0f, 0.58f, 1f)
    val InOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    val In = CubicBezierEasing(0.42f, 0f, 1f, 1f)

    const val Hover = 120
    const val Quick = 180
    const val Medium = 320
    const val Slow = 500

    fun stiffness(response: Float): Float {
        val omega = 2f * PI.toFloat() / response
        return omega * omega
    }

    fun <T> enter(duration: Int = Medium, delay: Int = 0): FiniteAnimationSpec<T> =
        if (delay == 0) spring(dampingRatio = 1f, stiffness = stiffness(duration * 0.0008f)) else tween(duration, delay, Out)

    fun <T> exit(duration: Int = Quick): FiniteAnimationSpec<T> = tween(duration, easing = In)

    fun <T> hover(): FiniteAnimationSpec<T> = tween(Hover, easing = Out)

    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1500f)

    fun <T> release(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = stiffness(0.3f))

    fun <T> settle(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = stiffness(0.32f))

    fun <T> bounce(): AnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.72f, stiffness = stiffness(0.34f))

    fun shift(density: Density, distance: Int): Int = if (reduced) 0 else with(density) { distance.dp.roundToPx() }

    fun screenEnter(density: Density, deeper: Boolean?): EnterTransition {
        val fade = fadeIn(enter(240, delay = 70))
        if (deeper == null || reduced) return fade
        val distance = shift(density, 22)
        return fade + slideInHorizontally(enter(Slow)) { if (deeper) distance else -distance }
    }

    fun screenExit(): ExitTransition = fadeOut(exit(90))

    fun overlayEnter(origin: TransformOrigin = TransformOrigin(0.5f, 0f)): EnterTransition =
        if (reduced) fadeIn(enter(Quick)) else fadeIn(enter(Quick)) + scaleIn(enter(260), initialScale = 0.96f, transformOrigin = origin)

    fun overlayExit(origin: TransformOrigin = TransformOrigin(0.5f, 0f)): ExitTransition =
        if (reduced) fadeOut(exit(100)) else fadeOut(exit(110)) + scaleOut(exit(140), targetScale = 0.98f, transformOrigin = origin)

    fun playerEnter(): EnterTransition =
        if (reduced) fadeIn(enter(Quick)) else fadeIn(enter(220)) + scaleIn(enter(Slow), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 0f))

    fun playerExit(): ExitTransition =
        if (reduced) fadeOut(exit(120)) else fadeOut(exit(180)) + scaleOut(exit(220), targetScale = 0.97f, transformOrigin = TransformOrigin(0.5f, 0f))

    fun trackEnter(density: Density, forward: Boolean, distance: Int, delay: Int = 60): EnterTransition {
        val offset = shift(density, distance)
        return fadeIn(enter(Medium, delay)) + slideInHorizontally(enter(Slow, delay)) { if (forward) offset else -offset }
    }

    fun trackExit(density: Density, forward: Boolean, distance: Int, fade: Int = 140): ExitTransition {
        val offset = shift(density, distance)
        return fadeOut(exit(fade)) + slideOutHorizontally(exit(fade + 60)) { if (forward) -offset else offset }
    }

    fun rise(density: Density, distance: Int = 8): EnterTransition =
        fadeIn(enter(Medium, delay = 40)) + slideInVertically(enter(Slow)) { shift(density, distance) }
}
