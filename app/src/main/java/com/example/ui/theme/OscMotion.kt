package com.example.ui.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Provides the device's reduced-motion preference across all transitions and micro-interactions.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Shared element keys linking controls and containers across INPUT, RESULTS, HISTORY,
 * and OSC MK6 / MS / SFC mode transitions inside the root SharedTransitionLayout.
 */
object OscSharedKeys {
    const val BRAND_ORB = "shared_brand_orb"
    const val HEADER_TITLE = "shared_header_title"
    const val PRIMARY_ORB = "shared_primary_orb"
    const val HISTORY_ORB = "shared_history_btn"
    const val NAV_BACK_PILL = "shared_nav_back"
    const val HERO_CARD = "shared_hero_card"
    const val SECONDARY_CARD = "shared_secondary_card"
    const val MODE_CAPSULE = "shared_mode_capsule"
}

/**
 * Centralized iOS 26 Liquid Glass motion curves, springs, and coordinated transition presets.
 */
object OscMotion {

    fun screenSlideSpring(): FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = 0.88f,
        stiffness = 360f
    )

    fun screenScaleSpring(): FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 360f
    )

    fun sheetSlideSpring(): FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    fun sheetScaleSpring(): FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 400f
    )

    fun layoutSizeSpring(): FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = 0.86f,
        stiffness = 420f
    )

    fun microSpring(): FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.74f,
        stiffness = 480f
    )

    fun colorTween(durationMs: Int = 220): FiniteAnimationSpec<Color> = tween(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )

    fun dpSpring(): FiniteAnimationSpec<Dp> = spring(
        dampingRatio = 0.82f,
        stiffness = 420f
    )

    @OptIn(ExperimentalSharedTransitionApi::class)
    fun boundsTransform(reducedMotion: Boolean): BoundsTransform = BoundsTransform { _, _ ->
        if (reducedMotion) {
            tween(durationMillis = 90, easing = FastOutSlowInEasing)
        } else {
            spring(dampingRatio = 0.84f, stiffness = 360f)
        }
    }

    /**
     * Fluid directional navigation transition paired with SharedTransitionLayout.
     * Supporting chrome glides smoothly while shared cards & orbs physically morph bounds.
     */
    fun screenTransition(forward: Boolean, reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return ContentTransform(
                targetContentEnter = fadeIn(tween(110)),
                initialContentExit = fadeOut(tween(90)),
                sizeTransform = SizeTransform(clip = false)
            )
        }

        val enter = slideInHorizontally(
            animationSpec = screenSlideSpring()
        ) { fullWidth ->
            if (forward) (fullWidth * 0.14f).toInt() else -(fullWidth * 0.14f).toInt()
        } + fadeIn(
            animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.975f,
            animationSpec = screenScaleSpring()
        )

        val exit = slideOutHorizontally(
            animationSpec = screenSlideSpring()
        ) { fullWidth ->
            if (forward) -(fullWidth * 0.10f).toInt() else (fullWidth * 0.10f).toInt()
        } + fadeOut(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 0.98f,
            animationSpec = screenScaleSpring()
        )

        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Coordinated mode-switch transformation across OSC MK6, OSC MS, and OSC SFC.
     * Pairs subtle directional depth glide with smooth spring size interpolation inside cards.
     */
    fun modeSwitchTransition(forward: Boolean, reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return ContentTransform(
                targetContentEnter = fadeIn(tween(90)),
                initialContentExit = fadeOut(tween(75)),
                sizeTransform = SizeTransform(clip = false)
            )
        }

        val enter = slideInHorizontally(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 400f)
        ) { fullWidth ->
            if (forward) (fullWidth * 0.06f).toInt() else -(fullWidth * 0.06f).toInt()
        } + fadeIn(
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.985f,
            animationSpec = sheetScaleSpring()
        )

        val exit = slideOutHorizontally(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 400f)
        ) { fullWidth ->
            if (forward) -(fullWidth * 0.05f).toInt() else (fullWidth * 0.05f).toInt()
        } + fadeOut(
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
        )

        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false) { _, _ -> layoutSizeSpring() }
        )
    }

    /**
     * Smooth coordinated fade + depth crossfade for inner mode / state panels.
     */
    fun panelCrossfade(reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return ContentTransform(
                targetContentEnter = fadeIn(tween(90)),
                initialContentExit = fadeOut(tween(70)),
                sizeTransform = SizeTransform(clip = false)
            )
        }

        val enter = fadeIn(tween(210, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.97f, animationSpec = sheetScaleSpring())
        val exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.98f, animationSpec = sheetScaleSpring())
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Dynamic-height panel crossfade with spring size interpolation to eliminate layout jumps
     * when cards switch between empty and populated states or between different matrices.
     */
    fun panelCrossfadeWithSize(reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return ContentTransform(
                targetContentEnter = fadeIn(tween(90)),
                initialContentExit = fadeOut(tween(70)),
                sizeTransform = SizeTransform(clip = false)
            )
        }

        val enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.975f, animationSpec = sheetScaleSpring())
        val exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.98f, animationSpec = sheetScaleSpring())
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false) { _, _ -> layoutSizeSpring() }
        )
    }

    /**
     * Subtle crisp rolling tick for live numeric readouts, metrics, and button label confirmation states.
     */
    fun numericTickTransition(reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return ContentTransform(
                targetContentEnter = fadeIn(tween(75)),
                initialContentExit = fadeOut(tween(65)),
                sizeTransform = SizeTransform(clip = false)
            )
        }
        val enter = slideInVertically(
            initialOffsetY = { (it * 0.28f).toInt() },
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 460f)
        ) + fadeIn(tween(170, easing = FastOutSlowInEasing))
        val exit = slideOutVertically(
            targetOffsetY = { -(it * 0.24f).toInt() },
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f)
        ) + fadeOut(tween(120, easing = FastOutSlowInEasing))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun floatingMenuEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(90))
        return fadeIn(tween(200, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.94f, animationSpec = sheetScaleSpring()) +
            slideInVertically(
                initialOffsetY = { -(it * 0.12f).toInt() },
                animationSpec = sheetSlideSpring()
            )
    }

    fun floatingMenuExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(75))
        return fadeOut(tween(150, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.95f, animationSpec = sheetScaleSpring()) +
            slideOutVertically(
                targetOffsetY = { -(it * 0.08f).toInt() },
                animationSpec = sheetSlideSpring()
            )
    }

    fun keypadEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(100))
        return slideInVertically(
            initialOffsetY = { (it * 0.65f).toInt() },
            animationSpec = sheetSlideSpring()
        ) + expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = layoutSizeSpring()
        ) + fadeIn(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        )
    }

    fun keypadExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(90))
        return slideOutVertically(
            targetOffsetY = { (it * 0.65f).toInt() },
            animationSpec = sheetSlideSpring()
        ) + shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = layoutSizeSpring()
        ) + fadeOut(
            animationSpec = tween(170, easing = FastOutSlowInEasing)
        )
    }

    fun drawerScrimEnter(reducedMotion: Boolean): EnterTransition =
        fadeIn(tween(if (reducedMotion) 90 else 230, easing = FastOutSlowInEasing))

    fun drawerScrimExit(reducedMotion: Boolean): ExitTransition =
        fadeOut(tween(if (reducedMotion) 80 else 190, easing = FastOutSlowInEasing))

    fun drawerSheetEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(100))
        return slideInVertically(
            initialOffsetY = { (it * 0.85f).toInt() },
            animationSpec = sheetSlideSpring()
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec = sheetScaleSpring()
        ) + fadeIn(
            animationSpec = tween(230, easing = FastOutSlowInEasing)
        )
    }

    fun drawerSheetExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(90))
        return slideOutVertically(
            targetOffsetY = { (it * 0.85f).toInt() },
            animationSpec = sheetSlideSpring()
        ) + scaleOut(
            targetScale = 0.97f,
            animationSpec = sheetScaleSpring()
        ) + fadeOut(
            animationSpec = tween(180, easing = FastOutSlowInEasing)
        )
    }

    fun sectionExpandEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(90))
        return expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = layoutSizeSpring()
        ) + fadeIn(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        )
    }

    fun sectionExpandExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(75))
        return shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = layoutSizeSpring()
        ) + fadeOut(
            animationSpec = tween(160, easing = FastOutSlowInEasing)
        )
    }

    fun horizontalExpandEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(90))
        return expandHorizontally(
            expandFrom = Alignment.Start,
            animationSpec = layoutSizeSpring()
        ) + fadeIn(
            animationSpec = tween(210, easing = FastOutSlowInEasing)
        )
    }

    fun horizontalExpandExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(75))
        return shrinkHorizontally(
            shrinkTowards = Alignment.Start,
            animationSpec = layoutSizeSpring()
        ) + fadeOut(
            animationSpec = tween(150, easing = FastOutSlowInEasing)
        )
    }

    fun badgeEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(tween(80))
        return scaleIn(
            initialScale = 0.65f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f)
        ) + fadeIn(tween(170))
    }

    fun badgeExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(tween(70))
        return scaleOut(
            targetScale = 0.65f,
            animationSpec = tween(140)
        ) + fadeOut(tween(140))
    }
}

