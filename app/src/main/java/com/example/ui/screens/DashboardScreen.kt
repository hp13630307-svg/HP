package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.content.Intent
import android.location.Location
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.database.SurveyPoint
import com.example.data.location.GnssInfo
import com.example.data.ntrip.NtripState
import com.example.ui.theme.*
import com.example.ui.viewmodel.SurveyViewModel
import com.example.ui.viewmodel.AveragingState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: SurveyViewModel = viewModel(),
    onOpenShamimPortal: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) }

    val lastLoc by viewModel.lastLocation.collectAsStateWithLifecycle()
    val gnssInfo by viewModel.gnssInfo.collectAsStateWithLifecycle()
    val savedPoints by viewModel.savedPoints.collectAsStateWithLifecycle()
    val ntripState by viewModel.ntripClient.state.collectAsStateWithLifecycle()
    val ntripSolutionType by viewModel.ntripClient.solutionType.collectAsStateWithLifecycle()
    val averagingState by viewModel.averagingState.collectAsStateWithLifecycle()
    val stakeoutTarget by viewModel.stakeoutTarget.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shamim Rover RTK",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Shamim Status Badges
                            val statusText = when (ntripState) {
                                is NtripState.Disconnected -> "دیسکانکت"
                                is NtripState.Connecting -> "اتصال..."
                                is NtripState.Authenticating -> "احراز..."
                                is NtripState.Connected -> "متصل"
                                is NtripState.SimulatedStream -> "شبیه‌ساز فعال"
                                is NtripState.Error -> "خطا"
                            }
                            val statusColor = when (ntripState) {
                                is NtripState.Connected, is NtripState.SimulatedStream -> StatusFixedColor
                                is NtripState.Connecting, is NtripState.Authenticating -> StatusFloatColor
                                else -> StatusSingleColor
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = statusColor),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text(
                                    text = statusText,
                                    fontSize = 11.sp,
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Satellite, contentDescription = "GNSS") },
                    label = { Text("سیگنال GNSS") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Save, contentDescription = "Survey") },
                    label = { Text("برداشت نقشه") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.CellTower, contentDescription = "Shamim") },
                    label = { Text("اتصال شمیم") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Map, contentDescription = "CAD") },
                    label = { Text("نقشه CAD") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Horizontal Overview Status Card
            LocationSummaryBanner(lastLoc = lastLoc, gnssInfo = gnssInfo, ntripSolution = ntripSolutionType)

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn() togetherWith fadeOut()
                },
                label = "tab_navigation"
            ) { tab ->
                when (tab) {
                    0 -> GnssSignalsTab(gnssInfo = gnssInfo)
                    1 -> SurveyTab(
                        viewModel = viewModel,
                        lastLoc = lastLoc,
                        gnssInfo = gnssInfo,
                        averagingState = averagingState,
                        savedPoints = savedPoints
                    )
                    2 -> ShamimNtripTab(
                        viewModel = viewModel,
                        ntripState = ntripState,
                        onOpenPortal = onOpenShamimPortal
                    )
                    3 -> CadPlotterTab(
                        viewModel = viewModel,
                        savedPoints = savedPoints,
                        currentLoc = lastLoc,
                        stakeoutTarget = stakeoutTarget
                    )
                }
            }
        }
    }
}

// Global Banner: Displays precise Coordinates and live satellite count
@Composable
fun LocationSummaryBanner(
    lastLoc: Location?,
    gnssInfo: GnssInfo,
    ntripSolution: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Precise Frequencies Display
                Text(
                    text = if (gnssInfo.activeBands.isEmpty()) "باندها: L1 - L2" else "باند فعال: ${gnssInfo.activeBands.joinToString(", ")}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "وضعیت حل: $ntripSolution",
                    fontSize = 12.sp,
                    color = if (ntripSolution.contains("Fixed")) StatusFixedColor else StatusFloatColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f))
            Spacer(modifier = Modifier.height(6.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CoordinateLabel(title = "latitude_y", label = "عرض جغرافیایی (Y)", value = String.format(Locale.US, "%.8f°", lastLoc?.latitude ?: 35.69439))
                    CoordinateLabel(title = "longitude_x", label = "طول جغرافیایی (X)", value = String.format(Locale.US, "%.8f°", lastLoc?.longitude ?: 51.38902))
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    CoordinateLabel(title = "altitude_z", label = "ارتفاع بیضوی (H)", value = "${String.format(Locale.US, "%.3f", lastLoc?.altitude ?: 1205.34)} m", alignEnd = true)
                    CoordinateLabel(title = "accuracy_3d", label = "خطای سه بعدی HRMS", value = "H: ${String.format(Locale.US, "%.2f", gnssInfo.hRms)}m | V: ${String.format(Locale.US, "%.2f", gnssInfo.vRms)}m", alignEnd = true)
                }
            }
        }
    }
}

