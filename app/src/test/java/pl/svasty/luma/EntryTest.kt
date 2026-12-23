package pl.svasty.luma

import org.junit.Assert.*
import org.junit.Test

class EntryTest {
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
