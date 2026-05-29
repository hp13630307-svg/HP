package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SurveyPointDao {
    @Query("SELECT * FROM survey_points ORDER BY timestamp DESC")
    fun getAllPoints(): Flow<List<SurveyPoint>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: SurveyPoint): Long

    @Delete
    suspend fun deletePoint(point: SurveyPoint)

    @Query("DELETE FROM survey_points WHERE id = :id")
    suspend fun deletePointById(id: Long)

    @Query("DELETE FROM survey_points")
    suspend fun deleteAllPoints()
}
