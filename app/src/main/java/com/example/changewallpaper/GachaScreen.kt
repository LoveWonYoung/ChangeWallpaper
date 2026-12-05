package com.example.changewallpaper

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.changewallpaper.ui.theme.LocalNeumorphicColors
import com.example.changewallpaper.ui.theme.NeumorphicButton
import com.example.changewallpaper.ui.theme.NeumorphicChip
import com.example.changewallpaper.ui.theme.NeumorphicPrimaryButton
import com.example.changewallpaper.ui.theme.neumorphicInset
import com.example.changewallpaper.ui.theme.neumorphicRaised
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private data class RarityPalette(
    val primary: Color,
    val secondary: Color,
    val deep: Color,
    val badgeBg: Color,
    val badgeText: Color
)

private fun rarityPalette(rarity: GachaRarity): RarityPalette = when (rarity) {
    GachaRarity.SSR -> RarityPalette(
        primary = Color(0xFFFFC107),
        secondary = Color(0xFFFFF3B0),
        deep = Color(0xFFFF6F00),
        badgeBg = Color(0xFFFFB300),
        badgeText = Color(0xFF2B1800)
    )
    GachaRarity.SR -> RarityPalette(
        primary = Color(0xFFA855F7),
        secondary = Color(0xFFE9D5FF),
        deep = Color(0xFF6D28D9),
        badgeBg = Color(0xFF9333EA),
        badgeText = Color.White
    )
    GachaRarity.R -> RarityPalette(
        primary = Color(0xFF3B82F6),
        secondary = Color(0xFFBFDBFE),
        deep = Color(0xFF1D4ED8),
        badgeBg = Color(0xFF2563EB),
        badgeText = Color.White
    )
}

