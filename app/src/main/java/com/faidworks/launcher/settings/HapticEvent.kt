package com.faidworks.launcher.settings

import androidx.annotation.StringRes
import com.faidworks.launcher.R

/** What the user can have the device vibrate for. */
enum class HapticEvent(@param:StringRes val title: Int, @param:StringRes val note: Int) {
    LONG_PRESS(R.string.haptic_long_press, R.string.haptic_long_press_note),
    DRAG(R.string.haptic_drag, R.string.haptic_drag_note),
    GESTURE(R.string.haptic_gesture, R.string.haptic_gesture_note),
    TAP(R.string.haptic_tap, R.string.haptic_tap_note),
    ;

    companion object {
        val Default = setOf(LONG_PRESS, DRAG, GESTURE)

        /** Skips names that this version does not know. */
        fun named(names: Collection<String>): Set<HapticEvent> = entries.filterTo(LinkedHashSet()) { it.name in names }
    }
}
