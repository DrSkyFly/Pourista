package com.pourista.ui.settings

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pourista.AppContainer
import com.pourista.R
import com.pourista.brew.FlowSmoothing
import com.pourista.brew.PaceTolerance
import com.pourista.data.io.BackupJson
import com.pourista.data.prefs.AppSettings
import com.pourista.ui.theme.AppPalette
import com.pourista.data.prefs.InterfaceMode
import com.pourista.data.prefs.SoundChannel
import com.pourista.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How an export or a restore ended: the screen shows this as a toast. */
data class BackupMessage(
    @StringRes val textRes: Int,
    val recipes: Int = 0,
    val brews: Int = 0,
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsState

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setThemeMode(mode: ThemeMode) = update { container.settings.setThemeMode(mode) }

    fun setPalette(palette: AppPalette) = update { container.settings.setPalette(palette) }

    fun setInterfaceMode(mode: InterfaceMode) = update { container.settings.setInterfaceMode(mode) }

    fun setKeepScreenOn(value: Boolean) = update { container.settings.setKeepScreenOn(value) }
    fun setSoundCues(value: Boolean) = update { container.settings.setSoundCues(value) }
    fun setSoundChannel(channel: SoundChannel) = update { container.settings.setSoundChannel(channel) }
    fun setHapticCues(value: Boolean) = update { container.settings.setHapticCues(value) }
    fun setCountdownCue(value: Boolean) = update { container.settings.setCountdownCue(value) }
    fun setNearTargetGrams(value: Float) = update { container.settings.setNearTargetGrams(value) }

    fun setPaceTolerance(value: PaceTolerance) = update { container.settings.setPaceTolerance(value) }

    fun setFlowSmoothing(value: FlowSmoothing) = update { container.settings.setFlowSmoothing(value) }
    fun setAutoFinish(value: Boolean) = update { container.settings.setAutoFinish(value) }

    /** Refusing a scale breaks the current connection too: otherwise the icon would stay hanging. */
    fun setUseScale(value: Boolean) = update {
        container.settings.setUseScale(value)
        if (!value) container.scale.disconnect()
    }

    fun setAutoConnect(value: Boolean) = update { container.settings.setAutoConnect(value) }
    fun setStopTimerOnDisconnect(value: Boolean) =
        update { container.settings.setStopTimerOnDisconnect(value) }

    fun setKeepScaleInGrams(value: Boolean) =
        update { container.settings.setKeepScaleInGrams(value) }

    private val _backupMessage = MutableStateFlow<BackupMessage?>(null)
    val backupMessage: StateFlow<BackupMessage?> = _backupMessage.asStateFlow()

    fun clearBackupMessage() {
        _backupMessage.value = null
    }

    /** The file is picked by the system, one uri to write to is enough for the app. */
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val recipes = container.recipes.exportAll()
            val brews = container.brews.exportAll()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = BackupJson.encode(recipes, brews, System.currentTimeMillis())
                    container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(text.toByteArray())
                    } ?: error("Could not open the file")
                }.isSuccess
            }
            _backupMessage.value = if (ok) {
                BackupMessage(R.string.backup_saved, recipes.size, brews.size)
            } else {
                BackupMessage(R.string.backup_save_failed)
            }
        }
    }

    /**
     * A restore adds rather than replaces: a recipe with the same name and a brew with the same time
     * are skipped. That way a backup can be poured over a live database without getting every cup
     * twice.
     */
    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val backup = withContext(Dispatchers.IO) {
                runCatching {
                    val text = container.appContext.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().decodeToString() }
                        ?: error("Could not open the file")
                    BackupJson.decode(text)
                }.getOrNull()
            }
            if (backup == null) {
                _backupMessage.value = BackupMessage(R.string.backup_restore_failed)
                return@launch
            }
            _backupMessage.value = BackupMessage(
                textRes = R.string.backup_restored,
                recipes = container.recipes.restoreAll(backup.recipes),
                brews = container.brews.restoreAll(backup.brews),
            )
        }
    }
}
