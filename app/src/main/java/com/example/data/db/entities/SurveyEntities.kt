package com.example.data.db.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.DataProvenance
import com.example.domain.model.HeatmapMetric
import com.example.domain.model.LocationAlgorithm

@Entity(
    tableName = "survey_sessions",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId")]
)
data class SurveySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val floorId: Long,
    val name: String,
    val surveyMode: String = "WALKTHROUGH", // WALKTHROUGH, DIRECTIONAL_360, STATIONARY
    val phoneHeightMeters: Float = 1.25f,
    val isMounted: Boolean = false,
    val startedAtMs: Long = System.currentTimeMillis(),
    val endedAtMs: Long? = null,
    val observationCount: Int = 0,
    val notes: String = ""
)

@Entity(
    tableName = "survey_positions",
    foreignKeys = [
        ForeignKey(
            entity = SurveySessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("floorId")]
)
data class SurveyPositionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val phoneHeightMeters: Float,
    val headingDeg: Float,
    val accuracyMeters: Float,
    val label: String = "",
    val recordedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "spatial_estimates",
    foreignKeys = [
        ForeignKey(
            entity = DeviceCandidateEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("candidateId"), Index("floorId")]
)
data class SpatialEstimateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val candidateId: Long,
    val floorId: Long,
    val algorithm: LocationAlgorithm,
    val estimatedX: Float,
    val estimatedY: Float,
    val estimatedZ: Float?,
    val uncertaintyRadiusMeters: Float,
    val verticalHeightKnown: Boolean,
    val confidenceLabel: String,
    val sampleCount: Int,
    val residualErrorMeters: Float,
    val limitationNote: String,
    val computedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "heatmap_configurations",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId")]
)
data class HeatmapConfigurationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val floorId: Long,
    val metric: HeatmapMetric = HeatmapMetric.SIGNAL_STRENGTH,
    val targetCandidateId: Long? = null,
    val targetRadioFilter: String = "ALL",
    val targetSessionId: Long? = null,
    val cellSizeMeters: Float = 0.75f,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "user_annotations",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId"), Index("floorId"), Index("candidateId")]
)
data class UserAnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val floorId: Long,
    val candidateId: Long? = null,
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val title: String,
    val body: String,
    val category: String = "GENERAL", // GENERAL, STRUCTURAL, MAGNETIC, OPTICAL, DEVICE
    val provenance: DataProvenance = DataProvenance.USER_ENTERED,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recon_findings",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId"), Index("floorId")]
)
data class ReconFindingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val floorId: Long,
    val moduleType: String, // MAGNETOMETER, OPTICAL, ACOUSTIC, WIFI_RTT
    val x: Float,
    val y: Float,
    val z: Float,
    val measuredValue: Float,
    val unit: String,
    val summary: String,
    val limitationNote: String,
    val recordedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reports",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId")]
)
data class ReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val reportScope: String,
    val format: String, // PDF, CSV, JSON
    val filePath: String,
    val summary: String,
    val generatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_history",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId"), Index("candidateId"), Index("timestampMs")]
)
data class AuditHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val candidateId: Long? = null,
    val actionType: String,
    val actor: String = "USER",
    val provenance: DataProvenance = DataProvenance.USER_ENTERED,
    val details: String,
    val previousStateJson: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)
