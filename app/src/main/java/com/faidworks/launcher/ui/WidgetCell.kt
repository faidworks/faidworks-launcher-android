package com.faidworks.launcher.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.drawToBitmap
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.widgets.WidgetRepository

/**
 * Keeps widget views alive while they are off screen, so that they neither flicker nor lose their
 * scroll position each time the drawer opens. Must not outlive the activity behind [context].
 */
class WidgetViews(private val context: Context, private val widgets: WidgetRepository) {
    private val views = HashMap<Int, AppWidgetHostView>()

    fun attach(widgetId: Int, info: AppWidgetProviderInfo): AppWidgetHostView {
        val view = views.getOrPut(widgetId) { widgets.createView(context, widgetId, info) }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    fun retain(widgetIds: Set<Int>) {
        views.keys.retainAll(widgetIds)
    }

    fun setSize(widgetId: Int, width: Float, height: Float) {
        val view = views[widgetId] ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(width, height)))
        } else {
            val (w, h) = width.toInt() to height.toInt()
            @Suppress("DEPRECATION")
            view.updateAppWidgetSize(null, w, h, w, h)
        }
    }

    fun picture(widgetId: Int): ImageBitmap? = try {
        views[widgetId]?.drawToBitmap()?.asImageBitmap()
    } catch (_: RuntimeException) {
        // Not laid out yet, or it contains hardware bitmaps, which cannot be drawn this way.
        null
    }
}

@Composable
fun WidgetCell(viewModel: LauncherViewModel, views: WidgetViews, item: HomeItem) {
    val widgetId = item.widgetId ?: return
    val widgets = viewModel.widgets
    val info = remember(widgetId, widgets.providersVersion) { widgets.info(widgetId) }
    val haptics = LocalHapticFeedback.current
    val remove = stringResource(R.string.remove)
    var origin by remember { mutableStateOf(Offset.Zero) }
    val isDragged = viewModel.drag.dragged?.source?.id == item.id

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (isDragged) 0.3f else 1f)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .onLongPressAnywhere {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.drag.pickUp(
                    Dragged(
                        app = null,
                        source = item,
                        picture = views.picture(widgetId),
                        grabbedAt = viewModel.drag.pointer - origin,
                    ),
                )
            }
            .semantics {
                customActions =
                    listOf(CustomAccessibilityAction(remove) { viewModel.removeItem(item); true })
            },
    ) {
        if (info == null) {
            WidgetPlaceholder()
        } else {
            key(widgetId, info.provider) {
                AndroidView(
                    factory = { views.attach(widgetId, info) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            LaunchedEffect(widgetId, info, maxWidth, maxHeight) {
                views.setSize(widgetId, maxWidth.value, maxHeight.value)
            }
        }
    }
}

@Composable
private fun WidgetPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                RoundedCornerShape(16.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.unavailable),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Detects a long press even where the content handles touches itself, as widgets do. It only
 * watches, so taps and scrolling still reach the content.
 */
@Composable
private fun Modifier.onLongPressAnywhere(onLongPress: () -> Unit): Modifier {
    val action by rememberUpdatedState(onLongPress)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.find { it.id == down.id }
                    if (change == null || !change.pressed || event.changes.size > 1) break
                    val moved = (change.position - down.position).getDistance()
                    if (moved > viewConfiguration.touchSlop) break
                }
                true
            }
            if (interrupted == null) action()
        }
    }
}
