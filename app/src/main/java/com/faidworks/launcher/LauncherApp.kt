package com.faidworks.launcher

import android.app.Application
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.layout.LauncherDatabase
import com.faidworks.launcher.layout.LayoutRepository

class LauncherApp : Application() {
    val apps by lazy { AppRepository(this) }
    val layout by lazy { LayoutRepository(LauncherDatabase.open(this).homeItems()) }
}
