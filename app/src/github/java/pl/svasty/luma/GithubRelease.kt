package pl.svasty.luma

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val REPO = "Svazsty/osmi"
private const val MAX_APK = 50L * 1024 * 1024
private val tagPattern = Regex("""(\d+)\.(\d+)\.(\d+)(?:-beta(?:\.(\d+))?)?""")
private val digestPattern = Regex("sha256:[a-f0-9]{64}")

class OsmiUpdateProvider : FileProvider()

internal data class Version(val major: Int, val minor: Int, val patch: Int, val beta: Int) :
    Comparable<Version> {
    override fun compareTo(other: Version) =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch, Version::beta)
}

internal fun versionOf(name: String): Version? {
    val parts = tagPattern.matchEntire(name)?.groupValues ?: return null
    val beta = when {
        '-' !in name -> Int.MAX_VALUE
        parts[4].isEmpty() -> 0
        else -> parts[4].toIntOrNull() ?: return null
    }
    return Version(parts[1].toIntOrNull() ?: return null, parts[2].toIntOrNull() ?: return null,
        parts[3].toIntOrNull() ?: return null, beta)
}

internal data class GithubRelease(val version: String, val size: Long, val sha256: String, val notes: List<String>) {
    val url get() = "https://github.com/$REPO/releases/download/v$version/Osmi-$version.apk"
}

internal fun latestRelease(releases: JSONArray): GithubRelease {
    val candidates = mutableListOf<GithubRelease>()
    for (i in 0 until releases.length()) {
        val release = releases.getJSONObject(i)
        if (release.optBoolean("draft") || release.isNull("published_at")) continue
        val tag = release.getString("tag_name")
        val version = tag.removePrefix("v")
        if (!tag.startsWith("v") || versionOf(version) == null) continue
        val assets = release.getJSONArray("assets")
        for (j in 0 until assets.length()) {
            val file = assets.getJSONObject(j)
            if (file.optString("name") != "Osmi-$version.apk" || file.optString("state") != "uploaded") continue
            val size = file.getLong("size")
            val digest = file.optString("digest")
            require(size in 1..MAX_APK && digestPattern.matches(digest))
            val notes = release.optString("body").lineSequence().map { it.trim() }
                .filter { it.startsWith("- ") }.take(3).map { it.drop(2).take(140) }.toList()
            candidates += GithubRelease(version, size, digest.removePrefix("sha256:"), notes)
        }
    }
    return candidates.maxByOrNull { requireNotNull(versionOf(it.version)) }
        ?: throw IOException("No published APK")
}

private fun <T> readGithub(address: String, read: (InputStream) -> T): T {
    var url = URL(address)
    repeat(4) {
        require(url.protocol == "https" && url.port in listOf(-1, 443) && url.userInfo == null)
        require(url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
            "objects.githubusercontent.com"))
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "Osmi-Android")
            when (connection.responseCode) {
                200 -> return connection.inputStream.use(read)
                301, 302, 303, 307, 308 -> url = URL(url, connection.getHeaderField("Location"))
                else -> throw IOException("HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw IOException("Too many redirects")
}

internal fun checkGithub(): GithubRelease =
    readGithub("https://api.github.com/repos/$REPO/releases?per_page=10") { input ->
        val text = input.bufferedReader().use { reader ->
            val buffer = CharArray(8192)
            buildString {
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(length + count <= 1_000_000)
                    append(buffer, 0, count)
                }
            }
        }
        latestRelease(JSONArray(text))
    }

internal fun GithubRelease.copyVerified(input: InputStream, output: OutputStream, progress: (Int) -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    var last = -1
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        require(total <= size)
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
        val percent = (100 * total / size).toInt()
        if (percent != last) progress(percent)
        last = percent
    }
    require(total == size && digest.digest().toHexString() == sha256)
}

internal fun Context.verifyPackage(file: File, version: String) {
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val installed = packageManager.getPackageInfo(packageName, flags)
    val next = requireNotNull(packageManager.getPackageArchiveInfo(file.path, flags))
    verifyUpdate(installed, next, version)
}

internal fun verifyUpdate(installed: PackageInfo, next: PackageInfo, version: String) {
    require(next.packageName == installed.packageName && next.versionName == version)
    require(next.longVersionCode > installed.longVersionCode)
    val signers = requireNotNull(installed.signingInfo).apkContentsSigners.toSet()
    require(signers.isNotEmpty() && signers == requireNotNull(next.signingInfo).apkContentsSigners.toSet())
}

internal suspend fun GithubRelease.download(context: Context, progress: (Int) -> Unit): File {
    val job = currentCoroutineContext()
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val apk = File.createTempFile("osmi-", ".apk", dir)
    try {
        readGithub(url) { input ->
            apk.outputStream().use { out ->
                copyVerified(input, out) { job.ensureActive(); progress(it) }
            }
        }
        job.ensureActive()
        context.verifyPackage(apk, version)
        return apk
    } catch (e: Exception) {
        apk.delete()
        throw e
    }
}