@Composable
internal fun GachaPage(
    uiState: WallpaperUiState,
    viewModel: WallpaperViewModel
) {
    val gacha = uiState.gacha
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var previewCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDownloadFileName by remember { mutableStateOf<String?>(null) }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val fileName = pendingDownloadFileName
        pendingDownloadFileName = null
        if (fileName != null) {
            if (granted) viewModel.downloadNetworkWallpaper(fileName)
            else viewModel.onStoragePermissionDenied(fileName)
        }
    }

    fun downloadWallpaper(fileName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.downloadNetworkWallpaper(fileName)
        } else {
            pendingDownloadFileName = fileName
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    LaunchedEffect(gacha.source, uiState.networkAlbums.albums.size) {
        if (gacha.source == WallpaperSource.NETWORK &&
            uiState.networkAlbums.albums.isEmpty() &&
            !uiState.networkAlbums.isLoading &&
            uiState.networkAlbums.error.isBlank()
        ) {
            viewModel.refreshNetworkAlbums()
        }
    }

    val previewCard = previewCardId?.let { id -> gacha.cards.firstOrNull { it.id == id } }
    val poolCount = remember(gacha, uiState.networkAlbums, uiState.imagesByAlbum, uiState.settings.excludedUris) {
        if (gacha.source == WallpaperSource.NETWORK) {
            val folder = gacha.selectedNetworkFolder
            if (folder == null) uiState.networkAlbums.totalCount
            else uiState.networkAlbums.albums.firstOrNull { it.name == folder }?.count ?: 0
        } else {
            val all = if (gacha.selectedLocalAlbumId == null) uiState.imagesByAlbum.values.flatten()
            else uiState.imagesByAlbum[gacha.selectedLocalAlbumId].orEmpty()
            val active = all.count { it.uri !in uiState.settings.excludedUris }
            if (active > 0) active else all.size
        }
    }
    val poolTitle = remember(gacha, uiState.networkAlbums.albums, uiState.settings.albums) {
        if (gacha.source == WallpaperSource.NETWORK) {
            val folder = gacha.selectedNetworkFolder
            if (folder == null) "全图库 · 常驻祈愿"
            else "${uiState.networkAlbums.albums.firstOrNull { it.name == folder }?.displayName ?: folder} · 限定祈愿"
        } else {
            val albumId = gacha.selectedLocalAlbumId
            if (albumId == null) "全部本地相册 · 盲盒池"
            else "${uiState.settings.albums.firstOrNull { it.id == albumId }?.name ?: "本地相册"} · 专属池"
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val gridColumns = if (wide) 5 else 2

        Column(Modifier.fillMaxSize()) {
            // Header + Pool Selector
            GachaPoolHeader(
                wide = wide,
                poolTitle = poolTitle,
                poolCount = poolCount,
                uiState = uiState,
                viewModel = viewModel
            )

            // Main Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = Triple(gacha.isDrawing, gacha.cards.size, gacha.drawSerial),
                    transitionSpec = {
                        (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)))
                            .togetherWith(fadeOut(tween(180)))
                    },
                    label = "gachaStage"
                ) { (isDrawing, cardCount, _) ->
                    when {
                        isDrawing -> GachaSummoningStage(poolTitle = poolTitle)
                        cardCount == 0 -> GachaIdleStage(
                            error = gacha.error,
                            poolCount = poolCount,
                            onQuickDrawOne = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.drawGacha(1)
                            }
                        )
                        cardCount == 1 -> {
                            val singleCard = gacha.cards.first()
                            GachaSingleDrawStage(
                                card = singleCard,
                                workRunning = uiState.workStatus.isRunning,
                                onReveal = {
                                    haptics.performHapticFeedback(
                                        if (singleCard.rarity == GachaRarity.R) HapticFeedbackType.TextHandleMove
                                        else HapticFeedbackType.LongPress
                                    )
                                    viewModel.revealGachaCard(singleCard.id)
                                },
                                onPreview = { previewCardId = singleCard.id },
                                onApplyDirectly = {
                                    if (singleCard.networkFileName != null) {
                                        viewModel.setNetworkWallpaper(singleCard.networkFileName)
                                    } else if (singleCard.localImage != null) {
                                        viewModel.setLocalWallpaper(
                                            image = singleCard.localImage,
                                            target = uiState.settings.target,
                                            cropMode = uiState.settings.cropMode
                                        )
                                    }
                                }
                            )
                        }
                        else -> GachaMultiDrawStage(
                            cards = gacha.cards,
                            drawSerial = gacha.drawSerial,
                            hasUnrevealed = gacha.hasUnrevealed,
                            columns = gridColumns,
                            onRevealCard = { card ->
                                haptics.performHapticFeedback(
                                    if (card.rarity == GachaRarity.R) HapticFeedbackType.TextHandleMove
                                    else HapticFeedbackType.LongPress
                                )
                                viewModel.revealGachaCard(card.id)
                            },
                            onRevealAll = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.revealAllGachaCards()
                            },
                            onOpenPreview = { card -> previewCardId = card.id }
                        )
                    }
                }
            }

            // Bottom Action Bar
            GachaActionBar(
                isDrawing = gacha.isDrawing,
                hasCards = gacha.cards.isNotEmpty(),
                hasUnrevealed = gacha.hasUnrevealed,
                onDrawOne = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.drawGacha(1)
                },
                onDrawTen = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.drawGacha(10)
                },
                onRevealAll = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.revealAllGachaCards()
                }
            )
        }
    }

    // Reuse existing full-screen WallpaperPreview
    if (previewCard != null) {
        val networkName = previewCard.networkFileName
        val localImage = previewCard.localImage
        if (networkName != null) {
            WallpaperPreview(
                name = previewCard.title,
                model = previewCard.previewModel,
                focusKey = previewCard.focusKey,
                settings = uiState.settings,
                workStatus = uiState.workStatus,
                onDismiss = { previewCardId = null },
                onApply = { target, crop, focus ->
                    viewModel.setNetworkWallpaper(networkName, target, crop, focus)
                },
                downloadInProgress = networkName in uiState.downloadingFileNames,
                downloadMessage = uiState.downloadMessages[networkName].orEmpty(),
                onDownload = { downloadWallpaper(networkName) }
            )
        } else if (localImage != null) {
            WallpaperPreview(
                name = localImage.name,
                model = localImage.uri,
                focusKey = localImage.uri,
                settings = uiState.settings,
                workStatus = uiState.workStatus,
                onDismiss = { previewCardId = null },
                onApply = { target, crop, focus ->
                    viewModel.setLocalWallpaper(localImage, target, crop, focus)
                },
                excluded = localImage.uri in uiState.settings.excludedUris,
                onToggleExcluded = { viewModel.toggleExcluded(localImage) }
            )
        }
    }
}

