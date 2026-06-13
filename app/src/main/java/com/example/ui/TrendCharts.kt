package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Trip
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

data class ChartDataPoint(
    val label: String,
    val speed: Double,     // km/h
    val distance: Double,  // km
    val durationMin: Double, // minutes
    val calories: Double,  // kcal
    val trip: Trip? = null
)

enum class ChartMetric(val displayName: String, val unit: String, val themeColor: Color) {
    DISTANCE("运动距离", "KM", Color(0xFFD0BCFF)),   // primary purple
    SPEED("平均时速", "KM/H", Color(0xFF80E5FF)),     // cool blue-sky
    DURATION("运动时间", "分钟", Color(0xFFFFB4AB)),  // soft salmon pink
    CALORIES("卡路里", "KCAL", Color(0xFF4ADE80))     // vibrant neon green
}

enum class ChartType(val displayName: String) {
    LINE("折线趋势图"),
    BAR("柱状统计图")
}

@Composable
fun TrendChartsDashboard(
    tripHistory: List<Trip>,
    modifier: Modifier = Modifier
) {
    var selectedMetric by remember { mutableStateOf(ChartMetric.DISTANCE) }
    var selectedChartType by remember { mutableStateOf(ChartType.LINE) }
    
    // Auto fallback to demo data if history is empty
    val hasRealData = tripHistory.isNotEmpty()
    var useDemoData by remember(hasRealData) { mutableStateOf(!hasRealData) }

    val pointsList = remember(tripHistory, useDemoData) {
        if (useDemoData) {
            getDemoPoints()
        } else {
            convertTripsToPoints(tripHistory)
        }
    }

    // High fidelity detail selection state
    var selectedPointIndex by remember(pointsList) { 
        mutableStateOf(if (pointsList.isNotEmpty()) pointsList.size - 1 else -1) 
    }

    val currentPoint = if (selectedPointIndex in pointsList.indices) pointsList[selectedPointIndex] else null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF1C1B1F)) // match overall dark theme
    ) {
        // Toggle Demo vs real history tab if real data actually exists
        if (hasRealData) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xFF211F26))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (!useDemoData) Color(0xFF49454F) else Color.Transparent)
                        .clickable { useDemoData = false }
                        .testTag("switch_real_data_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "专属历史数据 (${tripHistory.size}次记录)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (!useDemoData) Color.White else Color(0xFFCAC4D0)
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (useDemoData) Color(0xFF49454F) else Color.Transparent)
                        .clickable { useDemoData = true }
                        .testTag("switch_demo_data_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "查看模拟演示数据",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (useDemoData) Color.White else Color(0xFFCAC4D0)
                        )
                    )
                }
            }
        } else {
            // Notice card indicating that visual graphs are showing custom sample simulation data
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF381E72).copy(alpha = 0.25f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .border(1.dp, Color(0xFFD0BCFF).copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "数据提示",
                        tint = Color(0xFFD0BCFF),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "您暂无历史骑行或跑走记录，当前为您渲染示范数据的动态图表。在您完成第一次定位行程后将自动加载您的个人行踪变化！",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFE6DFF3),
                            lineHeight = 16.sp
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Sub selectors: Metric Grid Selection (2x2 rounded pills or Row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChartMetric.values().forEach { metric ->
                val isSelected = selectedMetric == metric
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedMetric = metric }
                        .testTag("metric_tab_${metric.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) metric.themeColor.copy(alpha = 0.15f) else Color(0xFF211F26),
                        contentColor = if (isSelected) metric.themeColor else Color(0xFFCAC4D0)
                    ),
                    border = if (isSelected) BorderStroke(1.dp, metric.themeColor) else null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = metric.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = metric.unit,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center,
                            color = if (isSelected) metric.themeColor.copy(alpha = 0.8f) else Color(0xFFCAC4D0).copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }

        // Row Selector for chart type
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .background(Color(0xFF2B2930), RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChartType.values().forEach { type ->
                val isSelected = selectedChartType == type
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) Color(0xFF49454F) else Color.Transparent)
                        .clickable { selectedChartType = type }
                        .testTag("chart_type_tab_${type.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = type.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else Color(0xFFCAC4D0)
                        )
                    )
                }
            }
        }

        // THE GLORIOUS GRAPH CONTAINER CANVAS
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141218)),
            border = BorderStroke(1.dp, Color(0xFF49454F).copy(alpha = 0.2f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            ) {
                if (pointsList.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "没有足够的数据点进行可视化绘图\n请添加新的行程数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCAC4D0),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    CustomChartCanvas(
                        points = pointsList,
                        metric = selectedMetric,
                        chartType = selectedChartType,
                        selectedIndex = selectedPointIndex,
                        onIndexSelected = { selectedPointIndex = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Selected Point Detail Panel
        AnimatedVisibility(
            visible = currentPoint != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (currentPoint != null) {
                val valueToShow = when (selectedMetric) {
                    ChartMetric.DISTANCE -> String.format("%.2f KM", currentPoint.distance)
                    ChartMetric.SPEED -> String.format("%.1f KM/H", currentPoint.speed)
                    ChartMetric.DURATION -> String.format("%.1f 分钟", currentPoint.durationMin)
                    ChartMetric.CALORIES -> String.format("%.0f KCAL", currentPoint.calories)
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = selectedMetric.themeColor.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(20.dp)
                        ),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2930))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        // Date header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📅 行程细节 (${currentPoint.label})",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            if (currentPoint.trip != null) {
                                val modeEmoji = when (currentPoint.trip.tripMode.uppercase(Locale.ROOT)) {
                                    "WALK" -> "🚶 步行"
                                    "RUN" -> "🏃 跑步"
                                    "CYCLE" -> "🚴 骑行"
                                    else -> "🚗 驾驶"
                                }
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF49454F), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = modeEmoji,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFD0BCFF)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .background(selectedMetric.themeColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "演示点",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = selectedMetric.themeColor
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Metric emphasis
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "所选指标: " + selectedMetric.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCAC4D0)
                                )
                                Text(
                                    text = valueToShow,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontWeight = FontWeight.Black,
                                        color = selectedMetric.themeColor
                                    ),
                                    modifier = Modifier.testTag("chart_selected_value")
                                )
                            }
                            
                            // Supplementary quick view metrics grid
                            Column(
                                modifier = Modifier.padding(end = 10.dp),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "里程: ${String.format("%.2f", currentPoint.distance)} KM",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFFCAC4D0)
                                )
                                Text(
                                    text = "均速: ${String.format("%.1f", currentPoint.speed)} KM/H",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFFCAC4D0)
                                )
                                Text(
                                    text = "卡路里: ${String.format("%.0f", currentPoint.calories)} KCAL",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFFCAC4D0)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomChartCanvas(
    points: List<ChartDataPoint>,
    metric: ChartMetric,
    chartType: ChartType,
    selectedIndex: Int,
    onIndexSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    // Retrieve numeric values list
    val values = remember(points, metric) {
        points.map { pt ->
            when (metric) {
                ChartMetric.DISTANCE -> pt.distance
                ChartMetric.SPEED -> pt.speed
                ChartMetric.DURATION -> pt.durationMin
                ChartMetric.CALORIES -> pt.calories
            }
        }
    }

    val maxVal = remember(values) {
        val maxOfList = values.maxOrNull() ?: 1.0
        if (maxOfList == 0.0) 1.0 else maxOfList * 1.25 // add a 25% clean headroom at the top
    }

    val minVal = 0.0

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(points, maxVal) {
                detectTapGestures { offset ->
                    val canvasWidth = size.width
                    val leftPadding = 120f
                    val rightPadding = 50f
                    val usableWidth = canvasWidth - leftPadding - rightPadding
                    val count = points.size
                    if (count > 1) {
                        val colWidth = usableWidth / (count - 1)
                        // Find closest data index based on horizontal tap coordinate
                        val rawIndex = ((offset.x - leftPadding) / colWidth).roundToInt()
                        val tappedIndex = rawIndex.coerceIn(0, count - 1)
                        onIndexSelected(tappedIndex)
                    } else if (count == 1) {
                        onIndexSelected(0)
                    }
                }
            }
    ) {
        val canvasWidth = size.width
        val canvasHeight = size.height

        // Horizontal axes constraints offsets
        val leftPadding = 120f
        val rightPadding = 50f
        val bottomPadding = 80f
        val topPadding = 60f

        val usableWidth = canvasWidth - leftPadding - rightPadding
        val usableHeight = canvasHeight - bottomPadding - topPadding

        // 1. Draw Axis Reference Grid Lines (Horizontal Grid Lines, Y-axis markings)
        val gridCount = 4
        for (i in 0..gridCount) {
            val ratio = i.toFloat() / gridCount
            val yPos = canvasHeight - bottomPadding - (usableHeight * ratio)
            
            // Draw standard dashed reference grid wire
            drawLine(
                color = Color(0xFF49454F).copy(alpha = 0.25f),
                start = Offset(leftPadding, yPos),
                end = Offset(canvasWidth - rightPadding, yPos),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )

            // Make beautiful rounded text measurement key labels
            val valueAtGrid = minVal + (maxVal - minVal) * ratio
            val gridLabel = String.format("%.1f", valueAtGrid)
            
            drawText(
                textMeasurer = textMeasurer,
                text = gridLabel,
                style = TextStyle(
                    color = Color(0xFFCAC4D0).copy(alpha = 0.6f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                ),
                topLeft = Offset(15f, yPos - 18f)
            )
        }

        // X and Y Border Axis Frame Lines
        drawLine(
            color = Color(0xFF49454F).copy(alpha = 0.5f),
            start = Offset(leftPadding, canvasHeight - bottomPadding),
            end = Offset(canvasWidth - rightPadding, canvasHeight - bottomPadding),
            strokeWidth = 2f
        )

        // 2. Plotting points conversion coordinates
        val count = points.size
        val pointsCoordinates = ArrayList<Offset>()

        for (i in 0 until count) {
            val ratioX = if (count > 1) i.toFloat() / (count - 1) else 0.5f
            val valY = values[i]
            val ratioY = ((valY - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)

            val cx = leftPadding + (usableWidth * ratioX)
            val cy = canvasHeight - bottomPadding - (usableHeight * ratioY)
            pointsCoordinates.add(Offset(cx, cy))
        }

        // Draw Chart Types
        if (chartType == ChartType.LINE) {
            // RENDERING PATH OF LINE CHART
            if (pointsCoordinates.isNotEmpty()) {
                val path = Path()
                path.moveTo(pointsCoordinates[0].x, pointsCoordinates[0].y)
                
                for (i in 1 until pointsCoordinates.size) {
                    val pCurrent = pointsCoordinates[i]
                    val pPrev = pointsCoordinates[i - 1]
                    // Smooth quadratic bezier anchor offsets to draw elegant curved routes
                    val controlX = (pPrev.x + pCurrent.x) / 2f
                    path.quadraticTo(controlX, pPrev.y, controlX, pCurrent.y)
                    path.lineTo(pCurrent.x, pCurrent.y)
                }

                // First draw fading glowing base area gradients under line path
                val gradientPath = Path().apply {
                    addPath(path)
                    // close back to bottom X axis coordinates
                    lineTo(pointsCoordinates.last().x, canvasHeight - bottomPadding)
                    lineTo(pointsCoordinates.first().x, canvasHeight - bottomPadding)
                    close()
                }

                drawPath(
                    path = gradientPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            metric.themeColor.copy(alpha = 0.35f),
                            Color.Transparent
                        ),
                        startY = topPadding,
                        endY = canvasHeight - bottomPadding
                    )
                )

                // Draw gorgeous thick primary line path stroke
                drawPath(
                    path = path,
                    color = metric.themeColor,
                    style = Stroke(
                        width = 8f,
                        cap = StrokeCap.Round
                    )
                )
            }
        } else {
            // RENDERING SOLID BARS OF BAR CHART
            val barGapRatio = 0.3f // 30% gap spacing
            val barUnitWidth = if (count > 1) {
                (usableWidth / (count - 1)) * (1f - barGapRatio)
            } else {
                usableWidth / 2f
            }

            pointsCoordinates.forEachIndexed { i, offset ->
                val barLeft = offset.x - (barUnitWidth / 2)
                val barTop = offset.y
                val barHeight = (canvasHeight - bottomPadding) - barTop
                val isPointSelected = i == selectedIndex

                // Draw glowing bar background
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isPointSelected) {
                            listOf(metric.themeColor, metric.themeColor.copy(alpha = 0.6f))
                        } else {
                            listOf(metric.themeColor.copy(alpha = 0.7f), metric.themeColor.copy(alpha = 0.15f))
                        }
                    ),
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barUnitWidth, barHeight.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(12f, 12f)
                )

                // Optional stroke for selected highlighting column
                if (isPointSelected) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(barLeft - 2f, barTop - 2f),
                        size = Size(barUnitWidth + 4f, barHeight + 4f),
                        style = Stroke(width = 2f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }
            }
        }

        // 3. Highlighted Index Node marker overlays & X Axis labels mapping
        pointsCoordinates.forEachIndexed { i, offset ->
            val isSelected = i == selectedIndex
            
            // X-Axis text date markings label drawing
            drawText(
                textMeasurer = textMeasurer,
                text = points[i].label,
                style = TextStyle(
                    color = if (isSelected) metric.themeColor else Color(0xFFCAC4D0).copy(alpha = 0.6f),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                ),
                topLeft = Offset(offset.x - 45f, canvasHeight - bottomPadding + 14f)
            )

            // Draw line node rings circles if LINE mode
            if (chartType == ChartType.LINE) {
                // outer glow
                drawCircle(
                    color = if (isSelected) Color.White else metric.themeColor,
                    radius = if (isSelected) 14f else 8f,
                    center = offset
                )

                // inner core
                drawCircle(
                    color = Color(0xFF141218),
                    radius = if (isSelected) 6f else 4f,
                    center = offset
                )
            }
        }
    }
}

