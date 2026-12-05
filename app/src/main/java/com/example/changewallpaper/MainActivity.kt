package com.example.changewallpaper

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.changewallpaper.ui.theme.ChangeWallpaperTheme
import com.example.changewallpaper.ui.theme.LocalNeumorphicColors
import com.example.changewallpaper.ui.theme.NeumorphicButton
import com.example.changewallpaper.ui.theme.NeumorphicChip
import com.example.changewallpaper.ui.theme.NeumorphicPrimaryButton
import com.example.changewallpaper.ui.theme.neumorphicInset
import com.example.changewallpaper.ui.theme.neumorphicRaised
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: WallpaperViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ChangeWallpaperTheme(
                themeMode = uiState.settings.themeMode,
                accentStyle = uiState.settings.accentStyle
            ) {
                WallpaperApp(uiState, viewModel)
            }
        }
    }
}

private enum class AppPage(val label: String, val icon: Int) {
    HOME("主页", R.drawable.ic_home),
    GALLERY("图库", R.drawable.ic_gallery),
    GACHA("抽卡", R.drawable.ic_gacha),
    HISTORY("历史", R.drawable.ic_history),
    SETTINGS("设置", R.drawable.ic_settings)
}

private enum class IntervalUnit(val label: String, val minutes: Long) {
    MINUTES("分钟", 1), HOURS("小时", 60), DAYS("天", 1_440)
}

