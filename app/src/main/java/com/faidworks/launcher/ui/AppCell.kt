package com.faidworks.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppRepository

val IconSize = 52.dp

/**
 * An icon with its label. [onAction] gives screen reader users what others do by dragging.
 * A null [app] shows a placeholder.
 */
@Composable
fun AppCell(
    app: AppEntry?,
    label: String,
    repository: AppRepository,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = IconSize,
    showLabel: Boolean = true,
    labelStyle: TextStyle = MaterialTheme.typography.labelMedium,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                if (!showLabel) contentDescription = label
                customActions = listOf(CustomAccessibilityAction(actionLabel) { onAction(); true })
            }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, repository, iconSize)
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

@Composable
fun AppIcon(
    app: AppEntry?,
    repository: AppRepository,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (app == null) {
        Box(
            modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), CircleShape),
        )
        return
    }
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    var icon by remember(app, sizePx) { mutableStateOf(repository.cachedIcon(app, sizePx)) }
    LaunchedEffect(app, sizePx) {
        if (icon == null) icon = repository.loadIcon(app, sizePx)
    }
    Box(modifier.size(size)) {
        // The cell already names the app for screen readers.
        icon?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) }
    }
}
