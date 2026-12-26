package pl.svasty.luma

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.core.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val model by viewModels<OsmiModel>()
    private val requests = Channel<Intent>(Channel.UNLIMITED)
    private var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requests.trySend(intent)
        setContent {
            val prefs = model.prefs.collectAsStateWithLifecycle()
            val theme by remember {
                derivedStateOf {
                    prefs.value?.let { values -> Theme.entries.find { it.name == values[model.themeKey] } ?: Theme.SYSTEM }
                }
            }
            val byTime by remember { derivedStateOf { prefs.value?.get(model.timeKey) == true } }
            val selected = theme ?: return@setContent
            val dark = when (selected) {
                Theme.SYSTEM -> isSystemInDarkTheme()
                Theme.LIGHT -> false
                Theme.DARK -> true
            }
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = if (dark) night else day) {
                Home(model, selected, byTime, requests, revision)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requests.trySend(intent)
    }

    override fun onResume() {
        super.onResume()
        revision++
        model.resume()
    }
}

internal val day = lightColorScheme(
    primary = Color(0xFF12654F), onPrimary = Color(0xFFFFFAF3),
    secondaryContainer = Color(0xFFDCEADF), onSecondaryContainer = Color(0xFF154C3B),
    background = Color(0xFFF6EBDD), onBackground = Color(0xFF30271F),
    surface = Color(0xFFFFFAF3), onSurface = Color(0xFF30271F),
    surfaceVariant = Color(0xFFEADAC6), onSurfaceVariant = Color(0xFF6D5948),
    primaryContainer = Color(0xFFDCEADF), onPrimaryContainer = Color(0xFF154C3B),
    outline = Color(0xFF897460), outlineVariant = Color(0xFFD8C5AF),
    surfaceContainerLow = Color(0xFFFBF2E6), surfaceContainer = Color(0xFFF6EBDD),
    surfaceContainerHigh = Color(0xFFF1E2D1)
)
internal val night = darkColorScheme(
    primary = Color(0xFF83D6B2), onPrimary = Color(0xFF102E23),
    secondaryContainer = Color(0xFF233F34), onSecondaryContainer = Color(0xFFC1EAD6),
    background = Color(0xFF101112), onBackground = Color(0xFFF4F1EB),
    surface = Color(0xFF1D1F20), onSurface = Color(0xFFF4F1EB),
    surfaceVariant = Color(0xFF292B2D), onSurfaceVariant = Color(0xFFB8B8B5),
    primaryContainer = Color(0xFF233F34), onPrimaryContainer = Color(0xFFC1EAD6),
    outline = Color(0xFF969895), outlineVariant = Color(0xFF414345),
    surfaceContainerLow = Color(0xFF191B1C), surfaceContainer = Color(0xFF212324),
    surfaceContainerHigh = Color(0xFF252729)
)

@Composable
fun Symbol(id: Int, label: String? = null, size: Int = 22, tint: Color = LocalContentColor.current) {
    Icon(painterResource(id), label, Modifier.size(size.dp), tint)
}

@Composable
fun Mark(size: Int) {
    Symbol(R.drawable.mark, size = size, tint = MaterialTheme.colorScheme.onBackground)
}

