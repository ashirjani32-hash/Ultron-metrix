package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.AssistantCorePhase
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.MatrixCardBorder
import com.example.ui.theme.MatrixCyanBorder
import com.example.ui.theme.MatrixDeepBg
import com.example.ui.theme.MatrixEmerald
import com.example.ui.theme.MatrixGlassElevated
import com.example.ui.theme.MatrixGlassSurface
import com.example.ui.theme.MatrixVoid
import com.example.ui.theme.ReactorAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val MATRIX_GLYPHS = charArrayOf(
    '0', '1', 'ｱ', 'ｲ', 'ｳ', 'ｴ', 'ｵ', 'ｶ', 'ｷ', 'ｸ', 'ｹ', 'ｺ',
    'ｻ', 'ｼ', 'ｽ', 'ｾ', 'ｿ', 'ﾀ', 'ﾁ', 'ﾂ', 'U', 'L', 'T', 'R', 'N', '∑', '∆', 'Ω'
)

private class RainColumn(
    var yOffset: Float,
    val speed: Float,
    val length: Int,
    var seed: Int
)

@Composable
fun MatrixRainBackground(
    intensity: Float,
    modifier: Modifier = Modifier
) {
    val clamped = intensity.coerceIn(0f, 1f)
    val columnCount = 22
    val columns = remember {
        List(columnCount) { idx ->
            RainColumn(
                yOffset = Random.nextFloat() * 40f - 20f,
                speed = 5f + (idx % 5) * 2.2f + Random.nextFloat() * 4f,
                length = 10 + (idx % 8),
                seed = idx * 31 + Random.nextInt(100)
            )
        }
    }
    var tickTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(clamped) {
        if (clamped <= 0.02f) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    tickTime += dt
                    for (col in columns) {
                        col.yOffset += col.speed * dt
                        if (col.yOffset > 48f) {
                            col.yOffset = -col.length.toFloat()
                            col.seed += 7
                        }
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val textPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 28f
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Deep radial base void
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF071A12), MatrixVoid),
                center = Offset(size.width * 0.5f, size.height * 0.34f),
                radius = size.maxDimension * 0.85f
            )
        )

        if (clamped > 0.02f) {
            val triggerRedraw = tickTime
            val colSpacing = size.width / columnCount
            val rowStep = 34f
            val canvas = drawContext.canvas.nativeCanvas
            val maxAlpha = (0.30f * clamped).coerceIn(0.05f, 0.32f)

            for (c in columns.indices) {
                val col = columns[c]
                val x = c * colSpacing + colSpacing * 0.25f
                val headRow = col.yOffset.toInt()
                for (i in 0 until col.length) {
                    val row = headRow - i
                    val y = row * rowStep + (triggerRedraw * 0f)
                    if (y < -20f || y > size.height + 20f) continue
                    val fade = 1f - (i.toFloat() / col.length.toFloat())
                    val alpha = (fade * fade * maxAlpha * 255).toInt().coerceIn(0, 255)
                    if (i == 0) {
                        textPaint.color = android.graphics.Color.argb(
                            (maxAlpha * 1.6f * 255).toInt().coerceIn(0, 255),
                            180,
                            255,
                            225
                        )
                    } else {
                        textPaint.color = android.graphics.Color.argb(alpha, 0, 255, 136)
                    }
                    val ch = MATRIX_GLYPHS[kotlin.math.abs(col.seed + row * 13) % MATRIX_GLYPHS.size]
                    canvas.drawText(ch.toString(), x, y, textPaint)
                }
            }
        }

        // Subtle tactical HUD grid lines
        val gridAlpha = 0.045f
        val step = 64.dp.toPx()
        var gx = 0f
        while (gx < size.width) {
            drawLine(
                color = MatrixEmerald.copy(alpha = gridAlpha),
                start = Offset(gx, 0f),
                end = Offset(gx, size.height),
                strokeWidth = 1f
            )
            gx += step
        }
        var gy = 0f
        while (gy < size.height) {
            drawLine(
                color = CyberCyan.copy(alpha = gridAlpha * 0.8f),
                start = Offset(0f, gy),
                end = Offset(size.width, gy),
                strokeWidth = 1f
            )
            gy += step
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    glowColor: Color = MatrixEmerald,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    MatrixGlassElevated,
                    MatrixGlassSurface
                )
            )
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.55f),
                    CyberCyan.copy(alpha = 0.22f),
                    glowColor.copy(alpha = 0.35f)
                )
            ),
            shape = shape
        )
        .let { m ->
            if (onClick != null) m.clickable(onClick = onClick) else m
        }
        .padding(16.dp)

    Column(modifier = baseModifier, content = content)
}

