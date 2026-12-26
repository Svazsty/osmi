package pl.svasty.luma

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

internal val autoUpdates = booleanPreferencesKey("autoUpdates")
private val lastCheck = longPreferencesKey("lastUpdateCheck")

internal fun checkDue(enabled: Boolean, last: Long?, now: Long) =
    enabled && (last == null || last > now || now - last >= TimeUnit.DAYS.toMillis(1))

internal suspend fun OsmiApp.shouldCheck(manual: Boolean): Boolean {
    val now = System.currentTimeMillis()
    val prefs = try { preferences.data.first() } catch (_: java.io.IOException) { return manual }
    if (!manual && !checkDue(prefs[autoUpdates] != false, prefs[lastCheck], now)) return false
    try { preferences.edit { it[lastCheck] = now } } catch (_: java.io.IOException) { return manual }
    return true
}

@Composable
internal fun UpdateControls(model: OsmiModel, version: String, source: String, checking: Boolean,
                            message: String?, check: () -> Unit) {
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val enabled = prefs?.get(autoUpdates) != false
    val colors = MaterialTheme.colorScheme
    SettingsTitle("Aktualizacje")
    Column(Modifier.fillMaxWidth().padding(start = 14.dp)) {
        Text("Osmi $version  ·  $source", color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)
        Row(Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch,
            onValueChange = { model.preference(autoUpdates, it) }).heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Sprawdzaj automatycznie", Modifier.weight(1f).padding(end = 10.dp), fontSize = 15.sp)
            Switch(checked = enabled, onCheckedChange = null)
        }
        Text(if (enabled) "Raz dziennie podczas korzystania z aplikacji." else "Tylko gdy wybierzesz „Sprawdź”.",
            fontSize = 13.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            BackupAction(if (checking) "Sprawdzam…" else "Sprawdź", R.drawable.ic_refresh, check)
            if (message != null) {
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
