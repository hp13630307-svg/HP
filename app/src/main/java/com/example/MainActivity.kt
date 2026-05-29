package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SurveyPrimary
import com.example.ui.viewmodel.SurveyViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SurveyViewModel by viewModels()

    private val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private val permissionsGrantedState = mutableStateOf(false)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = results[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineGranted || coarseGranted) {
            permissionsGrantedState.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Sync initial permissions state
        permissionsGrantedState.value = hasLocationPermissions()

        setContent {
            MyApplicationTheme {
                val hasPermission by permissionsGrantedState

                if (hasPermission) {
                    DashboardScreen(
                        viewModel = viewModel,
                        onOpenShamimPortal = {
                            openShamimWebPortal()
                        }
                    )
                } else {
                    PermissionRequestView(
                        onRequest = {
                            requestPermissionLauncher.launch(locationPermissions)
                        },
                        onOpenSettings = {
                            openAppSettings()
                        }
                    )
                }
            }
        }
    }

    private fun hasLocationPermissions(): Boolean {
        return locationPermissions.all { perm ->
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun openAppSettings() {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            startActivity(this)
        }
    }

    private fun openShamimWebPortal() {
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shamim.ssaa.ir"))
        startActivity(browserIntent)
    }
}

@Composable
fun PermissionRequestView(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF121212))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E272C)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = SurveyPrimary,
                        modifier = Modifier
                            .size(72.dp)
                            .padding(bottom = 16.dp)
                    )

                    Text(
                        text = "دسترسی به موقعیت مکانی دقیق (RTK)",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "سامانه مانیتورینگ شمیم برای محاسبه باگ‌های فرکانسی اتمسفر و ارتقای موقعیت‌یابی به دقت سانتی‌متری، نیاز مبرم به موقعیت‌یاب دقیق (GPS سه فرکانسه) دارد.",
                        color = Color.LightGray,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = onRequest,
                        colors = ButtonDefaults.buttonColors(containerColor = SurveyPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("اعطای دسترسی موقعیت‌یابی", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(onClick = onOpenSettings) {
                        Text("تنظیمات سیستم اندروید", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
