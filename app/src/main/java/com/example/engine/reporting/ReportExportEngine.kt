package com.example.engine.reporting

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.db.RfReconDatabase
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.ReportEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.AnomalyRecord
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiProvenance
import com.example.domain.model.RadioTechnology
import com.example.domain.model.WallMaterial
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportScope(val label: String) {
    COMPLETE_ENVIRONMENT("Complete Environment Report"),
    INDIVIDUAL_FLOOR("Individual Floor Report"),
    DEVICE_INVENTORY("Device Inventory"),
    INDIVIDUAL_DEVICE("Individual Device Report"),
    SURVEY_SESSION("Survey Session Report"),
    SELECTED_DEVICES("Selected Devices Report"),
    RF_ANOMALIES("RF Anomaly Report"),
    DEVICE_CORRELATIONS("Device Correlation Report")
}

/**
 * Evidence-Based Reporting, PDF, CSV, and Complete JSON Backup/Restore Engine (Section 19).
 * Explicitly tags provenance (Observed / Decoded / Inferred / User-Entered / User-Confirmed).
 */
class ReportExportEngine(
    private val context: Context,
    private val db: RfReconDatabase
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(ProjectBackupEnvelope::class.java).indent("  ")
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private fun exportsDir(): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun exportCsv(
        environmentId: Long,
        scope: ReportScope,
        floorId: Long? = null,
        selectedCandidateIds: Set<Long> = emptySet(),
        sessionId: Long? = null,
        anomalies: List<AnomalyRecord> = emptyList()
    ): File {
        val env = db.environmentDao().getEnvironmentById(environmentId)
        val candidates = db.deviceDao().getCandidatesOnce(environmentId)
        val addresses = db.deviceDao().getAllAddressIdentitiesOnce(environmentId)
        val observations = db.deviceDao().getAllObservationsOnce(environmentId)
        val correlations = db.deviceDao().getCorrelationsOnce(environmentId)
        val extracted = db.deviceDao().getAllExtractedStringsForEnvOnce(environmentId)

        val filteredCandidates = when (scope) {
            ReportScope.INDIVIDUAL_FLOOR -> candidates.filter { it.assignedFloorId == floorId }
            ReportScope.INDIVIDUAL_DEVICE, ReportScope.SELECTED_DEVICES ->
                if (selectedCandidateIds.isEmpty()) candidates else candidates.filter { it.id in selectedCandidateIds }
            else -> candidates
        }

        val sb = StringBuilder()
        when (scope) {
            ReportScope.RF_ANOMALIES -> {
                sb.appendLine("id,type,severity,candidate_id,address,measured_change,suspected_explanation,provenance,detected_at")
                anomalies.forEach { a ->
                    sb.appendLine(
                        listOf(
                            a.id,
                            a.type.label,
                            a.severity.label,
                            a.candidateId?.toString().orEmpty(),
                            a.address.orEmpty(),
                            a.measuredChange,
                            a.suspectedExplanation,
                            a.provenanceNote,
                            dateFmt.format(Date(a.detectedAtMs))
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
            ReportScope.DEVICE_CORRELATIONS -> {
                sb.appendLine("correlation_id,primary_candidate_id,secondary_candidate_id,confidence,composite_score_heuristic,status,explanation")
                correlations.forEach { c ->
                    sb.appendLine(
                        listOf(
                            c.id.toString(),
                            c.primaryCandidateId.toString(),
                            c.secondaryCandidateId.toString(),
                            c.confidence.label,
                            "%.2f".format(Locale.US, c.compositeScore),
                            c.status,
                            c.explanationSummary
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
            ReportScope.SURVEY_SESSION -> {
                val sessObs = if (sessionId != null) observations.filter { it.sessionId == sessionId } else observations
                sb.appendLine("observation_id,session_id,candidate_id,technology,rssi_dbm,freq_mhz,channel,pos_x,pos_y,pos_z,phone_height_m,heading_deg,cached_flag,timestamp")
                sessObs.forEach { o ->
                    sb.appendLine(
                        listOf(
                            o.id.toString(),
                            o.sessionId?.toString().orEmpty(),
                            o.candidateId.toString(),
                            o.technology.label,
                            o.rssi.toString(),
                            o.frequencyMhz.toString(),
                            o.channel.toString(),
                            "%.2f".format(Locale.US, o.posX),
                            "%.2f".format(Locale.US, o.posY),
                            "%.2f".format(Locale.US, o.posZ),
                            "%.2f".format(Locale.US, o.phoneHeightMeters),
                            "%.1f".format(Locale.US, o.headingDeg),
                            o.isCachedScan.toString(),
                            dateFmt.format(Date(o.timestampMs))
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
            else -> {
                sb.appendLine("candidate_id,display_name,technology,category,category_provenance,mac_addresses,ul_classification,manufacturer,oui_provenance,obs_count,avg_rssi_dbm,est_x,est_y,uncertainty_m,user_x,user_y,user_confirmed,extracted_ascii_strings")
                filteredCandidates.forEach { c ->
                    val addrs = addresses.filter { it.candidateId == c.id }
                    val obs = observations.filter { it.candidateId == c.id }
                    val avgRssi = if (obs.isNotEmpty()) "%.1f".format(Locale.US, obs.map { it.rssi }.average()) else ""
                    val ascii = extracted.filter { it.candidateId == c.id && it.decodedText.isNotEmpty() }
                        .map { it.decodedText }.distinct().take(5).joinToString(" | ")
                    sb.appendLine(
                        listOf(
                            c.id.toString(),
                            c.displayName,
                            c.primaryTechnology.label,
                            c.customCategoryName ?: c.category.label,
                            c.categoryProvenance.label,
                            addrs.joinToString(" ; ") { it.macAddress },
                            addrs.joinToString(" ; ") { it.administrationType.label },
                            addrs.mapNotNull { it.resolvedManufacturer }.distinct().joinToString(" ; "),
                            addrs.map { it.ouiProvenance.label }.distinct().joinToString(" ; "),
                            c.totalObservations.toString(),
                            avgRssi,
                            c.estimatedX?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                            c.estimatedY?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                            c.estimatedUncertaintyMeters?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                            (c.userConfirmedX ?: c.userAdjustedX)?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                            (c.userConfirmedY ?: c.userAdjustedY)?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                            c.isUserConfirmed.toString(),
                            ascii
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
        }

        val safeName = (env?.name ?: "env").replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(exportsDir(), "rfatlas_${safeName}_${scope.name.lowercase()}_${System.currentTimeMillis()}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        db.surveyDao().insertReport(
            ReportEntity(
                environmentId = environmentId,
                reportScope = scope.label,
                format = "CSV",
                filePath = file.absolutePath,
                summary = "${scope.label} (${filteredCandidates.size} candidates)"
            )
        )
        return file
    }

    suspend fun exportPdfReport(
        environmentId: Long,
        scope: ReportScope,
        floorId: Long? = null,
        selectedCandidateIds: Set<Long> = emptySet(),
        anomalies: List<AnomalyRecord> = emptyList()
    ): File {
        val env = db.environmentDao().getEnvironmentById(environmentId)
        val floors = db.environmentDao().getFloorsOnce(environmentId)
        val targetFloor = floors.find { it.id == floorId } ?: floors.firstOrNull()
        val walls = targetFloor?.let { db.environmentDao().getWallsOnce(it.id) }.orEmpty()
        val rooms = targetFloor?.let { db.environmentDao().getRoomsOnce(it.id) }.orEmpty()
        val calibration = db.environmentDao().getCalibrationOnce(environmentId)
        val candidates = db.deviceDao().getCandidatesOnce(environmentId)
        val addresses = db.deviceDao().getAllAddressIdentitiesOnce(environmentId)
        val observations = db.deviceDao().getAllObservationsOnce(environmentId)
        val annotations = db.surveyDao().getAnnotationsOnce(environmentId)
        val correlations = db.deviceDao().getCorrelationsOnce(environmentId)

        val filteredCandidates = when (scope) {
            ReportScope.INDIVIDUAL_FLOOR -> candidates.filter { it.assignedFloorId == targetFloor?.id }
            ReportScope.INDIVIDUAL_DEVICE, ReportScope.SELECTED_DEVICES ->
                if (selectedCandidateIds.isEmpty()) candidates else candidates.filter { it.id in selectedCandidateIds }
            else -> candidates
        }

        val safeName = (env?.name ?: "env").replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(exportsDir(), "rfatlas_${safeName}_${scope.name.lowercase()}_${System.currentTimeMillis()}.pdf")

        val androidPdfOk = runCatching {
            val doc = PdfDocument()
            try {
                val pageWidth = 595
                val pageHeight = 842
                val titlePaint = Paint().apply {
                    color = Color.parseColor("#0B1320")
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val sectionPaint = Paint().apply {
                    color = Color.parseColor("#006780")
                    textSize = 13f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint().apply {
                    color = Color.parseColor("#1E293B")
                    textSize = 9.5f
                }
                val monoPaint = Paint().apply {
                    color = Color.parseColor("#334155")
                    textSize = 8.5f
                    typeface = Typeface.MONOSPACE
                }

                var pageNum = 1
                var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                var canvas: Canvas = page.canvas
                var y = 42f

                fun newPageIfNeeded(requiredSpace: Float) {
                    if (y + requiredSpace > pageHeight - 40f) {
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                        canvas = page.canvas
                        y = 42f
                    }
                }

                canvas.drawText("RF ATLAS — ${scope.label.uppercase()}", 36f, y, titlePaint)
                y += 18f
                canvas.drawText(
                    "Environment: ${env?.name ?: "Unknown"} | Generated: ${dateFmt.format(Date())}",
                    36f, y, bodyPaint
                )
                y += 14f
                canvas.drawText(
                    "Provenance Legend: [OBSERVED]=Radio/Sensor | [DECODED]=OUI/ASCII | [INFERRED]=Algorithmic | [USER]=Entered | [CONFIRMED]=Verified",
                    36f, y, monoPaint
                )
                y += 20f

                // Floor-plan vector diagram on Page 1
                if (targetFloor != null) {
                    canvas.drawText("Floor Diagram: ${targetFloor.name} (${targetFloor.widthMeters}m x ${targetFloor.heightMeters}m, elev=${targetFloor.elevationMeters}m)", 36f, y, sectionPaint)
                    y += 10f
                    val boxTop = y
                    val boxW = pageWidth - 72f
                    val boxH = 190f
                    val borderPaint = Paint().apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 1.5f }
                    val fillPaint = Paint().apply { color = Color.parseColor("#F8FAFC"); style = Paint.Style.FILL }
                    canvas.drawRect(36f, boxTop, 36f + boxW, boxTop + boxH, fillPaint)
                    canvas.drawRect(36f, boxTop, 36f + boxW, boxTop + boxH, borderPaint)

                    val scale = minOf(boxW / targetFloor.widthMeters.coerceAtLeast(1f), boxH / targetFloor.heightMeters.coerceAtLeast(1f))
                    val wallPaint = Paint().apply { color = Color.parseColor("#0F172A"); strokeWidth = 2.5f }
                    val roomPaint = Paint().apply { color = Color.parseColor("#E2E8F0"); style = Paint.Style.FILL }
                    val devPaint = Paint().apply { color = Color.parseColor("#0284C7"); style = Paint.Style.FILL }
                    val uncPaint = Paint().apply { color = Color.argb(45, 2, 132, 199); style = Paint.Style.FILL }

                    rooms.forEach { r ->
                        canvas.drawRect(
                            36f + r.minX * scale,
                            boxTop + r.minY * scale,
                            36f + r.maxX * scale,
                            boxTop + r.maxY * scale,
                            roomPaint
                        )
                        canvas.drawText(r.name, 38f + r.minX * scale, boxTop + r.minY * scale + 12f, monoPaint)
                    }
                    walls.forEach { w ->
                        canvas.drawLine(
                            36f + w.startX * scale,
                            boxTop + w.startY * scale,
                            36f + w.endX * scale,
                            boxTop + w.endY * scale,
                            wallPaint
                        )
                    }
                    filteredCandidates.forEach { c ->
                        val px = c.userConfirmedX ?: c.userAdjustedX ?: c.estimatedX
                        val py = c.userConfirmedY ?: c.userAdjustedY ?: c.estimatedY
                        if (px != null && py != null) {
                            val sx = 36f + px * scale
                            val sy = boxTop + py * scale
                            val rad = (c.estimatedUncertaintyMeters ?: 1.5f) * scale
                            if (!c.isUserConfirmed) canvas.drawCircle(sx, sy, rad.coerceAtMost(45f), uncPaint)
                            canvas.drawCircle(sx, sy, 4f, devPaint)
                            canvas.drawText(c.displayName.take(14), sx + 6f, sy + 3f, monoPaint)
                        }
                    }
                    y = boxTop + boxH + 18f
                }

                // Calibration & Technical Limitations
                newPageIfNeeded(65f)
                canvas.drawText("Calibration & Technical Limitations", 36f, y, sectionPaint)
                y += 14f
                canvas.drawText(
                    "Path-loss exponents: 2.4GHz=${calibration?.pathLossExponent24Ghz ?: 2.7f}, 5GHz=${calibration?.pathLossExponent5Ghz ?: 3.2f}, BLE=${calibration?.pathLossExponentBle ?: 2.5f}.",
                    36f, y, bodyPaint
                )
                y += 12f
                canvas.drawText(
                    "Limitations: Standard Android Wi-Fi/BLE APIs do not provide raw 802.11 packet capture. RSSI location estimates carry multipath uncertainty.",
                    36f, y, bodyPaint
                )
                y += 18f

                // Device Inventory
                newPageIfNeeded(40f)
                canvas.drawText("Discovered Device Candidates (${filteredCandidates.size})", 36f, y, sectionPaint)
                y += 14f
                filteredCandidates.forEach { c ->
                    newPageIfNeeded(44f)
                    val addrs = addresses.filter { it.candidateId == c.id }
                    val obs = observations.filter { it.candidateId == c.id }
                    val avgRssi = if (obs.isNotEmpty()) "%.1f dBm".format(Locale.US, obs.map { it.rssi }.average()) else "N/A"
                    val macSummary = addrs.joinToString(", ") { "${it.macAddress} (${if (it.ulBit == 1) "U/L=1 Local" else "U/L=0 Univ"})" }
                    canvas.drawText(
                        "#${c.id} ${c.displayName} [${c.primaryTechnology.label}] — ${c.category.label} (${c.categoryProvenance.shortTag})",
                        36f, y, bodyPaint
                    )
                    y += 11f
                    canvas.drawText("   MACs: $macSummary | Avg RSSI: $avgRssi | Obs: ${c.totalObservations}", 36f, y, monoPaint)
                    y += 11f
                    val posText = when {
                        c.userConfirmedX != null -> "[CONFIRMED] (${c.userConfirmedX}, ${c.userConfirmedY})"
                        c.userAdjustedX != null -> "[USER] (${c.userAdjustedX}, ${c.userAdjustedY})"
                        c.estimatedX != null -> "[INFERRED] (${"%.2f".format(Locale.US, c.estimatedX)}, ${"%.2f".format(Locale.US, c.estimatedY)}) +/- ${"%.1f".format(Locale.US, c.estimatedUncertaintyMeters ?: 0f)}m"
                        else -> "Unplotted"
                    }
                    canvas.drawText("   Pos: $posText | Vendor: ${addrs.firstOrNull()?.resolvedManufacturer ?: "Unresolved"}", 36f, y, monoPaint)
                    y += 14f
                }

                if (correlations.isNotEmpty()) {
                    newPageIfNeeded(36f)
                    canvas.drawText("Identity Correlations (${correlations.size})", 36f, y, sectionPaint)
                    y += 14f
                    correlations.forEach { corr ->
                        newPageIfNeeded(24f)
                        canvas.drawText(
                            "#${corr.primaryCandidateId} <-> #${corr.secondaryCandidateId} [${corr.confidence.label}, ${corr.status}]: ${corr.explanationSummary.take(85)}",
                            36f, y, monoPaint
                        )
                        y += 12f
                    }
                }

                if (anomalies.isNotEmpty()) {
                    newPageIfNeeded(36f)
                    canvas.drawText("RF Anomalies (${anomalies.size})", 36f, y, sectionPaint)
                    y += 14f
                    anomalies.take(20).forEach { a ->
                        newPageIfNeeded(26f)
                        canvas.drawText("[${a.severity.label}] ${a.type.label}: ${a.measuredChange.take(85)}", 36f, y, bodyPaint)
                        y += 11f
                        canvas.drawText("   Suspected: ${a.suspectedExplanation.take(90)}", 36f, y, monoPaint)
                        y += 13f
                    }
                }

                if (annotations.isNotEmpty()) {
                    newPageIfNeeded(32f)
                    canvas.drawText("User Annotations (${annotations.size})", 36f, y, sectionPaint)
                    y += 14f
                    annotations.forEach { ann ->
                        newPageIfNeeded(20f)
                        canvas.drawText("[USER] (${ann.x}, ${ann.y}) ${ann.title}: ${ann.body.take(80)}", 36f, y, bodyPaint)
                        y += 12f
                    }
                }

                doc.finishPage(page)
                FileOutputStream(file).use { out -> doc.writeTo(out) }
                pageNum
            } finally {
                runCatching { doc.close() }
            }
        }

        val pageCount = androidPdfOk.getOrElse {
            val lines = buildList {
                add("RF ATLAS - ${scope.label.uppercase()}")
                add("Environment: ${env?.name ?: "Unknown"} | Generated: ${dateFmt.format(Date())}")
                add("Floor: ${targetFloor?.name ?: "None"} | Walls: ${walls.size} | Rooms: ${rooms.size}")
                add("Candidates: ${filteredCandidates.size} | Correlations: ${correlations.size} | Anomalies: ${anomalies.size}")
                filteredCandidates.take(40).forEach { c ->
                    val addrs = addresses.filter { it.candidateId == c.id }.joinToString(",") { it.macAddress }
                    add("#${c.id} ${c.displayName} [${c.primaryTechnology.label}] (${c.categoryProvenance.shortTag}) MACs=$addrs Obs=${c.totalObservations}")
                }
            }
            writeFallbackPdf14(file, lines)
            1
        }

        db.surveyDao().insertReport(
            ReportEntity(
                environmentId = environmentId,
                reportScope = scope.label,
                format = "PDF",
                filePath = file.absolutePath,
                summary = "${scope.label} ($pageCount page(s))"
            )
        )
        return file
    }

    suspend fun exportProjectJson(environmentId: Long): String {
        val env = db.environmentDao().getEnvironmentById(environmentId)
            ?: error("Environment $environmentId not found")
        val floors = db.environmentDao().getFloorsOnce(environmentId)
        val rooms = floors.flatMap { db.environmentDao().getRoomsOnce(it.id) }
        val walls = floors.flatMap { db.environmentDao().getWallsOnce(it.id) }
        val doors = floors.flatMap { db.environmentDao().getDoorsOnce(it.id) }
        val windows = floors.flatMap { db.environmentDao().getWindowsOnce(it.id) }
        val cal = db.environmentDao().getCalibrationOnce(environmentId)
        val sessions = db.surveyDao().getSessionsOnce(environmentId)
        val positions = db.surveyDao().getAllPositionsForEnvOnce(environmentId)
        val candidates = db.deviceDao().getCandidatesOnce(environmentId)
        val addresses = db.deviceDao().getAllAddressIdentitiesOnce(environmentId)
        val observations = db.deviceDao().getAllObservationsOnce(environmentId)
        val raw = candidates.flatMap { db.deviceDao().getRawMetadataForCandidateOnce(it.id) }
        val extracted = db.deviceDao().getAllExtractedStringsForEnvOnce(environmentId)
        val annotations = db.surveyDao().getAnnotationsOnce(environmentId)
        val audit = db.surveyDao().getAuditHistoryOnce(environmentId)

        val envelope = ProjectBackupEnvelope(
            exportedAtMs = System.currentTimeMillis(),
            environment = BackupEnvironmentDto(env.id, env.name, env.description, env.locationLabel, env.createdAtMs, env.updatedAtMs),
            floors = floors.map { BackupFloorDto(it.id, it.name, it.levelIndex, it.elevationMeters, it.ceilingHeightMeters, it.widthMeters, it.heightMeters) },
            rooms = rooms.map { BackupRoomDto(it.id, it.floorId, it.name, it.roomType, it.minX, it.minY, it.maxX, it.maxY, it.ceilingHeightMeters, it.origin.name) },
            walls = walls.map { BackupWallDto(it.id, it.floorId, it.startX, it.startY, it.endX, it.endY, it.thicknessMeters, it.heightMeters, it.material.name, it.origin.name, it.uncertaintyMeters) },
            doors = doors.map { BackupDoorDto(it.id, it.floorId, it.x, it.y, it.widthMeters, it.angleDeg) },
            windows = windows.map { BackupWindowDto(it.id, it.floorId, it.x, it.y, it.widthMeters, it.sillHeightMeters, it.angleDeg) },
            calibration = cal?.let {
                BackupCalibrationDto(
                    it.pathLossExponent24Ghz, it.pathLossExponent5Ghz, it.pathLossExponentBle,
                    it.referenceRssiAt1mWifi, it.referenceRssiAt1mBle, it.defaultPhoneHeightMeters,
                    it.compassDeclinationDeg, it.magneticBaselineUt, it.floorAttenuationDb
                )
            },
            sessions = sessions.map { BackupSessionDto(it.id, it.floorId, it.name, it.surveyMode, it.phoneHeightMeters, it.isMounted, it.startedAtMs, it.endedAtMs, it.observationCount, it.notes) },
            surveyPositions = positions.map { BackupSurveyPositionDto(it.id, it.sessionId, it.floorId, it.x, it.y, it.z, it.phoneHeightMeters, it.headingDeg, it.accuracyMeters, it.label, it.recordedAtMs) },
            candidates = candidates.map {
                BackupCandidateDto(
                    it.id, it.displayName, it.primaryTechnology.name, it.category.name, it.customCategoryName,
                    it.categoryProvenance.name, it.manufacturerHint, it.assignedFloorId, it.assignedRoomId,
                    it.estimatedX, it.estimatedY, it.estimatedZ, it.estimatedUncertaintyMeters,
                    it.userAdjustedX, it.userAdjustedY, it.userAdjustedZ,
                    it.userConfirmedX, it.userConfirmedY, it.userConfirmedZ,
                    it.positionLocked, it.isUserConfirmed, it.isMarkedUnknown,
                    it.markerHidden, it.markerRemovedFromPlot, it.firstObservedMs, it.lastObservedMs, it.totalObservations
                )
            },
            addresses = addresses.map {
                BackupAddressDto(
                    it.id, it.candidateId, it.macAddress, it.technology.name, it.ulBit, it.igBit,
                    it.administrationType.name, it.transmissionType.name, it.ouiHex, it.nicHex,
                    it.resolvedManufacturer, it.ouiProvenance.name, it.observedSsid, it.observedLocalName,
                    it.firstObservedMs, it.lastObservedMs, it.observationCount
                )
            },
            observations = observations.map {
                BackupObservationDto(
                    it.id, it.sessionId, it.surveyPositionId, it.addressIdentityId, it.candidateId, it.floorId,
                    it.technology.name, it.rssi, it.frequencyMhz, it.channel, it.ssid, it.deviceName, it.capabilities,
                    it.posX, it.posY, it.posZ, it.phoneHeightMeters, it.headingDeg, it.positionAccuracyMeters,
                    it.isCachedScan, it.timestampMs
                )
            },
            rawMetadata = raw.map { BackupRawMetadataDto(it.observationId, it.candidateId, it.sourceField, it.apiOrigin, it.rawHex, it.decodedSummary, it.byteCount, it.capturedAtMs) },
            extractedStrings = extracted.map { BackupExtractedStringDto(it.observationId, it.candidateId, it.sourceField, it.decodingMethod, it.decodingStatus, it.rawHex, it.decodedText, it.byteOffset, it.byteLength, it.isPrintableAscii, it.isValidUtf8) },
            annotations = annotations.map { BackupAnnotationDto(it.floorId, it.candidateId, it.x, it.y, it.z, it.title, it.body, it.category, it.provenance.name, it.createdAtMs) },
            auditHistory = audit.map { BackupAuditDto(it.candidateId, it.actionType, it.actor, it.provenance.name, it.details, it.timestampMs) }
        )

        return backupAdapter.toJson(envelope)
    }

    suspend fun importProjectJson(json: String): Long {
        val env = backupAdapter.fromJson(json) ?: error("Invalid project backup JSON.")
        val envDao = db.environmentDao()
        val devDao = db.deviceDao()
        val survDao = db.surveyDao()

        val newEnvId = envDao.insertEnvironment(
            EnvironmentEntity(
                name = "${env.environment.name} (Restored)",
                description = env.environment.description,
                locationLabel = env.environment.locationLabel,
                createdAtMs = env.environment.createdAtMs,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        val floorMap = mutableMapOf<Long, Long>()
        env.floors.forEach { f ->
            val nf = envDao.insertFloor(
                FloorEntity(
                    environmentId = newEnvId,
                    name = f.name,
                    levelIndex = f.levelIndex,
                    elevationMeters = f.elevationMeters,
                    ceilingHeightMeters = f.ceilingHeightMeters,
                    widthMeters = f.widthMeters,
                    heightMeters = f.heightMeters
                )
            )
            floorMap[f.id] = nf
        }

        env.rooms.forEach { r ->
            val nf = floorMap[r.floorId] ?: return@forEach
            envDao.insertRoom(RoomEntity(floorId = nf, name = r.name, roomType = r.roomType, minX = r.minX, minY = r.minY, maxX = r.maxX, maxY = r.maxY, ceilingHeightMeters = r.ceilingHeightMeters, origin = GeometryOrigin.valueOf(r.origin)))
        }
        env.walls.forEach { w ->
            val nf = floorMap[w.floorId] ?: return@forEach
            envDao.insertWall(WallEntity(floorId = nf, startX = w.startX, startY = w.startY, endX = w.endX, endY = w.endY, thicknessMeters = w.thicknessMeters, heightMeters = w.heightMeters, material = WallMaterial.valueOf(w.material), origin = GeometryOrigin.valueOf(w.origin), uncertaintyMeters = w.uncertaintyMeters))
        }
        env.doors.forEach { d ->
            val nf = floorMap[d.floorId] ?: return@forEach
            envDao.insertDoor(DoorEntity(floorId = nf, x = d.x, y = d.y, widthMeters = d.widthMeters, angleDeg = d.angleDeg))
        }
        env.windows.forEach { w ->
            val nf = floorMap[w.floorId] ?: return@forEach
            envDao.insertWindow(WindowEntity(floorId = nf, x = w.x, y = w.y, widthMeters = w.widthMeters, sillHeightMeters = w.sillHeightMeters, angleDeg = w.angleDeg))
        }

        env.calibration?.let { c ->
            envDao.upsertCalibration(
                CalibrationSettingsEntity(
                    environmentId = newEnvId,
                    pathLossExponent24Ghz = c.pathLossExponent24Ghz,
                    pathLossExponent5Ghz = c.pathLossExponent5Ghz,
                    pathLossExponentBle = c.pathLossExponentBle,
                    referenceRssiAt1mWifi = c.referenceRssiAt1mWifi,
                    referenceRssiAt1mBle = c.referenceRssiAt1mBle,
                    defaultPhoneHeightMeters = c.defaultPhoneHeightMeters,
                    compassDeclinationDeg = c.compassDeclinationDeg,
                    magneticBaselineUt = c.magneticBaselineUt,
                    floorAttenuationDb = c.floorAttenuationDb
                )
            )
        } ?: envDao.upsertCalibration(CalibrationSettingsEntity(environmentId = newEnvId))

        val sessionMap = mutableMapOf<Long, Long>()
        env.sessions.forEach { s ->
            val ns = survDao.insertSession(
                SurveySessionEntity(
                    environmentId = newEnvId,
                    floorId = floorMap[s.floorId] ?: 0L,
                    name = s.name,
                    surveyMode = s.surveyMode,
                    phoneHeightMeters = s.phoneHeightMeters,
                    isMounted = s.isMounted,
                    startedAtMs = s.startedAtMs,
                    endedAtMs = s.endedAtMs,
                    observationCount = s.observationCount,
                    notes = s.notes
                )
            )
            sessionMap[s.id] = ns
        }

        val posMap = mutableMapOf<Long, Long>()
        env.surveyPositions.forEach { p ->
            val np = survDao.insertSurveyPosition(
                SurveyPositionEntity(
                    sessionId = sessionMap[p.sessionId] ?: return@forEach,
                    floorId = floorMap[p.floorId] ?: 0L,
                    x = p.x, y = p.y, z = p.z,
                    phoneHeightMeters = p.phoneHeightMeters,
                    headingDeg = p.headingDeg,
                    accuracyMeters = p.accuracyMeters,
                    label = p.label,
                    recordedAtMs = p.recordedAtMs
                )
            )
            posMap[p.id] = np
        }

        val candMap = mutableMapOf<Long, Long>()
        env.candidates.forEach { c ->
            val nc = devDao.insertCandidate(
                DeviceCandidateEntity(
                    environmentId = newEnvId,
                    displayName = c.displayName,
                    primaryTechnology = RadioTechnology.valueOf(c.primaryTechnology),
                    category = DeviceCategory.valueOf(c.category),
                    customCategoryName = c.customCategoryName,
                    categoryProvenance = DataProvenance.valueOf(c.categoryProvenance),
                    manufacturerHint = c.manufacturerHint,
                    assignedFloorId = c.assignedFloorId?.let { floorMap[it] },
                    assignedRoomId = c.assignedRoomId,
                    estimatedX = c.estimatedX, estimatedY = c.estimatedY, estimatedZ = c.estimatedZ,
                    estimatedUncertaintyMeters = c.estimatedUncertaintyMeters,
                    userAdjustedX = c.userAdjustedX, userAdjustedY = c.userAdjustedY, userAdjustedZ = c.userAdjustedZ,
                    userConfirmedX = c.userConfirmedX, userConfirmedY = c.userConfirmedY, userConfirmedZ = c.userConfirmedZ,
                    positionLocked = c.positionLocked, isUserConfirmed = c.isUserConfirmed,
                    isMarkedUnknown = c.isMarkedUnknown, markerHidden = c.markerHidden,
                    markerRemovedFromPlot = c.markerRemovedFromPlot,
                    firstObservedMs = c.firstObservedMs, lastObservedMs = c.lastObservedMs,
                    totalObservations = c.totalObservations
                )
            )
            candMap[c.id] = nc
        }

        val addrMap = mutableMapOf<Long, Long>()
        env.addresses.forEach { a ->
            val nc = candMap[a.candidateId] ?: return@forEach
            val na = devDao.insertAddressIdentity(
                AddressIdentityEntity(
                    environmentId = newEnvId,
                    candidateId = nc,
                    macAddress = a.macAddress,
                    technology = RadioTechnology.valueOf(a.technology),
                    ulBit = a.ulBit, igBit = a.igBit,
                    administrationType = MacAdministrationType.valueOf(a.administrationType),
                    transmissionType = MacTransmissionType.valueOf(a.transmissionType),
                    ouiHex = a.ouiHex, nicHex = a.nicHex,
                    resolvedManufacturer = a.resolvedManufacturer,
                    ouiProvenance = OuiProvenance.valueOf(a.ouiProvenance),
                    observedSsid = a.observedSsid,
                    observedLocalName = a.observedLocalName,
                    firstObservedMs = a.firstObservedMs, lastObservedMs = a.lastObservedMs,
                    observationCount = a.observationCount
                )
            )
            addrMap[a.id] = na
        }

        val obsMap = mutableMapOf<Long, Long>()
        env.observations.forEach { o ->
            val nc = candMap[o.candidateId] ?: return@forEach
            val na = addrMap[o.addressIdentityId] ?: return@forEach
            val no = devDao.insertObservation(
                DeviceObservationEntity(
                    environmentId = newEnvId,
                    sessionId = o.sessionId?.let { sessionMap[it] },
                    surveyPositionId = o.surveyPositionId?.let { posMap[it] },
                    addressIdentityId = na,
                    candidateId = nc,
                    floorId = o.floorId?.let { floorMap[it] },
                    technology = RadioTechnology.valueOf(o.technology),
                    rssi = o.rssi, frequencyMhz = o.frequencyMhz, channel = o.channel,
                    ssid = o.ssid, deviceName = o.deviceName, capabilities = o.capabilities,
                    posX = o.posX, posY = o.posY, posZ = o.posZ,
                    phoneHeightMeters = o.phoneHeightMeters, headingDeg = o.headingDeg,
                    pitchDeg = 0f, rollDeg = 0f,
                    positionAccuracyMeters = o.positionAccuracyMeters,
                    isCachedScan = o.isCachedScan,
                    timestampMs = o.timestampMs
                )
            )
            obsMap[o.id] = no
        }

        env.rawMetadata.forEach { rm ->
            val nc = candMap[rm.candidateId] ?: return@forEach
            val no = obsMap[rm.observationId] ?: return@forEach
            devDao.insertRawMetadata(RawMetadataEntity(observationId = no, candidateId = nc, sourceField = rm.sourceField, apiOrigin = rm.apiOrigin, rawHex = rm.rawHex, decodedSummary = rm.decodedSummary, byteCount = rm.byteCount, capturedAtMs = rm.capturedAtMs))
        }
        val restoredStrings = env.extractedStrings.mapNotNull { es ->
            val nc = candMap[es.candidateId] ?: return@mapNotNull null
            val no = obsMap[es.observationId] ?: return@mapNotNull null
            ExtractedStringEntity(observationId = no, candidateId = nc, sourceField = es.sourceField, decodingMethod = es.decodingMethod, decodingStatus = es.decodingStatus, rawHex = es.rawHex, decodedText = es.decodedText, byteOffset = es.byteOffset, byteLength = es.byteLength, isPrintableAscii = es.isPrintableAscii, isValidUtf8 = es.isValidUtf8)
        }
        if (restoredStrings.isNotEmpty()) devDao.insertExtractedStrings(restoredStrings)

        env.annotations.forEach { ann ->
            survDao.insertAnnotation(
                UserAnnotationEntity(
                    environmentId = newEnvId,
                    floorId = floorMap[ann.floorId] ?: 0L,
                    candidateId = ann.candidateId?.let { candMap[it] },
                    x = ann.x, y = ann.y, z = ann.z,
                    title = ann.title, body = ann.body,
                    category = ann.category,
                    provenance = DataProvenance.valueOf(ann.provenance),
                    createdAtMs = ann.createdAtMs
                )
            )
        }
        env.auditHistory.forEach { ah ->
            survDao.insertAuditEntry(
                AuditHistoryEntity(
                    environmentId = newEnvId,
                    candidateId = ah.candidateId?.let { candMap[it] },
                    actionType = ah.actionType,
                    actor = ah.actor,
                    provenance = DataProvenance.valueOf(ah.provenance),
                    details = ah.details,
                    timestampMs = ah.timestampMs
                )
            )
        }
        return newEnvId
    }

    private fun csvEscape(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun writeFallbackPdf14(file: File, lines: List<String>) {
        val safeLines = lines.map { line ->
            line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
        }
        val streamContent = buildString {
            append("BT\n/F1 10 Tf\n36 800 Td\n14 TL\n")
            safeLines.forEachIndexed { idx, ln ->
                if (idx == 0) append("($ln) Tj\n") else append("T* ($ln) Tj\n")
            }
            append("ET\n")
        }
        val objects = listOf(
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
            "4 0 obj << /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream\nendobj\n",
            "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"
        )
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEach { obj ->
            offsets.add(sb.length)
            sb.append(obj)
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        offsets.forEach { off ->
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        file.writeText(sb.toString(), Charsets.US_ASCII)
    }
}
