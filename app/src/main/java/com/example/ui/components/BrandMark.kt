package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.Motion
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.LocalReduceMotion

/**
 * Custom editorial Mr. 10 WiFi geometric router-and-spark mark drawn in Canvas.
 * Matches the app's custom adaptive launcher icon.
 */
@Composable
fun Mr10BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color = LocalMr10Colors.current.accent,
    arcAlpha1: Float = 1f,
    arcAlpha2: Float = 1f,
    arcAlpha3: Float = 1f,
    sparkScale: Float = 1f
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f

        // Four-point spark centered near the top
        if (sparkScale > 0.01f) {
            val sy = h * 0.14f
            val rOuter = w * 0.085f * sparkScale
            val rInner = w * 0.025f * sparkScale
            val sparkPath = Path().apply {
                moveTo(cx, sy - rOuter)
                lineTo(cx + rInner, sy - rInner)
                lineTo(cx + rOuter, sy)
                lineTo(cx + rInner, sy + rInner)
                lineTo(cx, sy + rOuter)
                lineTo(cx - rInner, sy + rInner)
                lineTo(cx - rOuter, sy)
                lineTo(cx - rInner, sy - rInner)
                close()
            }
            drawPath(sparkPath, color = tint)
        }

        // Three concentric radiating Wi-Fi arcs above the router
        val arcCenter = Offset(cx, h * 0.60f)
        val strokeW = (w * 0.055f).coerceAtLeast(1.5f)
        val radii = listOf(w * 0.16f, w * 0.25f, w * 0.34f)
        val alphas = listOf(arcAlpha1, arcAlpha2, arcAlpha3)

        radii.forEachIndexed { idx, r ->
            val alpha = alphas[idx].coerceIn(0f, 1f)
            if (alpha > 0.01f) {
                drawArc(
                    color = tint.copy(alpha = alpha),
                    startAngle = -132f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = Offset(arcCenter.x - r, arcCenter.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        // Two antennas
        val antStroke = (w * 0.045f).coerceAtLeast(1.4f)
        drawLine(
            color = tint,
            start = Offset(cx - w * 0.18f, h * 0.71f),
            end = Offset(cx - w * 0.22f, h * 0.50f),
            strokeWidth = antStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(cx + w * 0.18f, h * 0.71f),
            end = Offset(cx + w * 0.22f, h * 0.50f),
            strokeWidth = antStroke,
            cap = StrokeCap.Round
        )

        // Geometric router body
        val bodyW = w * 0.62f
        val bodyH = h * 0.17f
        val bodyLeft = cx - bodyW / 2f
        val bodyTop = h * 0.70f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(bodyH * 0.35f, bodyH * 0.35f)
        )
        // Small feet
        val footW = bodyW * 0.16f
        val footH = h * 0.035f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft + bodyW * 0.10f, bodyTop + bodyH - 1f),
            size = Size(footW, footH),
            cornerRadius = CornerRadius(footH / 2f, footH / 2f)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft + bodyW * 0.74f, bodyTop + bodyH - 1f),
            size = Size(footW, footH),
            cornerRadius = CornerRadius(footH / 2f, footH / 2f)
        )
    }
}

/**
 * Radiating Wi-Fi signal arc loading animation used inside Control Panel tiles while executing.
 */
@Composable
fun RadiatingWifiLoader(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    tint: Color = LocalMr10Colors.current.accent
) {
    val reduceMotion = LocalReduceMotion.current
    val phase = if (reduceMotion) {
        0.5f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "wifi_loader")
        val value by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wifi_arc_phase"
        )
        value
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height * 0.78f
        val strokeW = (this.size.width * 0.09f).coerceAtLeast(2f)

        drawCircle(
            color = tint,
            radius = this.size.width * 0.08f,
            center = Offset(cx, cy)
        )

        val radii = listOf(this.size.width * 0.22f, this.size.width * 0.36f, this.size.width * 0.50f)
        radii.forEachIndexed { idx, r ->
            val alpha = if (reduceMotion) {
                0.75f
            } else {
                val dist = kotlin.math.abs(phase - idx)
                (1f - (dist / 1.5f)).coerceIn(0.2f, 1f)
            }
            drawArc(
                color = tint.copy(alpha = alpha),
                startAngle = -135f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * 300ms animated checkmark stroke draw-in for Control Panel tile success feedback.
 */
@Composable
fun AnimatedCheckmarkStroke(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    tint: Color = LocalMr10Colors.current.success
) {
    val reduceMotion = LocalReduceMotion.current
    var started by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        started = true
    }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduceMotion) Motion.Dur.reducedFade else Motion.Dur.successCheck,
            easing = Motion.Ease.out
        ),
        label = "checkmark_draw"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p1 = Offset(w * 0.22f, h * 0.54f)
        val p2 = Offset(w * 0.43f, h * 0.74f)
        val p3 = Offset(w * 0.80f, h * 0.30f)

        val path = Path().apply {
            moveTo(p1.x, p1.y)
            if (progress <= 0.45f) {
                val t = (progress / 0.45f).coerceIn(0f, 1f)
                lineTo(
                    p1.x + (p2.x - p1.x) * t,
                    p1.y + (p2.y - p1.y) * t
                )
            } else {
                lineTo(p2.x, p2.y)
                val t = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                lineTo(
                    p2.x + (p3.x - p2.x) * t,
                    p2.y + (p3.y - p2.y) * t
                )
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = (w * 0.11f).coerceAtLeast(2.4f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

data class RouterIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object RouterIconRegistry {
    val options: List<RouterIconOption> = listOf(
        RouterIconOption("users", "Devices / Clients", Icons.Rounded.Group),
        RouterIconOption("shield-ban", "Blacklist / Block", Icons.Rounded.Block),
        RouterIconOption("globe", "Internet / WAN", Icons.Rounded.Language),
        RouterIconOption("wifi", "Wireless / Wi-Fi", Icons.Rounded.Wifi),
        RouterIconOption("clock", "Parent Control / Schedule", Icons.Rounded.Schedule),
        RouterIconOption("router", "Router", Icons.Rounded.Router),
        RouterIconOption("devices", "Client Nodes", Icons.Rounded.Devices),
        RouterIconOption("shield", "Firewall", Icons.Rounded.Shield),
        RouterIconOption("security", "Security", Icons.Rounded.Security),
        RouterIconOption("lock", "Access Lock", Icons.Rounded.Lock),
        RouterIconOption("activity", "Speed / Signal", Icons.Rounded.Speed),
        RouterIconOption("radar", "Scan Network", Icons.Rounded.Radar),
        RouterIconOption("dns", "DNS / Gateway", Icons.Rounded.Dns),
        RouterIconOption("sliders", "Diagnostics / Tune", Icons.Rounded.Tune),
        RouterIconOption("refresh", "Sync / Reboot", Icons.Rounded.Refresh),
        RouterIconOption("power", "Power", Icons.Rounded.PowerSettingsNew),
        RouterIconOption("cpu", "System Load", Icons.Rounded.Memory),
        RouterIconOption("eye-off", "Hide SSID", Icons.Rounded.VisibilityOff),
        RouterIconOption("zap", "Quick Boost", Icons.Rounded.Bolt),
        RouterIconOption("terminal", "Raw Endpoint", Icons.Rounded.Terminal)
    )

    fun iconFor(key: String): ImageVector {
        return options.firstOrNull { it.key.equals(key, ignoreCase = true) }?.icon
            ?: Icons.Rounded.Wifi
    }
}
