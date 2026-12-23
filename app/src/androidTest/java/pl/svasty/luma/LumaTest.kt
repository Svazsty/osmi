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

class LumaTest {
    private val app = ApplicationProvider.getApplicationContext<LumaApp>()

    @Test fun launchAndRecreate() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }

    @Test fun backupRoundTripAndDuplicateDetection() = runBlocking {
        val dao = app.database.entries()
        val model = LumaModel(app)
        val file = File.createTempFile("roundtrip", ".json", app.cacheDir)
        val uri = Uri.fromFile(file)
        val text = "Pomyśl o kawie " + System.nanoTime()
        val entry = Entry(text = text, important = true, task = false)
        val id = dao.insert(entry)
        try {
            model.export(uri).join()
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
        val entry = Entry(text = "Luma test $now", times = listOf(now + 4500, now + 120000))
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
