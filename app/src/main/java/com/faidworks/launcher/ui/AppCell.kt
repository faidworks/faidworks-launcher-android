package com.faidworks.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.settings.LauncherSettings

private val BaseIconSize = 52.dp
private val CellRipple = ripple(bounded = false, radius = 44.dp)

/** The icon size chosen in the settings. */
val LauncherSettings.iconSize: Dp get() = BaseIconSize * (iconPercent / 100f)
val LauncherSettings.dockIconSize: Dp get() = BaseIconSize * (dockIconPercent / 100f)
val LauncherSettings.drawerIconSize: Dp get() = BaseIconSize * (drawerIconPercent / 100f)

/** How wide an icon may get, relative to its cell, where icons can overlap. */
internal const val MaxOverlap = 1.25f

/** An icon with its label. [onAction] gives screen reader users what others do by dragging. */
@Composable
fun IconCell(
    label: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    labelStyle: TextStyle = MaterialTheme.typography.labelMedium,
    icon: @Composable () -> Unit,
) {
    val haptics = LocalHaptics.current
    Column(
        modifier = modifier
            // Unbounded, because clipping a ripple to the cell would cost every cell a layer.
            .combinedClickable(
                interactionSource = null,
                indication = CellRipple,
                onClick = {
                    haptics.tap()
                    onClick()
                },
                onLongClick = onLongClick,
            )
            .semantics {
                if (!showLabel) contentDescription = label
                if (actionLabel != null) {
                    customActions = listOf(CustomAccessibilityAction(actionLabel) { onAction(); true })
                }
            }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        if (showLabel) {
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                style = labelStyle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * An app's icon, or a placeholder if [app] is null. With a [loadSize], the icon is loaded at that
 * size and scaled, to share the cached one.
 */
@Composable
fun AppIcon(
    app: AppEntry?,
    repository: AppRepository,
    size: Dp,
    modifier: Modifier = Modifier,
    loadSize: Dp = size,
) {
    if (app == null) {
        Box(
            modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), CircleShape),
        )
        return
    }
    val sizePx = with(LocalDensity.current) { loadSize.roundToPx() }
    val pack = repository.iconPack
    val themed = repository.themedIcons
    var icon by remember(app, sizePx, pack, themed) {
        mutableStateOf(repository.cachedIcon(app, sizePx))
    }
    if (icon == null) {
        LaunchedEffect(app, sizePx, pack, themed) { icon = repository.loadIcon(app, sizePx) }
    }
    // Drawn directly, as this is the part that repeats most while scrolling. It needs no
    // description, because the cell already names the app for screen readers.
    Spacer(
        modifier.size(size).drawBehind {
            icon?.let { drawImage(it, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt())) }
        },
    )
}

/** Marks an icon while [show] returns true, which is only read when drawing. */
fun Modifier.notificationDot(color: Color, description: String, show: () -> Boolean): Modifier = this
    .semantics { if (show()) stateDescription = description }
    .drawWithContent {
        drawContent()
        if (show()) {
            val center = Offset(size.width * 0.86f, size.height * 0.14f)
            // The dark edge keeps it visible on an icon of the same color.
            drawCircle(Color.Black.copy(alpha = 0.6f), size.width * 0.14f, center)
            drawCircle(color, size.width * 0.11f, center)
        }
    }
