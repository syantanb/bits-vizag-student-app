package com.example.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

internal data class PortalLayout(val rail: Boolean, val expanded: Boolean, val compactLabels: Boolean)

internal fun portalLayout(widthDp: Float, heightDp: Float, fontScale: Float): PortalLayout =
    PortalLayout(
        rail = widthDp >= 600f || (widthDp >= 480f && heightDp < 400f),
        expanded = widthDp >= 840f && fontScale <= 1.3f,
        compactLabels = widthDp < 360f || fontScale > 1.3f
    )

@Composable
internal fun AdaptiveColumns(
    minColumnWidth: Int,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        if (maxWidth >= (minColumnWidth * scale * 2 + 12).dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { first() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { second() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { first(); second() }
        }
    }
}
