package app.streamsave.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.streamsave.ui.glass.DockDestination
import app.streamsave.ui.glass.LiquidBottomBar
import com.kyant.backdrop.Backdrop

private val destinations = listOf(
    DockDestination("首页", Icons.Rounded.Home),
    DockDestination("历史", Icons.Rounded.History),
    DockDestination("设置", Icons.Rounded.Settings),
)

@Composable
fun GlassNavigation(
    selected: Int,
    select: (Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    LiquidBottomBar(
        destinations = destinations,
        selectedIndex = selected,
        onSelect = select,
        backdrop = backdrop,
        modifier = modifier,
    )
}
