package io.github.abdurazaaqmohammed.feature.webpreview.ui.icons

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.abdurazaaqmohammed.MPManager.R
import kotlin.math.min

private const val QUESTION_MARK_CYCLE_MS = 1400
private const val BROWSER_CYCLE_MS = 1800

// Proportions derived directly from the 512x512 SVG assets:
// - Badge circle center in globe_question_mark.svg is (337, 337) -> (0.6582, 0.6582)
// - Question mark glyph inside badge spans height 159 / 449 -> 0.354 of full icon size
// - Glyph visual center inside question_mark_glyph.svg is (0.486, 0.522)
private const val QUESTION_GLYPH_SCALE_RATIO = 0.354f
private const val QUESTION_GLYPH_OFFSET_X_RATIO = 0.486f
private const val QUESTION_GLYPH_OFFSET_Y_RATIO = 0.473f

/**
 * Plain transparent-interior globe icon matching globe_transparent_interior_1d027d18.svg
 * with its exact #8B7CFF -> #5B55D9 linear gradient and stroke geometry (works on API 23+).
 */
@Composable
fun GlobeOnlyIcon(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color? = null,
    contentDescription: String? = null
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    val view = LocalView.current
    val resolvedColor = remember(tint, view) {
        tint ?: Color(
            com.google.android.material.color.MaterialColors.getColor(
                view,
                com.google.android.material.R.attr.colorPrimary,
                0xFFA8C7FA.toInt()
            )
        )
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val s = min(this.size.width, this.size.height) / 512f
        val offsetX = (this.size.width - 512f * s) * 0.5f
        val offsetY = (this.size.height - 512f * s) * 0.5f
        fun p(x: Float, y: Float) = Offset(offsetX + x * s, offsetY + y * s)

        val strokeBrush = Brush.linearGradient(colors = listOf(resolvedColor, resolvedColor))

        // Outer globe outline: no fill, fully transparent inside
        drawCircle(
            brush = strokeBrush,
            radius = 190f * s,
            center = p(256f, 256f),
            style = Stroke(width = 18f * s)
        )

        // Equator
        drawLine(
            brush = strokeBrush,
            start = p(66f, 256f),
            end = p(446f, 256f),
            strokeWidth = 13f * s,
            cap = StrokeCap.Round
        )

        // Meridians
        val leftMeridian = Path().apply {
            moveTo(offsetX + 256f * s, offsetY + 66f * s)
            cubicTo(
                offsetX + 206f * s, offsetY + 116f * s,
                offsetX + 178f * s, offsetY + 184f * s,
                offsetX + 178f * s, offsetY + 256f * s
            )
            cubicTo(
                offsetX + 178f * s, offsetY + 328f * s,
                offsetX + 206f * s, offsetY + 396f * s,
                offsetX + 256f * s, offsetY + 446f * s
            )
        }
        drawPath(
            path = leftMeridian,
            brush = strokeBrush,
            style = Stroke(width = 13f * s, cap = StrokeCap.Round)
        )

        val rightMeridian = Path().apply {
            moveTo(offsetX + 256f * s, offsetY + 66f * s)
            cubicTo(
                offsetX + 306f * s, offsetY + 116f * s,
                offsetX + 334f * s, offsetY + 184f * s,
                offsetX + 334f * s, offsetY + 256f * s
            )
            cubicTo(
                offsetX + 334f * s, offsetY + 328f * s,
                offsetX + 306f * s, offsetY + 396f * s,
                offsetX + 256f * s, offsetY + 446f * s
            )
        }
        drawPath(
            path = rightMeridian,
            brush = strokeBrush,
            style = Stroke(width = 13f * s, cap = StrokeCap.Round)
        )

        // Latitude lines
        val upperLat = Path().apply {
            moveTo(offsetX + 103f * s, offsetY + 164f * s)
            cubicTo(
                offsetX + 145f * s, offsetY + 190f * s,
                offsetX + 198f * s, offsetY + 204f * s,
                offsetX + 256f * s, offsetY + 204f * s
            )
            cubicTo(
                offsetX + 314f * s, offsetY + 204f * s,
                offsetX + 367f * s, offsetY + 190f * s,
                offsetX + 409f * s, offsetY + 164f * s
            )
        }
        drawPath(
            path = upperLat,
            brush = strokeBrush,
            style = Stroke(width = 12f * s, cap = StrokeCap.Round)
        )

        val lowerLat = Path().apply {
            moveTo(offsetX + 103f * s, offsetY + 348f * s)
            cubicTo(
                offsetX + 145f * s, offsetY + 322f * s,
                offsetX + 198f * s, offsetY + 308f * s,
                offsetX + 256f * s, offsetY + 308f * s
            )
            cubicTo(
                offsetX + 314f * s, offsetY + 308f * s,
                offsetX + 367f * s, offsetY + 322f * s,
                offsetX + 409f * s, offsetY + 348f * s
            )
        }
        drawPath(
            path = lowerLat,
            brush = strokeBrush,
            style = Stroke(width = 12f * s, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun StaticGlobeBase(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color? = null,
    contentDescription: String? = null
) {
    Image(
        painter = painterResource(id = R.drawable.ic_globe_question_base),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = tint?.let { ColorFilter.tint(it) },
        modifier = modifier.size(size)
    )
}

@Composable
fun AnimatedQuestionMark(
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
    enabled: Boolean = true,
    translationRangeDp: Dp = 3.dp,
    tint: Color? = null,
    contentDescription: String? = null
) {
    val isActive = rememberAnimationActive(enabled = enabled)
    val density = LocalDensity.current
    val maxTranslationPx = with(density) { translationRangeDp.toPx() }

    if (isActive) {
        val transition = rememberInfiniteTransition(label = "question_mark_motion")
        val animSpec = remember {
            infiniteRepeatable<Float>(
                animation = tween(
                    durationMillis = QUESTION_MARK_CYCLE_MS,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            )
        }
        val rotation = transition.animateFloat(
            initialValue = -4f,
            targetValue = 4f,
            animationSpec = animSpec,
            label = "question_rotation"
        )
        val scale = transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.06f,
            animationSpec = animSpec,
            label = "question_scale"
        )
        val translationY = transition.animateFloat(
            initialValue = -maxTranslationPx,
            targetValue = maxTranslationPx,
            animationSpec = animSpec,
            label = "question_translation_y"
        )

        Image(
            painter = painterResource(id = R.drawable.ic_question_mark_glyph),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    rotationZ = rotation.value
                    scaleX = scale.value
                    scaleY = scale.value
                    this.translationY = translationY.value
                    alpha = 1.0f
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.ic_question_mark_glyph),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun GlobeQuestionMarkIcon(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    enabled: Boolean = true,
    tint: Color? = null,
    contentDescription: String? = null
) {
    val glyphSize = size * QUESTION_GLYPH_SCALE_RATIO
    val glyphOffsetX = size * QUESTION_GLYPH_OFFSET_X_RATIO
    val glyphOffsetY = size * QUESTION_GLYPH_OFFSET_Y_RATIO
    val proportionalScale = (size / 64.dp).coerceIn(0.35f, 1.0f)
    val translationRange = 3.dp * proportionalScale

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier.size(size),
            contentAlignment = Alignment.TopStart
        ) {
            StaticGlobeBase(
                size = size,
                tint = tint,
                contentDescription = contentDescription
            )
            AnimatedQuestionMark(
                size = glyphSize,
                enabled = enabled,
                translationRangeDp = translationRange,
                tint = tint,
                contentDescription = null,
                modifier = Modifier.offset(x = glyphOffsetX, y = glyphOffsetY)
            )
        }
    }
}

@Composable
fun BrowserAnimatedIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    enabled: Boolean = true,
    tint: Color? = null,
    contentDescription: String? = null
) {
    val isActive = rememberAnimationActive(enabled = enabled)

    if (isActive) {
        val transition = rememberInfiniteTransition(label = "browser_icon_motion")
        val animSpec = remember {
            infiniteRepeatable<Float>(
                animation = tween(
                    durationMillis = BROWSER_CYCLE_MS,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            )
        }
        val scale = transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = animSpec,
            label = "browser_scale"
        )
        val alphaState = transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.0f,
            animationSpec = animSpec,
            label = "browser_alpha"
        )

        Image(
            painter = painterResource(id = R.drawable.ic_browser_animated),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    alpha = alphaState.value
                    rotationZ = 0f
                    translationX = 0f
                    translationY = 0f
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.ic_browser_animated),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = modifier.size(size)
        )
    }
}

@Composable
private fun rememberAnimationActive(enabled: Boolean): Boolean {
    if (!enabled) return false
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var isViewVisible by remember(view) {
        mutableStateOf(view.isAttachedToWindow && view.windowVisibility == View.VISIBLE)
    }
    var animatorsEnabled by remember(context) {
        mutableStateOf(areSystemAnimatorsEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isLifecycleStarted) {
                animatorsEnabled = areSystemAnimatorsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(view) {
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                isViewVisible = v.windowVisibility == View.VISIBLE
            }

            override fun onViewDetachedFromWindow(v: View) {
                isViewVisible = false
            }
        }
        view.addOnAttachStateChangeListener(listener)
        isViewVisible = view.isAttachedToWindow && view.windowVisibility == View.VISIBLE
        onDispose {
            view.removeOnAttachStateChangeListener(listener)
        }
    }

    return enabled && animatorsEnabled && isLifecycleStarted && isViewVisible
}

private fun areSystemAnimatorsEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
        return false
    }
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        ) > 0f
    } catch (_: Exception) {
        true
    }
}
