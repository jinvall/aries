package com.example.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.HeatmapConfigurationEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.ReportEntity
import com.example.data.db.entities.SpatialEstimateEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SurveyDao {
    @Query("SELECT * FROM survey_sessions WHERE environmentId = :envId ORDER BY startedAtMs DESC")
    fun observeSessions(envId: Long): Flow<List<SurveySessionEntity>>

    @Query("SELECT * FROM survey_sessions WHERE environmentId = :envId ORDER BY startedAtMs DESC")
    suspend fun getSessionsOnce(envId: Long): List<SurveySessionEntity>

    @Query("SELECT * FROM survey_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): SurveySessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SurveySessionEntity): Long

    @Update
    suspend fun updateSession(session: SurveySessionEntity)

    @Query("SELECT * FROM survey_positions WHERE sessionId = :sessionId ORDER BY recordedAtMs ASC")
    fun observePositionsForSession(sessionId: Long): Flow<List<SurveyPositionEntity>>

    @Query("SELECT * FROM survey_positions WHERE floorId = :floorId ORDER BY recordedAtMs ASC")
    fun observePositionsForFloor(floorId: Long): Flow<List<SurveyPositionEntity>>

    @Query("SELECT * FROM survey_positions WHERE sessionId IN (SELECT id FROM survey_sessions WHERE environmentId = :envId)")
    suspend fun getAllPositionsForEnvOnce(envId: Long): List<SurveyPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSurveyPosition(position: SurveyPositionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpatialEstimate(estimate: SpatialEstimateEntity): Long

    @Query("SELECT * FROM spatial_estimates WHERE candidateId = :candidateId ORDER BY computedAtMs DESC")
    fun observeSpatialEstimatesForCandidate(candidateId: Long): Flow<List<SpatialEstimateEntity>>

    @Query("SELECT * FROM spatial_estimates WHERE floorId = :floorId ORDER BY computedAtMs DESC")
    suspend fun getSpatialEstimatesForFloorOnce(floorId: Long): List<SpatialEstimateEntity>

    @Query("SELECT * FROM heatmap_configurations WHERE environmentId = :envId LIMIT 1")
    fun observeHeatmapConfig(envId: Long): Flow<HeatmapConfigurationEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeatmapConfig(config: HeatmapConfigurationEntity): Long

    @Query("SELECT * FROM user_annotations WHERE environmentId = :envId ORDER BY createdAtMs DESC")
    fun observeAnnotations(envId: Long): Flow<List<UserAnnotationEntity>>

    @Query("SELECT * FROM user_annotations WHERE environmentId = :envId")
    suspend fun getAnnotationsOnce(envId: Long): List<UserAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: UserAnnotationEntity): Long

    @Delete
    suspend fun deleteAnnotation(annotation: UserAnnotationEntity)

    @Query("SELECT * FROM recon_findings WHERE environmentId = :envId ORDER BY recordedAtMs DESC")
    fun observeReconFindings(envId: Long): Flow<List<ReconFindingEntity>>

    @Query("SELECT * FROM recon_findings WHERE environmentId = :envId")
    suspend fun getReconFindingsOnce(envId: Long): List<ReconFindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReconFinding(finding: ReconFindingEntity): Long

    @Query("SELECT * FROM reports WHERE environmentId = :envId ORDER BY generatedAtMs DESC")
    fun observeReports(envId: Long): Flow<List<ReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: ReportEntity): Long

    @Query("SELECT * FROM audit_history WHERE environmentId = :envId ORDER BY timestampMs DESC LIMIT 500")
    fun observeAuditHistory(envId: Long): Flow<List<AuditHistoryEntity>>

    @Query("SELECT * FROM audit_history WHERE candidateId = :candidateId ORDER BY timestampMs DESC")
    fun observeAuditHistoryForCandidate(candidateId: Long): Flow<List<AuditHistoryEntity>>

    @Query("SELECT * FROM audit_history WHERE environmentId = :envId ORDER BY timestampMs DESC")
    suspend fun getAuditHistoryOnce(envId: Long): List<AuditHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEntry(entry: AuditHistoryEntity): Long
}
