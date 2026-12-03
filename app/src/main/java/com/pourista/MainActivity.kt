package com.pourista

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.core.content.IntentCompat
import com.pourista.core.AppLocale
import com.pourista.scale.ScaleRepository
import com.pourista.ui.AppNavigation
import com.pourista.ui.components.ReleaseNotesDialog
import com.pourista.ui.components.ScaleQuestionDialog
import com.pourista.ui.theme.PouristaTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val container: AppContainer get() = appContainer

    /**
     * Before Android 13 the system knows nothing about the language chosen in the app, so we
     * substitute the locale ourselves — before the screen gets to the resources.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Both the first-run answer and enabling a scale later in Settings pass through this flow.
        // A permission dialog may pause the activity. Returning from it must not prompt again.
        lifecycleScope.launch {
            container.settings.settings
                .map { it.useScale && !it.needScaleQuestion }
                .flowWithLifecycle(lifecycle)
                .distinctUntilChanged()
                .collect { useScale ->
                    if (useScale && !container.scale.hasPermissions()) {
                        permissionLauncher.launch(ScaleRepository.requiredPermissions())
                    }
                }
        }

        // Only on the first creation. After a process death the system recreates the activity
        // with the same intent, and a task started by a .pour file would import it again on
        // every return from the recents.
        if (savedInstanceState == null) openRecipeFrom(intent)

        setContent {
            val settings by container.settingsState.collectAsStateWithLifecycle()
            PouristaTheme(
                themeMode = settings.themeMode,
                palette = settings.palette,
                classic = settings.interfaceMode.isClassic,
            ) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AppNavigation()
                }
                FirstRun()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (++startedActivities == 1) container.scale.setAppForeground(true)
    }

    override fun onStop() {
        if (--startedActivities == 0) container.scale.setAppForeground(false)
        super.onStop()
    }

    /** The app was already open, and a file was tapped outside it. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRecipeFrom(intent)
    }

    /**
     * A recipe file tapped in a messenger or a file manager. "Open" arrives as a link to the file,
     * "share" as an attachment; in fact it is one and the same file, so we take both apart.
     */
    private fun openRecipeFrom(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            )

            else -> null
        } ?: return
        container.openRecipeFile(uri)
    }

    /**
     * The first run: first we ask about the scale and only on a "yes" ask for Bluetooth. While the
     * storage has not been read we show nothing — otherwise the question would flash for those who
     * answered it long ago.
     */
    @Composable
    private fun FirstRun() {
        var ask by remember { mutableStateOf<Boolean?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) { ask = container.settings.current().needScaleQuestion }

        val answer = { hasScale: Boolean ->
            ask = false
            scope.launch {
                container.settings.setUseScale(hasScale)
                container.settings.setScaleAsked()
            }
        }

        when (ask) {
            null -> Unit
            true -> ScaleQuestionDialog(onYes = { answer(true) }, onNo = { answer(false) })
            false -> WhatsNewDialog()
        }
    }

    /**
     * What is new — once per version. The mark is read from the storage rather than from the common
     * settings state: before the first read it holds the defaults, and the dialog would flash for
     * everyone.
     */
    @Composable
    private fun WhatsNewDialog() {
        var show by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            show = container.settings.current().whatsNewSeenVersion != BuildConfig.VERSION_CODE
        }
        if (!show) return

        val close = {
            show = false
            scope.launch { container.settings.setWhatsNewSeenVersion(BuildConfig.VERSION_CODE) }
            Unit
        }
        ReleaseNotesDialog(onDismiss = close)
    }

    private companion object {
        // Opening a .pour file can start a second MainActivity before the first one stops.
        var startedActivities = 0
    }
}
