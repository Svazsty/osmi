package pl.svasty.luma

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class EntryTest {
    @Test fun validatesLocalReminderTime() {
        val zone = ZoneId.of("Europe/Warsaw")
        val spring = LocalDate.of(2026, 3, 29)
        assertNull(reminderInstant(spring, "02", "30", zone))
        assertNull(reminderInstant(spring, "24", "00", zone))
        assertNull(reminderInstant(spring, "10", "60", zone))
        assertNull(reminderInstant(spring, "", "00", zone))
        assertEquals(Instant.parse("2026-03-29T01:15:00Z").toEpochMilli(),
            reminderInstant(spring, "03", "15", zone))
    }

    @Test fun normalizesUpcomingAlarms() {
        val item = Entry(text = "  Zapisać  ", times = listOf(7, 3, 5, 5, 1)).future(3)
        assertEquals("Zapisać", item.text)
        assertEquals(listOf(5L, 7L), item.times)
    }

    @Test fun closingAndRestoringNeverResurrectAlarms() {
        val item = Entry(times = listOf(4, 10)).closing()
        assertTrue(item.closed)
        assertTrue(item.times.isEmpty())
        assertFalse(item.closing().closed)
        assertTrue(item.closing().times.isEmpty())
    }

    @Test fun priorityAndUpcomingOrder() {
        val urgent = Entry(1, important = true)
        val soon = Entry(2, times = listOf(3))
        val later = Entry(3, times = listOf(5), created = soon.created + 1)
        val done = Entry(4, important = true, closed = true)
        val data = listOf(later, done, urgent, soon)
        assertEquals(listOf(urgent, later, soon, done), sortedEntries(data, false))
        assertEquals(listOf(soon, later, urgent, done), sortedEntries(data, true))
    }

    @Test fun persistedTimesRoundTrip() {
        val converter = TimesConverter()
        listOf(emptyList(), listOf(123L, 1798064314558L)).forEach {
            assertEquals(it, converter.decode(converter.encode(it)))
        }
    }
}