@Composable
private fun GachaPoolHeader(
    wide: Boolean,
    poolTitle: String,
    poolCount: Int,
    uiState: WallpaperUiState,
    viewModel: WallpaperViewModel
) {
    val gacha = uiState.gacha
    val horizontalPad = if (wide) 16.dp else 20.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = if (wide) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "壁纸祈愿",
                    style = if (wide) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (poolCount > 0) "$poolTitle · 共 $poolCount 张壁纸" else poolTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeumorphicChip(
                    selected = gacha.source == WallpaperSource.NETWORK,
                    onClick = { viewModel.setGachaSource(WallpaperSource.NETWORK) }
                ) { Text("网络池", style = MaterialTheme.typography.labelMedium) }
                NeumorphicChip(
                    selected = gacha.source == WallpaperSource.LOCAL,
                    onClick = { viewModel.setGachaSource(WallpaperSource.LOCAL) }
                ) { Text("本地池", style = MaterialTheme.typography.labelMedium) }
            }
        }

        // Sub-pool selector row (Albums)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (gacha.source == WallpaperSource.NETWORK) {
                NeumorphicChip(
                    selected = gacha.selectedNetworkFolder == null,
                    onClick = { viewModel.setGachaNetworkFolder(null) }
                ) { Text("✦ 全部相册", style = MaterialTheme.typography.labelMedium) }
                uiState.networkAlbums.albums.forEach { album ->
                    NeumorphicChip(
                        selected = gacha.selectedNetworkFolder == album.name,
                        onClick = { viewModel.setGachaNetworkFolder(album.name) }
                    ) {
                        Text(
                            "${album.displayName} (${album.count})",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            } else {
                NeumorphicChip(
                    selected = gacha.selectedLocalAlbumId == null,
                    onClick = { viewModel.setGachaLocalAlbum(null) }
                ) { Text("✦ 全部本地", style = MaterialTheme.typography.labelMedium) }
                uiState.settings.albums.forEach { album ->
                    val count = uiState.imagesByAlbum[album.id]?.size ?: 0
                    NeumorphicChip(
                        selected = gacha.selectedLocalAlbumId == album.id,
                        onClick = { viewModel.setGachaLocalAlbum(album.id) }
                    ) {
                        Text(
                            "${album.name} ($count)",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // Compact rate badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RarityRatePill("SSR 6%", rarityPalette(GachaRarity.SSR))
            RarityRatePill("SR 24%", rarityPalette(GachaRarity.SR))
            RarityRatePill("R 70%", rarityPalette(GachaRarity.R))
            Spacer(Modifier.weight(1f))
            Text(
                "十连必出 SR+ · 无限畅抽",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RarityRatePill(text: String, palette: RarityPalette) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.primary
        )
    }
}

@Composable
private fun GachaIdleStage(
    error: String,
    poolCount: Int,
    onQuickDrawOne: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "idleGlow")
    val pulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val starRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "starRot"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (error.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = error,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center
                )
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 220.dp)
                .fillMaxWidth(0.58f)
                .aspectRatio(0.64f)
                .shadow(
                    elevation = (14 * pulse).dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = Color(0xFFFFC107),
                    spotColor = Color(0xFFA855F7)
                )
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1A1438), Color(0xFF2D1B54), Color(0xFF131B3A))
                    )
                )
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color(0xFFFFD54F).copy(alpha = pulse),
                            Color(0xFFC084FC).copy(alpha = 0.85f),
                            Color(0xFF60A5FA).copy(alpha = pulse)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .clickable(onClick = onQuickDrawOne),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension * 0.34f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFD54F).copy(alpha = 0.24f * pulse),
                            Color(0xFFA855F7).copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius * 1.9f
                    ),
                    radius = radius * 1.9f,
                    center = center
                )
                rotate(starRotation, pivot = center) {
                    drawCircle(
                        color = Color(0xFFFFE082).copy(alpha = 0.35f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawStarburst(
                        center = center,
                        outerRadius = radius * 0.88f,
                        innerRadius = radius * 0.26f,
                        color = Color(0xFFFFE082).copy(alpha = 0.85f)
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 12.dp, end = 12.dp)
            ) {
                Text(
                    "轻触祈愿",
                    color = Color(0xFFFFF3C4),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (poolCount > 0) "点击卡背或下方按钮开始抽卡" else "请先选择有壁纸的卡池",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun GachaSummoningStage(poolTitle: String) {
    val infinite = rememberInfiniteTransition(label = "summoning")
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "rot"
    )
    val scale by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scale"
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.44f * scale
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xFFFFD54F).copy(alpha = 0.45f),
                            Color(0xFFA855F7).copy(alpha = 0.25f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r * 1.4f
                    ),
                    radius = r * 1.4f,
                    center = center
                )
                rotate(rotation, pivot = center) {
                    drawStarburst(
                        center = center,
                        outerRadius = r,
                        innerRadius = r * 0.22f,
                        color = Color(0xFFFFE082)
                    )
                }
            }
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                strokeWidth = 2.5.dp,
                color = Color(0xFFFFD54F)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "星光汇聚中…",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            poolTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GachaSingleDrawStage(
    card: GachaCard,
    workRunning: Boolean,
    onReveal: () -> Unit,
    onPreview: () -> Unit,
    onApplyDirectly: () -> Unit
) {
    val palette = rarityPalette(card.rarity)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Status banner
        AnimatedVisibility(visible = card.isRevealed) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.primary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.5f)),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Text(
                    text = when (card.rarity) {
                        GachaRarity.SSR -> "✦ 金光闪耀 · 典藏壁纸 ✦"
                        GachaRarity.SR -> "✦ 紫气东来 · 珍藏壁纸 ✦"
                        GachaRarity.R -> "✦ 精选壁纸 ✦"
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.primary
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 260.dp)
                .fillMaxWidth(0.72f)
                .aspectRatio(0.62f),
            contentAlignment = Alignment.Center
        ) {
            GachaFlipCard(
                card = card,
                large = true,
                onClick = {
                    if (!card.isRevealed) onReveal() else onPreview()
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(Modifier.height(14.dp))

        if (!card.isRevealed) {
            Text(
                "点击卡背揭晓这张壁纸",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeumorphicButton(
                    onClick = onPreview,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("焦点预览", maxLines = 1)
                }
                NeumorphicPrimaryButton(
                    onClick = onApplyDirectly,
                    enabled = !workRunning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (workRunning) "应用中…" else "设为壁纸", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun GachaMultiDrawStage(
    cards: List<GachaCard>,
    drawSerial: Int,
    hasUnrevealed: Boolean,
    columns: Int,
    onRevealCard: (GachaCard) -> Unit,
    onRevealAll: () -> Unit,
    onOpenPreview: (GachaCard) -> Unit
) {
    val ssrCount = cards.count { it.rarity == GachaRarity.SSR }
    val srCount = cards.count { it.rarity == GachaRarity.SR }
    val allRevealed = !hasUnrevealed

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            val highlightColor = when {
                ssrCount > 0 -> rarityPalette(GachaRarity.SSR).primary
                srCount > 0 -> rarityPalette(GachaRarity.SR).primary
                else -> rarityPalette(GachaRarity.R).primary
            }
            val summaryText = when {
                allRevealed && ssrCount > 0 -> "✦ 欧气爆发！本次获得 $ssrCount 张 SSR · $srCount 张 SR"
                allRevealed && srCount > 0 -> "✦ 本次获得 $srCount 张 SR · 点击任意壁纸可预览设为桌面"
                allRevealed -> "全部揭晓完成 · 点击任意壁纸即可预览或设为壁纸"
                ssrCount > 0 -> "✦ 检测到金色星光！点击卡背逐张翻开，或一键全翻"
                else -> "点击卡背逐张揭晓，翻开后点击可预览设为壁纸"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicInset(cornerRadius = 14.dp, depth = 2.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (ssrCount > 0) FontWeight.Bold else FontWeight.Medium,
                    color = if (ssrCount > 0) highlightColor else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (hasUnrevealed) {
                    TextButton(
                        onClick = onRevealAll,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text("一键全翻", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        itemsIndexed(cards, key = { _, card -> card.id }) { index, card ->
            var entered by remember(drawSerial, card.id) { mutableStateOf(false) }
            LaunchedEffect(drawSerial, card.id) {
                delay(index * 40L)
                entered = true
            }
            val enterScale by animateFloatAsState(
                targetValue = if (entered) 1f else 0.84f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                label = "cardEnterScale"
            )
            val enterAlpha by animateFloatAsState(
                targetValue = if (entered) 1f else 0f,
                animationSpec = tween(220),
                label = "cardEnterAlpha"
            )
            GachaFlipCard(
                card = card,
                large = false,
                onClick = {
                    if (!card.isRevealed) onRevealCard(card) else onOpenPreview(card)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.62f)
                    .graphicsLayer {
                        scaleX = enterScale
                        scaleY = enterScale
                        alpha = enterAlpha
                    }
            )
        }
    }
}

@Composable
private fun GachaFlipCard(
    card: GachaCard,
    large: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = rarityPalette(card.rarity)
    val density = LocalDensity.current.density
    val rotation by animateFloatAsState(
        targetValue = if (card.isRevealed) 180f else 0f,
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = 240f
        ),
        label = "flipRotation"
    )
    val infinite = rememberInfiniteTransition(label = "cardGlow")
    val shimmer by infinite.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (card.rarity == GachaRarity.SSR) 1800 else 2600,
                easing = LinearEasing
            )
        ),
        label = "shimmer"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    val corner = if (large) 24.dp else 16.dp
    val borderWidth = when (card.rarity) {
        GachaRarity.SSR -> if (large) 3.dp else 2.4.dp
        GachaRarity.SR -> if (large) 2.2.dp else 1.8.dp
        GachaRarity.R -> 1.4.dp
    }
    val glowElevation = when (card.rarity) {
        GachaRarity.SSR -> if (large) 16.dp else 10.dp
        GachaRarity.SR -> if (large) 10.dp else 6.dp
        GachaRarity.R -> 4.dp
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .shadow(
                elevation = glowElevation,
                shape = RoundedCornerShape(corner),
                ambientColor = palette.primary,
                spotColor = palette.primary
            )
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onClick)
    ) {
        if (rotation <= 90f) {
            // Card Back (with rarity omen glow)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF141229),
                                palette.deep.copy(alpha = if (card.rarity == GachaRarity.SSR) 0.55f else 0.32f),
                                Color(0xFF0F172A)
                            )
                        )
                    )
                    .border(
                        width = borderWidth,
                        brush = Brush.linearGradient(
                            listOf(
                                palette.secondary.copy(alpha = glowPulse),
                                palette.primary,
                                palette.deep.copy(alpha = glowPulse)
                            )
                        ),
                        shape = RoundedCornerShape(corner)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * 0.30f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                palette.primary.copy(alpha = 0.36f * glowPulse),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r * 1.9f
                        ),
                        radius = r * 1.9f,
                        center = center
                    )
                    drawStarburst(
                        center = center,
                        outerRadius = r,
                        innerRadius = r * 0.28f,
                        color = palette.secondary.copy(alpha = 0.9f)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (large) 20.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (card.rarity == GachaRarity.SSR) "✦ ✦ ✦" else "✦",
                        color = palette.secondary,
                        fontSize = if (large) 16.sp else 11.sp
                    )
                    Text(
                        text = "点击翻牌",
                        color = Color.White.copy(alpha = 0.78f),
                        style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall
                    )
                }
            }
        } else {
            // Card Front (Revealed wallpaper)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .border(
                        width = borderWidth,
                        brush = Brush.linearGradient(
                            listOf(palette.secondary, palette.primary, palette.deep)
                        ),
                        shape = RoundedCornerShape(corner)
                    )
            ) {
                GalleryImage(
                    model = card.thumbnailModel,
                    description = card.title,
                    modifier = Modifier.fillMaxSize()
                )

                // Shimmer sweep for SR / SSR
                if (card.rarity != GachaRarity.R) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sweepX = size.width * shimmer
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    palette.secondary.copy(alpha = if (card.rarity == GachaRarity.SSR) 0.28f else 0.16f),
                                    Color.Transparent
                                ),
                                start = Offset(sweepX - size.width * 0.35f, 0f),
                                end = Offset(sweepX + size.width * 0.35f, size.height)
                            )
                        )
                    }
                }

                // Rarity badge top-start
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (large) 12.dp else 7.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = palette.badgeBg,
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = card.rarity.badge,
                        modifier = Modifier.padding(
                            horizontal = if (large) 10.dp else 7.dp,
                            vertical = if (large) 3.dp else 2.dp
                        ),
                        color = palette.badgeText,
                        style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Bottom info overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                            )
                        )
                        .padding(horizontal = if (large) 12.dp else 8.dp, vertical = if (large) 10.dp else 7.dp)
                ) {
                    Column {
                        Text(
                            text = "★".repeat(card.rarity.stars),
                            color = palette.secondary,
                            fontSize = if (large) 13.sp else 10.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = card.title,
                            color = Color.White,
                            style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GachaActionBar(
    isDrawing: Boolean,
    hasCards: Boolean,
    hasUnrevealed: Boolean,
    onDrawOne: () -> Unit,
    onDrawTen: () -> Unit,
    onRevealAll: () -> Unit
) {
    val neu = LocalNeumorphicColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeumorphicButton(
                onClick = onDrawOne,
                enabled = !isDrawing,
                modifier = Modifier.weight(1f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("单抽 ×1", fontWeight = FontWeight.Bold)
                    Text(
                        "随手一发",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .neumorphicRaised(
                        cornerRadius = 18.dp,
                        elevation = 6.dp,
                        blurRadius = 14.dp,
                        surfaceColor = neu.surface
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (!isDrawing) {
                                listOf(Color(0xFF7C3AED), Color(0xFFD97706))
                            } else {
                                listOf(Color(0xFF6B7280), Color(0xFF6B7280))
                            }
                        )
                    )
                    .clickable(enabled = !isDrawing, onClick = onDrawTen)
                    .padding(vertical = 11.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isDrawing) "祈愿中…" else "✦ 十连祈愿 ×10",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (hasCards && hasUnrevealed) "必出 SR+ · 或先点上方全翻" else "必出 SR 及以上",
                        color = Color(0xFFFFF3C4),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarburst(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
    points: Int = 4
) {
    val path = Path()
    val totalVertices = points * 2
    val angleStep = (Math.PI * 2.0 / totalVertices)
    for (i in 0 until totalVertices) {
        val radius = if (i % 2 == 0) outerRadius else innerRadius
        val angle = i * angleStep - Math.PI / 2.0
        val x = center.x + (radius * cos(angle)).toFloat()
        val y = center.y + (radius * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}
