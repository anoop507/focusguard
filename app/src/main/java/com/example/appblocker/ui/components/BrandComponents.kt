package com.example.appblocker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appblocker.ui.theme.AccentCyan
import com.example.appblocker.ui.theme.BorderSubtle
import com.example.appblocker.ui.theme.PrimaryIndigo
import com.example.appblocker.ui.theme.PrimaryLight
import com.example.appblocker.ui.theme.SurfaceDark
import com.example.appblocker.ui.theme.TextPrimary
import com.example.appblocker.ui.theme.TextSecondary

/**
 * Minimalist Shield + Focus Aperture brand mark matching the FocusGuard launcher icon.
 */
@Composable
fun FocusGuardBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        val shieldPath = Path().apply {
            moveTo(cx, h * 0.08f)
            lineTo(w * 0.88f, h * 0.22f)
            quadraticBezierTo(w * 0.90f, h * 0.24f, w * 0.90f, h * 0.28f)
            lineTo(w * 0.90f, h * 0.50f)
            cubicTo(
                w * 0.90f, h * 0.72f,
                w * 0.72f, h * 0.86f,
                cx, h * 0.94f
            )
            cubicTo(
                w * 0.28f, h * 0.86f,
                w * 0.10f, h * 0.72f,
                w * 0.10f, h * 0.50f
            )
            lineTo(w * 0.10f, h * 0.28f)
            quadraticBezierTo(w * 0.10f, h * 0.24f, w * 0.12f, h * 0.22f)
            close()
        }

        drawPath(
            path = shieldPath,
            color = Color(0xFF162038)
        )

        drawPath(
            path = shieldPath,
            brush = Brush.linearGradient(
                colors = listOf(PrimaryLight, PrimaryIndigo, AccentCyan),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            style = Stroke(
                width = w * 0.075f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Focus aperture ring
        drawCircle(
            color = TextPrimary,
            radius = w * 0.20f,
            center = Offset(cx, cy * 0.96f),
            style = Stroke(width = w * 0.065f)
        )

        // Focus core dot
        drawCircle(
            color = AccentCyan,
            radius = w * 0.08f,
            center = Offset(cx, cy * 0.96f)
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceDark,
    borderColor: Color = BorderSubtle,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}
