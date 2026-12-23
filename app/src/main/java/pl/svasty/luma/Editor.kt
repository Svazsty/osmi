package pl.svasty.luma

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.edit
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay
import java.time.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun pickDate(context: Context, add: (Long) -> Unit) {
    val now = LocalDateTime.now().plusMinutes(15)
    DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, hour, minute ->
            val at = LocalDateTime.of(y, m + 1, d, hour, minute)
            add(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }, now.hour, now.minute, true).show()
    }, now.year, now.monthValue - 1, now.dayOfMonth).show()
}

@Composable
fun Permissions(enabled: Boolean, precise: Boolean) {
    val ctx = LocalContext.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val prefs = ctx.getSharedPreferences("permission", Context.MODE_PRIVATE)
    val appUri = ("package:" + ctx.packageName).toUri()
    fun open(intent: Intent) {
        try {
            ctx.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
        }
    }
    when {
        !enabled -> {
            Text("Powiadomienia są wyłączone. Przypomnienia nie pojawią się na ekranie.",
                color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
                    prefs.edit { putBoolean("asked", true) }
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }) { Text("Włącz powiadomienia") }
        }
        !precise && Build.VERSION.SDK_INT >= 31 -> {
            Text("Android może opóźniać przypomnienia. Zezwól na dokładne alarmy, jeśli liczy się godzina.",
                fontSize = 14.sp)
            TextButton(onClick = { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri)) }) {
                Text("Zezwól na dokładne alarmy")
            }
        }
        else -> Text("Powiadomienia i dokładne alarmy są włączone.", fontSize = 14.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(entry: Entry, enabled: Boolean, precise: Boolean, onDraft: (String) -> Unit,
           onSave: (Entry) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val focus = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf(entry.text) }
    var task by rememberSaveable { mutableStateOf(entry.task) }
    var important by rememberSaveable { mutableStateOf(entry.important) }
    var times by rememberSaveable { mutableStateOf(entry.times.toLongArray()) }
    var showTimes by rememberSaveable { mutableStateOf(times.isNotEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun add(t: Long) {
        error = when {
            t <= System.currentTimeMillis() -> "Wybierz godzinę w przyszłości."
            t in times -> "Ta godzina jest już na liście."
            else -> null
        }
        if (error == null) times = (times + t).sortedArray()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state,
        containerColor = MaterialTheme.colorScheme.surface) {
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (entry.id == 0L) "Nowy wpis" else "Edytuj wpis", Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                if (entry.id != 0L) Box {
                    IconButton(onClick = { menu = true }) { Symbol(R.drawable.ic_more, "Opcje wpisu") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Kopiuj") }, onClick = {
                            menu = false
                            ctx.getSystemService(android.content.ClipboardManager::class.java)
                                .setPrimaryClip(android.content.ClipData.newPlainText("Luma", text))
                        })
                        DropdownMenuItem(text = { Text("Udostępnij") }, onClick = {
                            menu = false
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                        })
                        DropdownMenuItem(text = { Text("Usuń", color = MaterialTheme.colorScheme.error) },
                            onClick = onDelete)
                    }
                }
                IconButton(onClick = onDismiss) { Symbol(R.drawable.ic_close, "Zamknij") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                OutlinedTextField(text, { text = it; onDraft(it) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(focus),
                    placeholder = { Text(if (task) "Co chcesz zrobić?" else "Zapisz myśl…") },
                    shape = RoundedCornerShape(18.dp), minLines = 2, maxLines = 6)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    AssistChip(onClick = { task = !task }, label = { Text(if (task) "Zadanie" else "Pomysł") },
                        leadingIcon = { Symbol(if (task) R.drawable.ic_circle else R.drawable.ic_spark, size = 16) })
                    FilterChip(important, { important = !important }, label = { Text("Ważne") },
                        leadingIcon = { Symbol(R.drawable.ic_star, size = 15) })
                    if (!entry.closed) FilterChip(showTimes, {
                        showTimes = !showTimes
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }, label = { Text(if (times.isEmpty()) "Kiedy?" else times.size.toString()) },
                        leadingIcon = { Symbol(R.drawable.ic_bell, "Przypomnienia", 17) })
                }
                AnimatedVisibility(showTimes) {
                    Column {
                        Section("Przypomnienia")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            times.forEach { t ->
                                InputChip(selected = true, onClick = { times = times.filterNot { it == t }.toLongArray() },
                                    label = { Text(timeLabel(t)) },
                                    trailingIcon = { Symbol(R.drawable.ic_close, "Usuń termin", 16) })
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15 to "Za 15 min", 60 to "Za godzinę").forEach { (minutes, label) ->
                                AssistChip(onClick = { add(System.currentTimeMillis() + minutes * 60_000L) },
                                    label = { Text(label) })
                            }
                            AssistChip(onClick = { pickDate(ctx, ::add) }, label = { Text("Data i godzina") },
                                leadingIcon = { Symbol(R.drawable.ic_plus, size = 16) })
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (!enabled || !precise) Permissions(enabled, precise)
                    }
                }
            }
            Button(onClick = {
                val now = System.currentTimeMillis()
                if (times.any { it <= now }) {
                    times = times.filter { it > now }.toLongArray()
                    error = "Pominięto minione godziny. Sprawdź terminy i zapisz ponownie."
                    showTimes = true
                } else onSave(entry.copy(task = task, text = text, important = important, times = times.toList()))
            }, enabled = text.isNotBlank(), shape = RoundedCornerShape(17.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 53.dp)) {
                Text("Zapisz", fontSize = 16.sp)
            }
        }
        LaunchedEffect(Unit) {
            if (entry.id == 0L && !showTimes) {
                delay(120)
                focus.requestFocus()
                keyboard?.show()
            }
        }
    }
}
