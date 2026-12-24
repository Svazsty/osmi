package pl.svasty.luma

import android.app.NotificationManager
import android.net.Uri
import java.io.File
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.json.JSONObject

class OsmiTest {
    private val app = ApplicationProvider.getApplicationContext<OsmiApp>()

    @Test fun updateKeepsAppIdentityAndReadsLegacyBackup() = runBlocking {
        assertEquals("pl.svasty.luma", app.packageName)
        assertEquals("Osmi", app.applicationInfo.loadLabel(app.packageManager).toString())
        val dao = app.database.entries()
        val file = File.createTempFile("legacy", ".json", app.cacheDir)
        val text = "Przed aktualizacją " + System.nanoTime()
        try {
            file.writeText("""{"luma":1,"entries":[{"text":"$text","task":false,"important":true,"closed":false,"created":42,"times":[]}]}""")
            OsmiModel(app).import(Uri.fromFile(file)).join()
            val restored = dao.all().single { it.text == text }
            assertTrue(restored.important && !restored.task)
        } finally {
            dao.all().filter { it.text == text }.forEach { dao.delete(it) }
            file.delete()
        }
        Unit
    }

    @Test fun undoCompletionAndRestore() = runBlocking {
        val dao = app.database.entries()
        val model = OsmiModel(app)
        val entry = Entry(text = "Cofnij " + System.nanoTime(), times = listOf(System.currentTimeMillis() + 600000))
        val item = entry.copy(id = dao.insert(entry))
        try {
            for (original in listOf(item, item.closing())) {
                dao.update(original)
                model.toggle(original).join()
                assertEquals(original.closing(), dao.get(item.id))
                val notice = withTimeout(3000) { model.notices.receive() }
                assertNotNull(notice.undo)
                model.undo(notice).join()
                assertEquals(original, dao.get(item.id))
            }
        } finally {
            model.remove(item).join()
        }
        Unit
    }

    @Test fun launchAndRecreate() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }

    @Test fun backupRoundTripAndDuplicateDetection() = runBlocking {
        val dao = app.database.entries()
        val model = OsmiModel(app)
        val file = File.createTempFile("roundtrip", ".json", app.cacheDir)
        val uri = Uri.fromFile(file)
        val text = "Pomyśl o kawie " + System.nanoTime()
        val entry = Entry(text = text, important = true, task = false)
        val id = dao.insert(entry)
        try {
            model.export(uri).join()
            assertEquals(1, JSONObject(file.readText()).getInt("osmi"))
            dao.delete(entry.copy(id = id))
            model.import(uri).join()
            model.import(uri).join()
            val restored = dao.all().single { it.text == text }
            assertEquals(entry, restored.copy(id = 0))
        } finally {
            dao.all().filter { it.text == text }.forEach { dao.delete(it) }
            file.delete()
        }
        Unit
    }

    @Test fun reminderDeliverySnoozeAndCompletion() = runBlocking {
        val scheduler = app.reminders
        assumeTrue("Enable notifications and exact alarms on the test device", scheduler.enabled() && scheduler.precise())
        val manager = app.getSystemService(NotificationManager::class.java)
        val dao = app.database.entries()
        val now = System.currentTimeMillis()
        val entry = Entry(text = "Osmi test $now", times = listOf(now + 4500, now + 120000))
        val id = dao.insert(entry)
        suspend fun awaitNotification() = withTimeout(25000) {
            while (manager.activeNotifications.none { it.tag == id.toString() }) delay(200)
            manager.activeNotifications.first { it.tag == id.toString() }.notification
        }
        try {
            scheduler.mutate {}
            val first = awaitNotification()
            assertTrue(first.extras.getCharSequence("android.text").toString().contains("Następne przypomnienie"))
            assertEquals("Za 15 min", first.actions[1].title.toString())
            first.actions[1].actionIntent.send()
            withTimeout(5000) {
                while ((dao.get(id)?.times?.lastOrNull() ?: 0L) < now + 900000L) delay(100)
            }
            assertEquals(2, dao.get(id)?.times?.size)
            first.actions[0].actionIntent.send()
            withTimeout(5000) {
                while (dao.get(id)?.closed != true) delay(100)
            }
            assertTrue(dao.get(id)!!.times.isEmpty())
        } finally {
            scheduler.remove(entry.copy(id = id))
        }
    }
}
