package com.example.engine.reporting

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ProjectBackupEnvelope(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long,
    val appVersion: String = "1.0",
    val environment: BackupEnvironmentDto,
    val floors: List<BackupFloorDto>,
    val rooms: List<BackupRoomDto>,
    val walls: List<BackupWallDto>,
    val doors: List<BackupDoorDto>,
    val windows: List<BackupWindowDto>,
    val calibration: BackupCalibrationDto?,
    val sessions: List<BackupSessionDto>,
    val surveyPositions: List<BackupSurveyPositionDto>,
    val candidates: List<BackupCandidateDto>,
    val addresses: List<BackupAddressDto>,
    val observations: List<BackupObservationDto>,
    val rawMetadata: List<BackupRawMetadataDto>,
    val extractedStrings: List<BackupExtractedStringDto>,
    val annotations: List<BackupAnnotationDto>,
    val auditHistory: List<BackupAuditDto>
)

@JsonClass(generateAdapter = true)
data class BackupEnvironmentDto(
    val id: Long,
    val name: String,
    val description: String,
    val locationLabel: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@JsonClass(generateAdapter = true)
data class BackupFloorDto(
    val id: Long,
    val name: String,
    val levelIndex: Int,
    val elevationMeters: Float,
    val ceilingHeightMeters: Float,
    val widthMeters: Float,
    val heightMeters: Float
)

@JsonClass(generateAdapter = true)
data class BackupRoomDto(
    val id: Long,
    val floorId: Long,
    val name: String,
    val roomType: String,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val ceilingHeightMeters: Float?,
    val origin: String
)

@JsonClass(generateAdapter = true)
data class BackupWallDto(
    val id: Long,
    val floorId: Long,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val thicknessMeters: Float,
    val heightMeters: Float,
    val material: String,
    val origin: String,
    val uncertaintyMeters: Float
)

@JsonClass(generateAdapter = true)
data class BackupDoorDto(
    val id: Long,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val widthMeters: Float,
    val angleDeg: Float
)

@JsonClass(generateAdapter = true)
data class BackupWindowDto(
    val id: Long,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val widthMeters: Float,
    val sillHeightMeters: Float,
    val angleDeg: Float
)

@JsonClass(generateAdapter = true)
data class BackupCalibrationDto(
    val pathLossExponent24Ghz: Float,
    val pathLossExponent5Ghz: Float,
    val pathLossExponentBle: Float,
    val referenceRssiAt1mWifi: Float,
    val referenceRssiAt1mBle: Float,
    val defaultPhoneHeightMeters: Float,
    val compassDeclinationDeg: Float,
    val magneticBaselineUt: Float,
    val floorAttenuationDb: Float
)

@JsonClass(generateAdapter = true)
data class BackupSessionDto(
    val id: Long,
    val floorId: Long,
    val name: String,
    val surveyMode: String,
    val phoneHeightMeters: Float,
    val isMounted: Boolean,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val observationCount: Int,
    val notes: String
)

@JsonClass(generateAdapter = true)
data class BackupSurveyPositionDto(
    val id: Long,
    val sessionId: Long,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val phoneHeightMeters: Float,
    val headingDeg: Float,
    val accuracyMeters: Float,
    val label: String,
    val recordedAtMs: Long
)

@JsonClass(generateAdapter = true)
data class BackupCandidateDto(
    val id: Long,
    val displayName: String,
    val primaryTechnology: String,
    val category: String,
    val customCategoryName: String?,
    val categoryProvenance: String,
    val manufacturerHint: String?,
    val assignedFloorId: Long?,
    val assignedRoomId: Long?,
    val estimatedX: Float?,
    val estimatedY: Float?,
    val estimatedZ: Float?,
    val estimatedUncertaintyMeters: Float?,
    val userAdjustedX: Float?,
    val userAdjustedY: Float?,
    val userAdjustedZ: Float?,
    val userConfirmedX: Float?,
    val userConfirmedY: Float?,
    val userConfirmedZ: Float?,
    val positionLocked: Boolean,
    val isUserConfirmed: Boolean,
    val isMarkedUnknown: Boolean,
    val markerHidden: Boolean,
    val markerRemovedFromPlot: Boolean,
    val firstObservedMs: Long,
    val lastObservedMs: Long,
    val totalObservations: Int
)

@JsonClass(generateAdapter = true)
data class BackupAddressDto(
    val id: Long,
    val candidateId: Long,
    val macAddress: String,
    val technology: String,
    val ulBit: Int,
    val igBit: Int,
    val administrationType: String,
    val transmissionType: String,
    val ouiHex: String,
    val nicHex: String,
    val resolvedManufacturer: String?,
    val ouiProvenance: String,
    val observedSsid: String?,
    val observedLocalName: String?,
    val firstObservedMs: Long,
    val lastObservedMs: Long,
    val observationCount: Int
)

@JsonClass(generateAdapter = true)
data class BackupObservationDto(
    val id: Long,
    val sessionId: Long?,
    val surveyPositionId: Long?,
    val addressIdentityId: Long,
    val candidateId: Long,
    val floorId: Long?,
    val technology: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val ssid: String?,
    val deviceName: String?,
    val capabilities: String?,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val phoneHeightMeters: Float,
    val headingDeg: Float,
    val positionAccuracyMeters: Float,
    val isCachedScan: Boolean,
    val timestampMs: Long
)

@JsonClass(generateAdapter = true)
data class BackupRawMetadataDto(
    val observationId: Long,
    val candidateId: Long,
    val sourceField: String,
    val apiOrigin: String,
    val rawHex: String,
    val decodedSummary: String,
    val byteCount: Int,
    val capturedAtMs: Long
)

@JsonClass(generateAdapter = true)
data class BackupExtractedStringDto(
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

@JsonClass(generateAdapter = true)
data class BackupAnnotationDto(
    val floorId: Long,
    val candidateId: Long?,
    val x: Float,
    val y: Float,
    val z: Float,
    val title: String,
    val body: String,
    val category: String,
    val provenance: String,
    val createdAtMs: Long
)

@JsonClass(generateAdapter = true)
data class BackupAuditDto(
    val candidateId: Long?,
    val actionType: String,
    val actor: String,
    val provenance: String,
    val details: String,
    val timestampMs: Long
)
