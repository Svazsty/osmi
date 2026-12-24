package pl.svasty.luma

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

// Both 24 and 60 divide this midpoint, so scrolling wraps in either direction.
private const val wheelCenter = 60_000
private const val wheelSize = wheelCenter * 2
private val polish = Locale.forLanguageTag("pl-PL")
private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", polish)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", polish)

internal fun reminderInstant(day: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long? {
    if (hour !in 0..23 || minute !in 0..59) return null
    val local = day.atTime(hour, minute)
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
    val hours = rememberLazyListState(wheelCenter + initial.hour - 1)
    val minutes = rememberLazyListState(wheelCenter + initial.minute - 1)
    val hour by remember { derivedStateOf { hours.selectedTime(24) } }
    val minute by remember { derivedStateOf { minutes.selectedTime(60) } }
    val moving = hours.isScrollInProgress || minutes.isScrollInProgress
    var invalid by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val at = reminderInstant(day, hour, minute, ZoneId.systemDefault())
    LaunchedEffect(hour, minute) { invalid = false }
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
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(when (day) {
                            today -> "Dziś"
                            today.plusDays(1) -> "Jutro"
                            else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", polish))
                        }, Modifier.weight(1f).padding(start = 4.dp), fontWeight = FontWeight.SemiBold)
                        TimeWheel("Godziny", hours, 24, hour)
                        Text(":", color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 23.sp)
                        TimeWheel("Minuty", minutes, 60, minute)
                    }
                    if (invalid) Text(if (at == null) "Ta godzina nie istnieje w dniu zmiany czasu." else "Wybierz przyszły termin.",
                        color = c.error, fontSize = 14.sp)
                }
                Button(enabled = !moving, colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = c.primary.copy(alpha = .80f), disabledContentColor = c.onPrimary
                ), onClick = {
                    if (at == null || at <= System.currentTimeMillis()) invalid = true else onConfirm(at)
                }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(16.dp)) { Text("Dodaj przypomnienie") }
            }
        }
    }
}

// At rest the first visible item is the neighbour above the selected value.
internal fun wheelValue(first: Int, offset: Int, height: Int, count: Int): Int =
    (first + 1 + if (offset * 2 > height) 1 else 0) % count

private fun LazyListState.selectedTime(count: Int): Int =
    wheelValue(firstVisibleItemIndex, firstVisibleItemScrollOffset,
        layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1, count)

@Composable
private fun TimeWheel(label: String, state: LazyListState, count: Int, value: Int) {
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val height = with(LocalDensity.current) { 34.sp.toDp().coerceAtLeast(48.dp) }
    fun scrollTo(first: Int): Boolean {
        scope.launch { state.animateScrollToItem(first.coerceIn(0, wheelSize - 3)) }
        return true
    }
    Box(Modifier.width(74.dp).height(height * 3).clearAndSetSemantics {
        contentDescription = label
        stateDescription = value.toString().padStart(2, '0')
        customActions = listOf(
            CustomAccessibilityAction("Zwiększ") { scrollTo(state.firstVisibleItemIndex + 1) },
            CustomAccessibilityAction("Zmniejsz") { scrollTo(state.firstVisibleItemIndex - 1) }
        )
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(height).background(c.primaryContainer, RoundedCornerShape(15.dp)))
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(),
            flingBehavior = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Start)) {
            items(wheelSize) { index ->
                Box(Modifier.fillMaxWidth().height(height)
                    .clickable(interactionSource = null, indication = null) { scrollTo(index - 1) },
                    contentAlignment = Alignment.Center) {
                    Text((index % count).toString().padStart(2, '0'),
                        Modifier.graphicsLayer {
                            val position = index - state.firstVisibleItemIndex - 1 -
                                state.firstVisibleItemScrollOffset / height.roundToPx().toFloat()
                            val distance = abs(position).coerceAtMost(1f)
                            scaleX = 1f - .28f * distance
                            scaleY = scaleX
                            alpha = 1f - .08f * distance
                            rotationX = -28f * position
                        }, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
                        color = if (index % count == value) c.onPrimaryContainer else c.onSurfaceVariant)
                }
            }
        }
    }
}