@Composable
fun CoordinateLabel(title: String, label: String, value: String, alignEnd: Boolean = false) {
    Column(
        modifier = Modifier.padding(vertical = 2.dp),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag(title)
        )
    }
}

// Tab 0: Displays GNSS detail analysis (SVs in view, multi frequencies analysis)
@Composable
fun GnssSignalsTab(gnssInfo: GnssInfo) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        item {
            // General Stats
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "تفکیک وضعیت ماهواره‌های ردیابی شده (سه فرکانسه)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Text(
                        text = "فرکانس‌های دریافت شده: GPS L1/L2/L5 | GLONASS G1/G2 | Galileo E1/E5/E6 | Beidou B1/B2/B3",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        SatelliteSectorCard(label = "GPS (L1/C, L2C, L5)", count = gnssInfo.gpsSatsCount, color = Color(0xFF1565C0))
                        SatelliteSectorCard(label = "GLONASS (G1, G2)", count = gnssInfo.glonassSatsCount, color = Color(0xFFC62828))
                        SatelliteSectorCard(label = "GALILEO (E1, E5a/b)", count = gnssInfo.galileoSatsCount, color = Color(0xFF2E7D32))
                        SatelliteSectorCard(label = "BEIDOU (B1, B2e, B3)", count = gnssInfo.beidouSatsCount, color = Color(0xFFEF6C00))
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "مجموع ماهواره‌های در حال رصد: ${gnssInfo.satellitesInView}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(text = "ماهواره‌های دخیل در محاسبات (Fix): ${gnssInfo.satellitesInUse}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusFixedColor)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "DOP افقی: ${String.format("%.2f", gnssInfo.hdop)} (HDOP)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text(text = "DOP عمودی: ${String.format("%.2f", gnssInfo.vdop)} (VDOP)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                text = "جزییات سیگنالینگ ماهواره‌ها (SNR در برابر فرکانس)",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                textAlign = TextAlign.Right
            )
        }

        // List individual satellites
        if (gnssInfo.satellitesList.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Satellite, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("در حال جستجوی ماهواره ردیاب...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        } else {
            items(gnssInfo.satellitesList) { sat ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (sat.usedInFix) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SVID ${sat.svid}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(62.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            
                            val systemColor = when (sat.constellation) {
                                "GPS" -> Color(0xFF1565C0)
                                "GLONASS" -> Color(0xFFC62828)
                                "GALILEO" -> Color(0xFF2E7D32)
                                "BEIDOU" -> Color(0xFFEF6C00)
                                else -> Color.Gray
                            }
                            Text(
                                text = sat.constellation,
                                color = systemColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(systemColor.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Display Bands (L1 / L2 / L5)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val bandBg = when (sat.frequencyBand) {
                                "L1", "G1", "E1", "B1" -> Color(0xFFD4E157)
                                "L2", "G2", "B3" -> Color(0xFFFFB74D)
                                "L5", "E5", "B2" -> Color(0xFF4DB6AC)
                                else -> Color.LightGray
                            }
                            Text(
                                text = sat.frequencyBand,
                                color = Color.Black,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(bandBg, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "SNR: ${sat.cn0.toInt()} dB-Hz",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "${sat.elevation.toInt()}° / ${sat.azimuth.toInt()}°",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    fontFamily = FontFamily.Monospace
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
fun SatelliteSectorCard(label: String, count: Int, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.padding(2.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = color)
            Text(text = "$count sv", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color, fontFamily = FontFamily.Monospace)
        }
    }
}

// Tab 1: Survey and Point average computation screen
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveyTab(
    viewModel: SurveyViewModel,
    lastLoc: Location?,
    gnssInfo: GnssInfo,
    averagingState: AveragingState,
    savedPoints: List<SurveyPoint>
) {
    val context = LocalContext.current
    var ptName by remember { mutableStateOf("") }
    var ptCode by remember { mutableStateOf("") }
    var epochsSelect by remember { mutableStateOf(10) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "برداشت نقطه با متد متوسط‌گیری فرکانس",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = ptName,
                        onValueChange = { ptName = it },
                        label = { Text("نام نقطه (e.g. PT01)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pt_name_input"),
                        singleLine = true,
                        trailingIcon = { Icon(Icons.Default.Add, contentDescription = null) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = ptCode,
                        onValueChange = { ptCode = it },
                        label = { Text("کد توصیفی (e.g. boundary, FNC, Tre)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pt_code_input"),
                        singleLine = true,
                        trailingIcon = { Icon(Icons.Default.Label, contentDescription = null) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "تعداد اپک قرائت ثانیه‌ای (Epochs)",
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(5, 10, 30, 60).forEach { epochOption ->
                            FilterChip(
                                selected = epochsSelect == epochOption,
                                onClick = { epochsSelect = epochOption },
                                label = { Text("$epochOption اپک") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    // Averaging progress bar or action
                    if (averagingState.isAveraging) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "در حال متوسط‌گیری محاسباتی: اپک ${averagingState.currentEpoch} از ${averagingState.totalEpochsNeeded}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = averagingState.currentEpoch.toFloat() / averagingState.totalEpochsNeeded,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.cancelAveraging() },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("لغو قرائت")
                            }
                        }
                    } else {
                        // Action buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.startLocationAveraging(epochsSelect)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("start_averaging_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("شروع متوسط‌گیری")
                            }

                            Button(
                                onClick = {
                                    viewModel.savePoint(ptName, ptCode, isAveragingResult = false)
                                    Toast.makeText(context, "نقطه با موفقیت ذخیره شد.", Toast.LENGTH_SHORT).show()
                                    ptName = ""
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_point_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ثبت آنی نقطه")
                            }
                        }
                    }

                    // Save averaged point prompt when ready
                    if (!averagingState.isAveraging && averagingState.averageLocation != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = StatusFixedColor.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "قرائت متوسط تمام شد! مختصات در $epochsSelect اپک فیکس شد.",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "میانگین نهایی:\nLat: ${String.format("%.8f", averagingState.averageLocation!!.latitude)}\nLon: ${String.format("%.8f", averagingState.averageLocation!!.longitude)}",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        viewModel.savePoint(ptName, ptCode, isAveragingResult = true)
                                        Toast.makeText(context, "نقطه میانگین‌گیری شده ثبت شد.", Toast.LENGTH_SHORT).show()
                                        ptName = ""
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ذخیره در دیتابیس پروژه")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "لیست نقاط برداشتی پروژه جاری (${savedPoints.size} نقطه)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                textAlign = TextAlign.Right
            )
        }

        if (savedPoints.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("تاکنون نقطه‌ای مپینگ نشده است.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        } else {
            items(savedPoints) { pt ->
                PointListItem(
                    point = pt,
                    onDelete = { viewModel.deletePoint(pt) },
                    onStake = { viewModel.setStakeoutTarget(pt) },
                    viewModel = viewModel
                )
            }
            
            item {
                Spacer(modifier = Modifier.height(12.dp))
                // Clean button
                Button(
                    onClick = { viewModel.clearAllPoints() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حذف کل نقاط پروژه جاری")
                }
            }
        }
    }
}

@Composable
fun PointListItem(
    point: SurveyPoint,
    onDelete: () -> Unit,
    onStake: () -> Unit,
    viewModel: SurveyViewModel
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = point.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "کد: ${point.code}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Stake Button
                    IconButton(
                        onClick = {
                            onStake()
                            Toast.makeText(context, "${point.name} جهت پیاده‌سازی (Stakeout) انتخاب شد.", Toast.LENGTH_SHORT).show()
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = "پیاده سازی")
                    }
                    
                    // Share individual CSV Point details
                    IconButton(
                        onClick = {
                            val detailText = "Name: ${point.name}\nCode: ${point.code}\nLat: ${point.latitude}\nLon: ${point.longitude}\nAlt: ${point.altitude}\nQuality: ${point.shamimStatusAtTime}"
                            val intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, detailText)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(intent, "ارسال مختصات نقطه"))
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "اشتراک گزاری")
                    }

                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = viewModel.convertToUtm(point.latitude, point.longitude),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "H: ${String.format(Locale.US, "%.3f", point.altitude)}m",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "سنس یا دقت: H: ${String.format(Locale.US, "%.2f", point.accuracyHorizontal)}m | Svid:${point.satellitesInUse}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

// Tab 2: Shamim Settings & Socket connection log console
@Composable
fun ShamimNtripTab(
    viewModel: SurveyViewModel,
    ntripState: NtripState,
    onOpenPortal: () -> Unit
) {
    val context = LocalContext.current
    val host by viewModel.casterHost.collectAsStateWithLifecycle()
    val port by viewModel.casterPort.collectAsStateWithLifecycle()
    val username by viewModel.username.collectAsStateWithLifecycle()
    val password by viewModel.password.collectAsStateWithLifecycle()
    val mountpoint by viewModel.mountpoint.collectAsStateWithLifecycle()
    val simulatedGps by viewModel.simulatedGps.collectAsStateWithLifecycle()

    val terminalLogs by viewModel.ntripClient.logs.collectAsStateWithLifecycle()
    val bytesCount by viewModel.ntripClient.bytesReceived.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "پیکربندی کلاینت NTRIP سامانه شمیم",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { viewModel.updateCasterHost(it) },
                            label = { Text("Caster IP / Host") },
                            modifier = Modifier
                                .weight(2f)
                                .testTag("ntrip_host_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { viewModel.updateCasterPort(it) },
                            label = { Text("Port") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ntrip_port_input"),
                            singleLine = true
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = username,
                        onValueChange = { viewModel.updateUsername(it) },
                        label = { Text("نام کاربری سامانه شمیم") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ntrip_user_input"),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { viewModel.updatePassword(it) },
                        label = { Text("رمز عبور شمیم (Password)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ntrip_pass_input"),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = mountpoint,
                        onValueChange = { viewModel.updateMountpoint(it) },
                        label = { Text("Mountpoint مرجع") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Option for Simulated GPS vs Real IP Server
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "حالت شبیه‌سازی RTK (تست آفلاین)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = simulatedGps,
                            onCheckedChange = { viewModel.toggleSimulation(it) },
                            modifier = Modifier.testTag("mock_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    // Start/Stop buttons
                    if (ntripState is NtripState.Connected || ntripState is NtripState.SimulatedStream) {
                        Button(
                            onClick = { viewModel.disconnectFromShamim() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("قطع جریان تصحیحات شمیم")
                        }
                    } else {
                        Button(
                            onClick = {
                                viewModel.connectToShamim()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("connect_shamim_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.CloudQueue, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("اتصال به شبکه شمیم (Caster Connect)")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            
            // Shamim Web Quick Actions Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "بارگذاری فایل‌های استاتیک در سایت شمیم",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = onOpenPortal,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("ادمین پنل شمیم", fontSize = 11.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Live Connection terminal logs
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "کنسول دیتا و اطلاعات سوکت شمیم",
                            color = Color.Green,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { viewModel.ntripClient.clearLogs() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Clear logs", tint = Color.Green, modifier = Modifier.size(16.dp))
                        }
                    }
                    Divider(color = Color.DarkGray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "حجم کل دریافتی RTCM: ${bytesCount}B (~${String.format("%.2f", bytesCount / 1024.0)} KB)",
                        color = Color.Yellow,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (terminalLogs.isEmpty()) {
                            item {
                                Text(
                                    text = "> منتظر فرکانس ورودی کلاینت...",
                                    color = Color.LightGray,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                            }
                        } else {
                            items(terminalLogs) { logLine ->
                                Text(
                                    text = logLine,
                                    color = if (logLine.contains("خطا") || logLine.contains("Error")) Color.Red else Color.Green,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Tab 3: Interactive Visual CAD Map, Plotter & Export points utility
@Composable
fun CadPlotterTab(
    viewModel: SurveyViewModel,
    savedPoints: List<SurveyPoint>,
    currentLoc: Location?,
    stakeoutTarget: SurveyPoint?
) {
    val context = LocalContext.current
    var panX by remember { mutableStateOf(0f) }
    var panY by remember { mutableStateOf(0f) }
    var zoomScale by remember { mutableStateOf(1f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Point Exports buttons
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "خروجی مختصات پروژه (CAD / GIS / Shamim Portal)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    exportButton(
                        text = "خروجی AutoCAD (DXF)",
                        color = Color(0xFFE64A19),
                        weight = 1f,
                        onClick = {
                            val path = viewModel.exportPoints(context, "DXF")
                            shareExportedFile(context, path, "dxf")
                        }
                    )
                    exportButton(
                        text = "گوگل ارث (KML)",
                        color = Color(0xFF1976D2),
                        weight = 1f,
                        onClick = {
                            val path = viewModel.exportPoints(context, "KML")
                            shareExportedFile(context, path, "kml")
                        }
                    )
                    exportButton(
                        text = "جدول اکسل (CSV)",
                        color = Color(0xFF2E7D32),
                        weight = 1f,
                        onClick = {
                            val path = viewModel.exportPoints(context, "CSV")
                            shareExportedFile(context, path, "csv")
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        // Interconnected Stake-out Target Panel
        stakeoutTarget?.let { target ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "پیاده‌سازی قطعه: ${target.name} (${target.code})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        // Calculate live bearing and distance
                        val distance = currentLoc?.let {
                            val res = FloatArray(1)
                            Location.distanceBetween(it.latitude, it.longitude, target.latitude, target.longitude, res)
                            res[0]
                        } ?: 12.3f

                        val bearing = currentLoc?.let {
                            val locTarget = Location("target").apply {
                                latitude = target.latitude
                                longitude = target.longitude
                            }
                            it.bearingTo(locTarget)
                        } ?: 45.0f

                        Text(
                            text = "مسافت تا هدف: ${String.format("%.2f", distance)} متر | بیرینگ: ${String.format("%.1f", bearing)}°",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(onClick = { viewModel.setStakeoutTarget(null) }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear Target")
                    }
                }
            }
        }

        // CAD Grid Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1E272C))
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        zoomScale = (zoomScale * zoom).coerceIn(0.2f, 8.0f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2 + panX, size.height / 2 + panY)
                val baseGridSize = 64f * zoomScale

                // 1. Draw Grid Lines representing UTM/Cartesian bounds
                val horizontalGridCount = (size.height / baseGridSize).toInt() + 2
                val verticalGridCount = (size.width / baseGridSize).toInt() + 2

                for (i in -horizontalGridCount..horizontalGridCount) {
                    val y = center.y + i * baseGridSize
                    drawLine(
                        color = GridGrey,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }

                for (j in -verticalGridCount..verticalGridCount) {
                    val x = center.x + j * baseGridSize
                    drawLine(
                        color = GridGrey,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }

                // Centred cross lines
                drawLine(
                    color = Color.White.copy(alpha = 0.25f),
                    start = Offset(0f, center.y),
                    end = Offset(size.width, center.y),
                    strokeWidth = 2f
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.25f),
                    start = Offset(center.x, 0f),
                    end = Offset(center.x, size.height),
                    strokeWidth = 2f
                )

                // Scale reference projection values: standard Teheran (lat 35.69, lon 51.38)
                val refLon = currentLoc?.longitude ?: 51.38902
                val refLat = currentLoc?.latitude ?: 35.69439

                fun gpsToCanvasOffset(lat: Double, lon: Double): Offset {
                    // Approximate lat/lon difference to custom isometric scale multiplier
                    val scaleFactor = 400000f * zoomScale
                    val dx = (lon - refLon) * scaleFactor
                    val dy = (lat - refLat) * scaleFactor * -1.0f // Latitude grows upward, canvas Y grows downward
                    return Offset(center.x + dx.toFloat(), center.y + dy.toFloat())
                }

                // 2. Draw Walk Path connecting survey steps
                if (savedPoints.size >= 2) {
                    val path = Path()
                    val p1 = gpsToCanvasOffset(savedPoints.first().latitude, savedPoints.first().longitude)
                    path.moveTo(p1.x, p1.y)
                    for (k in 1 until savedPoints.size) {
                        val pt = gpsToCanvasOffset(savedPoints[k].latitude, savedPoints[k].longitude)
                        path.lineTo(pt.x, pt.y)
                    }
                    drawPath(
                        path = path,
                        color = StatusFixedColor.copy(alpha = 0.4f),
                        style = Stroke(width = 3f)
                    )
                }

                // 3. Draw Saved Survey Points Nodes
                savedPoints.forEach { pt ->
                    val pos = gpsToCanvasOffset(pt.latitude, pt.longitude)
                    // Draw outer dot halo
                    drawCircle(
                        color = if (pt == stakeoutTarget) Color.Red else SurveyPrimary,
                        radius = 8f * zoomScale,
                        center = pos,
                        alpha = 0.6f
                    )
                    // Center core node
                    drawCircle(
                        color = Color.White,
                        radius = 3f * zoomScale,
                        center = pos
                    )
                }

                // 4. Draw Current Precision Position
                val curPos = gpsToCanvasOffset(refLat, refLon)
                drawCircle(
                    color = Color(0xFF00B0FF),
                    radius = 20f * zoomScale,
                    center = curPos,
                    alpha = 0.25f,
                    style = Stroke(width = 2f)
                )
                drawCircle(
                    color = Color(0xFF00B0FF),
                    radius = 6f,
                    center = curPos
                )
            }

            // Top-left Canvas Reset button
            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .align(Alignment.TopStart)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable {
                        panX = 0f
                        panY = 0f
                        zoomScale = 1f
                    }
                    .padding(8.dp)
            ) {
                Text("شروع مجدد دید (Reset)", color = Color.White, fontSize = 10.sp)
            }

            // Interactive HUD coordinates compass for the surveyor
            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .align(Alignment.BottomEnd)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Column {
                    Text("مقیاس زوم: ${String.format("%.1f", zoomScale)}x", color = Color.White, fontSize = 10.sp)
                    Text("تعداد نقطه نود: ${savedPoints.size}", color = Color.White, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun RowScope.exportButton(text: String, color: Color, weight: Float, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color),
        modifier = Modifier.weight(weight),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Text(text, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

// Share logic securely using android file chooser
fun shareExportedFile(context: Context, filePath: String, extension: String) {
    if (filePath.startsWith("Error")) {
        Toast.makeText(context, "خطا در ساخت فایل: $filePath", Toast.LENGTH_LONG).show()
        return
    }
    
    val file = File(filePath)
    if (!file.exists()) {
        Toast.makeText(context, "فایل خروجی یافت نشد.", Toast.LENGTH_SHORT).show()
        return
    }

    try {
        // Safe authority matching applicationID for FileProvider
        val authority = "${context.packageName}.fileprovider"
        val fileUri = FileProvider.getUriForFile(context, authority, file)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = when (extension) {
                "dxf" -> "application/dxf"
                "kml" -> "application/vnd.google-earth.kml+xml"
                else -> "text/csv"
            }
            putExtra(Intent.EXTRA_STREAM, fileUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        
        context.startActivity(Intent.createChooser(intent, "ارسال فایل خروجی نقشه"))
    } catch (e: Exception) {
        Toast.makeText(context, "سیستم نتوانست فایل را ارسال کند: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
