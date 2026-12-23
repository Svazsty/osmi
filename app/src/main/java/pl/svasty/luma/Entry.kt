package pl.svasty.luma

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Entity(tableName = "entries")
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String = "",
    val task: Boolean = true,
    val important: Boolean = false,
    val closed: Boolean = false,
    val times: List<Long> = emptyList(),
    val created: Long = System.currentTimeMillis()
) {
    fun closing() = copy(closed = !closed, times = emptyList())

    fun future(now: Long) = copy(
        text = text.trim(),
        times = if (closed) emptyList() else times.filter { it > now }.distinct().sorted()
    )
}

fun sortedEntries(items: List<Entry>, byTime: Boolean): List<Entry> =
    items.sortedWith(compareBy<Entry> { it.closed }
        .thenBy { if (byTime) it.times.firstOrNull() ?: Long.MAX_VALUE else 0L }
        .thenByDescending { it.important }
        .thenByDescending { it.created })

fun timeLabel(millis: Long, today: LocalDate = LocalDate.now()): String {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val day = when (date.toLocalDate()) {
        today -> "Dziś"
        today.plusDays(1) -> "Jutro"
        else -> date.format(DateTimeFormatter.ofPattern(
            if (today.year == date.year) "d MMM" else "d MMM yyyy", Locale.forLanguageTag("pl-PL")
        ))
    }
    return day + " · " + date.format(DateTimeFormatter.ofPattern("HH:mm"))
}

class TimesConverter {
    @TypeConverter fun encode(times: List<Long>): String = times.joinToString(",")
    @TypeConverter fun decode(value: String): List<Long> =
        if (value.isEmpty()) emptyList() else value.split(',').map(String::toLong)
}

@Dao
interface Entries {
    @Query("SELECT * FROM entries") fun observe(): Flow<List<Entry>>
    @Query("SELECT * FROM entries") suspend fun all(): List<Entry>
    @Query("SELECT * FROM entries WHERE times != '' AND closed = 0") suspend fun scheduled(): List<Entry>
    @Query("SELECT * FROM entries WHERE id = :id") suspend fun get(id: Long): Entry?
    @Insert suspend fun insert(entry: Entry): Long
    @Update suspend fun update(entry: Entry)
    @Delete suspend fun delete(entry: Entry)
}

@Database(entities = [Entry::class], version = 1)
@TypeConverters(TimesConverter::class)
abstract class LumaDb : RoomDatabase() {
    abstract fun entries(): Entries
}
