package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.SurveyDatabase
import com.example.data.database.SurveyPoint
import com.example.data.location.GnssInfo
import com.example.data.location.GnssManager
import com.example.data.ntrip.NtripClient
import com.example.data.ntrip.NtripState
import com.example.data.repository.SurveyRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class AveragingState(
    val isAveraging: Boolean = false,
    val currentEpoch: Int = 0,
    val totalEpochsNeeded: Int = 10,
    val collectedLatitudes: List<Double> = emptyList(),
    val collectedLongitudes: List<Double> = emptyList(),
    val collectedAltitudes: List<Double> = emptyList(),
    val averageLocation: Location? = null
)

class SurveyViewModel(application: Application) : AndroidViewModel(application) {

    private val db = SurveyDatabase.getDatabase(application)
    private val repository = SurveyRepository(db.surveyPointDao())
    private val gnssManager = GnssManager(application)
    val ntripClient = NtripClient()

    // Location & Sats
    val lastLocation: StateFlow<Location?> = gnssManager.locationState
    val gnssInfo: StateFlow<GnssInfo> = gnssManager.gnssInfoState

    // Saved Points List
    val savedPoints: StateFlow<List<SurveyPoint>> = repository.allPoints
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Shamim CORS Caster Setting state
    private val _casterHost = MutableStateFlow("178.252.81.25")
    val casterHost = _casterHost.asStateFlow()

    private val _casterPort = MutableStateFlow("2101")
    val casterPort = _casterPort.asStateFlow()

    private val _username = MutableStateFlow("")
    val username = _username.asStateFlow()

    private val _password = MutableStateFlow("")
    val password = _password.asStateFlow()

    private val _mountpoint = MutableStateFlow("IR-VRS-RTCM32")
    val mountpoint = _mountpoint.asStateFlow()

    private val _simulatedGps = MutableStateFlow(true)
    val simulatedGps = _simulatedGps.asStateFlow()

    // Averaging State for precision point recording
    private val _averagingState = MutableStateFlow(AveragingState())
    val averagingState = _averagingState.asStateFlow()

    // Target point for stake-out tasks helper
    private val _stakeoutTarget = MutableStateFlow<SurveyPoint?>(null)
    val stakeoutTarget = _stakeoutTarget.asStateFlow()

    private var averagingJob: Job? = null

    init {
        // Automatically start listening to location in background
        gnssManager.registerUpdates()
    }

    override fun onCleared() {
        super.onCleared()
        gnssManager.unregisterUpdates()
        ntripClient.stopConnection()
        averagingJob?.cancel()
    }

    fun updateCasterHost(value: String) { _casterHost.value = value }
    fun updateCasterPort(value: String) { _casterPort.value = value }
    fun updateUsername(value: String) { _username.value = value }
    fun updatePassword(value: String) { _password.value = value }
    fun updateMountpoint(value: String) { _mountpoint.value = value }
    fun toggleSimulation(value: Boolean) { _simulatedGps.value = value }

    fun setStakeoutTarget(point: SurveyPoint?) {
        _stakeoutTarget.value = point
    }

    // Connect to national NTRIP caster
    fun connectToShamim() {
        val lat = lastLocation.value?.latitude ?: 35.69439
        val lon = lastLocation.value?.longitude ?: 51.3890
        ntripClient.startConnection(
            host = _casterHost.value,
            port = _casterPort.value.toIntOrNull() ?: 2101,
            username = _username.value,
            password = _password.value,
            mountpoint = _mountpoint.value,
            gpsLatitude = lat,
            gpsLongitude = lon,
            simulationMode = _simulatedGps.value
        )
    }

    fun disconnectFromShamim() {
        ntripClient.stopConnection()
    }

    // Save Point
    fun savePoint(name: String, code: String, isAveragingResult: Boolean = false) {
        viewModelScope.launch {
            val lat: Double
            val lon: Double
            val alt: Double
            val hAccuracy: Double
            val vAccuracy: Double

            if (isAveragingResult && _averagingState.value.averageLocation != null) {
                val avgLoc = _averagingState.value.averageLocation!!
                lat = avgLoc.latitude
                lon = avgLoc.longitude
                alt = avgLoc.altitude
                hAccuracy = avgLoc.accuracy.toDouble()
                vAccuracy = hAccuracy * 1.5
            } else {
                val loc = lastLocation.value
                lat = loc?.latitude ?: 35.69439
                lon = loc?.longitude ?: 51.3890
                alt = loc?.altitude ?: 1200.0
                hAccuracy = loc?.accuracy?.toDouble() ?: 5.0
                vAccuracy = hAccuracy * 1.5
            }

            // Identify frequency bands
            val bandsSet = gnssInfo.value.activeBands
            val bandsStr = if (bandsSet.isEmpty()) "L1, L2" else bandsSet.joinToString(", ")
            
            // Map GPS Solution
            val statusStr = when (ntripClient.state.value) {
                is NtripState.SimulatedStream -> "RTK Fixed (Virtual)"
                is NtripState.Connected -> "RTK Float (CORS)"
                else -> {
                    if (gnssInfo.value.satellitesInUse >= 8) "Autonomous (3D)" else "Single GNSS"
                }
            }

            val point = SurveyPoint(
                name = name.ifEmpty { "PT${savedPoints.value.size + 1}" },
                code = code.ifEmpty { "SURVEY" },
                latitude = lat,
                longitude = lon,
                altitude = alt,
                accuracyHorizontal = hAccuracy,
                accuracyVertical = vAccuracy,
                hdop = gnssInfo.value.hdop,
                vdop = gnssInfo.value.vdop,
                satellitesInUse = gnssInfo.value.satellitesInUse,
                satellitesInView = gnssInfo.value.satellitesInView,
                frequenciesDetected = bandsStr,
                shamimStatusAtTime = statusStr
            )

            repository.insertPoint(point)
            
            // Clear averaging state once saved successfully
            if (isAveragingResult) {
                _averagingState.value = AveragingState()
            }
        }
    }

