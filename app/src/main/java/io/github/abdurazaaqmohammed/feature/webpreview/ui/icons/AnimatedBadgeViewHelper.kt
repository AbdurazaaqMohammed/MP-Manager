package io.github.abdurazaaqmohammed.feature.webpreview.ui.icons

import android.view.View
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import io.github.abdurazaaqmohammed.MPManager.R

/**
 * Interop bridge for binding Jetpack Compose icons inside Android XML layouts
 * and RecyclerView ViewHolders without recreating compositions on scroll/rebind.
 */
object AnimatedBadgeViewHelper {

    private data class IconUiState(
        val kind: IconKind,
        val sizeDp: Int,
        val animated: Boolean,
        val contentDescription: String?
    )

    private enum class IconKind {
        GLOBE_ONLY,
        GLOBE_QUESTION,
        BROWSER
    }

    @JvmStatic
    @JvmOverloads
    fun bindGlobeOnlyIcon(
        composeView: ComposeView?,
        sizeDp: Int = 28,
        contentDescription: String? = null
    ) {
        bindInternal(
            composeView = composeView,
            state = IconUiState(
                kind = IconKind.GLOBE_ONLY,
                sizeDp = sizeDp,
                animated = false,
                contentDescription = contentDescription
            )
        )
    }

    @JvmStatic
    @JvmOverloads
    fun bindGlobeQuestionIcon(
        composeView: ComposeView?,
        sizeDp: Int = 28,
        animated: Boolean = true,
        contentDescription: String? = null
    ) {
        bindInternal(
            composeView = composeView,
            state = IconUiState(
                kind = IconKind.GLOBE_QUESTION,
                sizeDp = sizeDp,
                animated = animated,
                contentDescription = contentDescription
            )
        )
    }

    @JvmStatic
    @JvmOverloads
    fun bindBrowserIcon(
        composeView: ComposeView?,
        sizeDp: Int = 20,
        animated: Boolean = true,
        contentDescription: String? = null
    ) {
        bindInternal(
            composeView = composeView,
            state = IconUiState(
                kind = IconKind.BROWSER,
                sizeDp = sizeDp,
                animated = animated,
                contentDescription = contentDescription
            )
        )
    }

    @JvmStatic
    fun clearIcon(composeView: ComposeView?) {
        if (composeView == null) return
        @Suppress("UNCHECKED_CAST")
        val existingState = composeView.getTag(R.id.tag_wp_compose_icon_state) as? MutableState<IconUiState>
        if (existingState != null) {
            existingState.value = existingState.value.copy(animated = false)
        }
        composeView.visibility = View.GONE
    }

    private fun bindInternal(composeView: ComposeView?, state: IconUiState) {
        if (composeView == null) return
        val wasHidden = composeView.visibility != View.VISIBLE
        composeView.isClickable = false
        composeView.isFocusable = false
        composeView.visibility = View.VISIBLE
        if (wasHidden) {
            composeView.requestLayout()
        }

        @Suppress("UNCHECKED_CAST")
        val existingState = composeView.getTag(R.id.tag_wp_compose_icon_state) as? MutableState<IconUiState>
        if (existingState != null) {
            existingState.value = state
            return
        }

        val stateHolder = mutableStateOf(state)
        composeView.setTag(R.id.tag_wp_compose_icon_state, stateHolder)
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            val current = stateHolder.value
            when (current.kind) {
                IconKind.GLOBE_ONLY -> GlobeOnlyIcon(
                    size = current.sizeDp.dp,
                    tint = androidx.compose.ui.graphics.Color(
                        com.google.android.material.color.MaterialColors.getColor(
                            composeView,
                            com.google.android.material.R.attr.colorPrimary,
                            0xFFA8C7FA.toInt()
                        )
                    ),
                    contentDescription = current.contentDescription
                )
                IconKind.GLOBE_QUESTION -> GlobeQuestionMarkIcon(
                    size = current.sizeDp.dp,
                    enabled = current.animated,
                    contentDescription = current.contentDescription
                )
                IconKind.BROWSER -> BrowserAnimatedIcon(
                    size = current.sizeDp.dp,
                    enabled = current.animated,
                    contentDescription = current.contentDescription
                )
            }
        }
    }
}
