package com.aizen.glassclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aizen.glassclock.R
import java.util.Calendar

/** Colours of the Glass style (docs/STYLE_PROMPT.md §3). */
object GlassColors {
    val Amber = Color(0xFFFFC85A)
    val OnAmber = Color(0xFF1C1E24)
    val Text = Color.White
    val TextSecondary = Color.White.copy(alpha = 0.70f)
    val TextFaint = Color.White.copy(alpha = 0.50f)
    val Track = Color.White.copy(alpha = 0.17f)
    /** App panel tint (#2E10161F). */
    val PanelTint = Color(0x2E10161F)
}

/** Inter, bundled in res/font (OFL). */
val Inter = FontFamily(
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Text styles shared by the app screens. */
object GlassType {
    val Body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = GlassColors.Text)
    val Secondary = Body.copy(fontSize = 13.sp, color = GlassColors.TextSecondary)
    val Title = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
        letterSpacing = 0.8.sp, color = GlassColors.TextSecondary,
    )
    val Heading = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = GlassColors.Text)
}

/**
 * The core Glass element: a dark translucent panel with a vertical sheen, a specular lobe near the
 * top-left and a 1 dp rim that is brightest top-left and bottom-right. No real blur: the look comes
 * from these four layers, all drawn in the draw phase.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    radius: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .drawBehind {
                val r = CornerRadius(radius.toPx())
                drawRoundRect(GlassColors.PanelTint, cornerRadius = r)
                // Sheen: white at the top, clear by ~46 %, a little black at the bottom.
                drawRoundRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.18f),
                        0.46f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.10f),
                    ),
                    cornerRadius = r,
                )
                // Specular lobe on the top edge, 18 % from the left.
                drawRoundRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.18f, 0f),
                        radius = size.maxDimension * 0.58f,
                    ),
                    cornerRadius = r,
                )
                // Rim: 1 dp, bright top-left, faint along the edges, picks up bottom-right.
                val w = 1.dp.toPx()
                drawRoundRect(
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.50f),
                        0.35f to Color.White.copy(alpha = 0.08f),
                        0.70f to Color.White.copy(alpha = 0.06f),
                        1f to Color.White.copy(alpha = 0.25f),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(radius.toPx() - w / 2),
                    style = Stroke(w),
                )
            }
            .padding(16.dp),
    ) {
        if (title != null) {
            Text(title.uppercase(), style = GlassType.Title, modifier = Modifier.padding(bottom = 10.dp))
        }
        content()
    }
}

/** Pill button: amber fill for the primary action, glass for secondary ones. */
@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (primary) GlassColors.Amber else Color.White.copy(alpha = 0.12f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = GlassType.Body.copy(
                fontWeight = FontWeight.SemiBold,
                color = if (primary) GlassColors.OnAmber else GlassColors.Text,
            ),
        )
    }
}

/**
 * Sky behind the screens. Phase 0: the clear-sky fallback gradient for the current time of day
 * (day / night). Weather palettes, golden hour and animated layers come with the visual phase.
 */
@Composable
fun SkyBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val (top, bottom) = if (hour in 7..19) {
        Color(0xFF2C7BD0) to Color(0xFF8FC6F2)
    } else {
        Color(0xFF050A1C) to Color(0xFF1E2A54)
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom)))
            // Light dark veil so white text stays legible on the bright day sky.
            .background(Color.Black.copy(alpha = 0.18f)),
    ) { content() }
}
