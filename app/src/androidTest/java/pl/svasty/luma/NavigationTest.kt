package pl.svasty.luma

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {
    private val ui = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun find(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser &&
            (node.contentDescription?.toString() == label || node.text?.toString() == label)) return node
        for (i in 0 until node.childCount) {
            find(node.getChild(i), label)?.let { return it }
        }
        return null
    }

    private fun awaitControl(label: String, focused: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 10000
        while (SystemClock.uptimeMillis() < deadline) {
            var node = find(ui.rootInActiveWindow, label)
            // The accessible description can live below the actionable Compose node.
            while (node != null) {
                // A window transition can invalidate the node between the lookup and the action.
                if (!node.refresh()) break
                if (node.isVisibleToUser && node.isEnabled &&
                    (if (focused) node.isEditable && node.isFocused else node.isClickable)) return node
                node = node.parent
            }
            SystemClock.sleep(50)
        }
        error("Missing control: $label (focused=$focused)")
    }

    private fun click(label: String) {
        assertTrue("Cannot click $label", awaitControl(label).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    @Test fun editorCanReopenAndReturnToSearch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            repeat(2) {
                click("Dodaj zadanie")
                click("Zamknij")
                awaitControl("Dodaj zadanie")
            }
            click("Szukaj")
            awaitControl("Szukaj w zakładce", focused = true)
            click("Zamknij wyszukiwanie")
            awaitControl("Szukaj")
        }
    }

    @Test fun searchFocusAndSettingsRoundTrip() {
        ActivityScenario.launch(MainActivity::class.java).use {
            click("Szukaj")
            awaitControl("Szukaj w zakładce", focused = true)
            click("Zamknij wyszukiwanie")
            click("Ustawienia")
            click("Wróć")
            click("Szukaj")
            awaitControl("Szukaj w zakładce", focused = true)
            click("Zamknij wyszukiwanie")
            awaitControl("Ustawienia")
        }
    }
}
