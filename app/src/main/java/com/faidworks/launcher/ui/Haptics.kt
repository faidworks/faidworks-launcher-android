package com.faidworks.launcher.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.settings.HapticEvent

/**
 * Vibrates for what the user chose. Uses the effects of the system, which fit the device and follow
 * the strength in Android's settings. The compat constants have a fallback on older versions.
 */
class Haptics(
    private val view: View,
    private val system: HapticFeedback,
    private val isOn: (HapticEvent) -> Boolean,
) : HapticFeedback {
    /** A dragged item is over another spot, or the edge of a widget moved by a cell. */
    fun step() = perform(HapticEvent.DRAG, HapticFeedbackConstantsCompat.SEGMENT_TICK)

    fun drop() = perform(HapticEvent.DRAG, HapticFeedbackConstantsCompat.CONFIRM)

    fun gesture() = perform(HapticEvent.GESTURE, HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_ACTIVATE)

    fun tap() = perform(HapticEvent.TAP, HapticFeedbackConstantsCompat.VIRTUAL_KEY)

    /** Compose itself calls this, for example for every long press. */
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (hapticFeedbackType != HapticFeedbackType.LongPress || isOn(HapticEvent.LONG_PRESS)) {
            system.performHapticFeedback(hapticFeedbackType)
        }
    }

    private fun perform(event: HapticEvent, effect: Int) {
        if (isOn(event)) ViewCompat.performHapticFeedback(view, effect)
    }
}

val LocalHaptics = staticCompositionLocalOf<Haptics> { error("Not inside ProvideHaptics") }

@Composable
fun ProvideHaptics(viewModel: LauncherViewModel, content: @Composable () -> Unit) {
    val view = LocalView.current
    val system = LocalHapticFeedback.current
    val haptics = remember(view, system, viewModel) { Haptics(view, system) { it in viewModel.settings.haptics } }
    CompositionLocalProvider(LocalHaptics provides haptics, LocalHapticFeedback provides haptics, content = content)
}
