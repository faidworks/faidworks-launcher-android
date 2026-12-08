package com.faidworks.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.IntentSender
import android.graphics.Color
import android.os.Bundle
import android.util.Log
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
import com.faidworks.launcher.notifications.NotificationDotService
import com.faidworks.launcher.ui.LauncherScreen
import com.faidworks.launcher.ui.LauncherTheme
import com.faidworks.launcher.ui.ProvideHaptics
import com.faidworks.launcher.widgets.backgroundStartOptions
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()

    /** False while another app covers the launcher. */
    private var inFront = false
    private var isDefault by mutableStateOf(true)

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
        setContent {
            LauncherTheme {
                ProvideHaptics(viewModel) {
                    LauncherScreen(
                        viewModel = viewModel,
                        isDefault = isDefault,
                        onSetDefault = { if (!openHomeSettings(this)) toast(getString(R.string.action_failed)) },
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
                        onPrivateSettings = ::openPrivateSpaceSettings,
                        onBackUp = { createBackup.launch(BACKUP_NAME) },
                        onRestore = { openBackup.launch(arrayOf("*/*")) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.widgets.startListening()
        viewModel.onStart()
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        isDefault = isDefaultHome(this)
        viewModel.dotsAllowed = NotificationDotService.isAllowed(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when {
            // Returning from another app.
            !inFront -> viewModel.showHome()
            intent.hasCategory(Intent.CATEGORY_LAUNCHER) -> viewModel.openSettings()
            else -> viewModel.onHomePressed()
        }
    }

    override fun onStop() {
        super.onStop()
        inFront = false
        viewModel.widgets.stopListening()
        // Keeps the drawer open across a rotation.
        if (isChangingConfigurations) viewModel.drag.end() else viewModel.onStop()
    }

    private fun launchApp(app: AppEntry) {
        // The launcher is already open, so its own icon leads to the settings instead.
        if (app.packageName == packageName) {
            viewModel.openSettings()
            return
        }
        if (!viewModel.repository.launch(app)) toast(getString(R.string.launch_failed, app.label))
    }

    private fun openPrivateSpaceSettings() {
        val opened = try {
            viewModel.repository.privateSpaceSettings()?.let {
                startIntentSender(it, null, 0, 0, 0, backgroundStartOptions())
            } != null
        } catch (e: IntentSender.SendIntentException) {
            Log.w(TAG, "Cannot open Private Space settings", e)
            false
        }
        if (!opened) toast(getString(R.string.action_failed))
    }

    private fun onGesture(gesture: Gesture) {
        val done = when (viewModel.settings.gestures[gesture]) {
            GestureAction.DRAWER -> viewModel.openDrawer(search = false).let { true }
            GestureAction.SEARCH -> viewModel.openDrawer(search = true).let { true }
            GestureAction.NOTIFICATIONS -> StatusBar.showNotifications(this)
            GestureAction.QUICK_SETTINGS -> StatusBar.showQuickSettings(this)
            GestureAction.TOGGLE_DOCK -> viewModel.toggleDock().let { true }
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
        const val TAG = "MainActivity"
        const val REQUEST_WIDGET_SETUP = 1
        const val BACKUP_NAME = "faidworks-launcher-backup.json"
    }
}
