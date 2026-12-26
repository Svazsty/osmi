package pl.svasty.luma

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class UpdateTest {
    @Test fun automaticChecksRespectTheSwitchAndFullDayInterval() {
        val day = 86_400_000L
        assertTrue(checkDue(true, null, 100))
        assertFalse(checkDue(false, null, 100))
        assertFalse(checkDue(true, 101, day + 100))
        assertTrue(checkDue(true, 100, day + 100))
        assertFalse(checkDue(false, 100, day + 100))
        assertTrue(checkDue(true, 200, 100))
    }

    @Test fun stableFollowsBetaAndNumericComponentsCompareAsNumbers() {
        val ordered = listOf("0.1.7-beta", "0.1.7-beta.2", "0.1.7-beta.10", "0.1.7",
            "0.1.10-beta", "0.10.0", "1.0.0-beta")
        ordered.zipWithNext { a, b -> assertTrue(versionOf(a)!! < versionOf(b)!!) }
        assertEquals(versionOf("0.1.7-beta"), versionOf("0.1.7-beta"))
        listOf("", "latest", "../a", "1.0.0/evil", "99999999999.0.1").forEach { assertNull(versionOf(it)) }
    }

    @Test fun verifiesEntireFileAndRejectsChangedTruncatedOrExtraBytes() {
        val data = ByteArray(150_000) { it.toByte() }
        val release = GithubRelease("0.1.8-beta", data.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(data).toHexString(), emptyList())
        val progress = mutableListOf<Int>()
        val output = ByteArrayOutputStream()
        release.copyVerified(data.inputStream(), output) { progress.add(it) }
        assertArrayEquals(data, output.toByteArray())
        assertEquals(100, progress.last())
        assertTrue(progress.zipWithNext().all { it.first < it.second })
        val changed = data.clone().apply { this[42] = 0 }
        for (invalid in listOf(changed, data.copyOf(data.size - 1), data + 1.toByte())) {
            assertThrows(IllegalArgumentException::class.java) {
                release.copyVerified(invalid.inputStream(), ByteArrayOutputStream()) {}
            }
        }
    }
}
