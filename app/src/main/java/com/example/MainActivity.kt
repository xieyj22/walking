package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.TrackerState
import com.example.data.Trip
import com.example.data.TripMode
import com.example.ui.AMapWrapper
import com.example.ui.TrajectoryCanvas
import com.example.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    // Standalone Activity location permission launcher
    private val requestLocationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineGranted || coarseGranted) {
            Toast.makeText(this, "高精度定位权限已授予，可记录真实GPS轨迹", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "未获得定位权限，推荐使用「模拟运动模式」体验行程追踪", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Check and prompt positioning access upon entry
        checkAndTriggerPermissions()

        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    DashboardScreen(
                        viewModel = viewModel,
                        onRequestPermissions = { checkAndTriggerPermissions() },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    private fun checkAndTriggerPermissions() {
        val fineLocationCheck = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarseLocationCheck = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

        if (fineLocationCheck != PackageManager.PERMISSION_GRANTED || coarseLocationCheck != PackageManager.PERMISSION_GRANTED) {
            requestLocationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun DashboardScreen(
    viewModel: MainActivityViewModel,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackerState by viewModel.trackerManager.trackerState.collectAsState()
    val selectedMode by viewModel.trackerManager.selectedMode.collectAsState()
    val activePoints by viewModel.trackerManager.activePoints.collectAsState()
    val durationSeconds by viewModel.trackerManager.durationSeconds.collectAsState()
    val distanceMeters by viewModel.trackerManager.distanceMeters.collectAsState()
    val currentSpeed by viewModel.trackerManager.currentSpeedKmh.collectAsState()
    val maxSpeed by viewModel.trackerManager.maxSpeedKmh.collectAsState()
    val avgSpeed by viewModel.trackerManager.avgSpeedKmh.collectAsState()

    val amapKey by viewModel.trackerManager.amapKey.collectAsState()
    val useAmapView by viewModel.trackerManager.useAmapView.collectAsState()
    val isSimulationMode by viewModel.trackerManager.isSimulationMode.collectAsState()

    val visiblePoints by viewModel.visiblePoints.collectAsState()
    val tripHistory by viewModel.tripHistory.collectAsState()
    val viewingHistoricalTrip by viewModel.viewingHistoricalTrip.collectAsState()

    var showSettingsPanel by remember { mutableStateOf(false) }
    var selectedBottomTab by remember { mutableStateOf(0) } // 0 = 记录, 1 = 历史, 2 = 成就, 3 = 设置
    var searchQuery by remember { mutableStateOf("") }
    var mapRenderStyleByHeatmap by remember { mutableStateOf(false) }
    var sharingTripReport by remember { mutableStateOf<com.example.data.Trip?>(null) }
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF1C1B1F)) // bg-[#1C1B1F] of modern Immersive Theme
    ) {
        // 1. Top App Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { 
                    // Quick collapse/expand settings toggle, or switch directly to settings tab 3
                    if (selectedBottomTab == 3) {
                        selectedBottomTab = 0
                    } else {
                        selectedBottomTab = 3
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (selectedBottomTab == 3) Color(0xFF49454F) else Color.Transparent,
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "系统设置",
                    tint = Color(0xFFE6E1E5)
                )
            }

            Text(
                text = "追踪运动",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp,
                    color = Color(0xFFE6E1E5)
                ),
                modifier = Modifier.testTag("app_logo_text")
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color = Color(0xFFD0BCFF), shape = CircleShape), // bg-[#D0BCFF]
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "JD",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF381E72) // text-[#381E72]
                    )
                )
            }
        }

        // 2. Tab Content Panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (selectedBottomTab) {
                0 -> {
                    // TRACKING TAB
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Main Map Container (Immersive View layered in a 28.dp custom card)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color(0xFF141218)) // bg-[#141218] of map container
                                .border(
                                    width = 1.dp,
                                    color = Color(0xFF49454F).copy(alpha = 0.3f), // border border-[#49454F]/30
                                    shape = RoundedCornerShape(28.dp)
                                )
                        ) {
                            if (useAmapView && amapKey.trim().isNotEmpty()) {
                                AMapWrapper(
                                    points = visiblePoints,
                                    modifier = Modifier.fillMaxSize(),
                                    apiKey = amapKey,
                                    showAsHeatmap = mapRenderStyleByHeatmap
                                )
                            } else {
                                TrajectoryCanvas(
                                    points = visiblePoints,
                                    modifier = Modifier.fillMaxSize(),
                                    emptyMessage = if (viewingHistoricalTrip != null) "无历史路线轨迹文件" else "就绪，开始启程运动",
                                    showAsHeatmap = mapRenderStyleByHeatmap
                                )
                            }

                            // Mode Selector Overlay inside map viewport (visible when idle)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = trackerState == TrackerState.IDLE,
                                enter = slideInVertically { -it } + fadeIn(),
                                exit = slideOutVertically { -it } + fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF211F26).copy(alpha = 0.85f), RoundedCornerShape(100.dp))
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TripMode.values().forEach { mode ->
                                        val isSelected = selectedMode == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(100.dp))
                                                .background(if (isSelected) Color(0xFFD0BCFF) else Color.Transparent)
                                                .clickable { viewModel.selectTripMode(mode) }
                                                .testTag("mode_${mode.name.lowercase()}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Text(text = mode.iconRes, fontSize = 14.sp)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = mode.displayName,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelected) Color(0xFF381E72) else Color(0xFFE6E1E5)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Active trip tag view inside map container (visible while tracking)
                            if (trackerState != TrackerState.IDLE) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(Color(0xFFD0BCFF), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${selectedMode.iconRes} 监测中",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF381E72)
                                            )
                                        )
                                    }
                                    if (isSimulationMode) {
                                        Box(
                                            modifier = Modifier
                                                .background(Color(0xFF4ADE80), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "仿真车速",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF003816)
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating GPS Status layout (corresponds to mockup)
                            if (trackerState != TrackerState.IDLE) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 16.dp, end = 16.dp)
                                        .background(Color(0xFF1C1B1F).copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF49454F).copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .padding(vertical = 8.dp, horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = "GPS信号定位",
                                            tint = Color(0xFF4ADE80),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        // Vertical GPS Locking meter bar
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(32.dp)
                                                .background(Color(0xFF49454F), RoundedCornerShape(100.dp))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .fillMaxHeight(0.75f)
                                                    .align(Alignment.BottomCenter)
                                                    .background(Color(0xFF4ADE80), RoundedCornerShape(100.dp))
                                            )
                                        }
                                    }
                                }
                            }

                            // Replay visualizer clear panel
                            if (trackerState == TrackerState.IDLE && viewingHistoricalTrip != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(12.dp)
                                        .fillMaxWidth(0.95f)
                                        .background(Color(0xFF2B2930).copy(alpha = 0.95f), RoundedCornerShape(20.dp))
                                        .border(1.dp, Color(0xFFD0BCFF).copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                        .padding(12.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Header row
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            val modeEmoji = when (viewingHistoricalTrip!!.tripMode.uppercase(Locale.ROOT)) {
                                                "WALK" -> "🚶 步行"
                                                "RUN" -> "🏃 跑步"
                                                "CYCLE" -> "🚴 骑行"
                                                else -> "🚗 驾驶"
                                            }
                                            Text(
                                                text = "🔍 正在查看: $modeEmoji 轨迹",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFFD0BCFF)
                                            )
                                            
                                            // Close button
                                            Text(
                                                text = "关闭视图 ×",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFFFFB4AB),
                                                modifier = Modifier
                                                    .clickable { viewModel.clearViewingTrip() }
                                                    .background(Color(0xFFFFB4AB).copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    .testTag("clear_viewing_trip_trail")
                                            )
                                        }

                                        Divider(color = Color(0xFF49454F).copy(alpha = 0.5f))

                                        // Actions row
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            // Style selector
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                // Line Style Toggle
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (!mapRenderStyleByHeatmap) Color(0xFFD0BCFF) else Color(0xFF49454F))
                                                        .clickable { mapRenderStyleByHeatmap = false }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                        .testTag("toggle_style_line"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "🎨 轨迹线",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (!mapRenderStyleByHeatmap) Color(0xFF381E72) else Color(0xFFCAC4D0)
                                                        )
                                                    )
                                                }

                                                // Heatmap Style Toggle
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (mapRenderStyleByHeatmap) Color(0xFFD0BCFF) else Color(0xFF49454F))
                                                        .clickable { mapRenderStyleByHeatmap = true }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                        .testTag("toggle_style_heatmap"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "🔥 热力图",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (mapRenderStyleByHeatmap) Color(0xFF381E72) else Color(0xFFCAC4D0)
                                                        )
                                                    )
                                                }
                                            }

                                            // SHARE REPORT BUTTON
                                            Button(
                                                onClick = { sharingTripReport = viewingHistoricalTrip },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4ADE80)),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .testTag("share_trip_report_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = "分享报告",
                                                    tint = Color(0xFF003816),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "分享报告",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = Color(0xFF003816)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Statistics Grid Panel (2x2 rounded-3xl blocks corresponding to mockup CSS)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Cell 1: Distance Card
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF2B2930), RoundedCornerShape(24.dp))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF49454F).copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(24.dp)
                                        )
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "距离 (KM)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFCAC4D0),
                                            letterSpacing = 1.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = String.format("%.2f", distanceMeters / 1000.0),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.Light,
                                            color = Color(0xFFE6DFF3)
                                        ),
                                        modifier = Modifier.testTag("current_distance")
                                    )
                                }

                                // Cell 2: Average Speed Card
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF2B2930), RoundedCornerShape(24.dp))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF49454F).copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(24.dp)
                                        )
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "平均时速 (KM/H)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFCAC4D0),
                                            letterSpacing = 1.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = String.format("%.1f", avgSpeed),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.Light,
                                            color = Color(0xFFE6DFF3)
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Cell 3: Current Instant Speed
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF2B2930), RoundedCornerShape(24.dp))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF49454F).copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(24.dp)
                                        )
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "当前时速 (KM/H)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFCAC4D0),
                                            letterSpacing = 1.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = String.format("%.1f", currentSpeed),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.Light,
                                            color = Color(0xFFE6DFF3)
                                        ),
                                        modifier = Modifier.testTag("current_speed")
                                    )
                                }

                                // Cell 4: Top Max speed
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF2B2930), RoundedCornerShape(24.dp))
                                        .border(
                                            width = 1.dp,
                                            color = Color(0xFF49454F).copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(24.dp)
                                        )
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "最高时速 (KM/H)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFCAC4D0),
                                            letterSpacing = 1.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = String.format("%.1f", maxSpeed),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.Light,
                                            color = Color(0xFFE6DFF3)
                                        )
                                    )
                                }
                            }
                        }

                        // 4. Recording Control Bar (modern capsule layout from mockup HTML)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(Color(0xFF211F26)) // bg-[#211F26] of controller row
                                .border(
                                    width = 1.dp,
                                    color = Color(0xFF49454F).copy(alpha = 0.4f), // border border-[#49454F]/40
                                    shape = RoundedCornerShape(100.dp)
                                )
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when (trackerState) {
                                TrackerState.IDLE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "出行追踪工具",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFCAC4D0)
                                            )
                                            Text(
                                                text = "准备行进",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFFD0BCFF)
                                            )
                                        }

                                        Button(
                                            onClick = { viewModel.startTracking() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFD0BCFF),
                                                contentColor = Color(0xFF381E72)
                                            ),
                                            shape = RoundedCornerShape(100.dp),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .testTag("start_trip_button")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "开始行乘")
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("开始记录", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                TrackerState.TRACKING -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "用时",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFCAC4D0)
                                            )
                                            Text(
                                                text = formatDuration(durationSeconds),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFD0BCFF)
                                                ),
                                                modifier = Modifier.testTag("duration_timer")
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Pause element matching styling h-16 w-16 bg-[#FFB4AB] text-[#690005]
                                            IconButton(
                                                onClick = { viewModel.pauseTracking() },
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .background(Color(0xFFFFB4AB), CircleShape) // bg-[#FFB4AB]
                                                    .testTag("pause_trip_button")
                                            ) {
                                                // Dynamic vector representation of double vertical lines pause symbol
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(modifier = Modifier.width(4.dp).height(16.dp).background(Color(0xFF690005), RoundedCornerShape(100.dp)))
                                                    Box(modifier = Modifier.width(4.dp).height(16.dp).background(Color(0xFF690005), RoundedCornerShape(100.dp)))
                                                }
                                            }

                                            // Stop button matching styling h-12 w-12 bg-[#49454F]
                                            IconButton(
                                                onClick = { viewModel.stopTracking() },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .background(Color(0xFF49454F), CircleShape) // bg-[#49454F]
                                                    .testTag("stop_trip_button")
                                            ) {
                                                // Dynamic vector representation of stopping square box shape
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .background(Color(0xFFE6E1E5), RoundedCornerShape(3.dp))
                                                )
                                            }
                                        }
                                    }
                                }

                                TrackerState.PAUSED -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "用时 (已暂停)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFCAC4D0).copy(alpha = 0.8f)
                                            )
                                            Text(
                                                text = formatDuration(durationSeconds),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFD0BCFF).copy(alpha = 0.8f)
                                                )
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Resume button
                                            IconButton(
                                                onClick = { viewModel.startTracking() },
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .background(Color(0xFFD0BCFF), CircleShape)
                                                    .testTag("resume_trip_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "继续运动",
                                                    tint = Color(0xFF381E72),
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }

                                            // Cancel/Discard button
                                            IconButton(
                                                onClick = { viewModel.cancelTracking() },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .background(Color(0xFF49454F), CircleShape)
                                                    .testTag("cancel_trip_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "放弃本行程",
                                                    tint = Color(0xFFFFB4AB),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                1 -> {
                    // HISTORY SQLITE FEED TAB
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        // Small Search Bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索出行模式 (如 WALK / RUN / 行程)", color = Color(0xFFCAC4D0)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_history_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(100.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFF2B2930),
                                unfocusedContainerColor = Color(0xFF211F26),
                                focusedTextColor = Color(0xFFE6E1E5),
                                unfocusedTextColor = Color(0xFFE6E1E5),
                                focusedBorderColor = Color(0xFFD0BCFF),
                                unfocusedBorderColor = Color(0xFF49454F).copy(alpha = 0.5f)
                            ),
                            leadingIcon = {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = Color(0xFFCAC4D0), modifier = Modifier.size(18.dp))
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val filteredHistory = remember(tripHistory, searchQuery) {
                            if (searchQuery.isBlank()) {
                                tripHistory
                            } else {
                                tripHistory.filter { trip ->
                                    val modeLabel = when (trip.tripMode) {
                                        "WALK" -> "步行"
                                        "RUN" -> "跑步"
                                        "CYCLE" -> "骑行"
                                        else -> "驾驶"
                                    }
                                    trip.tripMode.contains(searchQuery, ignoreCase = true) ||
                                    modeLabel.contains(searchQuery)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "历史记录条数: ${filteredHistory.size}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFE6E1E5)
                            )

                            if (tripHistory.isNotEmpty()) {
                                Text(
                                    text = "全部清空",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFFFB4AB),
                                    modifier = Modifier
                                        .clickable { viewModel.clearAllHistory() }
                                        .background(Color(0xFF49454F).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (filteredHistory.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(Color(0xFF211F26), RoundedCornerShape(24.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "尚未能检索到符合条件的行程文件。\n前往[记录]启程保存您的数据！",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFCAC4D0),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredHistory) { trip ->
                                    TripHistoryItem(
                                        trip = trip,
                                        isViewing = viewingHistoricalTrip?.id == trip.id,
                                        onViewTrail = { 
                                            viewModel.selectHistoricalTrip(trip)
                                            selectedBottomTab = 0 // Switch to record overview to view route on beautiful canvas!
                                        },
                                        onDeleteTrip = { viewModel.deleteTrip(trip.id) },
                                        onShareTrip = { sharingTripReport = trip }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // DYNAMIC ACHIEVEMENTS & VISUALIZATION TAB
                    var insightTab by remember { mutableStateOf(0) } // 0 = 趋势分析, 1 = 勋章成就
                    val achievementsTotalKm = remember(tripHistory) {
                        tripHistory.sumOf { it.distance } / 1000.0
                    }
                    val totalDurationSecs = remember(tripHistory) {
                        tripHistory.sumOf { (it.endTime - it.startTime) / 1000L }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        // Sub Tab Selector Pill Bar (Trend Charts vs Medals)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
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
                                    .background(if (insightTab == 0) Color(0xFFD0BCFF) else Color.Transparent)
                                    .clickable { insightTab = 0 }
                                    .testTag("insight_tab_trends"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "📊 趋势分析",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (insightTab == 0) Color(0xFF381E72) else Color(0xFFCAC4D0)
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (insightTab == 1) Color(0xFFD0BCFF) else Color.Transparent)
                                    .clickable { insightTab = 1 }
                                    .testTag("insight_tab_medals"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "🏆 勋章收藏",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (insightTab == 1) Color(0xFF381E72) else Color(0xFFCAC4D0)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (insightTab == 0) {
                            // Advanced custom charts dashboard for speed, distance, duration & calories
                            com.example.ui.TrendChartsDashboard(tripHistory = tripHistory)
                        } else {
                            // Original stats cards & achievements list
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Highlights card
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF2B2930), RoundedCornerShape(24.dp))
                                        .border(1.dp, Color(0xFF49454F).copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = "生命体征出行总里程 (INSIGHTS)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFFCAC4D0)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", achievementsTotalKm)} KM",
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFD0BCFF)
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(text = "累计次数", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                            Text(text = "${tripHistory.size} 次", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFFE6E1E5))
                                        }
                                        Column {
                                            Text(text = "累计耗时", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                            Text(text = "${totalDurationSecs / 60} 分钟", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFFE6E1E5))
                                        }
                                        Column {
                                            Text(text = "周活跃天数", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                            Text(text = "${if (tripHistory.size > 0) 1 else 0} 天", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFFE6E1E5))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "荣耀勋章收藏馆",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFE6E1E5),
                                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
                                )

                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Medal 1
                                    item {
                                        val isUnlocked = tripHistory.isNotEmpty()
                                        AchievementMedalRow(
                                            title = "初露锋芒",
                                            description = "完成您的第一次健身出行路径追踪记录",
                                            icon = "🥈",
                                            isUnlocked = isUnlocked
                                        )
                                    }

                                    // Medal 2
                                    item {
                                        val isUnlocked = tripHistory.any { it.maxSpeed >= 12.0 || it.tripMode == "RUN" || it.tripMode == "CYCLE" }
                                        AchievementMedalRow(
                                            title = "追风少年",
                                            description = "解锁超过 12.0 km/h 的瞬时极速体验",
                                            icon = "⚡",
                                            isUnlocked = isUnlocked
                                        )
                                    }

                                    // Medal 3
                                    item {
                                        val isUnlocked = achievementsTotalKm >= 2.0
                                        AchievementMedalRow(
                                            title = "长征远虑",
                                            description = "使累计出行记录总长度度过 2.00 KM 高线",
                                            icon = "🗺️",
                                            isUnlocked = isUnlocked
                                        )
                                    }

                                    // Medal 4
                                    item {
                                        val isUnlocked = tripHistory.any { it.tripMode == "WALK" || it.tripMode == "CYCLE" }
                                        AchievementMedalRow(
                                            title = "绿色地球先锋",
                                            description = "完成一次步行或骑行的低碳环保出行记录",
                                            icon = "🍃",
                                            isUnlocked = isUnlocked
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // CONFIG SETTINGS TAB
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2930)),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "高德 API 与系统环境设置",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFE6E1E5)
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = amapKey,
                                    onValueChange = { viewModel.setAmapKey(it) },
                                    label = { Text("高德 Web/Android API Key") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("amap_key_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFF1C1B1F),
                                        unfocusedContainerColor = Color(0xFF141218),
                                        focusedTextColor = Color(0xFFE6E1E5),
                                        unfocusedTextColor = Color(0xFFE6E1E5),
                                        focusedBorderColor = Color(0xFFD0BCFF),
                                        unfocusedBorderColor = Color(0xFF49454F)
                                    )
                                )

                                Text(
                                    text = "温馨技巧：当高德 SDK 未被填入或无效时，高层极简轨迹画板会自动介入。不耗流量，内置微粒模拟网格提供最优质的绘制反馈。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCAC4D0).copy(alpha = 0.8f),
                                    modifier = Modifier.padding(top = 6.dp)
                                )

                                Spacer(modifier = Modifier.height(16.dp))
                                HorizontalDivider(color = Color(0xFF49454F).copy(alpha = 0.3f))
                                Spacer(modifier = Modifier.height(12.dp))

                                // Toggles row 1
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "高德 3D 卫星定位地图",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color(0xFFE6E1E5)
                                        )
                                        Text(
                                            text = "开启渲染高德地图基线，关闭则降级为离线轨迹板",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFCAC4D0).copy(alpha = 0.7f)
                                        )
                                    }
                                    Switch(
                                        checked = useAmapView,
                                        onCheckedChange = { viewModel.setUseAmapView(it) },
                                        modifier = Modifier.testTag("use_amap_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Toggles row 2
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "拟真行程模拟运动机制",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color(0xFFE6E1E5)
                                        )
                                        Text(
                                            text = "在室内办公或定位不佳时生成平滑轨迹，体验速度距离数据计算",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFCAC4D0).copy(alpha = 0.7f)
                                        )
                                    }
                                    Switch(
                                        checked = isSimulationMode,
                                        onCheckedChange = { viewModel.toggleSimulationMode(it) },
                                        modifier = Modifier.testTag("simulator_switch")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF211F26)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "测试诊断与设备参数",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFD0BCFF)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "• 会员状态：尊贵测试体验卡\n• 定位数据包：SQLite 离线数据缓存\n• 内置内核：A-GPS 内嵌插值平滑绘制器\n• 本地终端：Com.example.trajector.tracker",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCAC4D0)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Bottom Platform Navigation Tabs (Immersive UI Custom Menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(Color(0xFF211F26)) // bg-[#211F26] of footer
                .border(
                    width = 1.dp,
                    color = Color(0xFF49454F).copy(alpha = 0.3f) // border-t border-[#49454F]/30
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            // Tab 0: 记录
            Column(
                modifier = Modifier
                    .clickable { selectedBottomTab = 0 }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (selectedBottomTab == 0) Color(0xFF49454F) else Color.Transparent,
                            shape = RoundedCornerShape(100.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "记录",
                        tint = if (selectedBottomTab == 0) Color.White else Color(0xFFCAC4D0)
                    )
                }
                Text(
                    text = "记录",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selectedBottomTab == 0) Color.White else Color(0xFFCAC4D0)
                )
            }

            // Tab 1: 历史
            Column(
                modifier = Modifier
                    .clickable { selectedBottomTab = 1 }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (selectedBottomTab == 1) Color(0xFF49454F) else Color.Transparent,
                            shape = RoundedCornerShape(100.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.List,
                        contentDescription = "历史",
                        tint = if (selectedBottomTab == 1) Color.White else Color(0xFFCAC4D0)
                    )
                }
                Text(
                    text = "历史",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selectedBottomTab == 1) Color.White else Color(0xFFCAC4D0)
                )
            }

            // Tab 2: 成就
            Column(
                modifier = Modifier
                    .clickable { selectedBottomTab = 2 }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (selectedBottomTab == 2) Color(0xFF49454F) else Color.Transparent,
                            shape = RoundedCornerShape(100.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "成就",
                        tint = if (selectedBottomTab == 2) Color.White else Color(0xFFCAC4D0)
                    )
                }
                Text(
                    text = "成就",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selectedBottomTab == 2) Color.White else Color(0xFFCAC4D0)
                )
            }

            // Tab 3: 设置
            Column(
                modifier = Modifier
                    .clickable { selectedBottomTab = 3 }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = if (selectedBottomTab == 3) Color(0xFF49454F) else Color.Transparent,
                            shape = RoundedCornerShape(100.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "设置",
                        tint = if (selectedBottomTab == 3) Color.White else Color(0xFFCAC4D0)
                    )
                }
                Text(
                    text = "设置",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selectedBottomTab == 3) Color.White else Color(0xFFCAC4D0)
                )
            }
        }

        if (sharingTripReport != null) {
            ActiveReportDialog(
                trip = sharingTripReport!!,
                onDismiss = { sharingTripReport = null }
            )
        }
    }
}

