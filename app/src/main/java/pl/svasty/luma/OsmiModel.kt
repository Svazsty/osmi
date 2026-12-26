package pl.svasty.luma

import android.app.Application
import android.net.Uri
import androidx.datastore.preferences.core.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject

enum class Theme(val label: String) { SYSTEM("Systemowy"), LIGHT("Jasny"), DARK("Ciemny") }
data class Notice(val text: String, val undo: (suspend () -> Unit)? = null)

class OsmiModel(application: Application) : AndroidViewModel(application) {
    private val app = application as OsmiApp
    private val dao = app.database.entries()
    val reminders = app.reminders
    internal val updates = Updates(app, viewModelScope)
    val entries = dao.observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val notices = Channel<Notice>(Channel.UNLIMITED)
    val themeKey = stringPreferencesKey("theme")
    val timeKey = booleanPreferencesKey("byTime")
    val prefs = app.preferences.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun draft(task: Boolean) = stringPreferencesKey(if (task) "draftTask" else "draftIdea")

    fun <T> preference(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { app.preferences.edit { it[key] = value } }
    }

    private fun execute(error: String = "Nie udało się zapisać zmiany", block: suspend () -> Unit) =
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Osmi", error, e)
                notices.send(Notice(error))
            }
        }

    fun resume() = execute("Sprawdź przypomnienia") { reminders.mutate {} }

    fun save(item: Entry, draftKey: Preferences.Key<String>? = null) = execute {
        reminders.save(item)
        if (draftKey != null) app.preferences.edit { it.remove(draftKey) }
    }

    fun toggle(item: Entry) = execute {
        reminders.save(item.closing())
        val msg = when {
            item.closed -> "Przywrócono wpis"
            item.task -> "Zrobione"
            else -> "Przeniesiono do archiwum"
        }
        notices.send(Notice(msg) {
            if (dao.get(item.id) == item.closing()) reminders.save(item)
        })
    }

    fun remove(item: Entry) = execute {
        reminders.remove(item)
        notices.send(Notice("Usunięto wpis") { reminders.save(item, restore = true) })
    }

    fun undo(notice: Notice) = execute { notice.undo?.invoke() }

    fun export(uri: Uri) = execute("Nie udało się zapisać kopii") {
        val array = JSONArray()
        for (e in dao.all()) {
            array.put(JSONObject().put("text", e.text).put("task", e.task)
                .put("important", e.important).put("closed", e.closed)
                .put("created", e.created).put("times", JSONArray(e.times)))
        }
        val backup = JSONObject().put("osmi", 1).put("entries", array)
        requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
            it.write(backup.toString())
        }
        notices.send(Notice("Zapisano kopię • wpisów: ${array.length()}"))
    }

    fun import(uri: Uri) = execute("Nie można wczytać kopii danych") {
        val json = requireNotNull(app.contentResolver.openInputStream(uri)).bufferedReader().use {
            val result = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                require(result.length + n <= 10_000_000)
                result.append(buffer, 0, n)
            }
            JSONObject(result.toString())
        }
        // Backups from the original betas used the same schema with a different version key.
        require(json.getInt(if (json.has("osmi")) "osmi" else "luma") == 1)
        val array = json.getJSONArray("entries")
        val now = System.currentTimeMillis()
        val items = List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            val times = obj.getJSONArray("times")
            Entry(text = obj.getString("text"), task = obj.getBoolean("task"),
                important = obj.getBoolean("important"), closed = obj.getBoolean("closed"),
                created = obj.getLong("created"),
                times = List(times.length()) { times.getLong(it) }
            ).future(now).also { require(it.text.isNotEmpty()) }
        }
        var added = 0
        reminders.mutate {
            app.database.withTransaction {
                val known = all().mapTo(hashSetOf()) { it.created to it.text }
                items.forEach {
                    if (known.add(it.created to it.text)) {
                        insert(it)
                        added++
                    }
                }
            }
        }
        notices.send(Notice("Zaimportowano wpisów: $added"))
    }
}
