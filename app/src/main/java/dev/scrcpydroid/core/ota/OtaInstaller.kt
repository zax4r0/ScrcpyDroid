package dev.scrcpydroid.core.ota

import android.app.DownloadManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.IntentCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadMeter(val downloaded: Long, val total: Long?) {
    val fraction: Float? get() = total?.takeIf { it > 0 }?.let {
        (downloaded.toDouble() / it).toFloat().coerceIn(0f, 1f)
    }
    val percent: Int? get() = fraction?.let { (it * 100).toInt() }

    companion object {
        fun from(bytes: Long, reportedTotal: Long, expectedTotal: Long?) =
            DownloadMeter(bytes.coerceAtLeast(0), reportedTotal.takeIf { it > 0 } ?: expectedTotal?.takeIf { it > 0 })
    }
}

sealed interface DownloadProgress {
    data object Queued : DownloadProgress
    data class Downloading(val meter: DownloadMeter, val paused: Boolean = false) : DownloadProgress
    data object Verifying : DownloadProgress
    data class Ready(val message: String? = null) : DownloadProgress
    data object NeedsPermission : DownloadProgress
    data object Installing : DownloadProgress
    data class NeedsConfirmation(val intent: Intent) : DownloadProgress
    data object Installed : DownloadProgress
    data class Failed(val error: String) : DownloadProgress
}

data class OtaTransfer(val release: AppReleaseInfo, val progress: DownloadProgress)

@Serializable
private data class TrackedDownload(val id: Long, val fileName: String, val release: AppReleaseInfo)

