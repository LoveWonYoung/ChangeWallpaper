package com.example.changewallpaper

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.changewallpaper.ui.theme.LocalNeumorphicColors
import com.example.changewallpaper.ui.theme.NeumorphicButton
import com.example.changewallpaper.ui.theme.neumorphicRaised

@Composable
internal fun DesktopProtectionCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var granted by remember { mutableStateOf(DesktopWallpaperGuard.hasUsageAccess(context)) }
    var settingsError by remember { mutableStateOf("") }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = DesktopWallpaperGuard.hasUsageAccess(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val neu = LocalNeumorphicColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .neumorphicRaised(
                cornerRadius = 24.dp,
                elevation = 6.dp,
                blurRadius = 14.dp,
                surfaceColor = if (!enabled || granted) neu.surface else MaterialTheme.colorScheme.secondaryContainer
            )
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(width = 4.dp, height = 16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    when {
                        !enabled -> "桌面保护 · 已关闭"
                        granted -> "桌面保护 · 已授权"
                        else -> "桌面保护 · 需要授权"
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            Text(
                when {
                    !enabled -> "关闭后不检查当前前台应用，自动和手动更换均可直接执行。"
                    granted -> "游戏、其他应用、锁屏或无法确认桌面时均跳过更换，自动任务在下个检查周期再尝试。"
                    else -> "请开启“使用情况访问权限”，用于在本机判断当前是否为桌面。未授权时不会更换壁纸。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (enabled) {
                Text(
                    "应用内手动更换同样受此限制。请返回桌面等待自动更换，或使用桌面快捷方式。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NeumorphicButton(
                    onClick = {
                        settingsError = ""
                        val opened = runCatching {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                                data = "package:${context.packageName}".toUri()
                            })
                        }.isSuccess || runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }.isSuccess
                        if (!opened) settingsError = "请在系统设置中搜索“使用情况访问权限”，并允许自动壁纸。"
                    }
                ) { Text(if (granted) "管理使用情况权限" else "去授权") }
            }
            if (enabled && settingsError.isNotBlank()) Text(settingsError, style = MaterialTheme.typography.bodySmall)
        }
    }
}
