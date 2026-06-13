package com.example.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LatLngPoint
import kotlin.math.abs
import kotlin.math.max

@Composable
fun TrajectoryCanvas(
    points: List<LatLngPoint>,
    modifier: Modifier = Modifier,
    emptyMessage: String = "准备就绪，点击开始出行记录状态",
    showAsHeatmap: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    var draggedPoint by remember { mutableStateOf<LatLngPoint?>(null) }
    var dragPointOffset by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp)) // rounded-[28px] matching map card
            .background(androidx.compose.ui.graphics.Color(0xFF141218)) // bg-[#141218]
            .border(
                width = 1.dp,
                color = androidx.compose.ui.graphics.Color(0xFF49454F).copy(alpha = 0.3f), // border border-[#49454F]/30
                shape = RoundedCornerShape(28.dp)
            )
    ) {
        if (points.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Compass-like decorative element
                Canvas(modifier = Modifier.size(80.dp)) {
                    val center = Offset(size.width / 2, size.height / 2)
                    drawCircle(
                        color = TrajectoryColors.PrimaryGreen.copy(alpha = 0.15f),
                        radius = size.width / 2,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = TrajectoryColors.PrimaryGreen.copy(alpha = 0.5f),
                        radius = 8.dp.toPx()
                    )
                    // draw north arrow
                    drawLine(
                        color = TrajectoryColors.PrimaryRed,
                        start = center,
                        end = Offset(center.x, center.y - 25.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = TrajectoryColors.PrimaryGreen,
                        start = center,
                        end = Offset(center.x, center.y + 25.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                Text(
                    text = "实时绘制您的GPS高精度路线、时间与速度变化",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            // Recalculate scale bounding boxes
            val minLat = points.minOf { it.latitude }
            val maxLat = points.maxOf { it.latitude }
            val minLng = points.minOf { it.longitude }
            val maxLng = points.maxOf { it.longitude }

            val latDiff = maxLat - minLat
            val lngDiff = maxLng - minLng

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                // Reset dragged item on start
                                draggedPoint = null
                                dragPointOffset = null
                            },
                            onDragEnd = {
                                draggedPoint = null
                                dragPointOffset = null
                            },
                            onDragCancel = {
                                draggedPoint = null
                                dragPointOffset = null
                            },
                            onDrag = { change, dragAmount ->
                                val canvasWidth = size.width
                                val canvasHeight = size.height
                                val padding = 40.dp.toPx()

                                val usableWidth = canvasWidth - (padding * 2)
                                val usableHeight = canvasHeight - (padding * 2)

                                // Find closest point to current gesture position
                                var bestPoint: LatLngPoint? = null
                                var bestDist = Double.MAX_VALUE
                                var bestOffset = Offset.Zero

                                for (p in points) {
                                    val x = padding + if (lngDiff > 0) {
                                        ((p.longitude - minLng) / lngDiff * usableWidth).toFloat()
                                    } else usableWidth / 2f

                                    val y = padding + if (latDiff > 0) {
                                        // Latitude increases upwards, so we invert y
                                        ((maxLat - p.latitude) / latDiff * usableHeight).toFloat()
                                    } else usableHeight / 2f

                                    val ptOffset = Offset(x, y)
                                    val localDist = (change.position - ptOffset).getDistance()
                                    if (localDist < bestDist) {
                                        bestDist = localDist.toDouble()
                                        bestPoint = p
                                        bestOffset = ptOffset
                                    }
                                }

                                if (bestDist < 60.dp.toPx() && bestPoint != null) {
                                    draggedPoint = bestPoint
                                    dragPointOffset = bestOffset
                                }
                            }
                        )
                    }
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val padding = 40.dp.toPx()

                // 1. Draw subtle dot pattern grid background matching the Immersive UI design
                val dotSpacing = 24.dp.toPx()
                val dotSize = 1.2f.dp.toPx()
                var xOffset = 0f
                while (xOffset < canvasWidth) {
                    var yOffset = 0f
                    while (yOffset < canvasHeight) {
                        drawCircle(
                            color = androidx.compose.ui.graphics.Color(0xFF49454F).copy(alpha = 0.35f),
                            radius = dotSize,
                            center = Offset(xOffset, yOffset)
                        )
                        yOffset += dotSpacing
                    }
                    xOffset += dotSpacing
                }

                val usableWidth = canvasWidth - (padding * 2)
                val usableHeight = canvasHeight - (padding * 2)

                // 2. Draw Trajectory Line
                val mappedOffsets = points.map { p ->
                    val x = padding + if (lngDiff > 0) {
                        ((p.longitude - minLng) / lngDiff * usableWidth).toFloat()
                    } else usableWidth / 2f

                    val y = padding + if (latDiff > 0) {
                        ((maxLat - p.latitude) / latDiff * usableHeight).toFloat()
                    } else usableHeight / 2f

                    Offset(x, y)
                }

                if (mappedOffsets.size >= 2) {
                    if (showAsHeatmap) {
                        // Underlay thick warm red-orange glowing path
                        for (i in 0 until mappedOffsets.size - 1) {
                            val p1 = mappedOffsets[i]
                            val p2 = mappedOffsets[i + 1]
                            drawLine(
                                color = Color(0xFFFF3D00).copy(alpha = 0.25f),
                                start = p1,
                                end = p2,
                                strokeWidth = 24.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFFFFC107).copy(alpha = 0.50f),
                                start = p1,
                                end = p2,
                                strokeWidth = 10.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Overlay overlapping radial heat circles
                        mappedOffsets.forEach { pt ->
                            // outer secondary glow
                            drawCircle(
                                color = Color(0xFFFF2F00).copy(alpha = 0.15f),
                                radius = 20.dp.toPx(),
                                center = pt
                            )
                            // inner intense glow
                            drawCircle(
                                color = Color(0xFFFFD54F).copy(alpha = 0.40f),
                                radius = 10.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.6f),
                                radius = 3.dp.toPx(),
                                center = pt
                            )
                        }
                    } else {
                        val maxSpeed = max(1.0, points.maxOf { it.speed })
                        for (i in 0 until mappedOffsets.size - 1) {
                            val p1 = mappedOffsets[i]
                            val p2 = mappedOffsets[i + 1]
                            val speed = points[i].speed

                            // Code color based on speed. Teal (slow) -> Green -> Yellow -> Orange -> Crimson (fast)
                            val ratio = (speed / maxSpeed).coerceIn(0.0, 1.0).toFloat()
                            val lineColor = TrajectoryColors.getSpeedColor(ratio)

                            drawLine(
                                color = lineColor,
                                start = p1,
                                end = p2,
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                // 3. Draw Start Marker (Pulsing Green)
                if (mappedOffsets.isNotEmpty()) {
                    val startOffset = mappedOffsets.first()
                    drawCircle(
                        color = TrajectoryColors.PrimaryGreen.copy(alpha = pulseAlpha * 0.4f),
                        radius = 16.dp.toPx(),
                        center = startOffset
                    )
                    drawCircle(
                        color = TrajectoryColors.PrimaryGreen,
                        radius = 6.dp.toPx(),
                        center = startOffset
                    )
                    drawCircle(
                        color = androidx.compose.ui.graphics.Color.White,
                        radius = 2.dp.toPx(),
                        center = startOffset
                    )
                }

                // 4. Draw Current/End Marker (Pulsing Red)
                if (mappedOffsets.size > 1) {
                    val endOffset = mappedOffsets.last()
                    drawCircle(
                        color = TrajectoryColors.PrimaryRed.copy(alpha = pulseAlpha * 0.4f),
                        radius = 16.dp.toPx(),
                        center = endOffset
                    )
                    drawCircle(
                        color = TrajectoryColors.PrimaryRed,
                        radius = 6.dp.toPx(),
                        center = endOffset
                    )
                    drawCircle(
                        color = androidx.compose.ui.graphics.Color.White,
                        radius = 2.dp.toPx(),
                        center = endOffset
                    )
                }

                // 5. Draw interactive search crosshair / point details if dragging
                dragPointOffset?.let { offset ->
                    drawLine(
                        color = TrajectoryColors.PrimaryBlue.copy(alpha = 0.5f),
                        start = Offset(offset.x, padding),
                        end = Offset(offset.x, canvasHeight - padding),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = TrajectoryColors.PrimaryBlue.copy(alpha = 0.5f),
                        start = Offset(padding, offset.y),
                        end = Offset(canvasWidth - padding, offset.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawCircle(
                        color = TrajectoryColors.PrimaryBlue,
                        radius = 8.dp.toPx(),
                        center = offset,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // Overlay dragged trace details
            draggedPoint?.let { pt ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "选定位置 - 纬度: ${String.format("%.4f", pt.latitude)} 经度: ${String.format("%.4f", pt.longitude)} | 瞬时速度: ${String.format("%.1f", pt.speed)} km/h",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

// Define custom design colors in a localized object to avoid clashing
object TrajectoryColors {
    val PrimaryGreen = androidx.compose.ui.graphics.Color(0xFF00C853)
    val PrimaryRed = androidx.compose.ui.graphics.Color(0xFFFF1744)
    val PrimaryBlue = androidx.compose.ui.graphics.Color(0xFF2979FF)
    val DottedGrid = androidx.compose.ui.graphics.Color(0xFFB0BEC5)

    fun getSpeedColor(ratio: Float): androidx.compose.ui.graphics.Color {
        return when {
            ratio < 0.25f -> lerpColor(androidx.compose.ui.graphics.Color(0xFF009688), androidx.compose.ui.graphics.Color(0xFF4CAF50), ratio / 0.25f) // Teal to Green
            ratio < 0.50f -> lerpColor(androidx.compose.ui.graphics.Color(0xFF4CAF50), androidx.compose.ui.graphics.Color(0xFFCDDC39), (ratio - 0.25f) / 0.25f) // Green to YellowGreen
            ratio < 0.75f -> lerpColor(androidx.compose.ui.graphics.Color(0xFFCDDC39), androidx.compose.ui.graphics.Color(0xFFFFC107), (ratio - 0.50f) / 0.25f) // YellowGreen to Amber
            else -> lerpColor(androidx.compose.ui.graphics.Color(0xFFFFC107), androidx.compose.ui.graphics.Color(0xFFFF3D00), (ratio - 0.75f) / 0.25f) // Amber to Deep Orange
        }
    }

    private fun lerpColor(
        c1: androidx.compose.ui.graphics.Color,
        c2: androidx.compose.ui.graphics.Color,
        fraction: Float
    ): androidx.compose.ui.graphics.Color {
        val f = fraction.coerceIn(0f, 1f)
        return androidx.compose.ui.graphics.Color(
            red = c1.red + (c2.red - c1.red) * f,
            green = c1.green + (c2.green - c1.green) * f,
            blue = c1.blue + (c2.blue - c1.blue) * f,
            alpha = c1.alpha + (c2.alpha - c1.alpha) * f
        )
    }
}
