package pl.svasty.luma

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val polish = Locale.forLanguageTag("pl-PL")
private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", polish)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", polish)

internal fun reminderInstant(day: LocalDate, hour: String, minute: String, zone: ZoneId): Long? {
    val h = hour.toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val m = minute.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val local = day.atTime(h, m)
    // Spring DST gaps must not silently shift the selected reminder by an hour.
    val offset = zone.rules.getValidOffsets(local).firstOrNull() ?: return null
    return local.toInstant(offset).toEpochMilli()
}

@Composable
fun ReminderPicker(onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val today = LocalDate.now()
    val initial = remember { LocalDateTime.now().plusMinutes(15) }
    var day by rememberSaveable { mutableStateOf(initial.toLocalDate()) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(day)) }
    var hour by rememberSaveable { mutableStateOf(initial.hour.toString().padStart(2, '0')) }
    var minute by rememberSaveable { mutableStateOf(initial.minute.toString().padStart(2, '0')) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val at = reminderInstant(day, hour, minute, ZoneId.systemDefault())
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.systemBarsPadding().imePadding().padding(12.dp).widthIn(max = 410.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp), color = c.surface) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Data i godzina", Modifier.weight(1f).padding(start = 5.dp),
                        fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                    IconButton(onClick = onDismiss) { Symbol(R.drawable.ic_close, "Zamknij kalendarz") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(month.format(monthFormat).replaceFirstChar { it.uppercase() },
                            Modifier.weight(1f).padding(start = 5.dp), fontWeight = FontWeight.Medium, color = c.primary)
                        for (delta in listOf(-1L, 1L)) {
                            IconButton(enabled = delta > 0 || month > YearMonth.from(today),
                                onClick = { month = month.plusMonths(delta) }) {
                                Icon(painterResource(R.drawable.ic_down),
                                    if (delta < 0) "Poprzedni miesiąc" else "Następny miesiąc",
                                    Modifier.size(20.dp).rotate(if (delta < 0) 90f else -90f))
                            }
                        }
                    }
                    Row(Modifier.padding(vertical = 6.dp)) {
                        listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach {
                            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                                color = c.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                    val start = month.atDay(1).dayOfWeek.value - 1
                    val weeks = (start + month.lengthOfMonth() + 6) / 7
                    repeat(weeks) { week ->
                        Row {
                            repeat(7) { col ->
                                val number = week * 7 + col - start + 1
                                Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                    if (number in 1..month.lengthOfMonth()) {
                                        val date = month.atDay(number)
                                        val selected = date == day
                                        val color by animateColorAsState(when {
                                            selected -> c.primary
                                            date == today -> c.primaryContainer
                                            else -> Color.Transparent
                                        })
                                        Surface(selected = selected, enabled = date >= today, shape = CircleShape,
                                            modifier = Modifier.size(44.dp).semantics {
                                                contentDescription = date.format(dayFormat)
                                            }, onClick = { day = date; invalid = false }, color = color) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(number.toString(), fontSize = 15.sp, color = when {
                                                    selected -> c.onPrimary
                                                    date < today -> c.onSurface.copy(alpha = .32f)
                                                    else -> c.onSurface
                                                })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(when (day) {
                            today -> "Dziś"
                            today.plusDays(1) -> "Jutro"
                            else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", polish))
                        }, Modifier.weight(1f).padding(start = 4.dp), fontWeight = FontWeight.SemiBold)
                        TimeField(hour, true) { hour = it; invalid = false }
                        Text(":", fontSize = 22.sp)
                        TimeField(minute, false) { minute = it; invalid = false }
                    }
                    if (invalid) Text(if (at == null) "Wpisz poprawną godzinę." else "Wybierz przyszły termin.",
                        color = c.error, fontSize = 14.sp)
                }
                Button(onClick = {
                    if (at == null || at <= System.currentTimeMillis()) invalid = true else onConfirm(at)
                }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(16.dp)) { Text("Dodaj przypomnienie") }
            }
        }
    }
}

@Composable
private fun TimeField(value: String, hours: Boolean, change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused) field = field.copy(selection = TextRange(0, field.text.length))
    }
    OutlinedTextField(field, { updated ->
        if (updated.text.length <= 2 && updated.text.all { it in '0'..'9' }) {
            val typed = field.text != updated.text
            field = updated
            change(updated.text)
            if (hours && typed && updated.text.length == 2) focus.moveFocus(FocusDirection.Next)
        }
    }, modifier = Modifier.width(86.dp).onFocusChanged {
        focused = it.isFocused
        if (!focused && field.text.length == 1) {
            field = TextFieldValue("0" + field.text)
            change(field.text)
        }
    }, singleLine = true, label = { Text(if (hours) "Godz." else "Min.") },
        textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
            imeAction = if (hours) ImeAction.Next else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
}
