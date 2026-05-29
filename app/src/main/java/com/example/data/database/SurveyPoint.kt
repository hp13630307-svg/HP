package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "survey_points")
data class SurveyPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val accuracyHorizontal: Double,
    val accuracyVertical: Double,
    val hdop: Double,
    val vdop: Double,
    val satellitesInUse: Int,
    val satellitesInView: Int,
    val frequenciesDetected: String, // e.g. "L1, L2, L5"
    val shamimStatusAtTime: String, // Safe status representation (e.g. "Fixed", "Float", "Autonomous")
    val timestamp: Long = System.currentTimeMillis()
)
