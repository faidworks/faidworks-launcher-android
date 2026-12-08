package com.faidworks.launcher.gestures

import androidx.annotation.StringRes
import com.faidworks.launcher.R

enum class Gesture(@param:StringRes val label: Int) {
    SWIPE_UP(R.string.swipe_up),
    SWIPE_DOWN(R.string.swipe_down),
    DOUBLE_TAP(R.string.double_tap),
}

/** Stored by name, so entries must not be renamed. */
enum class GestureAction(@param:StringRes val label: Int) {
    NONE(R.string.action_none),
    DRAWER(R.string.action_drawer),
    SEARCH(R.string.action_search),
    NOTIFICATIONS(R.string.action_notifications),
    QUICK_SETTINGS(R.string.action_quick_settings),
    TOGGLE_DOCK(R.string.action_dock),
    LOCK_SCREEN(R.string.action_lock);

    companion object {
        fun named(name: String?): GestureAction? = entries.find { it.name == name }
    }
}

val DefaultGestures = mapOf(
    Gesture.SWIPE_UP to GestureAction.DRAWER,
    Gesture.SWIPE_DOWN to GestureAction.NOTIFICATIONS,
    Gesture.DOUBLE_TAP to GestureAction.NONE,
)