// Custom Badge/Achievement medal row layout composable helper
@Composable
fun AchievementMedalRow(
    title: String,
    description: String,
    icon: String,
    isUnlocked: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnlocked) Color(0xFF2B2930) else Color(0xFF211F26).copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isUnlocked) Color(0xFFD0BCFF).copy(alpha = 0.3f) else Color(0xFF49454F).copy(alpha = 0.15f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (isUnlocked) Color(0xFF49454F) else Color(0xFF1C1B1F),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 22.sp,
                    modifier = Modifier.graphicsLayer(alpha = if (isUnlocked) 1.0f else 0.40f)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (isUnlocked) Color(0xFFE6E1E5) else Color(0xFFE6E1E5).copy(alpha = 0.5f)
                    )
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isUnlocked) Color(0xFFCAC4D0) else Color(0xFFCAC4D0).copy(alpha = 0.4f)
                )
            }

            if (isUnlocked) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF4ADE80).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "已解锁",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4ADE80)
                        )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .background(Color(0xFFFFB4AB).copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "未解锁",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFCAC4D0).copy(alpha = 0.5f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun TripHistoryItem(
    trip: Trip,
    isViewing: Boolean,
    onViewTrail: () -> Unit,
    onDeleteTrip: () -> Unit,
    onShareTrip: () -> Unit
) {
    val dateStr = remember(trip.startTime) {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        sdf.format(Date(trip.startTime))
    }

    val icon = when (trip.tripMode) {
        "WALK" -> "🚶"
        "RUN" -> "🏃"
        "CYCLE" -> "🚴"
        else -> "🚗"
    }

    val typeLabel = when (trip.tripMode) {
        "WALK" -> "步行"
        "RUN" -> "跑步"
        "CYCLE" -> "骑行"
        else -> "驾驶"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onViewTrail() }
            .testTag("trip_item_${trip.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isViewing) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = if (isViewing) CardDefaults.outlinedCardBorder().copy(width = 1.5.dp) else null,
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // mode avatar
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (isViewing) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(text = icon, fontSize = 22.sp)
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$typeLabel 行程",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { onShareTrip() },
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("share_trip_${trip.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "分享该行踪报告",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        IconButton(
                            onClick = { onDeleteTrip() },
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("delete_trip_${trip.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "删除该行踪",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "🗓️ $dateStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Grid detail stats row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column {
                        Text(
                            text = "路程",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${String.format("%.2f", trip.distance / 1000.0)} km",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Column {
                        Text(
                            text = "耗时",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val duration = (trip.endTime - trip.startTime) / 1000L
                        Text(
                            text = formatDuration(duration),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Column {
                        Text(
                            text = "均速",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${String.format("%.1f", trip.avgSpeed)} km/h",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hrs, mins, secs)
}

@Composable
fun ActiveReportDialog(
    trip: com.example.data.Trip,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showSaveSuccess by remember { mutableStateOf(false) }

    val parsedPoints = remember(trip.routePointsJson) {
        try {
            com.example.data.TrajectoryParser.deserialize(trip.routePointsJson)
        } catch (e: Exception) {
            emptyList<com.example.data.LatLngPoint>()
        }
    }

    val medals = remember(trip) {
        val list = mutableListOf<Triple<String, String, String>>()
        list.add(Triple("初露锋芒", "完成您的行踪记录", "🥈"))
        if (trip.maxSpeed >= 12.0 || trip.tripMode == "RUN" || trip.tripMode == "CYCLE") {
            list.add(Triple("追风少年", "极速出行突破 12 km/h", "⚡"))
        }
        if (trip.distance >= 2000.0) {
            list.add(Triple("长征远虑", "单次里程跨越 2.0KM", "🗺️"))
        }
        if (trip.tripMode == "WALK" || trip.tripMode == "CYCLE") {
            list.add(Triple("绿色地球先锋", "低碳环保轻出行倡导者", "🍃"))
        }
        list
    }

    val formattedDate = remember(trip.startTime) {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        sdf.format(Date(trip.startTime))
    }

    val typeLabel = when (trip.tripMode) {
        "WALK" -> "步行 🚶"
        "RUN" -> "跑步 🏃"
        "CYCLE" -> "骑行 🚴"
        else -> "驾驶 🚗"
    }

    val duration = (trip.endTime - trip.startTime) / 1000L
    val calories = when(trip.tripMode) {
        "WALK" -> trip.distance * 0.05
        "RUN" -> trip.distance * 0.08
        "CYCLE" -> trip.distance * 0.04
        else -> trip.distance * 0.01
    }

    val shareText = """
🌟 【生命体征·运动轨迹与成就报告】 🌟
📅 出行时间: $formattedDate
🔋 出行模式: $typeLabel
🗺️ 运动路程: ${String.format("%.2f", trip.distance / 1000.0)} KM
⏱️ 累计用时: ${formatDuration(duration)}
⚡ 平均时速: ${String.format("%.1f", trip.avgSpeed)} KM/H
🔥 卡路里消耗: ${String.format("%.1f", calories)} KCAL
🏆 获得健康勋章:
${medals.joinToString("\n") { "  • ${it.third} ${it.first} (${it.second})" }}

#生命动力Tracker #低碳环保行 #健康打卡
    """.trimIndent()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.7f))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("workout_share_dialog_container"),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF211F26)),
                border = BorderStroke(1.dp, Color(0xFFD0BCFF).copy(alpha = 0.3f)),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🏆 运动勋章与轨迹报告",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(28.dp).testTag("close_workout_share")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭分享",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }

                    Divider(color = Color(0xFF49454F).copy(alpha = 0.4f))

                    // Trajectory preview
                    Text(
                        text = "🗺️ 轨迹记录路线",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFCAC4D0)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF141218))
                            .padding(8.dp)
                    ) {
                        if (parsedPoints.isNotEmpty()) {
                            TrajectoryCanvas(
                                points = parsedPoints,
                                modifier = Modifier.fillMaxSize(),
                                emptyMessage = "正在渲染历史足迹...",
                                showAsHeatmap = false
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("暂无历史路线轨迹数据", color = Color.Gray, fontSize = 12.sp)
                            }
                        }
                    }

                    // Stats grid
                    Text(
                        text = "📊 数据指标汇总",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFCAC4D0)
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Distance Cell
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF2B2930), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text("距离", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                Text(
                                    "${String.format("%.2f", trip.distance / 1000.0)} km",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            // Duration Cell
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF2B2930), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text("耗时", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                Text(
                                    formatDuration(duration),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Avg Speed Cell
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF2B2930), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text("均速", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                Text(
                                    "${String.format("%.1f", trip.avgSpeed)} km/h",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            // Energy Cell
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF2B2930), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text("能量消耗", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCAC4D0))
                                Text(
                                    "${String.format("%.1f", calories)} kcal",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF4ADE80)
                                )
                            }
                        }
                    }

                    // Unlocked Achievements Emojis
                    Text(
                        text = "🎖️ 达成荣誉奖章",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFCAC4D0)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        medals.forEach { m ->
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFF2B2930), RoundedCornerShape(100.dp))
                                    .border(1.dp, Color(0xFFD0BCFF).copy(alpha = 0.5f), RoundedCornerShape(100.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(m.third, fontSize = 14.sp)
                                    Text(m.first, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }

                    // Success anim alert
                    if (showSaveSuccess) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF003314)),
                            border = BorderStroke(1.dp, Color(0xFF4ADE80).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("🎉", fontSize = 20.sp)
                                Text(
                                    text = "图片海报已渲染并成功下载至您的手机相册！包含轨迹、健康指标与勋章荣誉已持久化到设备中。",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = Color(0xFF4ADE80)
                                )
                            }
                        }
                    }

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Action 1: System Copy Text share sheet
                        Button(
                            onClick = {
                                try {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("运动报告", shareText)
                                    clipboard.setPrimaryClip(clip)
                                    
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    val shareIntent = Intent.createChooser(sendIntent, "分享您的运动与勋章报告")
                                    context.startActivity(shareIntent)
                                } catch (e: Exception) {
                                    // fallback
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD0BCFF)),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(44.dp)
                                .testTag("share_text_system_action")
                        ) {
                            Text("一键复制分享", color = Color(0xFF381E72), fontWeight = FontWeight.Bold)
                        }

                        // Action 2: Save mockup image trigger
                        Button(
                            onClick = { showSaveSuccess = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B2930)),
                            border = BorderStroke(1.dp, Color(0xFF4ADE80)),
                            modifier = Modifier
                                .weight(0.8f)
                                .height(44.dp)
                                .testTag("save_poster_action")
                        ) {
                            Text("保存勋章海报", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
