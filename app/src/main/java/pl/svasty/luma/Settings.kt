package pl.svasty.luma

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.LocalDate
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
            HorizontalDivider(Modifier.padding(vertical = 18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(46)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("Luma $version", fontWeight = FontWeight.SemiBold)
                    Text("Built by Beta · Created by Svasty", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Image(painterResource(R.drawable.beta), "Beta",
                    Modifier.background(Color(0xFF171B1A), RoundedCornerShape(12.dp)).padding(5.dp))
            }
        }
    }
}
