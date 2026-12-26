package pl.svasty.luma

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UpdatePackageTest {
    private val app = ApplicationProvider.getApplicationContext<OsmiApp>()

    @Test fun validatesIdentitySignatureAndIncreasingVersionCode() {
        val pm = app.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val installed = pm.getPackageInfo(app.packageName, flags)
        val candidate = requireNotNull(pm.getPackageArchiveInfo(app.applicationInfo.sourceDir, flags))
        val version = requireNotNull(candidate.versionName)
        assertThrows(IllegalArgumentException::class.java) { verifyUpdate(installed, candidate, version) }
        candidate.longVersionCode = installed.longVersionCode - 1
        assertThrows(IllegalArgumentException::class.java) { verifyUpdate(installed, candidate, version) }
        candidate.longVersionCode = installed.longVersionCode + 1
        verifyUpdate(installed, candidate, version)
        assertThrows(IllegalArgumentException::class.java) { verifyUpdate(installed, candidate, "0.0.0") }
        candidate.packageName = "another.app"
        assertThrows(IllegalArgumentException::class.java) { verifyUpdate(installed, candidate, version) }
        candidate.packageName = installed.packageName
        candidate.signingInfo = pm.getPackageInfo("android", flags).signingInfo
        assertThrows(IllegalArgumentException::class.java) { verifyUpdate(installed, candidate, version) }
    }

    @Test fun selectionIncludesBetasButSkipsDraftsAndIncompleteUploads() {
        fun release(version: String, state: String = "uploaded") = JSONObject()
            .put("tag_name", "v$version").put("published_at", "2026-01-01T10:00:00Z")
            .put("prerelease", '-' in version).put("body", "## Co nowego\n- Nowy motyw\n- Szybszy zapis")
            .put("assets", JSONArray().put(JSONObject().put("name", "Osmi-$version.apk")
                .put("size", 23456).put("state", state).put("digest", "sha256:" + "a".repeat(64))))
        val list = JSONArray().put(release("0.1.9")).put(release("0.1.10-beta"))
            .put(release("0.1.11", "starter")).put(release("0.1.12").put("draft", true))
        val result = latestRelease(list)
        assertEquals("0.1.10-beta", result.version)
        assertEquals(listOf("Nowy motyw", "Szybszy zapis"), result.notes)
        assertEquals("https://github.com/Svazsty/osmi/releases/download/v0.1.10-beta/Osmi-0.1.10-beta.apk",
            result.url)
        val bad = release("0.1.11")
        bad.getJSONArray("assets").getJSONObject(0).remove("digest")
        assertThrows(IllegalArgumentException::class.java) { latestRelease(JSONArray().put(bad)) }
    }
}
