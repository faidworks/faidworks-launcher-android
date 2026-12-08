package com.faidworks.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.widgets.WidgetChoice
import com.faidworks.launcher.widgets.WidgetGroup

private val PreviewSize = 112.dp

@Composable
fun WidgetPicker(viewModel: LauncherViewModel, onPick: (AppWidgetProviderInfo) -> Unit) {
    val widgets = viewModel.widgets
    val groups by produceState<List<WidgetGroup>?>(null, widgets.providersVersion) {
        value = widgets.loadChoices()
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        LazyColumn(Modifier.safeDrawingPadding()) {
            item {
                Text(
                    text = stringResource(R.string.widgets),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            if (groups?.isEmpty() == true) {
                item { Text(stringResource(R.string.no_widgets), Modifier.padding(24.dp)) }
            }
            groups.orEmpty().forEach { group ->
                item(key = group.key) {
                    Text(
                        text = group.appLabel,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(group.widgets, key = { "${group.key}/${it.info.provider.className}" }) {
                    WidgetRow(viewModel, it, onClick = { onPick(it.info) })
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(viewModel: LauncherViewModel, choice: WidgetChoice, onClick: () -> Unit) {
    val maxPx = with(LocalDensity.current) { PreviewSize.roundToPx() }
    val preview by produceState<ImageBitmap?>(null, choice.info, maxPx) {
        value = viewModel.widgets.loadPreview(choice.info, maxPx)
    }
    val span = viewModel.widgetSpan(choice.info)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(PreviewSize), contentAlignment = Alignment.Center) {
            preview?.let { Image(it, contentDescription = null) }
        }
        Column {
            Text(choice.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.widget_size, span.columns, span.rows),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
