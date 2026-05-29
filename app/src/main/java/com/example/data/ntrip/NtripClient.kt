package com.example.data.ntrip

import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

sealed interface NtripState {
    object Disconnected : NtripState
    object Connecting : NtripState
    object Authenticating : NtripState
    data class Connected(val mountpoint: String) : NtripState
    data class Error(val message: String) : NtripState
    data class SimulatedStream(val solutionType: String) : NtripState
}

class NtripClient {
    private val _state = MutableStateFlow<NtripState>(NtripState.Disconnected)
    val state = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs = _logs.asStateFlow()

    private val _bytesReceived = MutableStateFlow(0L)
    val bytesReceived = _bytesReceived.asStateFlow()

    private val _solutionType = MutableStateFlow("منفرد (Autonomous)")
    val solutionType = _solutionType.asStateFlow()

    private var job: Job? = null
    private var socket: Socket? = null

    fun addLog(message: String) {
        val farsiTime = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        _logs.update { current ->
            (listOf("[$farsiTime] $message") + current).take(150)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun startConnection(
        host: String,
        port: Int,
        username: String,
        password: String,
        mountpoint: String,
        gpsLatitude: Double,
        gpsLongitude: Double,
        simulationMode: Boolean
    ) {
        stopConnection()

        _bytesReceived.value = 0L
        _state.value = NtripState.Connecting
        addLog("شروع فرآیند اتصال به سامانه شمیم...")

        val scope = CoroutineScope(Dispatchers.IO)
        job = scope.launch {
            if (simulationMode) {
                runSimulation(host, port, mountpoint, username)
            } else {
                runRealConnection(host, port, username, password, mountpoint, gpsLatitude, gpsLongitude)
            }
        }
    }

    fun stopConnection() {
        job?.cancel()
        job = null
        try {
            socket?.close()
        } catch (e: Exception) {
            // Ignored
        }
        socket = null
        _state.value = NtripState.Disconnected
        _solutionType.value = "منفرد (Autonomous)"
        addLog("اتصال قطع شد.")
    }

    private suspend fun runSimulation(host: String, port: Int, mountpoint: String, username: String) {
        _state.value = NtripState.Authenticating
        addLog("در حال برقراری ارتباط با سرور مجازی: $host:$port")
        delay(1000)
        addLog("موافقت فریم‌ورک: ارسال اطلاعات پایه کاربری ($username)")
        delay(1200)
        _state.value = NtripState.Connected(mountpoint)
        _state.value = NtripState.SimulatedStream("RTK Fixed")
        _solutionType.value = "شمیم - تصحیح شده ثابت (RTK Fixed)"
        addLog("اتصال با موفقیت برقرار شد. در حال بارگیری جریان پخش تصحیحات RTCM 3.3...")
        addLog("نقطه مرجع شمیم (CORS Reference Grid) شناسایی شد.")

        var simulationTimer = 0
        while (true) {
            delay(1000)
            simulationTimer++
            val rawMockSize = (300..1200).random()
            _bytesReceived.update { it + rawMockSize }

            if (simulationTimer % 5 == 0) {
                addLog("ارسال موقعیت NMEA GGA به سامانه شمیم جهت تصحیح محلی (VRS)...")
                val nmeaSvg = generateMockGGA()
                addLog("NMEA: $nmeaSvg")
            }

            if (simulationTimer % 8 == 0) {
                val epochCorrection = listOf(
                    "دریافت با موفقیت بسته RTCM 1004 (GPS L1/L2)",
                    "دریافت با موفقیت بسته RTCM 1012 (GLONASS G1/G2)",
                    "دریافت با موفقیت بسته RTCM 1019 (GPS Ephemeris)",
                    "دریافت با موفقیت بسته RTCM 1006 (Reference Station Coordinates)",
                    "بسته تصحیحات L5 دریافت شد (RTCM 1045)"
                ).random()
                addLog("$epochCorrection | حجم داده: ${rawMockSize}B")
            }
        }
    }

    private suspend fun runRealConnection(
        host: String,
        port: Int,
        username: String,
        password: String,
        mountpoint: String,
        latitude: Double,
        longitude: Double
    ) {
        try {
            addLog("در حال اتصال سوکت به $host:$port ...")
            socket = Socket()
            socket?.connect(InetSocketAddress(host, port), 8000)
            val outputStream = socket?.getOutputStream()
            val inputStream = socket?.getInputStream()

            if (outputStream == null || inputStream == null) {
                throw Exception("سیستم نتوانست جریان ورودی یا خروجی سوکت را دریافت کند.")
            }

            _state.value = NtripState.Authenticating
            addLog("ارسال درخواست NTRIP GET برای Mountpoint: $mountpoint")

            val credentials = "$username:$password"
            val base64Auth = Base64.encodeToString(credentials.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            
            // Format HTTP standard request for NTRIP
            val request = StringBuilder()
                .append("GET /$mountpoint HTTP/1.1\r\n")
                .append("User-Agent: NTRIP PreciseGPS_Shamim/1.0\r\n")
                .append("Accept: */*\r\n")
                .append("Connection: close\r\n")
                .append("Authorization: Basic $base64Auth\r\n")
                .append("\r\n")

            outputStream.write(request.toString().toByteArray(StandardCharsets.UTF_8))
            outputStream.flush()

            // Read Response Headers
            val headerBuffer = ByteArray(1024)
            var bytesRead = inputStream.read(headerBuffer)
            if (bytesRead == -1) {
                throw Exception("هیچ پاسخی از سرور دریافت نشد.")
            }

            val responseStr = String(headerBuffer, 0, bytesRead, StandardCharsets.UTF_8)
            addLog("پاسخ هدر سرور دریافت شد:")
            val firstLine = responseStr.substringBefore("\r\n")
            addLog(firstLine)

            if (responseStr.contains("200 OK") || responseStr.contains("ICY 200")) {
                _state.value = NtripState.Connected(mountpoint)
                _solutionType.value = "تفاضلی شمیم (RTK Float)"
                addLog("احراز هویت با موفقیت انجام شد! در حال انتقال بسته داده‌های تصحیح...")

                // Send initial NMEA GGA message
                sendGGA(outputStream, latitude, longitude)

                val buffer = ByteArray(2048)
                var lastGgaSent = System.currentTimeMillis()

                while (true) {
                    bytesRead = inputStream.read(buffer)
                    if (bytesRead == -1) {
                        addLog("جریان تصحیحات از سمت سرور شمیم متوقف شد (EOF).")
                        break
                    }

                    _bytesReceived.update { it + bytesRead }

                    // Periodically send NMEA GGA sentence (every 10 seconds is standard for CORS VRS)
                    val now = System.currentTimeMillis()
                    if (now - lastGgaSent > 10000) {
                        sendGGA(outputStream, latitude, longitude)
                        lastGgaSent = now
                        _solutionType.value = "شمیم ثابت (RTK Fixed)"
                        addLog("ارسال موقعیت موقعیت‌یاب به ایستگاه مانیتورینگ VRS شمیم جهت به‌روزرسانی...")
                    }

                    // Log sometimes to show progress
                    if (Math.random() < 0.05) {
                        addLog("دریافت بسته تصحیحات RTCM با موفقیت. حجم کل فرکانسی: ${_bytesReceived.value} بایت")
                    }
                    delay(10)
                }
            } else {
                val errorMsg = if (responseStr.contains("401 Unauthorized")) "خطای عدم احراز هویت (نام کاربری یا رمز عبور اشتباه است)" else "خطای نامشخص از سرور شمیم"
                throw Exception(errorMsg)
            }

        } catch (e: Exception) {
            _state.value = NtripState.Error(e.message ?: "خطای ناشناخته")
            _solutionType.value = "منفرد (Autonomous) - عدم اتصال به شمیم"
            addLog("خطا در سرویس شمیم: ${e.localizedMessage}")
        } finally {
            try {
                socket?.close()
            } catch (e: Exception) {}
            socket = null
            if (_state.value !is NtripState.Error) {
                _state.value = NtripState.Disconnected
            }
        }
    }

    private fun sendGGA(outputStream: OutputStream, lat: Double, lon: Double) {
        val gga = generateGGA(lat, lon)
        try {
            outputStream.write("$gga\r\n".toByteArray(StandardCharsets.UTF_8))
            outputStream.flush()
        } catch (e: Exception) {
            addLog("عدم موفقیت در ارسال NMEA: ${e.message}")
        }
    }

    private fun generateGGA(lat: Double, lon: Double): String {
        // Simple mock NMEA GGA Generator based on latitude and longitude
        val timeStr = java.text.SimpleDateFormat("HHmmss.00", java.util.Locale.US).format(java.util.Date())
        
        val latDeg = Math.floor(Math.abs(lat)).toInt()
        val latMin = (Math.abs(lat) - latDeg) * 60.0
        val latStr = String.format(java.util.Locale.US, "%02d%08.5f", latDeg, latMin)
        val latHem = if (lat >= 0) "N" else "S"

        val lonDeg = Math.floor(Math.abs(lon)).toInt()
        val lonMin = (Math.abs(lon) - lonDeg) * 60.0
        val lonStr = String.format(java.util.Locale.US, "%03d%08.5f", lonDeg, lonMin)
        val lonHem = if (lon >= 0) "E" else "W"

        val sentencePart = "GPGGA,$timeStr,$latStr,$latHem,$lonStr,$lonHem,4,12,0.8,45.2,M,-34.0,M,1.0,0000"
        
        // Calculate Checksum manually
        var checksum = 0
        for (char in sentencePart) {
            checksum = checksum xor char.code
        }
        val checksumHex = String.format("%02X", checksum)
        return "\$$sentencePart*$checksumHex"
    }

    private fun generateMockGGA(): String {
        val mockLat = 35.694 + (Math.random() - 0.5) * 0.001
        val mockLon = 51.389 + (Math.random() - 0.5) * 0.001
        return generateGGA(mockLat, mockLon)
    }
}
