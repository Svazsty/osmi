package pl.svasty.luma

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE
import com.google.android.play.core.install.model.UpdateAvailability.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class Updates(private val app: OsmiApp, private val scope: CoroutineScope) {
    val manager by lazy { AppUpdateManagerFactory.create(app) }
    var checking by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var offer by mutableStateOf<AppUpdateInfo?>(null)
    var manual by mutableStateOf(false)
    var started by mutableStateOf(false)

    fun check(user: Boolean) {
        if (checking) return
        checking = true
        manual = user
        if (user) message = null
        scope.launch {
            if (!started && !app.shouldCheck(user)) {
                checking = false
                return@launch
            }
            manager.appUpdateInfo.addOnCompleteListener { result ->
                checking = false
                if (!result.isSuccessful) {
                    if (user) message = "Nie udało się połączyć z Google Play."
                    return@addOnCompleteListener
                }
                val info = result.result
                val status = info.updateAvailability()
                started = status == DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                when {
                    started || (status == UPDATE_AVAILABLE && info.isUpdateTypeAllowed(IMMEDIATE)) -> offer = info
                    user && status == UPDATE_NOT_AVAILABLE -> message = "Masz najnowszą wersję"
                    user -> message = "Sprawdź aktualizacje w Google Play."
                }
            }
        }
    }
}

@Composable
internal fun UpdateSection(model: OsmiModel, version: String) {
    val updates = model.updates
    UpdateControls(model, version, "Google Play", updates.checking, updates.message) { updates.check(true) }
}

@Composable
internal fun UpdateHost(model: OsmiModel, revision: Int, idle: Boolean) {
    val updates = model.updates
    val owner = LocalLifecycleOwner.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        updates.started = false
        if (it.resultCode != Activity.RESULT_OK) updates.message = "Aktualizacja odłożona"
    }
    LaunchedEffect(revision, idle) {
        if (idle || updates.started) {
            delay(1800)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) updates.check(false)
        }
    }
    val info = updates.offer ?: return
    if (!idle && !updates.manual) return
    LaunchedEffect(info, revision) {
        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        updates.offer = null
        updates.started = runCatching {
            updates.manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(IMMEDIATE).build())
        }.getOrDefault(false)
        if (!updates.started) updates.message = "Sprawdź aktualizacje w Google Play."
    }
}
