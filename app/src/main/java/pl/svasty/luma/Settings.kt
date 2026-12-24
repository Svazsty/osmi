package pl.svasty.luma

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.LocalDate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun Settings(model: OsmiModel, theme: Theme, byTime: Boolean, enabled: Boolean, precise: Boolean,
             host: SnackbarHostState, back: () -> Unit) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::import)
    }
    val ctx = LocalContext.current
    val name = stringResource(R.string.app_name)
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(theme) {
        if (snapshot != null) {
            progress.animateTo(1f, tween(580, easing = FastOutSlowInEasing))
            snapshot = null
        }
    }
    val reveal = Modifier.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
        snapshot?.let { image ->
            val extent = Offset(maxOf(origin.x, size.width - origin.x),
                maxOf(origin.y, size.height - origin.y)).getDistance()
            val circle = Path().apply { addOval(Rect(origin, extent * progress.value)) }
            clipPath(circle, ClipOp.Difference) { drawImage(image) }
        }
    }
    val systemDark = isSystemInDarkTheme()
    Scaffold(modifier = reveal, snackbarHost = { NoticeHost(host, Modifier.padding(bottom = 12.dp)) }) { padding ->
        Column(Modifier.padding(padding).widthIn(max = 680.dp).fillMaxSize()
            .verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Symbol(R.drawable.ic_back, "Wróć") }
                Text("Ustawienia", fontWeight = FontWeight.Bold, fontSize = 25.sp)
            }
            SettingsTitle("Motyw")
            Segments(Theme.entries.map { it.label }, theme.ordinal, Modifier.onGloballyPositioned {
                origin = it.positionInRoot() + Offset(it.size.width * (theme.ordinal + .5f) / Theme.entries.size,
                    it.size.height / 2f)
            }) {
                val next = Theme.entries[it]
                val nextDark = next == Theme.DARK || (next == Theme.SYSTEM && systemDark)
                val dark = theme == Theme.DARK || (theme == Theme.SYSTEM && systemDark)
                if (dark == nextDark) model.preference(model.themeKey, next.name)
                else scope.launch {
                    // A live layer would repaint its children with the new palette.
                    val image = try {
                        layer.toImageBitmap()
                    } catch (_: IllegalStateException) {
                        null // The screen can detach while the renderer is capturing it.
                    }
                    progress.snapTo(0f)
                    snapshot = image
                    model.preference(model.themeKey, next.name)
                }
            }
            SettingsTitle("Sortowanie")
            Segments(listOf("Ważność", "Przypomnienia"), if (byTime) 1 else 0) {
                model.preference(model.timeKey, it == 1)
            }
            SettingsTitle("Powiadomienia")
            Column(Modifier.padding(start = 14.dp)) { Permissions(enabled, precise) }
            SettingsTitle("Kopia danych")
            Column(Modifier.padding(start = 14.dp)) {
                Text("Plik JSON zawiera wpisy i terminy bez szyfrowania. Import dodaje tylko brakujące wpisy.",
                    fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BackupAction("Eksportuj", R.drawable.ic_export) {
                        export.launch("$name-${LocalDate.now()}.json")
                    }
                    BackupAction("Importuj", R.drawable.ic_import) {
                        load.launch(arrayOf("application/json", "text/plain"))
                    }
                }
            }
            Text("$name  $version", Modifier.align(Alignment.CenterHorizontally).padding(top = 22.dp),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(Modifier.padding(vertical = 20.dp))
            BetaFooter()
        }
    }
}

@Composable
private fun SettingsTitle(text: String) {
    Text(text, Modifier.padding(top = 21.dp, bottom = 8.dp),
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
}

@Composable
private fun BackupAction(label: String, icon: Int, click: () -> Unit) {
    val c = MaterialTheme.colorScheme
    OutlinedButton(onClick = click, shape = RoundedCornerShape(13.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surface),
        border = BorderStroke(1.dp, c.outlineVariant),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        Symbol(icon, size = 16)
        Spacer(Modifier.width(7.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BetaFooter() {
    val ink = MaterialTheme.colorScheme.onBackground
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(52.dp, 36.dp)) {
            for (left in listOf(true, false)) {
                Box(Modifier.offset(if (left) 1.dp else 20.dp, 2.dp)
                    .size(31.dp, 25.dp).rotate(if (left) 17f else -17f)
                    .border(3.dp, ink, RoundedCornerShape(18.dp)))
            }
            Box(Modifier.offset(24.dp, 17.dp).size(4.dp, 17.dp)
                .background(Color(0xFF707070), RoundedCornerShape(2.dp)))
        }
        Text("BUILT BY BETA", fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 2.4.sp,
            fontWeight = FontWeight.Black, color = ink)
        Text("always in beta", fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 1.6.sp,
            color = ink.copy(alpha = .7f))
        Text("created by Svazsty", Modifier.padding(top = 3.dp), fontSize = 12.sp, lineHeight = 18.sp,
            letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
