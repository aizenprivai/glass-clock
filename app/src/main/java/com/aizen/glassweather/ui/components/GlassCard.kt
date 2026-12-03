package com.aizen.glassweather.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aizen.glassweather.ui.theme.TextDim

private val CardShape = RoundedCornerShape(24.dp)

/**
 * Stylised glass panel, the app-side twin of the widgets' card: translucent tint, a sheen at
 * the top, a luminous edge lit from the top-left. (Real backdrop blur isn't available.)
 */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = CardShape): Modifier = this
    .clip(shape)
    .background(Color(0x2E10161F))
    .drawWithCache {
        val sheen = Brush.verticalGradient(
            0f to Color(0x24FFFFFF), 0.45f to Color(0x00FFFFFF), 1f to Color(0x14000000),
        )
        val lobe = Brush.radialGradient(
            listOf(Color(0x1AFFFFFF), Color(0x00FFFFFF)),
            center = Offset(size.width * 0.18f, 0f), radius = size.maxDimension * 0.6f,
        )
        onDrawBehind {
            drawRect(sheen)
            drawRect(lobe)
        }
    }
    .border(
        1.dp,
        Brush.linearGradient(
            listOf(Color(0x80FFFFFF), Color(0x1AFFFFFF), Color(0x10FFFFFF), Color(0x40FFFFFF)),
            start = Offset.Zero, end = Offset.Infinite,
        ),
        shape,
    )

/** Glass card with an optional small uppercase title. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.glass().raindrops(title?.hashCode() ?: 1).padding(16.dp)) {
        if (title != null) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 10.dp))
        }
        content()
    }
}
