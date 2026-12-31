package dev.scrcpydroid.core.ota

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AppReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val isNewer: Boolean,
    val isPrerelease: Boolean = false,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val releaseTitle: String = "",
    val htmlUrl: String = "",
)

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data class Available(val info: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

@Singleton
class OtaUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "OtaUpdateManager"
        const val DEFAULT_REPO = "zax4r0/ScrcpyDroid"
    }

    val currentVersion: String
        get() = try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pInfo.versionName ?: BuildConfig.VERSION_NAME
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME
        }

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdates(
        repoOrUrl: String? = null,
        includePrereleases: Boolean = false,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val repo = repoOrUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_REPO
            val usePublicReleasePage = repo.equals(DEFAULT_REPO, ignoreCase = true)
            val stableVersion = if (usePublicReleasePage && !includePrereleases) {
                runCatching { latestStableVersion() }.getOrNull()
            } else null

            if (stableVersion != null && !isVersionNewer(stableVersion, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            val endpoint = when {
                repo.startsWith("http://") || repo.startsWith("https://") -> repo
                includePrereleases -> "https://api.github.com/repos/$repo/releases?per_page=15"
                else -> "https://api.github.com/repos/$repo/releases/latest"
            }
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ScrcpyDroid-App")
            }

            val body = try {
                when (val status = connection.responseCode) {
                    200 -> connection.inputStream.bufferedReader().use { it.readText() }
                    403, 429 -> {
                        if (usePublicReleasePage) {
                            val version = stableVersion ?: runCatching { latestStableVersion() }.getOrNull()
                            if (version != null) return@withContext stableUpdate(version)
                        }
                        return@withContext UpdateCheckResult.Error("GitHub temporarily limited update checks. Try again later.")
                    }
                    else -> return@withContext UpdateCheckResult.Error("Update check failed (HTTP $status)")
                }
            } finally {
                connection.disconnect()
            }
            val parsedJson = json.parseToJsonElement(body)

            val targetRelease = if (parsedJson is kotlinx.serialization.json.JsonArray) {
                parsedJson.mapNotNull { it.jsonObject }.firstOrNull { releaseObj ->
                    val isDraft = releaseObj["draft"]?.jsonPrimitive?.booleanOrNull == true
                    val hasApk = releaseObj["assets"]?.jsonArray?.any {
                        it.jsonObject["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true
                    } ?: false
                    !isDraft && hasApk
                } ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)
            } else {
                parsedJson.jsonObject
            }

            val tagName = targetRelease["tag_name"]?.jsonPrimitive?.content ?: currentVersion
            val cleanVersion = tagName.trimStart('v', 'V')
            val releaseTitle = targetRelease["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            val bodyNotes = targetRelease["body"]?.jsonPrimitive?.content ?: "Bug fixes and improvements"
            val htmlUrl = targetRelease["html_url"]?.jsonPrimitive?.content.orEmpty()
            val isPrerelease = targetRelease["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false

            val apks = targetRelease["assets"]?.jsonArray.orEmpty().map { it.jsonObject }.filter {
                it["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true &&
                    it["browser_download_url"]?.jsonPrimitive?.content?.startsWith("https://") == true
            }
            val asset = apks.firstOrNull { it["name"]?.jsonPrimitive?.content == "ScrcpyDroid-v$cleanVersion.apk" }
                ?: apks.firstOrNull()
            val isNewer = isVersionNewer(cleanVersion, currentVersion)
            val finalUrl = asset?.get("browser_download_url")?.jsonPrimitive?.content.orEmpty()
            val sha256 = asset?.get("digest")?.jsonPrimitive?.content?.removePrefix("sha256:")
                ?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }

            val info = AppReleaseInfo(
                versionName = cleanVersion,
                releaseNotes = bodyNotes,
                downloadUrl = finalUrl,
                isNewer = isNewer,
                isPrerelease = isPrerelease,
                sizeBytes = asset?.get("size")?.jsonPrimitive?.longOrNull?.takeIf { it > 0 },
                sha256 = sha256,
                releaseTitle = releaseTitle,
                htmlUrl = htmlUrl,
            )

            if (isNewer && finalUrl.isNotBlank()) {
                UpdateCheckResult.Available(info)
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed: ${e.message}", e)
            UpdateCheckResult.Error(e.message ?: "Failed to check for updates")
        }
    }

    private fun latestStableVersion(): String? {
        val latest = URL("https://github.com/$DEFAULT_REPO/releases/latest")
        val connection = (latest.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        return try {
            if (connection.responseCode in 300..399) {
                stableVersionFromRedirect(latest, connection.getHeaderField("Location"), DEFAULT_REPO)
            } else null
        } finally {
            connection.disconnect()
        }
    }

    private fun stableUpdate(version: String): UpdateCheckResult {
        if (!isVersionNewer(version, currentVersion)) return UpdateCheckResult.UpToDate(currentVersion)
        return UpdateCheckResult.Available(
            AppReleaseInfo(
                versionName = version,
                releaseNotes = "GitHub release notes are temporarily unavailable.",
                downloadUrl = "https://github.com/$DEFAULT_REPO/releases/download/v$version/ScrcpyDroid-v$version.apk",
                isNewer = true,
                htmlUrl = "https://github.com/$DEFAULT_REPO/releases/tag/v$version",
            )
        )
    }
}

/**
 * SemVer-compliant version comparison supporting pre-release suffixes (e.g. "1.1.0" > "1.1.0-beta.2" > "1.1.0-beta.1").
 */
internal fun isVersionNewer(remote: String, current: String): Boolean {
    val remoteClean = remote.trim().trimStart('v', 'V')
    val currentClean = current.trim().trimStart('v', 'V')
    if (remoteClean.isBlank() || remoteClean == currentClean) return false

    val remoteSplit = remoteClean.split("-", limit = 2)
    val currentSplit = currentClean.split("-", limit = 2)

    val remoteBase = remoteSplit[0].split(".").map { it.toIntOrNull() ?: 0 }
    val currentBase = currentSplit[0].split(".").map { it.toIntOrNull() ?: 0 }

    val maxBase = maxOf(remoteBase.size, currentBase.size)
    for (i in 0 until maxBase) {
        val r = remoteBase.getOrElse(i) { 0 }
        val c = currentBase.getOrElse(i) { 0 }
        if (r > c) return true
        if (r < c) return false
    }

    val remotePre = remoteSplit.getOrNull(1)
    val currentPre = currentSplit.getOrNull(1)

    // Stable release is newer than a pre-release of the same version
    if (currentPre != null && remotePre == null) return true
    if (currentPre == null && remotePre != null) return false

    if (currentPre != null && remotePre != null) {
        val remoteNums = Regex("""\d+""").findAll(remotePre).mapNotNull { it.value.toIntOrNull() }.toList()
        val currentNums = Regex("""\d+""").findAll(currentPre).mapNotNull { it.value.toIntOrNull() }.toList()
        val maxPre = maxOf(remoteNums.size, currentNums.size)
        for (i in 0 until maxPre) {
            val r = remoteNums.getOrElse(i) { 0 }
            val c = currentNums.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return remotePre > currentPre
    }
    return false
}

internal fun stableVersionFromRedirect(latest: URL, location: String?, repo: String): String? {
    if (location.isNullOrBlank()) return null
    val redirected = runCatching { URL(latest, location) }.getOrNull() ?: return null
    if (redirected.protocol != "https" || !redirected.host.equals("github.com", ignoreCase = true) ||
        redirected.userInfo != null || redirected.port !in listOf(-1, 443)
    ) return null
    val parts = redirected.path.trim('/').split('/')
    if (parts.size != 5 || !parts.take(2).joinToString("/").equals(repo, ignoreCase = true) ||
        parts[2] != "releases" || parts[3] != "tag"
    ) return null
    return Regex("v([0-9]+\\.[0-9]+\\.[0-9]+)").matchEntire(parts[4])?.groupValues?.get(1)
}
