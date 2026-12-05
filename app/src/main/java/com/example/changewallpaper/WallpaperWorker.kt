package com.example.changewallpaper

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.io.IOException
import java.util.concurrent.TimeUnit

class WallpaperWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = workerMutex.withLock {
        val store = SettingsStore.get(applicationContext)
        val recurringSlot = inputData.getString(KEY_RECURRING_SLOT)
        try {
            var settings = store.read()
            val forced = inputData.getBoolean(KEY_FORCED, false)
            if (!forced && !settings.isEnabled) {
                return@withLock Result.success(output("自动更换已关闭"))
            }
            if (!forced && settings.isPaused()) {
                return@withLock Result.success(output("自动更换已暂停"))
            }
            if (!forced && settings.activeHoursEnabled && !isWithinActiveHours(settings)) {
                return@withLock Result.success(output("当前不在生效时间段"))
            }
            // Forced/manual jobs also honor the policy when the user has enabled it.
            DesktopWallpaperGuard.requireDesktop(applicationContext, settings.desktopProtectionEnabled)
            settings = settings.copy(
                target = inputData.getString(KEY_TARGET)?.let(WallpaperTarget::from) ?: settings.target,
                cropMode = inputData.getString(KEY_CROP_MODE)?.let(CropMode::from) ?: settings.cropMode
            )
            val localUri = inputData.getString(KEY_LOCAL_URI)
            if (localUri != null) {
                return@withLock changeSelectedLocalWallpaper(store, settings, localUri)
            }
            val networkFileName = inputData.getString(KEY_NETWORK_FILE)
            if (networkFileName != null || settings.source == WallpaperSource.NETWORK) {
                return@withLock changeNetworkWallpaper(store, settings, networkFileName)
            }
            if (settings.albums.isEmpty()) {
                store.update { it.copy(lastError = "尚未添加壁纸相册") }
                return@withLock Result.failure(output("尚未添加壁纸相册"))
            }

            val command = runCatching {
                RunCommand.valueOf(inputData.getString(KEY_COMMAND) ?: RunCommand.NEXT.name)
            }.getOrDefault(RunCommand.NEXT)
            val targets = when (settings.target) {
                WallpaperTarget.HOME -> listOf(WallpaperTarget.HOME)
                WallpaperTarget.LOCK -> listOf(WallpaperTarget.LOCK)
                WallpaperTarget.BOTH -> {
                    if (settings.albumFor(WallpaperTarget.HOME)?.id == settings.albumFor(WallpaperTarget.LOCK)?.id) {
                        listOf(WallpaperTarget.BOTH)
                    } else listOf(WallpaperTarget.HOME, WallpaperTarget.LOCK)
                }
            }

            var lastSuccess: HistoryEntry? = null
            var failureMessage = ""
            for (target in targets) {
                val album = settings.albumFor(target)
                if (album == null) {
                    failureMessage = "没有为${target.label()}选择相册"
                    continue
                }
                val images = try {
                    WallpaperScanner.scan(applicationContext, album)
                } catch (_: SecurityException) {
                    failureMessage = "相册“${album.name}”访问权限已失效"
                    emptyList()
                } catch (exception: Exception) {
                    failureMessage = exception.message ?: "无法扫描相册“${album.name}”"
                    emptyList()
                }
                if (images.isEmpty()) {
                    if (failureMessage.isBlank()) failureMessage = "相册“${album.name}”内没有可用图片"
                    continue
                }

                val attempted = mutableSetOf<String>()
                var applied = false
                while (attempted.size < images.size) {
                    val choice = SelectionLogic.select(
                        images = images,
                        settings = settings.copy(excludedUris = settings.excludedUris + attempted),
                        albumId = album.id,
                        command = command
                    ) ?: break
                    attempted += choice.image.uri
                    try {
                        WallpaperRenderer.apply(
                            applicationContext,
                            choice.image,
                            settings.cropMode,
                            target,
                            settings.desktopProtectionEnabled,
                            settings.cropFocusFor(choice.image.uri)
                        )
                        val entry = HistoryEntry(
                            System.currentTimeMillis(),
                            choice.image.name,
                            choice.image.uri,
                            target,
                            true
                        )
                        settings = store.update { current ->
                            current.copy(
                                indexes = current.indexes + (album.id to choice.nextIndex),
                                recentUris = choice.recentUris,
                                history = (listOf(entry) + current.history).take(MAX_HISTORY),
                                lastError = ""
                            )
                        }
                        lastSuccess = entry
                        applied = true
                        break
                    } catch (exception: WallpaperChangeDeferredException) {
                        throw exception
                    } catch (exception: kotlinx.coroutines.CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        failureMessage = "已跳过 ${choice.image.name}：${exception.message ?: "图片不可用"}"
                        val failedEntry = HistoryEntry(
                            System.currentTimeMillis(),
                            choice.image.name,
                            choice.image.uri,
                            target,
                            false,
                            failureMessage
                        )
                        settings = store.update { current ->
                            val remainingCount = (images.count { image ->
                                image.uri !in current.excludedUris && image.uri != choice.image.uri
                            }).coerceAtLeast(1)
                            current.copy(
                                indexes = current.indexes + (album.id to (choice.selectedIndex % remainingCount)),
                                excludedUris = current.excludedUris + choice.image.uri,
                                history = (listOf(failedEntry) + current.history).take(MAX_HISTORY),
                                lastError = failureMessage
                            )
                        }
                    }
                }
                if (!applied && failureMessage.isBlank()) failureMessage = "所有图片都已排除或无法使用"
            }

            if (lastSuccess != null) {
                if (settings.notificationsEnabled) showNotification(lastSuccess!!)
                Result.success(output("已更换为 ${lastSuccess!!.imageName}"))
            } else {
                store.update { it.copy(lastError = failureMessage.ifBlank { "更换壁纸失败" }) }
                Result.failure(output(failureMessage.ifBlank { "更换壁纸失败" }))
            }
        } catch (exception: WallpaperChangeDeferredException) {
            Result.success(output(exception.message.orEmpty()))
        } finally {
            store.pruneNetworkHistory()
            if (recurringSlot != null && !isStopped) {
                val latest = store.read()
                if (latest.isEnabled) {
                    WallpaperScheduler.scheduleNext(
                        applicationContext,
                        latest.intervalMinutes,
                        latest.source,
                        recurringSlot
                    )
                }
            }
        }
    }

    private suspend fun changeSelectedLocalWallpaper(store: SettingsStore, settings: AppSettings, uri: String): Result {
        val image = WallpaperImage(
            albumId = "",
            uri = uri,
            name = inputData.getString(KEY_LOCAL_NAME) ?: "所选壁纸"
        )
        return try {
            WallpaperRenderer.apply(
                applicationContext,
                image,
                settings.cropMode,
                settings.target,
                settings.desktopProtectionEnabled,
                settings.cropFocusFor(uri)
            )
            val entry = HistoryEntry(System.currentTimeMillis(), image.name, uri, settings.target, true)
            store.update { current ->
                current.copy(history = (listOf(entry) + current.history).take(MAX_HISTORY), lastError = "")
            }
            if (settings.notificationsEnabled) showNotification(entry)
            Result.success(output("已更换为 ${image.name}"))
        } catch (exception: WallpaperChangeDeferredException) {
            throw exception
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (exception: Exception) {
            val message = exception.message ?: "无法使用此图片，请重新授权相册或选择其他图片"
            val entry = HistoryEntry(System.currentTimeMillis(), image.name, uri, settings.target, false, message)
            store.update { current ->
                current.copy(history = (listOf(entry) + current.history).take(MAX_HISTORY), lastError = message)
            }
            Result.failure(output(message))
        }
    }

    private suspend fun changeNetworkWallpaper(
        store: SettingsStore,
        settings: AppSettings,
        fileName: String?
    ): Result {
        val command = runCatching {
            RunCommand.valueOf(inputData.getString(KEY_COMMAND) ?: RunCommand.NEXT.name)
        }.getOrDefault(RunCommand.NEXT)
        val mode = if (command == RunCommand.RANDOM) NetworkMode.RANDOM else settings.networkMode
        val apiBaseUrl = NetworkEndpointResolver.currentBaseUrl(applicationContext, settings)
        val targets = if (fileName != null || settings.networkFavoritesOnly) {
            listOf(settings.target)
        } else {
            when (settings.target) {
                WallpaperTarget.HOME -> listOf(WallpaperTarget.HOME)
                WallpaperTarget.LOCK -> listOf(WallpaperTarget.LOCK)
                WallpaperTarget.BOTH -> {
                    if (settings.networkAlbumFor(WallpaperTarget.HOME) == settings.networkAlbumFor(WallpaperTarget.LOCK)) {
                        listOf(WallpaperTarget.BOTH)
                    } else listOf(WallpaperTarget.HOME, WallpaperTarget.LOCK)
                }
            }
        }
        return try {
            var lastEntry: HistoryEntry? = null
            for (target in targets) {
                val folder = settings.networkAlbumFor(target)
                val downloaded = if (fileName != null) {
                    NetworkWallpaperClient.downloadGalleryImage(applicationContext, fileName, apiBaseUrl)
                } else if (settings.networkFavoritesOnly && settings.favoriteNetworkNames.isNotEmpty()) {
                    val pool = settings.favoriteNetworkNames
                        .filterNot { it in settings.excludedNetworkNames }
                        .ifEmpty { settings.favoriteNetworkNames.toList() }
                    val lastNetworkName = settings.history.firstOrNull { it.success }?.networkFileName
                    val candidates = pool.filterNot { it == lastNetworkName }.ifEmpty { pool }
                    val picked = candidates.random()
                    NetworkWallpaperClient.downloadGalleryImage(applicationContext, picked, apiBaseUrl)
                } else if (command == RunCommand.PREVIOUS) {
                    NetworkWallpaperClient.previousDownload(applicationContext, folder, apiBaseUrl)
                        ?: downloadWithExclusionSkip(mode, apiBaseUrl, folder, settings.excludedNetworkNames)
                } else {
                    downloadWithExclusionSkip(mode, apiBaseUrl, folder, settings.excludedNetworkNames)
                }
                val resolvedName = fileName ?: downloaded.networkFileName
                val cropFocus = resolvedName?.let { settings.cropFocuses[it] }
                    ?: settings.cropFocusFor(downloaded.historyUrl)
                WallpaperRenderer.apply(
                    applicationContext,
                    downloaded.image,
                    settings.cropMode,
                    target,
                    settings.desktopProtectionEnabled,
                    cropFocus
                )
                val entry = HistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    imageName = downloaded.image.name,
                    imageUri = downloaded.historyUrl,
                    target = target,
                    success = true,
                    networkFileName = resolvedName
                )
                store.update { current ->
                    current.copy(
                        history = (listOf(entry) + current.history).take(MAX_HISTORY),
                        // A later automatic download of these bytes uses the same snapshot key.
                        cropFocuses = if (resolvedName != null) current.cropFocuses + (downloaded.historyUrl to cropFocus)
                            else current.cropFocuses,
                        lastError = ""
                    )
                }
                lastEntry = entry
            }
            val finalEntry = lastEntry ?: return Result.failure(output("未能获取网络壁纸"))
            if (settings.notificationsEnabled) showNotification(finalEntry)
            Result.success(output("已从网络更换为 ${finalEntry.imageName}"))
        } catch (exception: WallpaperChangeDeferredException) {
            throw exception
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (exception: WallpaperHttpException) {
            recordNetworkFailure(store, exception.message ?: "网络壁纸请求失败")
            if (exception.retryable && !isRecurringRun()) Result.retry()
            else Result.failure(output(exception.message ?: "网络壁纸请求失败"))
        } catch (exception: IOException) {
            recordNetworkFailure(store, "网络连接失败，稍后重试")
            if (isRecurringRun()) Result.failure(output("网络连接失败，稍后重试")) else Result.retry()
        } catch (exception: Exception) {
            val message = exception.message ?: "网络图片无法使用"
            recordNetworkFailure(store, message)
            if (!isRecurringRun() && runAttemptCount < 1) Result.retry() else Result.failure(output(message))
        }
    }

    private suspend fun downloadWithExclusionSkip(
        mode: NetworkMode,
        apiBaseUrl: String,
        folder: String?,
        excludedNames: Set<String>
    ): DownloadedWallpaper {
        val maxAttempts = if (mode == NetworkMode.CURRENT || excludedNames.isEmpty()) 1 else 3
        var latest: DownloadedWallpaper? = null
        repeat(maxAttempts) {
            val downloaded = NetworkWallpaperClient.downloadCurrent(applicationContext, mode, apiBaseUrl, folder)
            latest = downloaded
            val name = downloaded.networkFileName
            if (name == null || name !in excludedNames) return downloaded
        }
        return requireNotNull(latest)
    }

    private suspend fun recordNetworkFailure(store: SettingsStore, message: String) {
        store.update { it.copy(lastError = message) }
    }

    private fun isRecurringRun(): Boolean = inputData.getString(KEY_RECURRING_SLOT) != null

    private fun isWithinActiveHours(settings: AppSettings): Boolean {
        val now = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val start = settings.activeStartHour
        val end = settings.activeEndHour
        if (start == end) return true
        return if (start < end) now in start until end else now >= start || now < end
    }

    private fun showNotification(entry: HistoryEntry) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "壁纸更换结果", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("壁纸已更换")
            .setContentText(entry.imageName)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_history,
                "上一张",
                notificationAction(WallpaperActionReceiver.ACTION_PREVIOUS, 701)
            )
            .addAction(
                R.drawable.ic_home,
                "下一张",
                notificationAction(WallpaperActionReceiver.ACTION_NEXT, 702)
            )
            .addAction(
                R.drawable.ic_settings,
                "暂停一天",
                notificationAction(WallpaperActionReceiver.ACTION_PAUSE_ONE_DAY, 703)
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    private fun notificationAction(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            applicationContext,
            requestCode,
            Intent(applicationContext, WallpaperActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun output(message: String) = Data.Builder().putString(KEY_MESSAGE, message).build()

    private fun WallpaperTarget.label(): String = when (this) {
        WallpaperTarget.HOME -> "主屏幕"
        WallpaperTarget.LOCK -> "锁定屏幕"
        WallpaperTarget.BOTH -> "主屏幕和锁屏"
    }

    companion object {
        const val KEY_COMMAND = "command"
        const val KEY_FORCED = "forced"
        const val KEY_MESSAGE = "message"
        const val KEY_NETWORK_FILE = "network_file"
        const val KEY_LOCAL_URI = "local_uri"
        const val KEY_LOCAL_NAME = "local_name"
        const val KEY_TARGET = "target"
        const val KEY_CROP_MODE = "crop_mode"
        const val KEY_RECURRING_SLOT = "recurring_slot"
        private const val MAX_HISTORY = 50
        private const val CHANNEL_ID = "wallpaper_changes"
        internal const val NOTIFICATION_ID = 7001
        private val workerMutex = Mutex()
    }
}

object WallpaperScheduler {
    const val PERIODIC_WORK_NAME = "automatic_wallpaper_change"
    private const val ALTERNATE_WORK_NAME = "automatic_wallpaper_change_alternate"
    const val IMMEDIATE_WORK_NAME = "immediate_wallpaper_change"

    fun start(
        context: Context,
        intervalMinutes: Long,
        source: WallpaperSource
    ) {
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(ALTERNATE_WORK_NAME)
        manager.enqueueUniqueWork(
            PERIODIC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            recurringRequest(intervalMinutes, source, SLOT_PRIMARY)
        )
    }

    internal fun scheduleNext(
        context: Context,
        intervalMinutes: Long,
        source: WallpaperSource,
        completedSlot: String
    ) {
        val nextIsPrimary = completedSlot != SLOT_PRIMARY
        WorkManager.getInstance(context).enqueueUniqueWork(
            if (nextIsPrimary) PERIODIC_WORK_NAME else ALTERNATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            recurringRequest(intervalMinutes, source, if (nextIsPrimary) SLOT_PRIMARY else SLOT_ALTERNATE)
        )
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(PERIODIC_WORK_NAME)
            cancelUniqueWork(ALTERNATE_WORK_NAME)
        }
    }

    fun changeNow(
        context: Context,
        command: RunCommand = RunCommand.NEXT,
        source: WallpaperSource = WallpaperSource.LOCAL,
        networkFileName: String? = null,
        localImage: WallpaperImage? = null,
        target: WallpaperTarget? = null,
        cropMode: CropMode? = null,
        initialDelaySeconds: Long = 0
    ) {
        val input = Data.Builder()
            .putString(WallpaperWorker.KEY_COMMAND, command.name)
            .putBoolean(WallpaperWorker.KEY_FORCED, true)
            .apply { networkFileName?.let { putString(WallpaperWorker.KEY_NETWORK_FILE, it) } }
            .apply {
                localImage?.let {
                    putString(WallpaperWorker.KEY_LOCAL_URI, it.uri)
                    putString(WallpaperWorker.KEY_LOCAL_NAME, it.name)
                }
                target?.let { putString(WallpaperWorker.KEY_TARGET, it.storedValue) }
                cropMode?.let { putString(WallpaperWorker.KEY_CROP_MODE, it.storedValue) }
            }
            .build()
        val needsNetwork = source == WallpaperSource.NETWORK || networkFileName != null
        val request = OneTimeWorkRequestBuilder<WallpaperWorker>()
            .setInitialDelay(initialDelaySeconds.coerceAtLeast(0), TimeUnit.SECONDS)
            .setInputData(input)
            .setConstraints(networkConstraints(needsNetwork))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun recurringRequest(
        intervalMinutes: Long,
        source: WallpaperSource,
        slot: String
    ) = OneTimeWorkRequestBuilder<WallpaperWorker>()
        .setInputData(Data.Builder().putString(WallpaperWorker.KEY_RECURRING_SLOT, slot).build())
        .setInitialDelay(intervalMinutes.coerceAtLeast(5), TimeUnit.MINUTES)
        .setConstraints(networkConstraints(source == WallpaperSource.NETWORK))
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
        .build()

    private fun networkConstraints(needsNetwork: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(
                if (needsNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
            )
            .build()

    private const val SLOT_PRIMARY = "primary"
    private const val SLOT_ALTERNATE = "alternate"
}