fun Modifier.oscAnimateContentSize(reducedMotion: Boolean): Modifier {
    return if (reducedMotion) {
        this
    } else {
        this.animateContentSize(animationSpec = OscMotion.layoutSizeSpring())
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.oscSharedBounds(
    key: Any,
    sharedScope: SharedTransitionScope?,
    visibilityScope: AnimatedVisibilityScope?,
    clipShape: Shape? = null,
    zIndexInOverlay: Float = 0f,
    useScaleToBounds: Boolean = false,
    useCropScaleToBounds: Boolean = false
): Modifier {
    if (sharedScope == null || visibilityScope == null) return this
    val reducedMotion = LocalReducedMotion.current
    val boundsTransform = remember(reducedMotion) { OscMotion.boundsTransform(reducedMotion) }
    return with(sharedScope) {
        val state = rememberSharedContentState(key = key)
        val resizeMode = when {
            useCropScaleToBounds -> SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.Crop, Alignment.TopCenter)
            useScaleToBounds -> SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.Fit, Alignment.Center)
            else -> SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.FillBounds, Alignment.Center)
        }
        if (clipShape != null) {
            this@oscSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = visibilityScope,
                enter = fadeIn(tween(if (reducedMotion) 80 else 210, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(if (reducedMotion) 70 else 160, easing = FastOutSlowInEasing)),
                boundsTransform = boundsTransform,
                resizeMode = resizeMode,
                zIndexInOverlay = zIndexInOverlay,
                clipInOverlayDuringTransition = OverlayClip(clipShape)
            )
        } else {
            this@oscSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = visibilityScope,
                enter = fadeIn(tween(if (reducedMotion) 80 else 210, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(if (reducedMotion) 70 else 160, easing = FastOutSlowInEasing)),
                boundsTransform = boundsTransform,
                resizeMode = resizeMode,
                zIndexInOverlay = zIndexInOverlay
            )
        }
    }
}
