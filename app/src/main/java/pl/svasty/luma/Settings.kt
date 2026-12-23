package pl.svasty.luma

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.LocalDate
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Settings(model: LumaModel, theme: Theme, byTime: Boolean, enabled: Boolean, precise: Boolean,
             host: SnackbarHostState, back: () -> Unit) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::import)
    }
    val ctx = LocalContext.current
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
    Scaffold(snackbarHost = { SnackbarHost(host) }) { padding ->
        Column(Modifier.padding(padding).widthIn(max = 680.dp).fillMaxSize()
            .verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Symbol(R.drawable.ic_back, "Wróć") }
                Text("Ustawienia", fontWeight = FontWeight.Bold, fontSize = 25.sp)
            }
            Section("Motyw")
            Segments(Theme.entries.map { it.label }, theme.ordinal) {
                model.preference(model.themeKey, Theme.entries[it].name)
            }
            Section("Sortowanie")
            Segments(listOf("Ważność", "Przypomnienia"), if (byTime) 1 else 0) {
                model.preference(model.timeKey, it == 1)
            }
            Section("Powiadomienia")
            Permissions(enabled, precise)
            Section("Kopia danych")
            Text("Kopia zawiera treść wpisów i terminy w jawnym pliku JSON. Import dodaje brakujące wpisy.",
                fontSize = 14.sp, lineHeight = 20.sp)
            Row {
                TextButton(onClick = { export.launch("Luma-${LocalDate.now()}.json") }) { Text("Eksportuj") }
                TextButton(onClick = { load.launch(arrayOf("application/json", "text/plain")) }) { Text("Importuj") }
            }
            Text("Luma  $version", Modifier.align(Alignment.CenterHorizontally).padding(top = 22.dp),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(Modifier.padding(vertical = 20.dp))
            BetaFooter()
        }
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
            letterSpacing = 1.sp, color = ink.copy(alpha = .56f))
    }
}
