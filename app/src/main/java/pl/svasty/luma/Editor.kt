package pl.svasty.luma

import android.Manifest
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri)) }) {
                Text("Zezwól na dokładne alarmy")
            }
        }
        else -> Text("Powiadomienia i dokładne alarmy są włączone.",
            fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    var picking by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var drag by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    fun close(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                focusManager.clearFocus()
                keyboard?.hide()
                reveal.animateTo(0f, tween(190))
            } finally {
                action()
            }
        }
    }
    fun add(t: Long) {
        error = when {
            t <= System.currentTimeMillis() -> "Wybierz godzinę w przyszłości."
            times.any { it / 60_000 == t / 60_000 } -> "Ta godzina jest już na liście."
            else -> null
        }
        if (error == null) times = (times + t).sortedArray()
    }
    BackHandler { close(onDismiss) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = reveal.value }
            .background(Color.Black.copy(alpha = .4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Zamknij wpis") { close(onDismiss) })
        if (picking) {
            ReminderPicker(onDismiss = { picking = false }, onConfirm = {
                picking = false
                add(it)
            })
        }
        Surface(modifier = Modifier.statusBarsPadding().imePadding().widthIn(max = 680.dp)
            .fillMaxWidth().onSizeChanged { height = it.height }
            .graphicsLayer { translationY = size.height * (1f - reveal.value) + drag }
            .semantics { paneTitle = if (entry.id == 0L) "Nowy wpis" else "Edytuj wpis" },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
                Box(Modifier.fillMaxWidth().height(36.dp).draggable(
                    state = rememberDraggableState { drag = (drag + it).coerceAtLeast(0f) },
                    orientation = Orientation.Vertical,
                    onDragStopped = { speed ->
                        if (drag > height * .28f || speed > 900 * density.density) close(onDismiss)
                        else androidx.compose.animation.core.animate(drag, 0f) { value, _ -> drag = value }
                    }), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(34.dp, 4.dp).background(MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(2.dp)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (entry.id == 0L) "Nowy wpis" else "Edytuj wpis", Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                    if (entry.id != 0L) Box {
                        IconButton(onClick = { menu = true }) { Symbol(R.drawable.ic_more, "Opcje wpisu") }
                        val colors = MaterialTheme.colorScheme
                        val appName = stringResource(R.string.app_name)
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false },
                            modifier = Modifier.widthIn(min = 184.dp),
                            shape = RoundedCornerShape(20.dp), containerColor = colors.surface,
                            tonalElevation = 0.dp, shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, colors.outlineVariant)) {
                            DropdownMenuItem(leadingIcon = { Symbol(R.drawable.ic_copy, size = 19) },
                                text = { Text("Kopiuj", fontSize = 15.sp) }, onClick = {
                                menu = false
                                ctx.getSystemService(android.content.ClipboardManager::class.java)
                                    .setPrimaryClip(android.content.ClipData.newPlainText(appName, text))
                            })
                            DropdownMenuItem(leadingIcon = { Symbol(R.drawable.ic_share, size = 19) },
                                text = { Text("Udostępnij", fontSize = 15.sp) }, onClick = {
                                menu = false
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                            })
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            DropdownMenuItem(leadingIcon = { Symbol(R.drawable.ic_delete, size = 19, tint = colors.error) },
                                text = { Text("Usuń", color = colors.error, fontSize = 15.sp) },
                                onClick = { menu = false; close(onDelete) })
                        }
                    }
                    IconButton(onClick = { close(onDismiss) }) { Symbol(R.drawable.ic_close, "Zamknij") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(text, { text = it; onDraft(it) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(focus),
                        placeholder = { Text(if (task) "Co chcesz zrobić?" else "Zapisz myśl…") },
                        shape = RoundedCornerShape(18.dp), minLines = 2, maxLines = 6)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    InputChip(selected = true, onClick = { times = times.filterNot { it == t }.toLongArray(); error = null },
                                        label = { Text(timeLabel(t)) },
                                        trailingIcon = { Symbol(R.drawable.ic_close, "Usuń termin", 16) })
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15 to "Za 15 min", 60 to "Za godzinę").forEach { (minutes, label) ->
                                    AssistChip(onClick = { add(System.currentTimeMillis() + minutes * 60_000L) },
                                        label = { Text(label) })
                                }
                                AssistChip(onClick = { picking = true }, label = { Text("Data i godzina") },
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
                    } else {
                        val updated = entry.copy(task = task, text = text, important = important, times = times.toList())
                        close { onSave(updated) }
                    }
                }, enabled = text.isNotBlank(), shape = RoundedCornerShape(17.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 53.dp)) {
                    Text("Zapisz", fontSize = 16.sp)
                }
            }
        }
        val ime = WindowInsets.ime
        val imeTarget = WindowInsets.imeAnimationTarget
        LaunchedEffect(closing) {
            if (closing) return@LaunchedEffect
            val typing = entry.id == 0L && !showTimes
            if (typing) {
                val start = ime.getBottom(density)
                focus.requestFocus()
                keyboard?.show()
                // Follow the system's actual travel, including keyboards with a custom duration.
                if (start == 0) {
                    // Give immediate feedback while the IME starts, revealing only the handle.
                    val handle = launch { reveal.animateTo(.10f, tween(200)) }
                    val target = withTimeoutOrNull(680) {
                        snapshotFlow { imeTarget.getBottom(density) to ime.getBottom(density) }
                            .first { (end, current) -> end > 0 && current > 0 }.first
                    }
                    handle.cancelAndJoin()
                    if (target != null && ime.getBottom(density) < target) {
                        val initial = reveal.value
                        withTimeoutOrNull(500) {
                            snapshotFlow { ime.getBottom(density) }.first { bottom ->
                                val progress = (bottom.toFloat() / target).coerceIn(0f, 1f)
                                val next = initial + (1f - initial) * progress
                                if (next > reveal.value) reveal.snapTo(next)
                                progress == 1f
                            }
                        }
                    }
                }
            }
            // Editing, floating keyboards and hardware keyboards can have no inset animation.
            if (reveal.value < 1f) reveal.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
    }
}
