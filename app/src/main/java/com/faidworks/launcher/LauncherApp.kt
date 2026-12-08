package com.faidworks.launcher

import android.app.Application
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.layout.LauncherDatabase
import com.faidworks.launcher.layout.LayoutRepository
import com.faidworks.launcher.settings.SettingsRepository
import com.faidworks.launcher.widgets.WidgetRepository

class LauncherApp : Application() {
    val apps by lazy { AppRepository(this) }
    val widgets by lazy { WidgetRepository(this) }
    val settings by lazy { SettingsRepository(this) }
    val layout by lazy { LayoutRepository(LauncherDatabase.open(this).homeItems()) }
}
