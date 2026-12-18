package app.streamsave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.Backdrop

/**
 * Lightweight 0.1ms GPU edge fade protecting status bar and floating bottom bar legibility
 * without burning 6 offscreen full-screen blur passes every frame.
 */
@Composable
fun ProgressiveEdgeBlur(
    @Suppress("UNUSED_PARAMETER") backdrop: Backdrop,
    top: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.background(
            Brush.verticalGradient(
                if (top) {
                    listOf(
                        color.copy(alpha = 0.94f),
                        color.copy(alpha = 0.55f),
                        Color.Transparent,
                    )
                } else {
                    listOf(
                        Color.Transparent,
                        color.copy(alpha = 0.52f),
                        color.copy(alpha = 0.92f),
                    )
                },
            ),
        ),
    )
}
