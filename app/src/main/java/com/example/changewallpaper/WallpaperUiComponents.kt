package com.example.changewallpaper

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.changewallpaper.ui.theme.NeumorphicButton
import com.example.changewallpaper.ui.theme.NeumorphicChip
import com.example.changewallpaper.ui.theme.NeumorphicPrimaryButton
import com.example.changewallpaper.ui.theme.neumorphicInset
import com.example.changewallpaper.ui.theme.neumorphicRaised
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun GalleryImage(model: Any?, description: String?, modifier: Modifier = Modifier) {
    var retry by remember(model) { mutableIntStateOf(0) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        key(model, retry) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(model).crossfade(true).build(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) } },
                error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TextButton({ retry++ }) { Text("重试", style = MaterialTheme.typography.labelSmall) } } }
            )
        }
    }
}

private data class PreviewBitmap(val bitmap: Bitmap? = null, val error: String? = null)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WallpaperPreview(
    name: String,
    model: String,
    focusKey: String = model,
    settings: AppSettings,
    workStatus: WorkStatus,
    onDismiss: () -> Unit,
    onApply: (WallpaperTarget, CropMode, WallpaperCropFocus) -> Unit,
    downloadInProgress: Boolean = false,
    downloadMessage: String = "",
    onDownload: (() -> Unit)? = null,
    excluded: Boolean? = null,
    onToggleExcluded: (() -> Unit)? = null,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var target by rememberSaveable(model) { mutableStateOf(settings.target) }
    var crop by rememberSaveable(model) { mutableStateOf(settings.cropMode) }
    val savedFocus = remember(model, settings.cropFocuses) { settings.cropFocusFor(focusKey) }
    var homeFocusX by rememberSaveable(model) { mutableFloatStateOf(savedFocus.home.x) }
    var homeFocusY by rememberSaveable(model) { mutableFloatStateOf(savedFocus.home.y) }
    var lockFocusX by rememberSaveable(model) { mutableFloatStateOf(savedFocus.lock.x) }
    var lockFocusY by rememberSaveable(model) { mutableFloatStateOf(savedFocus.lock.y) }
    var focusTarget by rememberSaveable(model) { mutableStateOf(WallpaperTarget.HOME) }
    val activeFocusTarget = when (target) {
        WallpaperTarget.HOME -> WallpaperTarget.HOME
        WallpaperTarget.LOCK -> WallpaperTarget.LOCK
        WallpaperTarget.BOTH -> focusTarget
    }
    val activeFocus = if (activeFocusTarget == WallpaperTarget.LOCK) {
        CropFocus(lockFocusX, lockFocusY)
    } else {
        CropFocus(homeFocusX, homeFocusY)
    }
    var retry by remember(model) { mutableIntStateOf(0) }
    val configuration = LocalConfiguration.current
    val targetSize = remember(context, configuration.screenWidthDp, configuration.screenHeightDp) {
        val fullSize = WallpaperRenderer.resolveTargetSize(context)
        val scale = minOf(1f, 720f / fullSize.width, 1_600f / fullSize.height)
        WallpaperRenderer.TargetSize(
            width = (fullSize.width * scale).toInt().coerceAtLeast(1),
            height = (fullSize.height * scale).toInt().coerceAtLeast(1)
        )
    }
    // Keep the real screen ratio and renderer while limiting drag-preview allocations.
    val source by produceState(PreviewBitmap(), model, retry, targetSize) {
        value = PreviewBitmap()
        value = withContext(Dispatchers.IO) {
            try {
                val result = context.imageLoader.execute(
                    ImageRequest.Builder(context).data(model).allowHardware(false)
                        .size(targetSize.width, targetSize.height).build()
                )
                val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                if (bitmap == null) PreviewBitmap(error = "图片加载失败，请重试") else PreviewBitmap(bitmap)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                PreviewBitmap(error = "图片加载失败，请检查网络或相册权限")
            }
        }
    }
    val rendered by produceState(PreviewBitmap(), source, crop, activeFocus, targetSize) {
        value = PreviewBitmap()
        val bitmap = source.bitmap
        value = if (bitmap == null) PreviewBitmap(error = source.error) else withContext(Dispatchers.Default) {
            try {
                PreviewBitmap(WallpaperRenderer.render(bitmap, targetSize.width, targetSize.height, crop, activeFocus))
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                PreviewBitmap(error = "无法生成预览，请重试")
            }
        }
    }
    var applicationRequested by rememberSaveable(model) { mutableStateOf(false) }
    val imageContent: @Composable (Modifier) -> Unit = { modifier ->
        BoxWithConstraints(modifier.padding(8.dp), contentAlignment = Alignment.Center) {
            val bitmap = rendered.bitmap
            when {
                bitmap != null -> {
                    val previewRatio = targetSize.width.toFloat() / targetSize.height
                    val availableRatio = maxWidth.value / maxHeight.value
                    val previewModifier = if (availableRatio > previewRatio) {
                        Modifier.fillMaxHeight().aspectRatio(previewRatio)
                    } else {
                        Modifier.fillMaxWidth().aspectRatio(previewRatio)
                    }
                    Box(
                        previewModifier.pointerInput(activeFocusTarget, crop) {
                            fun updateFocus(position: Offset) {
                                val x = (position.x / size.width).coerceIn(0f, 1f)
                                val y = (position.y / size.height).coerceIn(0f, 1f)
                                if (activeFocusTarget == WallpaperTarget.LOCK) {
                                    lockFocusX = x
                                    lockFocusY = y
                                } else {
                                    homeFocusX = x
                                    homeFocusY = y
                                }
                            }
                            detectDragGestures(
                                onDragStart = ::updateFocus,
                                onDrag = { change, _ ->
                                    change.consume()
                                    updateFocus(change.position)
                                }
                            )
                        }
                    ) {
                        Image(
                            bitmap.asImageBitmap(),
                            "${cropModeLabel(crop)}效果预览",
                            Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            val center = Offset(activeFocus.x * size.width, activeFocus.y * size.height)
                            drawCircle(Color.Black.copy(alpha = 0.55f), radius = 15.dp.toPx(), center = center)
                            drawCircle(Color.White, radius = 11.dp.toPx(), center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                            drawLine(Color.White, center - Offset(17.dp.toPx(), 0f), center + Offset(17.dp.toPx(), 0f), 2.dp.toPx())
                            drawLine(Color.White, center - Offset(0f, 17.dp.toPx()), center + Offset(0f, 17.dp.toPx()), 2.dp.toPx())
                        }
                    }
                }
                rendered.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(rendered.error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    TextButton({ retry++ }) { Text("重新加载") }
                }
                else -> CircularProgressIndicator()
            }
        }
    }
    val options: @Composable () -> Unit = {
        Text("按屏幕比例预览 · ${cropModeLabel(crop)}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Text(
            if (settings.desktopProtectionEnabled) "桌面保护已开启；请返回桌面或使用桌面快捷方式更换。"
            else "桌面保护未开启；可直接从应用内更换。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("应用到", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WallpaperTarget.entries.forEach { item ->
                NeumorphicChip(
                    selected = target == item,
                    onClick = { target = item },
                    enabled = !workStatus.isRunning
                ) { Text(if (item == WallpaperTarget.BOTH) "两者" else targetLabel(item)) }
            }
        }
        if (target == WallpaperTarget.BOTH) {
            Spacer(Modifier.height(10.dp))
            Text("调整裁剪焦点", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(WallpaperTarget.HOME, WallpaperTarget.LOCK).forEach { item ->
                    NeumorphicChip(
                        selected = focusTarget == item,
                        onClick = { focusTarget = item },
                        enabled = !workStatus.isRunning
                    ) { Text(targetLabel(item)) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("显示方式", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CropMode.entries.forEach { item ->
                NeumorphicChip(
                    selected = crop == item,
                    onClick = { crop = item },
                    enabled = !workStatus.isRunning
                ) { Text(cropModeLabel(item)) }
            }
        }
        Text(cropModeDescription(crop), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "拖动预览中的准星调整${targetLabel(activeFocusTarget)}裁剪位置；仅在需要裁剪时生效。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = {
                if (activeFocusTarget == WallpaperTarget.LOCK) {
                    lockFocusX = 0.5f
                    lockFocusY = 0.5f
                } else {
                    homeFocusX = 0.5f
                    homeFocusY = 0.5f
                }
            }
        ) { Text("焦点居中") }
        if (isFavorite != null && onToggleFavorite != null) {
            TextButton(onToggleFavorite) { Text(if (isFavorite) "★ 已收藏（点击取消）" else "☆ 收藏这张壁纸") }
        }
        if (excluded != null && onToggleExcluded != null) {
            TextButton(onToggleExcluded) { Text(if (excluded) "恢复参与自动轮播" else "从自动轮播中排除") }
        }
        if (onDelete != null) {
            var confirmDelete by remember { mutableStateOf(false) }
            TextButton({ confirmDelete = true }) { Text("从服务端删除", color = MaterialTheme.colorScheme.error) }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("确认删除壁纸") },
                    text = { Text("将从服务器永久删除“$name”，此操作不可恢复。") },
                    confirmButton = {
                        TextButton({ confirmDelete = false; onDelete() }) {
                            Text("确认删除", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = { TextButton({ confirmDelete = false }) { Text("取消") } }
                )
            }
        }
    }
    val applyAction: @Composable () -> Unit = {
        if (workStatus.isRunning) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Text(workStatus.message.ifBlank { "正在提交任务" }, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else if (applicationRequested && workStatus.message.isNotBlank()) {
            Text(workStatus.message, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        NeumorphicPrimaryButton(
            onClick = {
                applicationRequested = true
                onApply(
                    target,
                    crop,
                    WallpaperCropFocus(CropFocus(homeFocusX, homeFocusY), CropFocus(lockFocusX, lockFocusY))
                )
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            enabled = rendered.bitmap != null && !workStatus.isRunning
        ) {
            Text(if (workStatus.isRunning) "正在更换…" else "设为${if (target == WallpaperTarget.BOTH) "主屏幕和锁屏" else targetLabel(target)}壁纸")
        }
        if (onDownload != null) {
            NeumorphicButton(
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                enabled = !downloadInProgress
            ) {
                if (downloadInProgress) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (downloadInProgress) "正在下载…" else "下载原图到相册")
            }
            if (downloadMessage.isNotBlank()) {
                Text(
                    downloadMessage,
                    modifier = Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    val optionsScroll = rememberScrollState()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                val wide = maxWidth >= 520.dp && maxWidth > maxHeight
                val controlsWidth = (maxWidth * 0.43f).coerceIn(240.dp, 380.dp)
                val portraitOptionsHeight = (maxHeight * 0.42f).coerceAtMost(270.dp)
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text("壁纸预览", style = MaterialTheme.typography.titleLarge)
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onDismiss) { Text("关闭") }
                    }
                    if (wide) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            imageContent(Modifier.weight(1f).fillMaxHeight())
                            Column(Modifier.width(controlsWidth).fillMaxHeight()) {
                                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(optionsScroll)) { options() }
                                applyAction()
                            }
                        }
                    } else {
                        imageContent(Modifier.fillMaxWidth().weight(1f))
                        Column(Modifier.fillMaxWidth().heightIn(max = portraitOptionsHeight).verticalScroll(optionsScroll)) { options() }
                        applyAction()
                    }
                }
            }
        }
    }
}

/** Keep the configured page size while using extra columns in a wider window. */
internal fun adaptiveGalleryColumns(width: Dp, preferredColumns: Int): Int {
    val preferred = preferredColumns.coerceIn(2, 4)
    if (width < 540.dp) return preferred
    return ((width.value - 32f + 8f) / 128f).toInt().coerceIn(preferred, 8)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentPicker(selected: AccentStyle, onSelected: (AccentStyle) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentStyle.entries.forEach { style ->
            val color = when (style) {
                AccentStyle.MINIMAL -> Color(0xFF141414)
                AccentStyle.LAVENDER -> Color(0xFF564787)
                AccentStyle.FOREST -> Color(0xFF2C5E49)
                AccentStyle.OCEAN -> Color(0xFF265C7A)
                AccentStyle.SUNSET -> Color(0xFF9C4750)
                AccentStyle.DYNAMIC -> MaterialTheme.colorScheme.primary
            }
            val label = when (style) {
                AccentStyle.MINIMAL -> "极简"
                AccentStyle.LAVENDER -> "雾紫"
                AccentStyle.FOREST -> "松绿"
                AccentStyle.OCEAN -> "海蓝"
                AccentStyle.SUNSET -> "绯红"
                AccentStyle.DYNAMIC -> "动态"
            }
            val isSelected = selected == style
            val tileMod = if (isSelected) {
                Modifier.neumorphicInset(cornerRadius = 16.dp, depth = 3.dp)
            } else {
                Modifier.neumorphicRaised(cornerRadius = 16.dp, elevation = 4.dp, blurRadius = 10.dp)
            }
            Box(
                modifier = Modifier
                    .padding(2.dp)
                    .then(tileMod)
                    .selectable(isSelected, role = Role.RadioButton, onClick = { onSelected(style) })
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun HourPickerDialog(title: String, initialHour: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(initialHour) }
    val listHeight = (LocalConfiguration.current.screenHeightDp.dp - 220.dp).coerceIn(64.dp, 260.dp)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (initialHour - 2).coerceAtLeast(0))
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title) },
        text = {
            Column {
                Text("选择生效整点", style = MaterialTheme.typography.bodySmall)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = listHeight), state = listState) {
                    items(24) { hour ->
                        Row(Modifier.fillMaxWidth().selectable(selected == hour, role = Role.RadioButton,
                            onClick = { selected = hour }).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected == hour, onClick = null)
                            Spacer(Modifier.width(16.dp))
                            Text("%02d:00".format(hour))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onConfirm(selected) }) { Text("确定") } },
        dismissButton = { TextButton(onDismiss) { Text("取消") } }
    )
}
