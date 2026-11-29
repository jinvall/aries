package com.example.data.db.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.CorrelationConfidence
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.EvidenceType
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiProvenance
import com.example.domain.model.RadioTechnology

/**
 * Concept A: Physical Device Candidate.
 * Maintains strict separation between algorithmic estimates, user-adjusted positions,
 * and user-confirmed positions, plus non-destructive marker visibility/removal flags.
 */
@Entity(
    tableName = "device_candidates",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId"), Index("assignedFloorId")]
)
data class DeviceCandidateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val displayName: String,
    val primaryTechnology: RadioTechnology = RadioTechnology.UNKNOWN,
    val category: DeviceCategory = DeviceCategory.UNCLASSIFIED,
    val customCategoryName: String? = null,
    val categoryProvenance: DataProvenance = DataProvenance.ALGORITHMIC_INFERENCE,
    val modelHint: String? = null,
    val manufacturerHint: String? = null,
    val assignedFloorId: Long? = null,
    val assignedRoomId: Long? = null,
    // Separate spatial fields (Rule 15 & Rule 17)
    val estimatedX: Float? = null,
    val estimatedY: Float? = null,
    val estimatedZ: Float? = null,
    val estimatedUncertaintyMeters: Float? = null,
    val userAdjustedX: Float? = null,
    val userAdjustedY: Float? = null,
    val userAdjustedZ: Float? = null,
    val userConfirmedX: Float? = null,
    val userConfirmedY: Float? = null,
    val userConfirmedZ: Float? = null,
    val positionLocked: Boolean = false,
    val isUserConfirmed: Boolean = false,
    val isMarkedUnknown: Boolean = false,
    val markerHidden: Boolean = false,
    val markerRemovedFromPlot: Boolean = false,
    val groupTag: String? = null,
    val firstObservedMs: Long = System.currentTimeMillis(),
    val lastObservedMs: Long = System.currentTimeMillis(),
    val totalObservations: Int = 0
)

/**
 * Concept B: Address Identity.
 * Every observed MAC address is preserved independently; never overwritten on rotation.
 */
@Entity(
    tableName = "address_identities",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DeviceCandidateEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("environmentId"),
        Index("candidateId"),
        Index(value = ["environmentId", "macAddress", "technology"], unique = true)
    ]
)
data class AddressIdentityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val candidateId: Long,
    val macAddress: String,
    val technology: RadioTechnology,
    val ulBit: Int,
    val igBit: Int,
    val administrationType: MacAdministrationType,
    val transmissionType: MacTransmissionType,
    val ouiHex: String,
    val nicHex: String,
    val resolvedManufacturer: String?,
    val ouiProvenance: OuiProvenance,
    val observedSsid: String? = null,
    val observedLocalName: String? = null,
    val isRandomizationSuspected: Boolean = false,
    val firstObservedMs: Long = System.currentTimeMillis(),
    val lastObservedMs: Long = System.currentTimeMillis(),
    val observationCount: Int = 1
)

/**
 * Concept C: Observation event.
 */
@Entity(
    tableName = "device_observations",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AddressIdentityEntity::class,
            parentColumns = ["id"],
            childColumns = ["addressIdentityId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DeviceCandidateEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("environmentId"),
        Index("addressIdentityId"),
        Index("candidateId"),
        Index("sessionId"),
        Index("timestampMs")
    ]
)
data class DeviceObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val sessionId: Long?,
    val surveyPositionId: Long?,
    val addressIdentityId: Long,
    val candidateId: Long,
    val floorId: Long?,
    val technology: RadioTechnology,
    val rssi: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val ssid: String? = null,
    val deviceName: String? = null,
    val capabilities: String? = null,
    val txPowerDbm: Int? = null,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val phoneHeightMeters: Float,
    val headingDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float,
    val positionAccuracyMeters: Float,
    val isCachedScan: Boolean = false,
    val scanFreshnessMs: Long = 0L,
    val observationQuality: String = "FRESH",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rf_measurements",
    foreignKeys = [
        ForeignKey(
            entity = DeviceObservationEntity::class,
            parentColumns = ["id"],
            childColumns = ["observationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("observationId"), Index("candidateId")]
)
data class RfMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val observationId: Long,
    val candidateId: Long,
    val rssi: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val bandwidthMhz: Int? = null,
    val rttDistanceMm: Int? = null,
    val rttStdDevMm: Int? = null,
    val timestampMs: Long
)

@Entity(
    tableName = "raw_metadata",
    foreignKeys = [
        ForeignKey(
            entity = DeviceObservationEntity::class,
            parentColumns = ["id"],
            childColumns = ["observationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("observationId"), Index("candidateId")]
)
data class RawMetadataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val observationId: Long,
    val candidateId: Long,
    val sourceField: String,
    val apiOrigin: String,
    val rawHex: String,
    val decodedSummary: String,
    val byteCount: Int,
    val capturedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "extracted_strings",
    foreignKeys = [
        ForeignKey(
            entity = DeviceObservationEntity::class,
            parentColumns = ["id"],
            childColumns = ["observationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("observationId"), Index("candidateId"), Index("decodedText")]
)
data class ExtractedStringEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val observationId: Long,
    val candidateId: Long,
    val sourceField: String,
    val decodingMethod: String,
    val decodingStatus: String,
    val rawHex: String,
    val decodedText: String,
    val byteOffset: Int,
    val byteLength: Int,
    val isPrintableAscii: Boolean,
    val isValidUtf8: Boolean
)

@Entity(
    tableName = "device_correlations",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId"), Index("primaryCandidateId"), Index("secondaryCandidateId")]
)
data class DeviceCorrelationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val primaryCandidateId: Long,
    val secondaryCandidateId: Long,
    val confidence: CorrelationConfidence,
    val compositeScore: Float,
    val status: String, // SUGGESTED, MERGED, REJECTED, SEPARATED
    val explanationSummary: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "correlation_evidence",
    foreignKeys = [
        ForeignKey(
            entity = DeviceCorrelationEntity::class,
            parentColumns = ["id"],
            childColumns = ["correlationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("correlationId")]
)
data class CorrelationEvidenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val correlationId: Long,
    val evidenceType: EvidenceType,
    val weight: Float,
    val provenance: DataProvenance,
    val details: String
)

@Entity(
    tableName = "device_classifications",
    foreignKeys = [
        ForeignKey(
            entity = DeviceCandidateEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("candidateId")]
)
data class DeviceClassificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val candidateId: Long,
    val category: DeviceCategory,
    val customName: String? = null,
    val provenance: DataProvenance,
    val rationale: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "user_question_answers",
    foreignKeys = [
        ForeignKey(
            entity = DeviceCandidateEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("candidateId")]
)
data class UserQuestionAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val candidateId: Long,
    val questionKey: String,
    val questionPrompt: String,
    val answerValue: String,
    val provenance: DataProvenance = DataProvenance.USER_ENTERED,
    val updatedAtMs: Long = System.currentTimeMillis()
)