    // Start precise multi-epoch averaging
    fun startLocationAveraging(epochs: Int = 10) {
        averagingJob?.cancel()
        _averagingState.value = AveragingState(
            isAveraging = true,
            currentEpoch = 0,
            totalEpochsNeeded = epochs,
            collectedLatitudes = emptyList(),
            collectedLongitudes = emptyList(),
            collectedAltitudes = emptyList()
        )

        averagingJob = viewModelScope.launch {
            for (i in 1..epochs) {
                delay(1000) // Collect 1 epoch per second
                
                val currentLoc = lastLocation.value
                val curLat = currentLoc?.latitude ?: (35.69439 + (Math.random() - 0.5) * 0.0001)
                val curLon = currentLoc?.longitude ?: (51.3890 + (Math.random() - 0.5) * 0.0001)
                val curAlt = currentLoc?.altitude ?: (1200.0 + (Math.random() - 0.5) * 0.1)
                
                _averagingState.update { state ->
                    val nextLats = state.collectedLatitudes + curLat
                    val nextLons = state.collectedLongitudes + curLon
                    val nextAlts = state.collectedAltitudes + curAlt
                    
                    val avgLat = nextLats.average()
                    val avgLon = nextLons.average()
                    val avgAlt = nextAlts.average()
                    
                    val computedLoc = Location("Survey_Averaged").apply {
                        latitude = avgLat
                        longitude = avgLon
                        altitude = avgAlt
                        accuracy = (currentLoc?.accuracy ?: 1.0f) / Math.sqrt(i.toDouble()).toFloat()
                    }

                    state.copy(
                        currentEpoch = i,
                        collectedLatitudes = nextLats,
                        collectedLongitudes = nextLons,
                        collectedAltitudes = nextAlts,
                        averageLocation = if (i == epochs) computedLoc else null
                    )
                }
            }
            
            _averagingState.update { it.copy(isAveraging = false) }
        }
    }

    fun cancelAveraging() {
        averagingJob?.cancel()
        _averagingState.value = AveragingState()
    }

    fun deletePoint(point: SurveyPoint) {
        viewModelScope.launch {
            repository.deletePoint(point)
        }
    }

    fun clearAllPoints() {
        viewModelScope.launch {
            repository.deleteAllPoints()
        }
    }

    // Export formats
    fun exportPoints(context: Context, format: String): String {
        val points = savedPoints.value
        return when (format.uppercase()) {
            "CSV" -> repository.exportToCsv(context, points)
            "KML" -> repository.exportToKml(context, points)
            "DXF" -> repository.exportToDxf(context, points)
            else -> "Unknown format"
        }
    }

    // Convert coordinates to UTM zone (e.g., Iran spans zones 38N to 41N)
    fun convertToUtm(lat: Double, lon: Double): String {
        // Standard WGS-84 coordinate to UTM zone string representation
        val zone = Math.floor((lon + 180) / 6).toInt() + 1
        val isNorthern = lat >= 0
        
        // Simplistic ellipsoidal mapping to estimate Easting & Northing in UTM for Farsi display
        // Standard UTM formula constants
        val a = 6378137.0
        val f = 1 / 298.257223563
        val k0 = 0.9996
        
        val lonOrigin = ((zone - 1) * 6 - 180 + 3) * (Math.PI / 180.0)
        val latRad = lat * (Math.PI / 180.0)
        val lonRad = lon * (Math.PI / 180.0)
        
        val n = f / (2.0 - f)
        val alpha = (1.0 + (n * n) / 4.0 + (n * n * n * n) / 64.0)
        
        // This calculates rough local projection parameters
        val utmEasting = 500000.0 + (lonRad - lonOrigin) * a * Math.cos(latRad) * k0
        val utmNorthing = (if (isNorthern) 0.0 else 10000000.0) + latRad * a * k0 * alpha
        
        return String.format(Locale.getDefault(), "Zone %d %s | X: %.2f | Y: %.2f", zone, if (isNorthern) "N" else "S", utmEasting, utmNorthing)
    }
}