fun convertTripsToPoints(trips: List<Trip>): List<ChartDataPoint> {
    val sdf = SimpleDateFormat("MM-dd", Locale.getDefault())
    return trips.sortedBy { it.startTime }.map { trip ->
        val durationMins = (trip.endTime - trip.startTime) / 1000.0 / 60.0
        // standard safety check for 0 duration ticks
        val durationVal = if (durationMins <= 0.0) 0.1 else durationMins
        
        val calFactor = when (trip.tripMode.uppercase(Locale.ROOT)) {
            "WALK" -> 0.05
            "RUN" -> 0.08
            "CYCLE" -> 0.04
            else -> 0.005
        }
        val computedCalories = trip.distance * calFactor
        
        ChartDataPoint(
            label = sdf.format(Date(trip.startTime)),
            speed = trip.avgSpeed,
            distance = trip.distance / 1000.0,
            durationMin = durationVal,
            calories = computedCalories,
            trip = trip
        )
    }
}

// Custom curated mock dataset for amazing out of the box playability
fun getDemoPoints(): List<ChartDataPoint> {
    return listOf(
        ChartDataPoint("06-01", 4.8, 2.10, 26.0, 105.0),
        ChartDataPoint("06-02", 9.2, 4.35, 28.5, 348.0),
        ChartDataPoint("06-03", 15.5, 8.20, 31.8, 328.0),
        ChartDataPoint("06-04", 5.0, 1.95, 23.4, 98.0),
        ChartDataPoint("06-05", 10.4, 5.60, 32.0, 448.0),
        ChartDataPoint("06-06", 52.0, 15.20, 17.5, 76.0), // Drive session representation
        ChartDataPoint("06-07", 18.2, 12.40, 41.0, 496.0)
    )
}
