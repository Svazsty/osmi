package pl.svasty.luma

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale

internal class Updates(private val app: OsmiApp, private val scope: CoroutineScope) {
    var offer by mutableStateOf<GithubRelease?>(null)
        private set
    var manual by mutableStateOf(false)
        private set
    var checking by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set
    var file by mutableStateOf<File?>(null)
        private set
    var error by mutableStateOf<String?>(null)
    private var transfer: Job? = null

    fun check(user: Boolean) {
        if (checking || offer != null) {
            if (user) manual = true
            return
        }
        manual = user
        checking = true
        if (user) message = null
        scope.launch {
            try {
                if (!app.shouldCheck(user)) return@launch
                val newer = withContext(Dispatchers.IO) {
                    val current = app.packageManager.getPackageInfo(app.packageName, 0)
                    val latest = checkGithub()
                    latest.takeIf { requireNotNull(versionOf(it.version)) >
                        requireNotNull(versionOf(current.versionName.orEmpty())) }
                }
                offer = newer
                message = if (newer != null) "Dostępna wersja ${newer.version}"
                    else if (manual) "Masz najnowszą wersję" else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (manual) message = "Nie udało się sprawdzić. Spróbuj ponownie."
            } finally {
                checking = false
            }
        }
    }

    fun download() {
        val release = offer ?: return
        if (progress != null) return
        error = null
        progress = 0
        transfer = scope.launch {
            try {
                file = withContext(Dispatchers.IO) {
                    release.download(app) { progress = it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                error = "Plik nie przeszedł weryfikacji. Instalacja została zablokowana."
            } catch (_: Exception) {
                error = "Pobieranie nie powiodło się. Sprawdź połączenie i spróbuj ponownie."
            } finally {
                progress = null
            }
        }
    }

    fun dismiss() {
        transfer?.cancel()
        offer = null
        error = null
        file = null
    }

    fun install(context: Context) {
        val apk = file ?: return
        try {
            val uri = FileProvider.getUriForFile(context, "${app.packageName}.updates", apk)
            context.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            dismiss()
        } catch (_: Exception) {
            error = "Nie można uruchomić instalatora. Sprawdź uprawnienia Osmi."
        }
    }
}

@Composable
internal fun UpdateSection(model: OsmiModel, version: String) {
    val updates = model.updates
    UpdateControls(model, version, "GitHub", updates.checking && updates.manual, updates.message) {
        updates.check(true)
    }
}

@Composable
internal fun UpdateHost(model: OsmiModel, revision: Int, idle: Boolean) {
    val updates = model.updates
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(revision, idle) {
        if (idle) {
            delay(1800)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) updates.check(false)
        }
    }
    val release = updates.offer ?: return
    if (!idle && !updates.manual) return
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) updates.install(context)
        else updates.error = "Bez zgody na instalację Osmi nie może otworzyć aktualizacji."
    }
    val ready = updates.file != null
    val allowed = remember(ready, revision) { context.packageManager.canRequestPackageInstalls() }
    LaunchedEffect(ready) {
        if (ready && allowed) owner.lifecycle.withResumed {
            updates.install(context)
        }
    }
    UpdateDialog(release, updates.progress, ready, allowed, updates.error, updates::dismiss) {
        when {
            !ready -> updates.download()
            allowed -> updates.install(context)
            else -> try {
                permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    "package:${context.packageName}".toUri()))
            } catch (_: android.content.ActivityNotFoundException) {
                updates.error = "Zezwól na instalowanie aplikacji z Osmi w ustawieniach Androida."
            }
        }
    }
}

@Composable
private fun UpdateDialog(release: GithubRelease, percent: Int?, ready: Boolean, allowed: Boolean,
                         error: String?, dismiss: () -> Unit, confirm: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val size = String.format(Locale.forLanguageTag("pl-PL"), "%.2f MiB", release.size / 1048576.0)
    Dialog(onDismissRequest = dismiss) {
        Surface(Modifier.widthIn(max = 420.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp),
            color = c.surface) {
            Column(Modifier.animateContentSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(16.dp), color = c.primaryContainer) {
                        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                            Symbol(if (ready) R.drawable.ic_check else R.drawable.ic_import, size = 23, tint = c.primary)
                        }
                    }
                    Column(Modifier.padding(start = 13.dp)) {
                        Text(if (ready) "Gotowe do instalacji" else "Nowa wersja Osmi",
                            fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("${release.version.replace('-', ' ')}  ·  $size", color = c.onSurfaceVariant,
                            fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (ready) {
                    Text(if (allowed) "Potwierdź aktualizację w instalatorze Androida." else
                        "Android wymaga zgody na instalowanie aplikacji z Osmi. Włącz ją, a następnie wróć tutaj, aby potwierdzić aktualizację.",
                        fontSize = 15.sp, lineHeight = 22.sp)
                } else if (release.notes.isNotEmpty()) {
                    Text("Co nowego", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    release.notes.forEach {
                        Row(Modifier.padding(top = 8.dp)) {
                            Text("•", color = c.primary, modifier = Modifier.padding(end = 9.dp))
                            Text(it, color = c.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                } else {
                    Text("Aktualizacja jest dostępna na GitHubie. Twoje wpisy i ustawienia pozostaną na urządzeniu.",
                        color = c.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
                }
                if (error != null) Text(error, Modifier.padding(top = 12.dp), color = c.error,
                    fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(20.dp))
                if (percent != null) {
                    val fraction by animateFloatAsState(percent / 100f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(),
                        color = c.primary, trackColor = c.primaryContainer)
                    Text(if (percent == 100) "Sprawdzam plik…" else "Pobieranie  ·  $percent%",
                        Modifier.padding(top = 8.dp), color = c.onSurfaceVariant, fontSize = 13.sp)
                } else {
                    Button(onClick = confirm, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = RoundedCornerShape(16.dp)) {
                        Text(when {
                            ready && !allowed -> "Otwórz ustawienia"
                            ready -> "Zainstaluj"
                            error != null -> "Spróbuj ponownie"
                            else -> "Pobierz i zainstaluj"
                        })
                    }
                }
                TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(if (percent != null) "Anuluj pobieranie" else "Przypomnij później")
                }
            }
        }
    }
}