@Composable
fun UltronAuraCore(
    phase: AssistantCorePhase,
    audioRmsLevel: Float,
    aiName: String,
    isActiveService: Boolean,
    onTapCore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor by animateColorAsState(
        targetValue = when (phase) {
            AssistantCorePhase.OFFLINE -> Color(0xFF2D5E47)
            AssistantCorePhase.STANDBY -> MatrixEmerald
            AssistantCorePhase.LISTENING -> CyberCyan
            AssistantCorePhase.THINKING -> ReactorAmber
            AssistantCorePhase.SPEAKING -> AlertCrimson
        },
        animationSpec = tween(420),
        label = "auraPrimaryColor"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (phase) {
            AssistantCorePhase.OFFLINE -> Color(0xFF1A3A2C)
            AssistantCorePhase.STANDBY -> CyberCyan
            AssistantCorePhase.LISTENING -> MatrixEmerald
            AssistantCorePhase.THINKING -> CyberCyan
            AssistantCorePhase.SPEAKING -> MatrixEmerald
        },
        animationSpec = tween(420),
        label = "auraSecondaryColor"
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioRmsLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "audioRms"
    )

    val infinite = rememberInfiniteTransition(label = "auraInfinite")
    val outerAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    AssistantCorePhase.THINKING -> 2600
                    AssistantCorePhase.SPEAKING -> 3800
                    AssistantCorePhase.LISTENING -> 5500
                    else -> 12000
                },
                easing = LinearEasing
            )
        ),
        label = "outerRotation"
    )
    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    AssistantCorePhase.THINKING -> 1900
                    AssistantCorePhase.SPEAKING -> 2900
                    else -> 9000
                },
                easing = LinearEasing
            )
        ),
        label = "innerRotation"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "corePulse"
    )

    val phaseText = when (phase) {
        AssistantCorePhase.OFFLINE -> "STANDBY // TAP TO ACTIVATE"
        AssistantCorePhase.STANDBY -> "ALWAYS-ON // READY"
        AssistantCorePhase.LISTENING -> "SILENT MIC // LISTENING"
        AssistantCorePhase.THINKING -> "NEURAL PROCESSING"
        AssistantCorePhase.SPEAKING -> "VOICE OUTPUT ACTIVE"
    }

    Box(
        modifier = modifier
            .size(260.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onTapCore)
            .semantics {
                contentDescription = "$aiName voice core, status $phaseText. Double tap to toggle."
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.38f
            val dynamicBoost = if (isActiveService) smoothedAudio * 22.dp.toPx() else 0f

            // Outer ambient radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (isActiveService) 0.34f else 0.14f),
                        secondaryColor.copy(alpha = if (isActiveService) 0.12f else 0.04f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.35f * pulse + dynamicBoost
                ),
                center = center,
                radius = baseRadius * 1.35f * pulse + dynamicBoost
            )

            // Reactive audio shockwave ring
            if (isActiveService) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.25f + smoothedAudio * 0.45f),
                    radius = baseRadius * (1.06f + smoothedAudio * 0.22f),
                    center = center,
                    style = Stroke(width = (1.5f + smoothedAudio * 3f).dp.toPx())
                )
            }

            // Segmented Outer Orbital Arcs
            rotate(degrees = outerAngle, pivot = center) {
                val arcRadius = baseRadius * 1.02f
                val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                for (i in 0 until 4) {
                    drawArc(
                        color = primaryColor.copy(alpha = if (i % 2 == 0) 0.9f else 0.45f),
                        startAngle = i * 90f + 10f,
                        sweepAngle = 56f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Dashed Counter-Rotating Telemetry Ring
            rotate(degrees = innerAngle, pivot = center) {
                val dashRadius = baseRadius * 0.86f
                drawCircle(
                    color = secondaryColor.copy(alpha = 0.68f),
                    radius = dashRadius,
                    center = center,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
                    )
                )

                // Orbiting neural nodes
                for (n in 0 until 6) {
                    val rad = (n * 60.0) * PI / 180.0
                    val nx = center.x + (dashRadius * cos(rad)).toFloat()
                    val ny = center.y + (dashRadius * sin(rad)).toFloat()
                    drawCircle(
                        color = if (n % 2 == 0) primaryColor else secondaryColor,
                        radius = 3.5.dp.toPx(),
                        center = Offset(nx, ny)
                    )
                }
            }

            // Inner glowing reactor core disc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f),
                        MatrixDeepBg.copy(alpha = 0.92f)
                    ),
                    center = center,
                    radius = baseRadius * 0.72f
                ),
                radius = baseRadius * 0.72f,
                center = center
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.75f),
                radius = baseRadius * 0.72f,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Text(
                text = aiName.uppercase(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    letterSpacing = 2.5.sp
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = primaryColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.55f))
            ) {
                Text(
                    text = if (isActiveService) "CORE ONLINE" else "CORE IDLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun GlowingStatusPill(
    label: String,
    accentColor: Color = MatrixEmerald,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