@Composable
fun NoticeHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier.widthIn(max = 680.dp).padding(horizontal = 18.dp)) { data ->
        val c = MaterialTheme.colorScheme
        val enter = remember(data) { Animatable(0f) }
        LaunchedEffect(data) { enter.animateTo(1f, tween(200)) }
        Surface(Modifier.fillMaxWidth().graphicsLayer { translationY = 10.dp.toPx() * (1f - enter.value) },
            shape = RoundedCornerShape(18.dp), color = c.surface,
            border = BorderStroke(1.dp, c.outlineVariant), shadowElevation = 3.dp) {
            Row(Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = data.visuals.actionLabel
                if (label != null) Symbol(R.drawable.ic_undo, size = 19, tint = c.primary)
                Text(data.visuals.message, Modifier.weight(1f), fontSize = 14.sp,
                    lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                if (label != null) {
                    TextButton(onClick = data::performAction) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(model: OsmiModel, theme: Theme, byTime: Boolean, requests: Channel<Intent>, revision: Int) {
    val items by model.entries.collectAsStateWithLifecycle()
    var tasks by rememberSaveable { mutableStateOf(true) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }
    val query = searchText.takeIf { searchOpen }
    var settings by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var shared by rememberSaveable { mutableStateOf<String?>(null) }
    val host = remember { SnackbarHostState() }
    val enabled = remember(revision) { model.reminders.enabled() }
    val precise = remember(revision) { model.reminders.precise() }

    LaunchedEffect(model) {
        for (msg in model.notices) {
            if (host.showSnackbar(msg.text, if (msg.undo != null) "Cofnij" else null,
                    duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) model.undo(msg)
        }
    }
    LaunchedEffect(requests) {
        requests.receiveAsFlow().collect { request ->
            if (request.action == Intent.ACTION_SEND) {
                val text = request.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                if (!text.isNullOrBlank()) {
                    shared = text
                    settings = false
                    tasks = false
                    editing = 0L
                }
            } else if (request.hasExtra("open")) {
                settings = false
                editing = request.getLongExtra("open", -1)
            }
        }
    }
    BackHandler(enabled = searchOpen && !settings && editing == null) { searchOpen = false }
    BackHandler(enabled = settings) { settings = false }

    val hasTimers = remember(items) { items.orEmpty().any { it.times.isNotEmpty() } }
    val navigation = updateTransition(settings, label = "Settings")
    val depth by navigation.animateFloat(
        transitionSpec = { tween(if (targetState) 290 else 245) },
        label = "List offset"
    ) { if (it) 1f else 0f }
    Scaffold(snackbarHost = { if (!settings) NoticeHost(host, Modifier.padding(bottom = 82.dp)) },
        modifier = Modifier.graphicsLayer {
            translationX = -size.width * .14f * depth
        }.then(when {
            settings || navigation.currentState || editing != null -> Modifier.semantics { hideFromAccessibility() }
            else -> Modifier.imePadding()
        })) { padding ->
        Column(Modifier.padding(padding).widthIn(max = 680.dp).fillMaxSize()
            .padding(horizontal = 18.dp)) {
            HomeHeader(searchOpen, searchText, onQuery = { searchText = it },
                open = { searchText = ""; searchOpen = true },
                close = { searchOpen = false }, settings = { settings = true })
            Segments(listOf("Zadania", "Pomysły"), if (tasks) 0 else 1) { tasks = it == 0 }
            if (hasTimers && (!enabled || !precise)) {
                TextButton(onClick = { settings = true }) {
                    Symbol(R.drawable.ic_bell, size = 16)
                    Text(if (enabled) "  Przypomnienia mogą się opóźniać" else "  Powiadomienia wyłączone")
                }
            }
            AnimatedContent(tasks, modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    val sign = if (targetState) -1 else 1
                    (slideInHorizontally(tween(235)) { sign * it / 6 } + fadeIn(tween(165, 45)))
                        .togetherWith(slideOutHorizontally(tween(190)) { -sign * it / 6 } + fadeOut(tween(125)))
                }, label = "List switch") { showTasks ->
                EntriesPane(items, showTasks, query, byTime, model) { editing = it }
            }
            val addInteraction = remember { MutableInteractionSource() }
            val pressed by addInteraction.collectIsPressedAsState()
            val addScale by animateFloatAsState(if (pressed) .97f else 1f, tween(120))
            Button(onClick = { shared = null; editing = 0L }, shape = RoundedCornerShape(18.dp),
                interactionSource = addInteraction, modifier = Modifier.fillMaxWidth()
                    .padding(vertical = 12.dp).heightIn(min = 58.dp)
                    .graphicsLayer { scaleX = addScale; scaleY = addScale }) {
                Symbol(R.drawable.ic_plus)
                Spacer(Modifier.width(8.dp))
                Crossfade(tasks, animationSpec = tween(160), label = "Add label") { task ->
                    Text(if (task) "Dodaj zadanie" else "Zapisz pomysł", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    navigation.AnimatedVisibility(visible = { it },
        enter = slideInHorizontally(tween(290)) { it },
        exit = slideOutHorizontally(tween(245)) { it }) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, shadowElevation = 6.dp) {
            Settings(model, theme, byTime, enabled, precise, host) { settings = false }
        }
    }
    val editId = editing
    UpdateHost(model, revision, idle = editId == null && !searchOpen && !settings)
    if (editId != null && items != null) {
        val key = model.draft(tasks)
        val entry = if (editId == 0L) remember(tasks, shared) {
            Entry(task = tasks, text = shared ?: model.prefs.value?.get(key).orEmpty())
        } else items?.find { it.id == editId }
        if (entry != null) {
            val newDraft = editId == 0L && shared == null
            key(editId, shared) {
                Editor(entry, enabled, precise,
                    onDraft = { if (newDraft) model.preference(key, it) },
                    onSave = {
                        model.save(it, if (newDraft) key else null)
                        tasks = it.task
                        searchOpen = false
                        editing = null
                        shared = null
                    },
                    onDelete = { model.remove(entry); editing = null },
                    onDismiss = { editing = null; shared = null })
            }
        } else LaunchedEffect(editId) { editing = null }
    }
}

@Composable
private fun HomeHeader(searching: Boolean, text: String, onQuery: (String) -> Unit,
                       open: () -> Unit, close: () -> Unit, settings: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val motion = updateTransition(searching, label = "Search")
    val progress by motion.animateFloat(
        transitionSpec = { tween(if (targetState) 300 else 235, easing = FastOutSlowInEasing) },
        label = "Search expansion"
    ) { if (it) 1f else 0f }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart) {
        if (!searching || !motion.currentState) {
            Row(Modifier.fillMaxWidth().graphicsLayer {
                alpha = (1f - progress * 2.4f).coerceAtLeast(0f)
                translationX = -12.dp.toPx() * progress
            }.then(if (searching) Modifier.clearAndSetSemantics {} else Modifier),
                verticalAlignment = Alignment.CenterVertically) {
                Mark(36)
                Text(stringResource(R.string.app_name), Modifier.padding(start = 9.dp).weight(1f), fontSize = 31.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp)
                Spacer(Modifier.size(48.dp))
                IconButton(onClick = settings, enabled = !searching) {
                    Symbol(R.drawable.ic_settings, "Ustawienia")
                }
            }
        }
        // Grow the field from the lens without stretching the text or relaying out each frame.
        if (searching || motion.currentState) {
            Box(Modifier.matchParentSize().drawBehind {
                val left = (size.width - 96.dp.toPx()) * (1f - progress)
                drawRoundRect(c.surface, Offset(left, 0f),
                    Size(size.width - left - 48.dp.toPx() * (1f - progress), size.height),
                    CornerRadius(18.dp.toPx()), alpha = (progress * 3f).coerceAtMost(1f))
            })
            BasicTextField(text, onQuery, singleLine = true, enabled = searching,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).graphicsLayer {
                    alpha = ((progress - .65f) / .35f).coerceIn(0f, 1f)
                }.then(if (searching) Modifier.semantics { contentDescription = "Szukaj w zakładce" }
                    else Modifier.clearAndSetSemantics {}),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                cursorBrush = SolidColor(c.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                decorationBox = { input ->
                    Row(Modifier.fillMaxWidth().padding(start = 48.dp).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).clipToBounds()) {
                            Box(Modifier.fillMaxWidth().graphicsLayer {
                                translationX = size.width * (1f - progress)
                            }) {
                                if (text.isEmpty()) Text("Szukaj w zakładce", color = c.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                input()
                            }
                        }
                        IconButton(onClick = close, enabled = searching) {
                            Symbol(R.drawable.ic_close, "Zamknij wyszukiwanie", size = 20, tint = c.onSurfaceVariant)
                        }
                    }
                })
            LaunchedEffect(searching) {
                if (searching) focus.requestFocus() else focusManager.clearFocus()
            }
        }
        Box(Modifier.matchParentSize().graphicsLayer {
            translationX = (size.width - 96.dp.toPx()) * (1f - progress)
        }, contentAlignment = Alignment.CenterStart) {
            val action = if (searching) Modifier else Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = open)
            Box(Modifier.size(48.dp).then(action), contentAlignment = Alignment.Center) {
                Symbol(R.drawable.ic_search, if (searching) null else "Szukaj",
                    tint = if (searching) c.primary else c.onBackground)
            }
        }
    }
}

@Composable
private fun EntriesPane(items: List<Entry>?, tasks: Boolean, query: String?, byTime: Boolean,
                        model: OsmiModel, edit: (Long) -> Unit) {
    var closed by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val c = MaterialTheme.colorScheme
    val term = query.orEmpty().trim()
    LaunchedEffect(term, byTime) { list.scrollToItem(0) }
    val ordered = remember(items, tasks, byTime) {
        sortedEntries(items.orEmpty().filter { it.task == tasks }, byTime)
    }
    val groups = remember(ordered, term, byTime) { groupEntries(ordered, term, byTime) }
    val archive = groups.archive
    if (items != null && groups.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(76.dp).background(c.primaryContainer, RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center) {
                    Symbol(if (query != null) R.drawable.ic_search else if (tasks)
                        R.drawable.ic_check else R.drawable.ic_spark, size = 36, tint = c.primary)
                }
                Spacer(Modifier.height(20.dp))
                Text(when { query != null -> "Brak wyników"; tasks -> "Co dziś do zrobienia?"
                    else -> "Co Ci chodzi po głowie?" }, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                Spacer(Modifier.height(5.dp))
                Text(when { query != null -> "Spróbuj innego hasła."; tasks -> "Dodaj pierwsze zadanie."
                    else -> "Na początek wystarczą trzy słowa." }, color = c.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), state = list,
            contentPadding = PaddingValues(bottom = 16.dp)) {
            if (groups.first.isNotEmpty()) {
                item("primary") { Section(if (byTime) "Najbliższe" else "Ważne") }
                entryRows(groups.first, model, byTime, edit)
            }
            if (groups.rest.isNotEmpty()) {
                item("secondary") { Section(if (byTime) "Bez przypomnienia" else "Pozostałe") }
                entryRows(groups.rest, model, byTime, edit)
            }
            if (archive.isNotEmpty()) {
                item("archive") {
                    ArchiveButton(tasks, archive.size, closed) { closed = !closed }
                }
                if (closed) entryRows(archive, model, byTime, edit)
            }
        }
    }
}

@Composable
private fun ArchiveButton(tasks: Boolean, count: Int, open: Boolean, toggle: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, tween(125))
    val angle by animateFloatAsState(if (open) 0f else -90f, tween(230))
    Row(Modifier.padding(top = 6.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = toggle)
        .semantics { stateDescription = if (open) "Rozwinięte" else "Zwinięte" }
        .heightIn(min = 48.dp).padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_down), null, Modifier.size(16.dp).graphicsLayer { rotationZ = angle },
            tint = c.primary)
        Text(if (tasks) "Zrobione" else "Archiwum", fontSize = 14.sp, color = c.primary,
            fontWeight = FontWeight.SemiBold)
        Text(count.toString(), color = c.onSurfaceVariant, fontSize = 13.sp)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun Segments(names: List<String>, index: Int, modifier: Modifier = Modifier, select: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val position by animateFloatAsState(index.toFloat(), spring(dampingRatio = 1f, stiffness = 520f))
    Box(modifier.fillMaxWidth().background(c.surfaceVariant, RoundedCornerShape(18.dp)).padding(4.dp)) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / names.size)
                .graphicsLayer { translationX = size.width * position }
                .background(c.surface, RoundedCornerShape(14.dp)))
        }
        Row(Modifier.selectableGroup().fillMaxWidth()) {
            names.forEachIndexed { i, label ->
                val selected = index == i
                val color by animateColorAsState(if (selected) c.primary else c.onSurfaceVariant, tween(190))
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .94f else 1f, tween(110))
                Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(selected, interaction, null,
                    role = Role.Tab, onClick = { if (!selected) select(i) }),
                    contentAlignment = Alignment.Center) {
                    Text(label, Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                        color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun Section(name: String) {
    val hot = name == "Ważne"
    val color = if (hot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.padding(start = 5.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hot) Symbol(R.drawable.ic_star, size = 15, tint = color)
        Text(name, Modifier.padding(start = if (hot) 6.dp else 0.dp), color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun LazyListScope.entryRows(group: List<Entry>, model: OsmiModel, byTime: Boolean, edit: (Long) -> Unit) {
    items(group, key = { it.id }) { entry ->
        // The row already animates its height. A second placement animation makes siblings lag behind.
        val motion = Modifier.animateItem(fadeInSpec = tween(210), placementSpec = null, fadeOutSpec = tween(155))
        EntryRow(entry, byTime, motion, { edit(entry.id) }, { model.toggle(entry) },
            { model.save(entry.copy(important = !entry.important)) })
    }
}

@Composable
private fun EntryRow(e: Entry, byTime: Boolean, modifier: Modifier, edit: () -> Unit,
                     toggle: () -> Unit, star: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var expanded by rememberSaveable(e.id) { mutableStateOf(false) }
    var long by remember(e.text) { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, tween(210))
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressure by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 165))
    val expand = Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button,
        onClickLabel = if (expanded) "Zwiń" else "Rozwiń") { expanded = !expanded }
    Surface(modifier.fillMaxWidth().padding(bottom = 8.dp).graphicsLayer {
        scaleX = 1f - .018f * pressure
        scaleY = scaleX
    }, color = c.surface, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.drawBehind {
            if (pressure > 0f) drawRect(c.primary, alpha = .07f * pressure)
        }.animateContentSize(tween(220))) {
            Row(Modifier.padding(start = 3.dp, end = 5.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Top) {
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    if (e.task || e.closed) toggle() else edit()
                }) {
                    when {
                        e.closed -> Symbol(R.drawable.ic_check, "Przywróć", tint = c.primary)
                        e.task -> Symbol(R.drawable.ic_circle, "Oznacz jako zrobione", tint = c.outline)
                        else -> Symbol(R.drawable.ic_spark, "Edytuj pomysł", tint = c.primary)
                    }
                }
                Column(Modifier.weight(1f).then(expand).heightIn(min = 48.dp)
                    .padding(vertical = 4.dp), verticalArrangement = Arrangement.Center) {
                    Text(e.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp,
                        color = if (e.closed) c.onSurfaceVariant else c.onSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!expanded) long = it.hasVisualOverflow })
                    if (e.times.isNotEmpty()) {
                        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Symbol(R.drawable.ic_bell, size = 14, tint = c.primary)
                            val label = if (expanded) e.times.joinToString("  •  ") { timeLabel(it) }
                                else timeLabel(e.times.first()) + if (e.times.size > 1) "   +${e.times.size-1}" else ""
                            Text(label, Modifier.padding(start = 5.dp), color = c.primary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
                if (byTime && e.important) Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                    Symbol(R.drawable.ic_star, "Ważne", 15, c.primary)
                }
                Box(Modifier.size(48.dp).then(expand), contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (long || expanded) R.drawable.ic_down else R.drawable.ic_more),
                        if (expanded) "Zwiń" else "Rozwiń", Modifier.size(19.dp).graphicsLayer { rotationZ = rotation },
                        tint = c.onSurfaceVariant)
                }
            }
            if (expanded) {
                FlowRow(Modifier.padding(horizontal = 9.dp)) {
                    EntryAction("Edytuj", edit)
                    if (!e.closed) EntryAction(if (e.important) "Zwykłe" else "Ważne", star)
                    if (!e.task && !e.closed) EntryAction("Archiwizuj", toggle)
                }
            }
        }
    }
}

@Composable
private fun EntryAction(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressure = remember { Animatable(0f) }
    // Inside a scrollable the press and release of a quick tap may arrive in the same frame.
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> pressure.animateTo(1f, tween(70))
                is PressInteraction.Release -> pressure.animateTo(0f, tween(145))
                is PressInteraction.Cancel -> pressure.snapTo(0f)
            }
        }
    }
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, Modifier.graphicsLayer {
            scaleX = 1f - .07f * pressure.value
            scaleY = scaleX
            alpha = 1f - .28f * pressure.value
        }, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
            fontSize = 13.sp, lineHeight = 18.sp,
            textDecoration = if (focused) TextDecoration.Underline else null)
    }
}