@Composable
private fun WallpaperApp(uiState: WallpaperUiState, viewModel: WallpaperViewModel) {
    var page by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var gallerySource by rememberSaveable { mutableStateOf(uiState.settings.source) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val updateViewModel: AppUpdateViewModel = viewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { updateViewModel.checkAutomatically() }
    LaunchedEffect(updateState.installRequest) {
        if (updateState.installRequest > 0) {
            val apk = updateState.downloadedApk
            val result = if (apk != null) {
                AppUpdateInstaller.launch(context, apk)
            } else {
                InstallLaunchResult.FAILED
            }
            updateViewModel.onInstallLaunchResult(result)
        }
    }

    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage.isNotBlank()) {
            snackbar.showSnackbar(uiState.userMessage)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(uiState.workStatus.message) {
        if (!uiState.workStatus.isRunning && uiState.workStatus.message.isNotBlank()) {
            snackbar.showSnackbar(uiState.workStatus.message)
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        it?.let(viewModel::addAlbum)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.setNotifications(granted) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { it?.let(viewModel::exportSettings) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { it?.let(viewModel::importSettings) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight
        Row(Modifier.fillMaxSize().then(
            if (wide) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier
        )) {
            if (wide) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)
                ) {
                    AppPage.entries.forEach { destination ->
                        NavigationRailItem(
                            selected = page == destination,
                            onClick = { page = destination },
                            icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (!wide) Box(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicRaised(cornerRadius = 28.dp, elevation = 7.dp, blurRadius = 16.dp)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppPage.entries.forEach { destination ->
                                val isSelected = page == destination
                                val itemMod = if (isSelected) {
                                    Modifier.neumorphicInset(cornerRadius = 20.dp, depth = 3.dp)
                                } else {
                                    Modifier.clip(RoundedCornerShape(20.dp))
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(itemMod)
                                        .clickable(role = Role.Tab) { page = destination }
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        painterResource(destination.icon),
                                        contentDescription = destination.label,
                                        modifier = Modifier.size(21.dp),
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        destination.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(padding)
                ) {
                    val pages = rememberSaveableStateHolder()
                    pages.SaveableStateProvider(page) {
                        when (page) {
                            AppPage.HOME -> HomePage(uiState, viewModel) {
                                gallerySource = uiState.settings.source
                                page = AppPage.GALLERY
                            }
                            AppPage.GALLERY -> Column(Modifier.fillMaxSize()) {
                                if (wide) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("图库", style = MaterialTheme.typography.titleLarge)
                                        ChoiceRow(WallpaperSource.entries, gallerySource,
                                            { if (it == WallpaperSource.NETWORK) "网络图库" else "本地相册" }
                                        ) { gallerySource = it }
                                    }
                                } else {
                                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                                        PageTitle("图库", "挑选一张，让屏幕焕然一新")
                                        Spacer(Modifier.height(10.dp))
                                        ChoiceRow(WallpaperSource.entries, gallerySource,
                                            { if (it == WallpaperSource.NETWORK) "网络图库" else "本地相册" }
                                        ) { gallerySource = it }
                                    }
                                }
                                Box(Modifier.weight(1f)) {
                                    val galleries = rememberSaveableStateHolder()
                                    galleries.SaveableStateProvider(gallerySource) {
                                        if (gallerySource == WallpaperSource.NETWORK) NetworkAlbumsPage(uiState, viewModel)
                                        else AlbumsPage(uiState, viewModel) { folderLauncher.launch(null) }
                                    }
                                }
                            }
                            AppPage.GACHA -> GachaPage(uiState, viewModel)
                            AppPage.HISTORY -> HistoryPage(uiState.settings, viewModel)
                            AppPage.SETTINGS -> SettingsPage(
                                settings = uiState.settings,
                                networkConnection = uiState.networkConnection,
                                currentWifiSsid = uiState.currentWifiSsid,
                                connectionStatus = uiState.connectionStatus,
                                isAdminLoggedIn = uiState.isAdminLoggedIn,
                                isAdminBusy = uiState.isAdminBusy,
                                viewModel = viewModel,
                                updateState = updateState,
                                onCheckForUpdates = updateViewModel::checkManually,
                                onShowUpdate = updateViewModel::showAvailableUpdate,
                                onNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    else viewModel.setNotifications(true)
                                },
                                onExport = { exportLauncher.launch("wallpaper-settings.json") },
                                onImport = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                                onBatterySettings = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                                        .onFailure { scope.launch { snackbar.showSnackbar("无法打开电池优化设置") } }
                                },
                                onPinShortcut = {
                                    val requested = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        QuickActionActivity.requestPinnedShortcut(context)
                                    } else false
                                    scope.launch {
                                        snackbar.showSnackbar(if (requested) "请在系统弹窗中确认添加" else "当前桌面不支持固定快捷方式")
                                    }
                                },
                                onPinWidget = {
                                    val requested = WallpaperWidgetProvider.requestPin(context)
                                    scope.launch {
                                        snackbar.showSnackbar(if (requested) "请在系统弹窗中确认添加小组件" else "当前桌面不支持快捷添加小组件")
                                    }
                                },
                                onAddTile = {
                                    val requested = WallpaperTileService.requestAdd(context) { }
                                    scope.launch {
                                        snackbar.showSnackbar(if (requested) "已提交快速设置磁贴添加请求" else "请从系统快速设置编辑页手动添加“换壁纸”")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    if (updateState.showDialog && updateState.availableUpdate != null) {
        AppUpdateDialog(
            state = updateState,
            onDismiss = updateViewModel::dismissDialog,
            onInstall = updateViewModel::downloadAndInstall
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomePage(
    uiState: WallpaperUiState,
    viewModel: WallpaperViewModel,
    openAlbums: () -> Unit
) {
    val settings = uiState.settings
    val busy = uiState.workStatus.isRunning
    val paused = settings.isEnabled && settings.isPaused()
    var expanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(expanded, settings.source, settings.wifiApiBaseUrl,
        settings.mobileApiBaseUrl, settings.wifiSsid, uiState.networkConnection, uiState.currentWifiSsid) {
        if (expanded && settings.source == WallpaperSource.NETWORK && uiState.networkAlbums.albums.isEmpty()) {
            viewModel.refreshNetworkAlbums()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= 600.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (twoColumns) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { AppHeader(settings) }
            item {
                SectionCard("换一张壁纸") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("自动更换", style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    paused -> "已暂停至 ${formatPauseTime(settings.pausedUntilMillis)}"
                                    settings.isEnabled -> "已开启 · 每 ${formatInterval(settings.intervalMinutes)}"
                                    else -> "已停止 · 随时可以手动更换"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(settings.isEnabled, viewModel::setEnabled)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (paused) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .neumorphicInset(cornerRadius = 16.dp, depth = 3.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("通知中选择了暂停一天", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                TextButton(viewModel::resumeAutomation) { Text("立即恢复") }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    NeumorphicPrimaryButton({ viewModel.changeNow() }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text(if (busy) "正在更换…" else "换一张")
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (settings.source == WallpaperSource.LOCAL) {
                            NeumorphicButton({ viewModel.changeNow(RunCommand.PREVIOUS) }, enabled = !busy) { Text("上一张") }
                        }
                        NeumorphicButton({ viewModel.changeNow(RunCommand.RANDOM) }, enabled = !busy) { Text("随机一张") }
                        NeumorphicButton(openAlbums) { Text("去图库挑选") }
                    }
                    if (busy) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(uiState.workStatus.message, style = MaterialTheme.typography.bodySmall)
                    }
                    if (settings.lastError.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(settings.lastError, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                                Row {
                                    TextButton({ viewModel.changeNow() }, enabled = !busy) { Text("重试") }
                                    TextButton(openAlbums) { Text(if (settings.source == WallpaperSource.LOCAL) "检查相册" else "查看图库") }
                                }
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                DesktopProtectionCard(settings.desktopProtectionEnabled, viewModel::setDesktopProtection)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard("轮播设置") {
                    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${if (settings.source == WallpaperSource.NETWORK) settings.networkAlbumName ?: "网络图库" else "本地相册"} · ${formatInterval(settings.intervalMinutes)}")
                            Text("${targetLabel(settings.target)} · ${cropModeLabel(settings.cropMode)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton({ expanded = !expanded }) { Text(if (expanded) "收起" else "调整") }
                    }
                    if (expanded) {
                        Spacer(Modifier.height(14.dp))
                        Text("壁纸来源", style = MaterialTheme.typography.labelLarge)
                        ChoiceRow(WallpaperSource.entries, settings.source,
                            { if (it == WallpaperSource.NETWORK) "网络图库" else "本地相册" }, viewModel::setSource)
                        Spacer(Modifier.height(12.dp))
                        Text("轮播方式", style = MaterialTheme.typography.labelLarge)
                        if (settings.source == WallpaperSource.NETWORK) {
                            val topAlbums = uiState.rootNetworkAlbums.ifEmpty { uiState.networkAlbums.albums }
                            ChoiceRow(NetworkMode.entries, settings.networkMode, ::networkModeLabel, viewModel::setNetworkMode)
                            Text(networkModeDescription(settings.networkMode), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (settings.favoriteNetworkNames.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                SettingSwitch(
                                    "仅轮换我的收藏（${settings.favoriteNetworkNames.size} 张）",
                                    settings.networkFavoritesOnly,
                                    viewModel::setNetworkFavoritesOnly
                                )
                            }
                            if (!settings.networkFavoritesOnly) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    if (settings.target == WallpaperTarget.BOTH) "主屏网络相册" else "网络相册范围",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeumorphicChip(settings.networkAlbumName == null, { viewModel.setNetworkAlbum(null) }) {
                                        Text("全部相册")
                                    }
                                    topAlbums.filter { it.count > 0 }.forEach { album ->
                                        NeumorphicChip(
                                            selected = settings.networkAlbumName == album.name,
                                            onClick = { viewModel.setNetworkAlbum(album.name) }
                                        ) { Text(album.displayName) }
                                    }
                                }
                                if (settings.target == WallpaperTarget.BOTH) {
                                    Spacer(Modifier.height(12.dp))
                                    Text("锁屏网络相册", style = MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        NeumorphicChip(settings.lockNetworkAlbumName == null, { viewModel.setLockNetworkAlbum(null) }) {
                                            Text("跟随主屏")
                                        }
                                        topAlbums.filter { it.count > 0 }.forEach { album ->
                                            NeumorphicChip(
                                                selected = settings.lockNetworkAlbumName == album.name,
                                                onClick = { viewModel.setLockNetworkAlbum(album.name) }
                                            ) { Text(album.displayName) }
                                        }
                                    }
                                }
                                if (uiState.networkAlbums.isLoading) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                } else if (uiState.networkAlbums.error.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(uiState.networkAlbums.error, Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error)
                                        TextButton(viewModel::refreshNetworkAlbums) { Text("重试") }
                                    }
                                }
                                if (settings.networkAlbumName != null) {
                                    Text("已指定相册“${settings.networkAlbumName}”，同步 / 独立轮换 / 随机模式均支持按相册筛选。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (!uiState.networkAlbums.isLoading && uiState.networkAlbums.error.isBlank() &&
                                        topAlbums.isNotEmpty() &&
                                        topAlbums.none { it.name == settings.networkAlbumName }) {
                                        Text("当前服务端没有这个相册，请重新选择。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        } else {
                            ChoiceRow(RotationMode.entries, settings.rotationMode, ::rotationLabel, viewModel::setRotationMode)
                        }
                        Spacer(Modifier.height(16.dp))
                        IntervalOptions(settings.intervalMinutes, viewModel::setInterval)
                        Spacer(Modifier.height(16.dp))
                        Text("应用范围", style = MaterialTheme.typography.labelLarge)
                        ChoiceRow(WallpaperTarget.entries, settings.target, ::targetLabel, viewModel::setTarget)
                        Spacer(Modifier.height(12.dp))
                        Text("图片显示", style = MaterialTheme.typography.labelLarge)
                        ChoiceRow(CropMode.entries, settings.cropMode, ::cropModeLabel, viewModel::setCropMode)
                        Text(cropModeDescription(settings.cropMode), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (settings.source == WallpaperSource.LOCAL && settings.albums.isEmpty()) {
                item {
                    SectionCard("从喜欢的照片开始") {
                        Text("选择一个图片文件夹，就能用自己的照片自动更换壁纸。", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(14.dp))
                        NeumorphicPrimaryButton(openAlbums, Modifier.fillMaxWidth()) { Text("添加本地相册") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsPage(uiState: WallpaperUiState, viewModel: WallpaperViewModel, addAlbum: () -> Unit) {
    var selectedUri by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = uiState.imagesByAlbum.values.asSequence().flatten().firstOrNull { it.uri == selectedUri }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = adaptiveGalleryColumns(maxWidth, uiState.settings.galleryColumns)
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${uiState.settings.albums.size} 个本地相册", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(viewModel::refreshImages, enabled = !uiState.isScanning) { Text("重新扫描") }
                    Spacer(Modifier.width(6.dp))
                    NeumorphicPrimaryButton(addAlbum) { Text("添加文件夹") }
                }
                if (uiState.isScanning) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            items(uiState.settings.albums, key = { it.id }) { album ->
                AlbumCard(album, uiState.imagesByAlbum[album.id].orEmpty(), uiState.settings, viewModel, columns) { selectedUri = it.uri }
            }
            if (uiState.settings.albums.isEmpty()) item { EmptyState("收藏你的日常风景", "添加图片文件夹后，点击照片即可预览和设为壁纸。") }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    selected?.let { image ->
        WallpaperPreview(
            name = image.name, model = image.uri, focusKey = image.uri,
            settings = uiState.settings, workStatus = uiState.workStatus,
            onDismiss = { selectedUri = null },
            onApply = { target, crop, focus -> viewModel.setLocalWallpaper(image, target, crop, focus) },
            excluded = image.uri in uiState.settings.excludedUris,
            onToggleExcluded = {
                val wasExcluded = image.uri in uiState.settings.excludedUris
                viewModel.setExcluded(image, !wasExcluded)
                selectedUri = null
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    if (snackbar.showSnackbar(if (wasExcluded) "已恢复参与轮播" else "已从轮播中排除", "撤销") == SnackbarResult.ActionPerformed) {
                        viewModel.setExcluded(image, wasExcluded)
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetworkAlbumsPage(uiState: WallpaperUiState, viewModel: WallpaperViewModel) {
    var selectedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDownloadFileName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = uiState.networkGallery.wallpapers.firstOrNull { it.fileName == selectedFileName }
    val context = LocalContext.current
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val fileName = pendingDownloadFileName
        pendingDownloadFileName = null
        if (granted && fileName != null) viewModel.downloadNetworkWallpaper(fileName)
        else if (!granted && fileName != null) viewModel.onStoragePermissionDenied(fileName)
    }
    val uploadPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val targetFolder = uiState.selectedNetworkAlbum?.name
                ?: uiState.networkAlbums.currentFolder
                ?: ""
            viewModel.adminUploadImage(uri, targetFolder)
        }
    }
    val downloadWallpaper: (String) -> Unit = { fileName ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.downloadNetworkWallpaper(fileName)
        } else {
            pendingDownloadFileName = fileName
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
    val listState = rememberLazyListState()
    val album = uiState.selectedNetworkAlbum
    val mode = uiState.networkGalleryMode
    val gallery = uiState.networkGallery
    val albums = uiState.networkAlbums
    val canGoBack = mode != null || albums.currentFolder != null
    BackHandler(enabled = canGoBack) { viewModel.closeNetworkAlbum() }
    LaunchedEffect(Unit) { if (albums.albums.isEmpty() && albums.currentFolder == null) viewModel.refreshNetworkAlbums(null) }
    val positionKey = "${mode}:${album?.name}:${albums.currentFolder}:${gallery.offset}"
    var previousPositionKey by rememberSaveable { mutableStateOf(positionKey) }
    LaunchedEffect(positionKey) {
        if (previousPositionKey != positionKey) {
            listState.scrollToItem(0)
            previousPositionKey = positionKey
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = adaptiveGalleryColumns(maxWidth, uiState.settings.galleryColumns)
        LazyColumn(
            modifier = Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (canGoBack) TextButton(viewModel::closeNetworkAlbum) { Text("返回") }
                    Column(Modifier.weight(1f)) {
                        val headerTitle = when (mode) {
                            NetworkGalleryMode.RECENT -> "近 30 天上新"
                            NetworkGalleryMode.FAVORITES -> "我的收藏"
                            NetworkGalleryMode.ALBUM -> album?.displayName ?: "相册"
                            null -> albums.currentFolder?.substringAfterLast('/') ?: "全部相册"
                        }
                        val headerCount = if (mode == null) albums.totalCount else gallery.totalCount
                        Text(headerTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$headerCount 张壁纸", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (uiState.isAdminLoggedIn && (mode == null || mode == NetworkGalleryMode.ALBUM)) {
                        TextButton(
                            onClick = { uploadPickerLauncher.launch("image/*") },
                            enabled = !uiState.isAdminBusy
                        ) { Text(if (uiState.isAdminBusy) "上传中…" else "上传") }
                    }
                    TextButton({ if (mode == null) viewModel.refreshNetworkAlbums() else viewModel.refreshNetworkGallery() },
                        enabled = !(if (mode == null) albums.isLoading else gallery.isLoading)) { Text("刷新") }
                }
                if (mode == null && albums.currentFolder == null) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeumorphicChip(selected = false, onClick = viewModel::openRecentGallery) {
                            Text("近 30 天上新")
                        }
                        NeumorphicChip(selected = false, onClick = viewModel::openFavoritesGallery) {
                            Text("我的收藏（${uiState.settings.favoriteNetworkNames.size}）")
                        }
                    }
                }
            }
            val loading = if (mode == null) albums.isLoading else gallery.isLoading
            val error = if (mode == null) albums.error else gallery.error
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (error.isNotBlank()) item {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton({ if (mode == null) viewModel.refreshNetworkAlbums() else viewModel.refreshNetworkGallery() }, enabled = !loading) { Text("重新加载") }
                    }
                }
            }
            if (mode == null) {
                items(albums.albums.chunked(columns)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { item ->
                            Column(
                                Modifier
                                    .weight(1f)
                                    .neumorphicRaised(cornerRadius = 20.dp, elevation = 5.dp, blurRadius = 12.dp)
                                    .clickable { viewModel.openNetworkAlbum(item) }
                                    .padding(8.dp)
                            ) {
                                GalleryImage(
                                    item.coverUrl,
                                    item.displayName,
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.72f)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Text(
                                    item.displayName,
                                    Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (item.hasAlbums) "${item.count} 张 · 含子相册" else "${item.count} 张",
                                    Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (!loading && error.isBlank() && albums.albums.isEmpty()) item { EmptyState("图库还没有图片", "刷新试试，或切换到本地相册添加照片。") }
            } else {
                items(gallery.wallpapers.chunked(columns)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { item ->
                            val isFav = item.fileName in uiState.settings.favoriteNetworkNames
                            val isExcluded = item.fileName in uiState.settings.excludedNetworkNames
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(0.62f)
                                    .neumorphicRaised(cornerRadius = 16.dp, elevation = 4.dp, blurRadius = 10.dp)
                                    .clickable { selectedFileName = item.fileName }
                                    .padding(4.dp)
                            ) {
                                GalleryImage(
                                    item.thumbnailUrl,
                                    item.fileName,
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .alpha(if (isExcluded) 0.5f else 1f)
                                )
                                if (isFav) {
                                    Surface(
                                        Modifier.align(Alignment.TopEnd).padding(6.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("★", Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            color = Color(0xFFFFD54F), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                val bottomTag = when {
                                    isExcluded -> "已排除"
                                    !item.postedAt.isNullOrBlank() -> item.postedAt.take(10)
                                    else -> null
                                }
                                if (bottomTag != null) {
                                    Surface(
                                        Modifier.align(Alignment.BottomCenter).padding(6.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(bottomTag, Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (gallery.totalCount > 0) item {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeumorphicButton(viewModel::previousNetworkGalleryPage, Modifier.weight(1f), enabled = !loading && gallery.hasPreviousPage) { Text("上一页") }
                        Box(
                            Modifier
                                .neumorphicInset(cornerRadius = 14.dp, depth = 3.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${gallery.pageIndex + 1} / ${gallery.pageCount}", style = MaterialTheme.typography.labelLarge)
                        }
                        NeumorphicButton(viewModel::nextNetworkGalleryPage, Modifier.weight(1f), enabled = !loading && gallery.hasNextPage) { Text("下一页") }
                    }
                }
                if (!loading && error.isBlank() && gallery.wallpapers.isEmpty()) {
                    item {
                        EmptyState(
                            when (mode) {
                                NetworkGalleryMode.RECENT -> "近 30 天暂无上新"
                                NetworkGalleryMode.FAVORITES -> "还没有收藏的壁纸"
                                NetworkGalleryMode.ALBUM -> "相册还是空的"
                            },
                            when (mode) {
                                NetworkGalleryMode.FAVORITES -> "在图库预览页点击收藏，喜欢的壁纸会出现在这里。"
                                else -> "返回挑选其他相册。"
                            }
                        )
                    }
                }
            }
        }
    }
    selected?.let { wallpaper ->
        WallpaperPreview(
            name = wallpaper.fileName.substringAfterLast('/'),
            model = wallpaper.imageUrl,
            focusKey = wallpaper.fileName,
            settings = uiState.settings,
            workStatus = uiState.workStatus,
            onDismiss = { selectedFileName = null },
            onApply = { target, crop, focus -> viewModel.setNetworkWallpaper(wallpaper.fileName, target, crop, focus) },
            downloadInProgress = wallpaper.fileName in uiState.downloadingFileNames,
            downloadMessage = uiState.downloadMessages[wallpaper.fileName].orEmpty(),
            onDownload = { downloadWallpaper(wallpaper.fileName) },
            excluded = wallpaper.fileName in uiState.settings.excludedNetworkNames,
            onToggleExcluded = { viewModel.toggleExcludedNetwork(wallpaper.fileName) },
            isFavorite = wallpaper.fileName in uiState.settings.favoriteNetworkNames,
            onToggleFavorite = { viewModel.toggleFavoriteNetwork(wallpaper.fileName) },
            onDelete = if (uiState.isAdminLoggedIn) {
                {
                    selectedFileName = null
                    viewModel.adminDeleteWallpaper(wallpaper.fileName)
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumCard(
    album: WallpaperAlbum,
    images: List<WallpaperImage>,
    settings: AppSettings,
    viewModel: WallpaperViewModel,
    columns: Int,
    onOpen: (WallpaperImage) -> Unit
) {
    var manage by rememberSaveable(album.id) { mutableStateOf(false) }
    var page by rememberSaveable(album.id, settings.galleryPageSize) { mutableStateOf(0) }
    val pageCount = ((images.size + settings.galleryPageSize - 1) / settings.galleryPageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, pageCount - 1)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${images.size} 张 · ${images.count { it.uri !in settings.excludedUris }} 张参与轮播", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton({ manage = !manage }) { Text(if (manage) "完成" else "管理") }
        }
        if (manage) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NeumorphicChip(
                    selected = settings.albumFor(WallpaperTarget.HOME)?.id == album.id,
                    onClick = { viewModel.setHomeAlbum(album.id) }
                ) { Text("主屏幕使用") }
                NeumorphicChip(
                    selected = settings.albumFor(WallpaperTarget.LOCK)?.id == album.id,
                    onClick = { viewModel.setLockAlbum(album.id) }
                ) { Text("锁屏使用") }
            }
            Text("主屏幕：${settings.albumFor(WallpaperTarget.HOME)?.name.orEmpty()} · 锁屏：${settings.albumFor(WallpaperTarget.LOCK)?.name.orEmpty()}", style = MaterialTheme.typography.bodySmall)
            SettingSwitch("扫描子文件夹", album.includeSubfolders) { viewModel.setIncludeSubfolders(album, it) }
            TextButton({ viewModel.removeAlbum(album) }) { Text("移除相册", color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(10.dp))
        images.drop(safePage * settings.galleryPageSize).take(settings.galleryPageSize).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { image ->
                    val excluded = image.uri in settings.excludedUris
                    Box(Modifier.weight(1f).aspectRatio(0.62f).clip(RoundedCornerShape(16.dp)).clickable { onOpen(image) }) {
                        GalleryImage(image.uri, image.name, Modifier.fillMaxSize().alpha(if (excluded) 0.5f else 1f))
                        if (excluded) Surface(Modifier.align(Alignment.BottomCenter).padding(6.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(10.dp)) { Text("已排除", Modifier.padding(horizontal = 6.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall) }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (images.isEmpty()) Text("暂无图片，请检查文件夹或重新扫描。", style = MaterialTheme.typography.bodySmall)
        if (pageCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton({ page = safePage - 1 }, enabled = safePage > 0) { Text("上一页") }
            Text("${safePage + 1} / $pageCount", style = MaterialTheme.typography.labelLarge)
            TextButton({ page = safePage + 1 }, enabled = safePage < pageCount - 1) { Text("下一页") }
        }
    }
}

@Composable
private fun HistoryPage(settings: AppSettings, viewModel: WallpaperViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PageTitle("更换历史", "最多保留最近 50 条成功和失败记录")
            if (settings.history.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                NeumorphicButton(viewModel::clearHistory, Modifier.fillMaxWidth()) { Text("清空历史") }
            }
        }
        items(settings.history) { entry ->
            val neu = LocalNeumorphicColors.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicRaised(
                        cornerRadius = 20.dp,
                        elevation = 5.dp,
                        blurRadius = 12.dp,
                        surfaceColor = if (entry.success) neu.surface else MaterialTheme.colorScheme.errorContainer
                    )
            ) {
                Column(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .neumorphicInset(cornerRadius = 14.dp, depth = 3.dp)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (entry.imageUri.isNotBlank()) {
                            GalleryImage(entry.imageUri, entry.imageName, Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)))
                        } else {
                            Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.imageName, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${targetLabel(entry.target)} · ${formatTime(entry.timestamp)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (entry.message.isNotBlank()) Text(entry.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier
                            .neumorphicInset(cornerRadius = 10.dp, depth = 2.dp)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            if (entry.success) "成功" else "跳过",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (entry.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
                val netName = entry.networkFileName
                if (netName != null) {
                    val isFav = netName in settings.favoriteNetworkNames
                    val isExcluded = netName in settings.excludedNetworkNames
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton({ viewModel.toggleFavoriteNetwork(netName) }) {
                            Text(if (isFav) "★ 已收藏" else "☆ 收藏", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton({ viewModel.toggleExcludedNetwork(netName) }) {
                            Text(if (isExcluded) "恢复轮换" else "不再随机", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton({ viewModel.downloadNetworkWallpaper(netName) }) {
                            Text("保存原图", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                }
            }
        }
        if (settings.history.isEmpty()) item { EmptyState("暂无记录", "更换壁纸后会在这里显示") }
    }
}

@Composable
private fun SettingsPage(
    settings: AppSettings,
    networkConnection: NetworkConnection,
    currentWifiSsid: String?,
    connectionStatus: ServerConnectionStatus,
    isAdminLoggedIn: Boolean,
    isAdminBusy: Boolean,
    viewModel: WallpaperViewModel,
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onShowUpdate: () -> Unit,
    onNotificationPermission: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onBatterySettings: () -> Unit,
    onPinShortcut: () -> Unit,
    onPinWidget: () -> Unit,
    onAddTile: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (maxWidth >= 640.dp) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { PageTitle("设置", "让壁纸更贴合你的使用习惯") }
            item { DesktopProtectionCard(settings.desktopProtectionEnabled, viewModel::setDesktopProtection) }
            item { ActiveHoursCard(settings, viewModel) }
            item {
                SectionCard("图库布局") {
                    Text("每行列数", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(listOf(2, 3, 4), settings.galleryColumns, { "$it 列" }, viewModel::setGalleryColumns)
                    Spacer(Modifier.height(12.dp))
                    Text("每页行数", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow((3..8).toList(), settings.galleryRows, { "$it 行" }, viewModel::setGalleryRows)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "每页 ${settings.galleryPageSize} 张图片；宽屏会自动增加显示列数。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                SectionCard("通知与后台") {
                    SettingSwitch("更换成功后通知", settings.notificationsEnabled) { enabled ->
                        if (enabled) onNotificationPermission() else viewModel.setNotifications(false)
                    }
                    Text("部分品牌手机会限制后台任务，可在系统中允许本应用后台运行。", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    NeumorphicButton(onBatterySettings, Modifier.fillMaxWidth()) { Text("打开电池优化设置") }
                }
            }
            item {
                SectionCard("外观") {
                    Text("显示模式", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(AppThemeMode.entries, settings.themeMode, {
                        when (it) { AppThemeMode.SYSTEM -> "跟随系统"; AppThemeMode.LIGHT -> "浅色"; AppThemeMode.DARK -> "深色" }
                    }, viewModel::setTheme)
                    Spacer(Modifier.height(12.dp))
                    Text("主题颜色", style = MaterialTheme.typography.labelLarge)
                    AccentPicker(settings.accentStyle, viewModel::setAccent)
                }
            }
            item {
                SectionCard("一键快捷方式") {
                    Text("可通过应用图标、桌面小组件或系统快速设置立即控制壁纸。")
                    Spacer(Modifier.height(14.dp))
                    NeumorphicPrimaryButton(onPinWidget, Modifier.fillMaxWidth()) { Text("添加桌面控制小组件") }
                    Spacer(Modifier.height(12.dp))
                    NeumorphicButton(onAddTile, Modifier.fillMaxWidth()) { Text("添加快速设置磁贴") }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onPinShortcut, Modifier.fillMaxWidth()) { Text("添加一键更换图标") }
                    Text(
                        "开启更换通知后，还可以直接使用上一张、下一张和暂停一天。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                ApiBaseUrlCard(
                    settings.wifiApiBaseUrl,
                    settings.mobileApiBaseUrl,
                    settings.wifiSsid.orEmpty(),
                    networkConnection,
                    currentWifiSsid,
                    connectionStatus,
                    viewModel::refreshNetworkConnection,
                    viewModel::setApiBaseUrls,
                    viewModel::testServerConnection
                )
            }
            item {
                AdminManagementCard(
                    isLoggedIn = isAdminLoggedIn,
                    isBusy = isAdminBusy,
                    onLogin = viewModel::adminLogin,
                    onLogout = viewModel::adminLogout
                )
            }
            item { AppUpdateCard(updateState, onCheckForUpdates, onShowUpdate) }
            item {
                SectionCard("备份与恢复") {
                    Text("导出轮播、主题、排除列表和相册配置。导入后可能需要重新授权文件夹。")
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NeumorphicButton(onExport, Modifier.weight(1f)) { Text("导出设置") }
                        NeumorphicButton(onImport, Modifier.weight(1f)) { Text("导入设置") }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "自动壁纸 ${BuildConfig.VERSION_NAME} · Android 7.0+",
                    Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun AppUpdateCard(
    state: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onShowUpdate: () -> Unit
) {
    val available = state.availableUpdate
    SectionCard("应用更新") {
        Text("当前版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Stable")
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                state.isChecking -> "正在检查更新…"
                available != null -> "发现新版本 ${available.version} (${available.versionCode})"
                state.message.isNotBlank() -> state.message
                else -> "启动后会自动检查新版本"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        NeumorphicPrimaryButton(
            onClick = if (available != null) onShowUpdate else onCheckForUpdates,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isChecking && !state.isDownloading
        ) {
            Text(if (available != null) "查看更新" else "检查更新")
        }
    }
}

@Composable
private fun AppUpdateDialog(
    state: AppUpdateState,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    val info = state.availableUpdate ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本 ${info.version}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("版本号 ${info.versionCode}${formatFileSize(info.size)?.let { " · $it" }.orEmpty()}")
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(info.notes)
                }
                if (state.isDownloading) {
                    Spacer(Modifier.height(16.dp))
                    val progress = state.downloadProgress
                    if (progress == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "已下载 ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (state.message.isNotBlank() && !state.isDownloading) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onInstall, enabled = !state.isDownloading) {
                Text(
                    when {
                        state.isDownloading -> "下载中…"
                        state.downloadedApk != null -> "安装"
                        else -> "下载并安装"
                    }
                )
            }
        },
        dismissButton = {
            if (!state.isDownloading) TextButton(onDismiss) { Text("稍后") }
        }
    )
}

private fun formatFileSize(bytes: Long): String? = when {
    bytes <= 0 -> null
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun ApiBaseUrlCard(
    wifiUrl: String,
    mobileUrl: String,
    wifiSsid: String,
    connection: NetworkConnection,
    currentWifiSsid: String?,
    connectionStatus: ServerConnectionStatus,
    onRefreshNetwork: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onTestConnection: (String) -> Unit
) {
    val context = LocalContext.current
    var wifiValue by rememberSaveable(wifiUrl) { mutableStateOf(wifiUrl) }
    var mobileValue by rememberSaveable(mobileUrl) { mutableStateOf(mobileUrl) }
    var ssidValue by rememberSaveable(wifiSsid) { mutableStateOf(wifiSsid) }
    var permissionRefresh by remember { mutableStateOf(0) }
    val wifiValid = NetworkWallpaperClient.normalizeBaseUrl(wifiValue) != null
    val mobileValid = NetworkWallpaperClient.normalizeBaseUrl(mobileValue) != null
    val fineLocationGranted = remember(permissionRefresh) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
    val backgroundLocationGranted = remember(permissionRefresh) {
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
    val fineLocationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRefresh++
        onRefreshNetwork()
    }
    val backgroundLocationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionRefresh++
        onRefreshNetwork()
    }
    val appSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permissionRefresh++
        onRefreshNetwork()
    }
    SectionCard("接口网址") {
        Text(
            when {
                connection == NetworkConnection.WIFI &&
                    (wifiSsid.isBlank() || wifiSsid == currentWifiSsid) -> "当前使用 Wi-Fi 地址"
                connection == NetworkConnection.CELLULAR -> "当前使用移动数据地址"
                connection == NetworkConnection.WIFI -> "当前使用移动数据地址（Wi-Fi 名称未匹配或无法识别）"
                else -> "当前使用移动数据地址（其他网络）"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = wifiValue,
            onValueChange = { wifiValue = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Wi-Fi 时的 API 地址") },
            placeholder = { Text(NetworkWallpaperClient.BASE_URL) },
            supportingText = {
                Text(if (wifiValid) "支持 HTTP 和 HTTPS 地址" else "网址格式无效")
            },
            isError = !wifiValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = ssidValue,
            onValueChange = { ssidValue = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("指定 Wi-Fi 名称（可选）") },
            supportingText = { Text("留空表示所有 Wi-Fi；填写后仅名称完全匹配时使用上方地址") },
            singleLine = true
        )
        if (currentWifiSsid != null) {
            TextButton({ ssidValue = currentWifiSsid }) { Text("使用当前 Wi-Fi：$currentWifiSsid") }
        }
        if (ssidValue.isNotBlank()) {
            Text(
                when {
                    !fineLocationGranted -> "读取 Wi-Fi 名称需要精确位置权限"
                    !backgroundLocationGranted -> "后台自动更换还需要始终允许位置权限；在应用权限的“位置信息”中选择“始终允许”"
                    connection == NetworkConnection.WIFI && currentWifiSsid == null -> "未读取到当前 Wi-Fi 名称，请检查系统定位是否开启"
                    else -> "已启用 Wi-Fi 名称匹配"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!fineLocationGranted || !backgroundLocationGranted) {
                TextButton({
                    when {
                        !fineLocationGranted -> fineLocationLauncher.launch(arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ))
                        Build.VERSION.SDK_INT == 29 -> backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        else -> appSettingsLauncher.launch(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "package:${context.packageName}".toUri())
                        )
                    }
                }) { Text(if (fineLocationGranted) "授权后台识别" else "授权读取 Wi-Fi 名称") }
            } else if (connection == NetworkConnection.WIFI && currentWifiSsid == null) {
                TextButton({ permissionRefresh++; onRefreshNetwork() }) { Text("重新检测") }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = mobileValue,
            onValueChange = { mobileValue = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("移动数据时的 API 地址") },
            placeholder = { Text(NetworkWallpaperClient.BASE_URL) },
            supportingText = {
                Text(if (mobileValid) "其他网络也使用此地址" else "网址格式无效")
            },
            isError = !mobileValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true
        )
        Spacer(Modifier.height(10.dp))
        val activeDraftUrl = if (connection == NetworkConnection.WIFI &&
            (ssidValue.isBlank() || ssidValue.trim() == currentWifiSsid)
        ) wifiValue else mobileValue
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NeumorphicButton(
                onClick = { onTestConnection(activeDraftUrl) },
                modifier = Modifier.weight(1f),
                enabled = !connectionStatus.isTesting && NetworkWallpaperClient.normalizeBaseUrl(activeDraftUrl) != null
            ) { Text(if (connectionStatus.isTesting) "测试中…" else "测试连接") }
            NeumorphicPrimaryButton(
                onClick = { onSave(wifiValue, mobileValue, ssidValue) },
                modifier = Modifier.weight(1f),
                enabled = wifiValid && mobileValid &&
                    (NetworkWallpaperClient.normalizeBaseUrl(wifiValue) != wifiUrl ||
                        NetworkWallpaperClient.normalizeBaseUrl(mobileValue) != mobileUrl ||
                        ssidValue.trim() != wifiSsid)
            ) { Text("保存网址") }
        }
        if (connectionStatus.message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                connectionStatus.message,
                style = MaterialTheme.typography.bodySmall,
                color = when (connectionStatus.success) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun AdminManagementCard(
    isLoggedIn: Boolean,
    isBusy: Boolean,
    onLogin: (String) -> Unit,
    onLogout: () -> Unit
) {
    var showLoginDialog by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    SectionCard("服务端管理") {
        Text(
            if (isLoggedIn) "已登录管理员会话，可在网络图库直接上传新图片或删除壁纸。"
            else "登录后可在图库内直接上传图片到服务端或删除壁纸（仅当前会话有效，不保存明文密码）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        if (isLoggedIn) {
            NeumorphicButton(onLogout, Modifier.fillMaxWidth(), enabled = !isBusy) {
                Text("退出管理员登录")
            }
        } else {
            NeumorphicButton({ showLoginDialog = true }, Modifier.fillMaxWidth(), enabled = !isBusy) {
                Text(if (isBusy) "登录中…" else "登录服务端管理")
            }
        }
    }
    if (showLoginDialog) {
        AlertDialog(
            onDismissRequest = { showLoginDialog = false; password = "" },
            title = { Text("登录服务端管理") },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("管理密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val submitted = password
                        password = ""
                        showLoginDialog = false
                        onLogin(submitted)
                    },
                    enabled = password.isNotBlank() && !isBusy
                ) { Text("登录") }
            },
            dismissButton = {
                TextButton({ showLoginDialog = false; password = "" }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun IntervalOptions(currentMinutes: Long, onSave: (Long) -> Unit) {
    val presets = listOf(5L, 30L, 60L)
    var custom by rememberSaveable(currentMinutes) { mutableStateOf(currentMinutes !in presets) }
    val initial = displayInterval(currentMinutes)
    var value by rememberSaveable(currentMinutes) { mutableStateOf(initial.first.toString()) }
    var unit by rememberSaveable(currentMinutes) { mutableStateOf(initial.second) }
    Text("切换间隔", style = MaterialTheme.typography.labelLarge)
    ChoiceRow(presets + 0L, if (custom) 0L else currentMinutes,
        { if (it == 0L) "自定义" else formatInterval(it) }) {
        custom = it == 0L
        if (it != 0L) onSave(it)
    }
    if (custom) {
        val minutes = (value.toLongOrNull() ?: 0) * unit.minutes
        OutlinedTextField(value, { if (it.all(Char::isDigit) && it.length <= 5) value = it }, Modifier.fillMaxWidth(),
            label = { Text("间隔数值") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
            isError = value.isNotBlank() && minutes < 5,
            supportingText = { Text("最短 5 分钟") })
        ChoiceRow(IntervalUnit.entries, unit, { it.label }) { unit = it }
        TextButton({ onSave(minutes) }, enabled = minutes >= 5 && minutes != currentMinutes) { Text("保存自定义间隔") }
    }
    Text("实际更换时间可能受系统省电影响。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ActiveHoursCard(settings: AppSettings, viewModel: WallpaperViewModel) {
    var editingStart by rememberSaveable { mutableStateOf<Boolean?>(null) }
    editingStart?.let { isStart ->
        HourPickerDialog(
            title = if (isStart) "开始时间" else "结束时间",
            initialHour = if (isStart) settings.activeStartHour else settings.activeEndHour,
            onDismiss = { editingStart = null },
            onConfirm = { hour ->
                viewModel.setActiveHours(settings.activeHoursEnabled, if (isStart) hour else settings.activeStartHour,
                    if (isStart) settings.activeEndHour else hour)
                editingStart = null
            }
        )
    }
    SectionCard("每日生效时间") {
        SettingSwitch("仅在指定时间自动更换", settings.activeHoursEnabled) {
            viewModel.setActiveHours(it, settings.activeStartHour, settings.activeEndHour)
        }
        if (settings.activeHoursEnabled) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(true, false).forEach { isStart ->
                    val hour = if (isStart) settings.activeStartHour else settings.activeEndHour
                    NeumorphicButton({ editingStart = isStart }, Modifier.weight(1f)) {
                        Text("${if (isStart) "开始" else "结束"}  %02d:00".format(hour))
                    }
                }
            }
            Text(when {
                settings.activeStartHour == settings.activeEndHour -> "开始和结束相同，全天生效。"
                settings.activeStartHour > settings.activeEndHour -> "时间段跨越午夜，次日结束。"
                else -> "在此时间段内自动更换，手动更换不受限制。"
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else Text("全天可自动更换", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(values: List<T>, selected: T?, label: (T) -> String, onSelected: (T) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        values.forEach { value ->
            NeumorphicChip(selected = selected == value, onClick = { onSelected(value) }) {
                Text(label(value))
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChecked).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .neumorphicRaised(cornerRadius = 24.dp, elevation = 6.dp, blurRadius = 14.dp)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun AppHeader(settings: AppSettings) {
    val latest = settings.history.firstOrNull { it.success && it.imageUri.isNotBlank() }
    val hasImage = latest != null
    val contentColor = if (hasImage) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryContentColor = if (hasImage) Color.White.copy(alpha = 0.84f) else MaterialTheme.colorScheme.onSurfaceVariant
    val neu = LocalNeumorphicColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .neumorphicRaised(cornerRadius = 26.dp, elevation = 8.dp, blurRadius = 18.dp)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (hasImage) {
                        Brush.verticalGradient(listOf(neu.recessedSurface, neu.surface))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                neu.surface,
                                neu.recessedSurface
                            )
                        )
                    }
                )
        ) {
            latest?.let { entry ->
                AsyncImage(
                    model = entry.imageUri.toUri(),
                    contentDescription = entry.imageName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.18f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
            }
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Box(
                    modifier = if (hasImage) {
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                    } else {
                        Modifier.neumorphicInset(cornerRadius = 99.dp, depth = 2.dp)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        settings.isEnabled && hasImage -> Color(0xFFA8F0BE)
                                        settings.isEnabled -> Color(0xFF2E7D5B)
                                        hasImage -> Color.White.copy(alpha = 0.6f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (settings.isEnabled) "自动轮播中" else "等待开启",
                            color = contentColor,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (latest == null) "SOFT NEUMORPHIC" else "CURRENT WALLPAPER",
                    color = secondaryContentColor,
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (latest == null) "柔光与触感之间" else "上次使用的壁纸",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    latest?.let { "${formatTime(it.timestamp)} · ${targetLabel(it.target)}" }
                        ?: if (settings.isEnabled) "每一次点亮，都遇见一幅新风景。" else "开启轮播，让喜欢的图片自然出现。",
                    color = secondaryContentColor,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .neumorphicInset(cornerRadius = 30.dp, depth = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("◇", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun rotationLabel(mode: RotationMode) = when (mode) {
    RotationMode.SEQUENTIAL -> "顺序"
    RotationMode.RANDOM -> "随机"
    RotationMode.SHUFFLE -> "随机不重复"
}

private fun networkModeLabel(mode: NetworkMode) = when (mode) {
    NetworkMode.CURRENT -> "同步（推荐）"
    NetworkMode.NEXT -> "独立轮换"
    NetworkMode.RANDOM -> "随机"
}

private fun networkModeDescription(mode: NetworkMode) = when (mode) {
    NetworkMode.CURRENT -> "所有设备在同一 15 分钟窗口使用同一张图片"
    NetworkMode.NEXT -> "使用服务端共享队列，适合只有一台设备的场景"
    NetworkMode.RANDOM -> "每次从服务端随机获取一张图片"
}

internal fun targetLabel(target: WallpaperTarget) = when (target) {
    WallpaperTarget.HOME -> "主屏幕"
    WallpaperTarget.LOCK -> "锁定屏幕"
    WallpaperTarget.BOTH -> "主屏幕和锁屏"
}

internal fun cropModeLabel(mode: CropMode) = when (mode) {
    CropMode.SMART -> "智能"
    CropMode.FILL -> "居中裁剪"
    CropMode.FIT -> "完整显示"
    CropMode.BLUR -> "柔焦背景"
}

internal fun cropModeDescription(mode: CropMode) = when (mode) {
    CropMode.SMART -> "根据图片与屏幕方向自动选择裁剪或柔焦补边"
    CropMode.FILL -> "填满整个屏幕，超出部分从中心裁剪，不产生黑边"
    CropMode.FIT -> "保留完整图片，空余区域使用图片边缘柔焦填充"
    CropMode.BLUR -> "完整显示主体，并使用更明显的柔焦背景填满屏幕"
}

private fun displayInterval(minutes: Long): Pair<Long, IntervalUnit> = when {
    minutes >= 1_440 && minutes % 1_440 == 0L -> minutes / 1_440 to IntervalUnit.DAYS
    minutes >= 60 && minutes % 60 == 0L -> minutes / 60 to IntervalUnit.HOURS
    else -> minutes to IntervalUnit.MINUTES
}

private fun formatInterval(minutes: Long): String = when {
    minutes % 1_440 == 0L -> "${minutes / 1_440} 天"
    minutes % 60 == 0L -> "${minutes / 60} 小时"
    else -> "$minutes 分钟"
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(timestamp))

private fun formatPauseTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(timestamp))
