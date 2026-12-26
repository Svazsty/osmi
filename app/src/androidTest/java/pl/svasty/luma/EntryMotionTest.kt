package pl.svasty.luma

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EntryMotionTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun adjacentIdeasStaySeparatedDuringExpansionAndReversal() = runBlocking {
        val dao = (ui.activity.application as OsmiApp).database.entries()
        val now = System.currentTimeMillis()
        val lower = Entry(text = "Drugi wpis $now", task = false, important = true, created = now)
        val upper = lower.copy(text = "Album $now\n" + "Kolejny wiersz\n".repeat(6) + "Koniec",
            created = now + 1)
        val inserted = mutableListOf<Entry>()
        try {
            for (entry in listOf(lower, upper)) inserted += entry.copy(id = dao.insert(entry))
            ui.waitUntil(10_000) { ui.onAllNodesWithText("Pomysły").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Pomysły").performClick()
            ui.waitUntil(10_000) { ui.onAllNodesWithText(upper.text).fetchSemanticsNodes().isNotEmpty() }
            val first = ui.onNodeWithText(upper.text)
            val second = ui.onNodeWithText(lower.text)
            val start = second.fetchSemanticsNode().boundsInRoot.top
            ui.mainClock.autoAdvance = false
            var moved = false
            // Interrupt an opening, then check a complete open/close cycle.
            for (frames in listOf(7, 18, 18, 24)) {
                first.performClick()
                repeat(frames) {
                    ui.mainClock.advanceTimeByFrame()
                    val top = second.fetchSemanticsNode().boundsInRoot.top
                    val bottom = first.fetchSemanticsNode().boundsInRoot.bottom
                    assertTrue("First text ends at $bottom, next starts at $top", bottom < top)
                    if (top > start) moved = true
                }
            }
            assertTrue("The lower card never moved", moved)
        } finally {
            ui.mainClock.autoAdvance = true
            inserted.forEach { dao.delete(it) }
        }
    }
}
