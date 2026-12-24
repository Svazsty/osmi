package pl.svasty.luma

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class EntryTest {
    @Test fun wheelsUseTheMiddleRowAndWrapIndependently() {
        for (count in listOf(24, 60)) {
            assertEquals(0, wheelValue(59999, 0, 120, count))
            assertEquals(count - 1, wheelValue(59998, 59, 120, count))
            assertEquals(0, wheelValue(59998, 61, 120, count))
            assertEquals(1, wheelValue(60000, 0, 120, count))
        }
    }

    @Test fun themeTextAndActionsHaveReadableContrast() {
        for (scheme in listOf(day, night)) with(scheme) {
            for ((ink, paper) in listOf(onBackground to background, onSurface to surface,
                onSurfaceVariant to background, onSurfaceVariant to surfaceVariant,
                primary to background, primary to surface, onPrimary to primary,
                onPrimaryContainer to primaryContainer)) {
                val a = ink.luminance()
                val b = paper.luminance()
                assertTrue("$ink on $paper", (maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f)
            }
        }
    }

    @Test fun validatesLocalReminderTime() {
        val zone = ZoneId.of("Europe/Warsaw")
        val spring = LocalDate.of(2026, 3, 29)
        assertNull(reminderInstant(spring, 2, 30, zone))
        assertNull(reminderInstant(spring, 24, 0, zone))
        assertNull(reminderInstant(spring, 10, 60, zone))
        assertNull(reminderInstant(spring, -1, 0, zone))
        assertEquals(Instant.parse("2026-03-29T01:15:00Z").toEpochMilli(),
            reminderInstant(spring, 3, 15, zone))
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

    @Test fun filteringKeepsOrderAndSeparatesCompletedEntriesInBothModes() {
        val urgent = Entry(1, "Łódź", important = true)
        val soon = Entry(2, "pociąg do Łodzi", times = listOf(3))
        val later = Entry(3, "Łódź wieczorem", times = listOf(5), created = soon.created + 1)
        val done = Entry(4, "Łódź", important = true, closed = true)
        val all = listOf(done, later, urgent, soon, Entry(5, "Kraków"))
        val priority = groupEntries(sortedEntries(all, false), "łÓD", false)
        assertEquals(EntryGroups(listOf(urgent), listOf(later), listOf(done)), priority)
        val schedule = groupEntries(sortedEntries(all, true), "Ł", true)
        assertEquals(EntryGroups(listOf(soon, later), listOf(urgent), listOf(done)), schedule)
        assertTrue(groupEntries(all, "Berlin", false).isEmpty())
        assertEquals(listOf(done), groupEntries(listOf(done), "", true).archive)
        assertFalse(groupEntries(listOf(done), "", false).isEmpty())
    }

    @Test fun persistedTimesRoundTrip() {
        val converter = TimesConverter()
        listOf(emptyList(), listOf(123L, 1798064314558L)).forEach {
            assertEquals(it, converter.decode(converter.encode(it)))
        }
    }
}
