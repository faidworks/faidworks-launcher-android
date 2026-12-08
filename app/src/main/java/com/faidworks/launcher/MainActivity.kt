package com.faidworks.launcher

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
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.ui.LauncherScreen
import com.faidworks.launcher.ui.LauncherTheme

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()
    /** False while another app covers the launcher. */
    private var inFront = false
    private var isDefault by mutableStateOf(true)

    // The role prompt needs startActivityForResult; onResume picks up the outcome.
    private val requestHome =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light bar icons throughout: the UI is always dark or directly on the wallpaper.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        setContent {
            LauncherTheme {
                LauncherScreen(
                    viewModel = viewModel,
                    isDefault = isDefault,
                    onSetDefault = { requestHome.launch(requestHomeIntent(this)) },
                    onLaunch = ::launchApp,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        isDefault = isDefaultHome(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed on the home screen itself, rather than to return from another app.
        if (inFront) viewModel.onHomePressed()
    }

    override fun onStop() {
        super.onStop()
        inFront = false
        viewModel.drag.end()
        // Come back to the home screen, but keep the drawer open across a rotation.
        if (!isChangingConfigurations) viewModel.closeDrawer()
    }

    private fun launchApp(app: AppEntry) {
        if (!viewModel.repository.launch(app)) {
            Toast.makeText(this, getString(R.string.launch_failed, app.label), Toast.LENGTH_SHORT)
                .show()
        }
    }
}
