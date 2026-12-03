package app.monthly.ui

import android.content.Context
import app.monthly.data.Settings
import app.monthly.update.Release
import app.monthly.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Update check state for the dashboard line and the update dialog. */
class UpdateModel(private val settings: Settings, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** A newer release found earlier, for the "Update available" line. */
    private val _available = MutableStateFlow(loadPending())
    val available: StateFlow<Release?> = _available

    /** At most once a day, when the app opens. Errors are ignored. */
    fun quietCheck() {
        if (!Updater.isDue(settings.lastUpdateCheck)) return
        scope.launch(Dispatchers.IO) { runCatching { fetch() } }
    }

    fun checkNow() {
        _state.value = UpdateState.Checking
        scope.launch(Dispatchers.IO) {
            _state.value = runCatching { fetch() }.fold(
                { r -> if (r != null) UpdateState.Available(r) else UpdateState.UpToDate },
                { UpdateState.Failed("Couldn't check: ${it.message ?: "no connection"}") },
            )
        }
    }

    fun show(r: Release) {
        _state.value = UpdateState.Available(r)
    }

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    /** Downloads the APK and opens the installer. Asks for "install unknown apps" first if needed. */
    fun update(context: Context, r: Release) {
        if (!Updater.canInstall(context)) {
            _state.value = UpdateState.Failed("Allow Monthly to install apps on the next screen, then tap Update again.")
            Updater.openInstallPermission(context)
            return
        }
        _state.value = UpdateState.Downloading(r, 0f)
        scope.launch(Dispatchers.IO) {
            val result = runCatching { Updater.download(context, r) { p -> _state.value = UpdateState.Downloading(r, p) } }
            withContext(Dispatchers.Main) {
                result.fold(
                    { apk: File ->
                        _state.value = UpdateState.Available(r)
                        Updater.install(context, apk)
                    },
                    { _state.value = UpdateState.Failed("Download failed: ${it.message ?: "no connection"}") },
                )
            }
        }
    }

    /** Fetches the latest release; returns it when newer than this app, and remembers it. */
    private fun fetch(): Release? {
        val latest = Updater.fetchLatest()
        settings.lastUpdateCheck = System.currentTimeMillis()
        val newer = latest?.takeIf { Updater.isNewer(it) }
        settings.pendingUpdate = newer?.let {
            JSONObject().put("tag", it.tag).put("apkUrl", it.apkUrl).put("size", it.apkSize).put("notes", it.notes).toString()
        } ?: ""
        _available.value = newer
        return newer
    }

    private fun loadPending(): Release? = runCatching {
        val o = JSONObject(settings.pendingUpdate)
        Release(o.getString("tag"), o.optString("notes"), o.getString("apkUrl"), o.optLong("size"))
    }.getOrNull()?.takeIf { Updater.isNewer(it) }
}
