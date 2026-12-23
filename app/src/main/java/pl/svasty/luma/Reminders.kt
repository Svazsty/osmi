package pl.svasty.luma

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import androidx.core.net.toUri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHANNEL = "reminders"
private const val TICK = "pl.svasty.luma.TICK"
private const val DONE = "pl.svasty.luma.DONE"
private const val SNOOZE = "pl.svasty.luma.SNOOZE"
private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

class Reminders(private val app: LumaApp, private val dao: Entries) {
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Przypomnienia", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun enabled() = manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun precise() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    private fun broadcast(action: String, id: Long = 0): PendingIntent {
        val intent = Intent(app, ReminderReceiver::class.java).setAction(action)
            .setData("luma://entry/$id".toUri())
        return PendingIntent.getBroadcast(app, 0, intent, FLAGS)
    }

    suspend fun mutate(change: suspend Entries.() -> Unit) = lock.withLock {
        dao.change()
        schedule()
    }

    suspend fun save(entry: Entry, restore: Boolean = false) = mutate {
        require(entry.text.isNotBlank())
        val clean = entry.future(System.currentTimeMillis())
        if (clean.id == 0L || restore) insert(clean) else {
            update(clean)
            dismiss(clean.id)
        }
    }

    suspend fun remove(entry: Entry) = mutate {
        delete(entry)
        dismiss(entry.id)
    }

    suspend fun receive(intent: Intent) = mutate {
        if (intent.action == DONE || intent.action == SNOOZE) {
            val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return@mutate
            val item = get(id) ?: return@mutate
            if (!item.closed) {
                val now = System.currentTimeMillis()
                update(if (intent.action == DONE) item.closing()
                    else item.copy(times = item.times + (now + 15 * 60_000L)).future(now))
            }
            dismiss(id)
        }
    }

    private fun dismiss(id: Long) = manager.cancel(id.toString(), 1)

    // One wake-up for all entries. Coalesce missed times for an entry after reboot.
    private suspend fun schedule() {
        val alarm = broadcast(TICK)
        val now = System.currentTimeMillis()
        var next: Long? = null
        for (entry in dao.scheduled()) {
            val future = entry.future(now)
            if (future.times != entry.times && enabled()) {
                try {
                    notifyEntry(future, entry.times.last { it <= now })
                    dao.update(future)
                } catch (_: SecurityException) {
                    // A permission change raced delivery. Retry when the app resumes.
                }
            }
            future.times.firstOrNull()?.let { next = minOf(next ?: it, it) }
        }
        val at = next ?: return alarms.cancel(alarm)
        if (precise()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
                return
            } catch (_: SecurityException) {
                // Exact alarm access may be revoked between the check and scheduling.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
    }

    @SuppressLint("MissingPermission")
    private fun notifyEntry(entry: Entry, scheduled: Long) {
        val open = Intent(app, MainActivity::class.java)
            .setData("luma://entry/${entry.id}".toUri())
            .putExtra("open", entry.id)
        val firstLine = entry.text.lineSequence().first()
        val title = firstLine.take(80)
        val detail = entry.times.firstOrNull()?.let { "Następne przypomnienie · " + timeLabel(it) }
            ?: "Przypomnienie · " + timeLabel(scheduled)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.notification)
            .setColor(app.getColor(R.color.evergreen))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentTitle(title)
            .setContentText(detail)
            .setContentIntent(PendingIntent.getActivity(app, 0, open, FLAGS))
            .setAutoCancel(true)
            .addAction(0, if (entry.task) "Zrobione" else "Archiwizuj", broadcast(DONE, entry.id))
            .addAction(0, "Za 15 min", broadcast(SNOOZE, entry.id))
        if (entry.text.length > title.length) {
            notification.setStyle(NotificationCompat.BigTextStyle()
                .setBigContentTitle(if (firstLine.length > 80) "Przypomnienie" else firstLine)
                .bigText(if (firstLine.length > 80) entry.text.take(3000)
                    else entry.text.drop(firstLine.length).trimStart().take(3000))
                .setSummaryText(detail))
        }
        manager.notify(entry.id.toString(), 1, notification.build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TICK, DONE, SNOOZE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> Unit
            else -> return
        }
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                (context.applicationContext as LumaApp).reminders.receive(intent)
            } catch (e: Exception) {
                Log.e("Luma", "Reminder processing failed", e)
            } finally {
                result.finish()
            }
        }
    }
}
