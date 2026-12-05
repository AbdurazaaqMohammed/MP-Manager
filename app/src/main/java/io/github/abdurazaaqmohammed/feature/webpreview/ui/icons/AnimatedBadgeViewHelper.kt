package io.github.abdurazaaqmohammed.feature.webpreview.ui.icons

import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import androidx.core.widget.ImageViewCompat
import com.google.android.material.color.MaterialColors
import io.github.abdurazaaqmohammed.MPManager.R

/**
 * Binds the Web Preview Studio badge icons onto plain ImageView instances.
 *
 * These used to be Jetpack Compose views, but the single Compose dependency was
 * the source of a Huorong false positive and the icons are all static, so they
 * are now regular vector drawables shown in an ImageView.
 */
object AnimatedBadgeViewHelper {

    @JvmStatic
    @JvmOverloads
    fun bindGlobeOnlyIcon(
        iconView: ImageView?,
        sizeDp: Int = 28,
        contentDescription: String? = null
    ) {
        bind(iconView, R.drawable.ic_globe_transparent_interior, sizeDp, contentDescription)
    }

    @JvmStatic
    @JvmOverloads
    fun bindGlobeQuestionIcon(
        iconView: ImageView?,
        sizeDp: Int = 28,
        animated: Boolean = true,
        contentDescription: String? = null
    ) {
        bind(iconView, R.drawable.ic_globe_question_base, sizeDp, contentDescription)
    }

    @JvmStatic
    @JvmOverloads
    fun bindBrowserIcon(
        iconView: ImageView?,
        sizeDp: Int = 20,
        animated: Boolean = true,
        contentDescription: String? = null
    ) {
        bind(iconView, R.drawable.ic_browser_animated, sizeDp, contentDescription)
    }

    @JvmStatic
    fun clearIcon(iconView: ImageView?) {
        iconView?.visibility = View.GONE
    }

    private fun bind(
        iconView: ImageView?,
        drawableRes: Int,
        sizeDp: Int,
        contentDescription: String?
    ) {
        if (iconView == null) return
        iconView.isClickable = false
        iconView.isFocusable = false
        iconView.visibility = View.VISIBLE
        iconView.scaleType = ImageView.ScaleType.FIT_CENTER
        iconView.setImageResource(drawableRes)
        val color = MaterialColors.getColor(
            iconView,
            com.google.android.material.R.attr.colorPrimary,
            0xFFA8C7FA.toInt()
        )
        ImageViewCompat.setImageTintList(iconView, ColorStateList.valueOf(color))
        iconView.contentDescription = contentDescription
        iconView.importantForAccessibility = if (contentDescription == null) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        val density = iconView.resources.displayMetrics.density
        val px = (sizeDp * density).toInt()
        if (iconView.layoutParams.width != px || iconView.layoutParams.height != px) {
            iconView.layoutParams.width = px
            iconView.layoutParams.height = px
            iconView.requestLayout()
        }
    }
}
