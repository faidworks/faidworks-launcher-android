package com.faidworks.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.gestures.LockScreenService
import com.faidworks.launcher.gestures.StatusBar
import com.faidworks.launcher.ui.LauncherScreen
import com.faidworks.launcher.ui.LauncherTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()

    /** False while another app covers the launcher. */
    private var inFront = false
    private var isDefault by mutableStateOf(true)

    // The role prompt needs startActivityForResult; onResume picks up the outcome.
    private val requestHome =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    private val allowWidget =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) setUpWidget() else viewModel.cancelAddingWidget()
        }

    private val createBackup =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
            if (it != null) lifecycleScope.launch {
                val saved = viewModel.backUpTo(it)
                toast(getString(if (saved) R.string.backup_done else R.string.backup_failed))
            }
        }

    // Accepts any type, as file providers disagree on the type of a JSON file.
    private val openBackup =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) lifecycleScope.launch {
                val missing = viewModel.restoreFrom(it)
                toast(
                    when (missing) {
                        null -> getString(R.string.restore_failed)
                        0 -> getString(R.string.restore_done)
                        else -> resources.getQuantityString(R.plurals.restore_partly, missing, missing)
                    },
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light bar icons throughout: the UI is always dark or directly on the wallpaper.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && isSettingsIntent(intent)) viewModel.openSettings()
        setContent {
            LauncherTheme {
                LauncherScreen(
                    viewModel = viewModel,
                    isDefault = isDefault,
                    onSetDefault = { requestHome.launch(requestHomeIntent(this)) },
                    onLaunch = ::launchApp,
                    onShortcut = {
                        if (!viewModel.repository.launch(it)) {
                            toast(getString(R.string.launch_failed, it.label))
                        }
                    },
                    onAppInfo = { viewModel.repository.openAppInfo(it) },
                    onUninstall = { startActivity(viewModel.repository.uninstallIntent(it)) },
                    onAddWidget = ::addWidget,
                    onGesture = ::onGesture,
                    onBackUp = { createBackup.launch(BACKUP_NAME) },
                    onRestore = { openBackup.launch(arrayOf("*/*")) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.widgets.startListening()
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        isDefault = isDefaultHome(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed on the home screen itself, rather than to return from another app.
        if (isSettingsIntent(intent)) viewModel.openSettings() else if (inFront) viewModel.onHomePressed()
    }

    override fun onStop() {
        super.onStop()
        inFront = false
        viewModel.drag.end()
        viewModel.widgets.stopListening()
        // Come back to the home screen, but keep the drawer open across a rotation.
        if (!isChangingConfigurations) viewModel.showHome()
    }

    /** Whether the settings icon was opened, rather than the launcher. */
    private fun isSettingsIntent(intent: Intent) = intent.component?.className == SETTINGS_ALIAS

    private fun launchApp(app: AppEntry) {
        if (app.packageName == packageName && app.className == SETTINGS_ALIAS) {
            // Going through the system would start a second copy of this activity.
            viewModel.openSettings()
            return
        }
        if (!viewModel.repository.launch(app)) toast(getString(R.string.launch_failed, app.label))
    }

    private fun onGesture(gesture: Gesture) {
        val done = when (viewModel.settings.gestures[gesture]) {
            GestureAction.DRAWER -> viewModel.openDrawer(search = false).let { true }
            GestureAction.SEARCH -> viewModel.openDrawer(search = true).let { true }
            GestureAction.NOTIFICATIONS -> StatusBar.showNotifications(this)
            GestureAction.QUICK_SETTINGS -> StatusBar.showQuickSettings(this)
            GestureAction.LOCK_SCREEN -> {
                if (!LockScreenService.lock()) viewModel.askForLockAccess = true
                true
            }
            GestureAction.NONE, null -> true
        }
        if (!done) toast(getString(R.string.action_failed))
    }

    // Adding a widget takes up to three steps: the user's permission, its setup, then placing it.

    private fun addWidget(info: AppWidgetProviderInfo) {
        val widget = viewModel.beginAddingWidget(info)
        if (viewModel.widgets.bind(widget.id, info)) {
            setUpWidget()
            return
        }
        try {
            allowWidget.launch(viewModel.widgets.bindIntent(widget.id, info))
        } catch (_: ActivityNotFoundException) {
            widgetFailed()
        }
    }

    private fun setUpWidget() {
        val widget = viewModel.pendingWidget ?: return
        if (!viewModel.widgets.needsSetup(widget.info)) {
            viewModel.finishAddingWidget()
        } else if (!viewModel.widgets.startSetup(this, widget.id, REQUEST_WIDGET_SETUP)) {
            widgetFailed()
        }
    }

    // The widget host starts the setup screen itself and only supports this older callback.
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_WIDGET_SETUP) {
            @Suppress("DEPRECATION")
            super.onActivityResult(requestCode, resultCode, data)
        } else if (resultCode == RESULT_OK) {
            viewModel.finishAddingWidget()
        } else {
            viewModel.cancelAddingWidget()
        }
    }

    private fun widgetFailed() {
        viewModel.cancelAddingWidget()
        toast(getString(R.string.widget_failed))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQUEST_WIDGET_SETUP = 1
        const val SETTINGS_ALIAS = "com.faidworks.launcher.SettingsAlias"
        const val BACKUP_NAME = "faidworks-launcher-backup.json"
    }
}