@Singleton
class OtaInstaller @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val packages = context.packageManager
    private val prefs = context.getSharedPreferences("ota_transfer", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()
    private val _transfer = MutableStateFlow<OtaTransfer?>(null)
    val transfer = _transfer.asStateFlow()
    private var record: TrackedDownload? = null
    private var monitor: Job? = null

    init {
        scope.launch {
            lock.withLock {
                if (record == null) readSavedDownload()?.let(::watch)
            }
        }
    }

    fun act(release: AppReleaseInfo) {
        scope.launch {
            lock.withLock {
                val current = _transfer.value?.takeIf { it.release.downloadUrl == release.downloadUrl }?.progress
                when (current) {
                    is DownloadProgress.Ready -> install()
                    DownloadProgress.NeedsPermission -> {
                        if (packages.canRequestPackageInstalls()) install()
                        else openActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        )
                    }
                    is DownloadProgress.NeedsConfirmation -> {
                        openActivity(current.intent)
                    }
                    DownloadProgress.Queued, is DownloadProgress.Downloading,
                    DownloadProgress.Verifying, DownloadProgress.Installing, DownloadProgress.Installed -> Unit
                    is DownloadProgress.Failed, null -> start(release)
                }
            }
        }
    }

    fun cancel() {
        scope.launch {
            lock.withLock {
                when (_transfer.value?.progress) {
                    DownloadProgress.Installing, is DownloadProgress.NeedsConfirmation -> return@withLock
                    else -> clear()
                }
            }
        }
    }

    fun refreshPermission() {
        scope.launch {
            lock.withLock {
                if (_transfer.value?.progress == DownloadProgress.NeedsPermission && packages.canRequestPackageInstalls()) {
                    record?.let { publish(it, DownloadProgress.Ready()) }
                }
            }
        }
    }

    private fun start(release: AppReleaseInfo) {
        if (_transfer.value?.progress == DownloadProgress.Installing ||
            _transfer.value?.progress is DownloadProgress.NeedsConfirmation
        ) return
        clear()
        _transfer.value = OtaTransfer(release, DownloadProgress.Queued)
        try {
            val url = Uri.parse(release.downloadUrl)
            if (url.scheme != "https" || url.host.isNullOrBlank()) throw IOException("Update download requires HTTPS")
            val name = "scrcpydroid-${UUID.randomUUID()}.apk"
            val directory = downloadDirectory()
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create update storage")
            val request = DownloadManager.Request(url)
                .setTitle("ScrcpyDroid v${release.versionName}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "updates/$name")
            val item = TrackedDownload(manager.enqueue(request), name, release)
            prefs.edit().putString(RECORD, Json.encodeToString(item)).apply()
            watch(item)
        } catch (error: Exception) {
            _transfer.value = OtaTransfer(release, DownloadProgress.Failed(error.message ?: "Could not start download"))
        }
    }

    private fun watch(item: TrackedDownload) {
        record = item
        monitor?.cancel()
        monitor = scope.launch {
            try {
                while (true) {
                    val continuing = lock.withLock {
                        if (record != item) return@withLock false
                        when (val row = readStatus(item.id)) {
                            null -> publish(item, DownloadProgress.Failed("Download was removed. Tap Retry to download again."))
                            else -> when (row.status) {
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    publish(item, DownloadProgress.Verifying)
                                    if (verify(item)) publish(item, DownloadProgress.Ready())
                                    else clear(cancelMonitor = false)
                                }
                                DownloadManager.STATUS_FAILED -> publish(item, DownloadProgress.Failed(downloadError(row.reason)))
                                DownloadManager.STATUS_PENDING -> {
                                    publish(item, DownloadProgress.Queued)
                                    return@withLock true
                                }
                                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> {
                                    val meter = DownloadMeter.from(row.bytes, row.total, item.release.sizeBytes)
                                    publish(item, DownloadProgress.Downloading(meter, row.status == DownloadManager.STATUS_PAUSED))
                                    return@withLock true
                                }
                                else -> publish(item, DownloadProgress.Failed("Unknown download state. Tap Retry."))
                            }
                        }
                        false
                    }
                    if (!continuing) break
                    delay(350)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                lock.withLock {
                    if (record == item) publish(item, DownloadProgress.Failed(error.message ?: "Could not verify update"))
                }
            }
        }
    }

    private data class DownloadRow(val status: Int, val reason: Int, val bytes: Long, val total: Long)

    private fun readStatus(id: Long): DownloadRow? {
        return manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            DownloadRow(
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            )
        }
    }

    private fun downloadError(reason: Int) = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough space for the update. Free some space and retry."
        DownloadManager.ERROR_CANNOT_RESUME -> "Download interrupted. Tap Retry to start again."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Update storage is unavailable. Reconnect storage and retry."
        in 400..599 -> "Download server returned HTTP $reason. Tap Retry."
        else -> "Download failed. Check the connection and tap Retry."
    }

    private fun file(item: TrackedDownload): File {
        if (!item.fileName.matches(Regex("scrcpydroid-[0-9a-f-]{36}\\.apk"))) {
            throw IOException("Invalid update file")
        }
        return File(downloadDirectory(), item.fileName)
    }

    private fun downloadDirectory(): File {
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: throw IOException("Update storage is unavailable")
        return File(directory, "updates")
    }

    /** Returns false when this version is already installed. */
    private fun verify(item: TrackedDownload): Boolean {
        val apk = file(item)
        if (!apk.isFile || apk.length() == 0L) throw IOException("Update download is empty")
        if (item.release.sizeBytes != null && apk.length() != item.release.sizeBytes) {
            throw IOException("Incomplete update download")
        }
        if (item.release.sha256 != null && !apkSha256(apk).equals(item.release.sha256, ignoreCase = true)) {
            throw IOException("Update checksum mismatch. Download it again.")
        }
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        @Suppress("DEPRECATION")
        val archive = packages.getPackageArchiveInfo(apk.absolutePath, flags) ?: throw IOException("Invalid update APK")
        @Suppress("DEPRECATION")
        val installed = packages.getPackageInfo(context.packageName, flags)
        if (archive.packageName != context.packageName || archive.versionName != item.release.versionName ||
            signers(archive).isEmpty() || signers(archive) != signers(installed)
        ) throw IOException("APK does not match this app, its release version, or its signing certificate")
        return PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed)
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo) =
        if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners.orEmpty().toSet()
        else info.signatures.orEmpty().toSet()

    private suspend fun install() {
        val item = record ?: return
        if (!packages.canRequestPackageInstalls()) {
            publish(item, DownloadProgress.NeedsPermission)
            openActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        publish(item, DownloadProgress.Verifying)
        try {
            if (!verify(item)) {
                clear()
                return
            }
        } catch (error: Exception) {
            publish(item, DownloadProgress.Failed(error.message ?: "Could not verify update. Download it again."))
            return
        }

        val installer = packages.packageInstaller
        var id: Int? = null
        try {
            abandonPreviousSession()
            val apk = file(item)
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            id = installer.createSession(params)
            prefs.edit().putInt(SESSION, id).apply()
            publish(item, DownloadProgress.Installing)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { input -> input.copyTo(output, 128 * 1024) }
                    session.fsync(output)
                }
                val callback = Intent(context, OtaInstallReceiver::class.java)
                val options = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val sender = PendingIntent.getBroadcast(context, id, callback, options).intentSender
                session.commit(sender)
            }
        } catch (error: Exception) {
            if (id != null) runCatching { installer.abandonSession(id) }
            prefs.edit().remove(SESSION).apply()
            publish(item, DownloadProgress.Ready(error.message ?: "Could not install update. Try again."))
        }
    }

    internal suspend fun onInstallStatus(intent: Intent) {
        lock.withLock {
            val ses = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            if (ses < 0 || ses != prefs.getInt(SESSION, -1)) return
            val item = record ?: readSavedDownload() ?: return
            record = item
            monitor?.cancel()
            monitor = null
            when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirmation = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    if (confirmation != null) publish(item, DownloadProgress.NeedsConfirmation(confirmation))
                    else publish(item, DownloadProgress.Ready("Android did not provide an install prompt. Try again."))
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    clear()
                    publish(item, DownloadProgress.Installed)
                }
                else -> {
                    prefs.edit().remove(SESSION).apply()
                    val message = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) "Installation cancelled."
                        else intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android rejected the update."
                    publish(item, DownloadProgress.Ready(message))
                }
            }
        }
    }

    private suspend fun openActivity(intent: Intent) = withContext(Dispatchers.Main) {
        try {
            context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            record?.let { publish(it, DownloadProgress.Ready("Android could not open the installer. Try again.")) }
        }
    }

    private fun readSavedDownload(): TrackedDownload? = prefs.getString(RECORD, null)?.let {
        runCatching { Json.decodeFromString<TrackedDownload>(it) }.getOrNull()
    }

    private fun publish(item: TrackedDownload, progress: DownloadProgress) {
        _transfer.value = OtaTransfer(item.release, progress)
    }

    private fun abandonPreviousSession() {
        val old = prefs.getInt(SESSION, -1)
        if (old >= 0) runCatching { packages.packageInstaller.abandonSession(old) }
        prefs.edit().remove(SESSION).apply()
    }

    private fun clear(cancelMonitor: Boolean = true) {
        if (cancelMonitor) monitor?.cancel()
        monitor = null
        record?.let { runCatching { manager.remove(it.id) } }
        record = null
        prefs.edit().remove(RECORD).remove(SESSION).apply()
        _transfer.value = null
    }

    private companion object {
        const val RECORD = "download"
        const val SESSION = "install_session"
    }
}

internal fun apkSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(128 * 1024)
        var count = input.read(buffer)
        while (count != -1) {
            digest.update(buffer, 0, count)
            count = input.read(buffer)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
