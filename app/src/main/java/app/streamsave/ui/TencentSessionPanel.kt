package app.streamsave.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassIconBadge
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.GlyphTone
import app.streamsave.ui.glass.GroupedCard
import app.streamsave.ui.glass.LiquidBadge
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LocalGlassPalette
import kotlinx.coroutines.launch

@Composable
fun TencentSessionPanel(model: MainViewModel, login: () -> Unit) {
    val palette = LocalGlassPalette.current
    val session by model.graph.tencentSession.state.collectAsState()
    val scope = rememberCoroutineScope()
    var clearing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val (badgeText, badgeDot) = when {
        session.expired -> "会话已失效" to palette.destructive
        session.verified -> "已验证" to palette.success
        session.enabled -> "已保留会话" to palette.primary
        else -> "未登录" to palette.onSurfaceTertiary
    }

    GroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassIconBadge(
                    icon = Icons.Rounded.VerifiedUser,
                    tint = badgeDot,
                    glyphTone = if (session.expired) null else GlyphTone.CONNECTION,
                    respectFilledPreference = true,
                )
                GlassText("腾讯网页登录", style = GlassTypography.headline, color = palette.onSurface)
            }
            LiquidBadge(text = badgeText, dotColor = badgeDot)
        }
        if (session.expired) {
            Caption("会话已失效，请重新登录")
        }
        LiquidButton(
            text = if (session.enabled) "重新打开登录页" else "登录腾讯元宝",
            onClick = login,
            modifier = Modifier.fillMaxWidth(),
            style = if (session.enabled && !session.expired) GlassButtonStyle.SECONDARY else GlassButtonStyle.PRIMARY,
            icon = Icons.AutoMirrored.Rounded.Login,
            enabled = !clearing,
            minHeight = 46.dp,
        )
        LiquidButton(
            text = if (clearing) "正在清除…" else "清除本机网页登录",
            onClick = {
                clearing = true
                scope.launch {
                    try {
                        model.graph.tencentSession.clear()
                        message = "已清除本应用的网页登录信息"
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        message = "未能清除网页登录，请更新系统网页组件后重试"
                    } finally {
                        clearing = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            style = GlassButtonStyle.SECONDARY,
            icon = Icons.Rounded.DeleteSweep,
            enabled = !clearing,
            minHeight = 44.dp,
        )
        AnimatedVisibility(
            visible = message.isNotBlank(),
            enter = fadeIn(tween(240, easing = LiquidGlassEasings.Reveal)) + expandVertically(),
            exit = fadeOut(tween(150, easing = LiquidGlassEasings.OutQuint)) + shrinkVertically(),
        ) {
            Caption(message)
        }
    }
}
