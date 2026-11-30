package com.example.data.repository

import com.example.data.db.RfReconDatabase
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceClassificationEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.HeatmapConfigurationEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SpatialEstimateEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.LocationEstimateResult
import com.example.engine.intelligence.DeviceCorrelationEngine
import com.example.engine.mapping.FloorPlanAction
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.spatial.LocationEstimator
import kotlinx.coroutines.flow.Flow

/**
 * Unified Persistence Repository mediating between Room DAOs, FloorPlanEngine,
 * LocationEstimator, and DeviceCorrelationEngine.
 */
class RfAtlasRepository(
    private val db: RfReconDatabase,
    private val floorPlanEngine: FloorPlanEngine,
    private val locationEstimator: LocationEstimator,
    private val correlationEngine: DeviceCorrelationEngine
) {
    private val envDao = db.environmentDao()
    private val devDao = db.deviceDao()
    private val survDao = db.surveyDao()

    fun observeEnvironments(): Flow<List<EnvironmentEntity>> = envDao.observeAllEnvironments()
    fun observeFloors(envId: Long): Flow<List<FloorEntity>> = envDao.observeFloors(envId)
    fun observeRooms(floorId: Long): Flow<List<RoomEntity>> = envDao.observeRooms(floorId)
    fun observeWalls(floorId: Long): Flow<List<WallEntity>> = envDao.observeWalls(floorId)
    fun observeDoors(floorId: Long): Flow<List<DoorEntity>> = envDao.observeDoors(floorId)
    fun observeWindows(floorId: Long): Flow<List<WindowEntity>> = envDao.observeWindows(floorId)
    fun observeCalibration(envId: Long): Flow<CalibrationSettingsEntity?> = envDao.observeCalibration(envId)

    fun observeCandidates(envId: Long) = devDao.observeCandidates(envId)
    fun observeAddressIdentities(envId: Long) = devDao.observeAddressIdentities(envId)
    fun observeObservations(envId: Long) = devDao.observeObservations(envId)
    fun observeCorrelations(envId: Long) = devDao.observeCorrelations(envId)
    fun observeCorrelationEvidence(envId: Long) = devDao.observeAllCorrelationEvidenceForEnv(envId)

    fun observeCandidate(id: Long) = devDao.observeCandidateById(id)
    fun observeAddressesForCandidate(id: Long) = devDao.observeAddressesForCandidate(id)
    fun observeObservationsForCandidate(id: Long) = devDao.observeObservationsForCandidate(id)
    fun observeRawMetadataForCandidate(id: Long) = devDao.observeRawMetadataForCandidate(id)
    fun observeExtractedStringsForCandidate(id: Long) = devDao.observeExtractedStringsForCandidate(id)
    fun observeUserAnswers(id: Long) = devDao.observeUserAnswers(id)
    fun observeSpatialEstimatesForCandidate(id: Long) = survDao.observeSpatialEstimatesForCandidate(id)
    fun observeAuditForCandidate(id: Long) = survDao.observeAuditHistoryForCandidate(id)

    fun observeSessions(envId: Long) = survDao.observeSessions(envId)
    fun observePositionsForFloor(floorId: Long) = survDao.observePositionsForFloor(floorId)
    fun observeAnnotations(envId: Long) = survDao.observeAnnotations(envId)
    fun observeReconFindings(envId: Long) = survDao.observeReconFindings(envId)
    fun observeReports(envId: Long) = survDao.observeReports(envId)
    fun observeAuditHistory(envId: Long) = survDao.observeAuditHistory(envId)
    fun observeHeatmapConfig(envId: Long) = survDao.observeHeatmapConfig(envId)

    suspend fun createEnvironment(name: String, description: String, locationLabel: String): Pair<Long, Long> {
        val pair = envDao.createEnvironmentWithDefaultFloor(
            EnvironmentEntity(name = name, description = description, locationLabel = locationLabel)
        )
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = pair.first,
                actionType = "CREATE_ENVIRONMENT",
                actor = "USER",
                provenance = DataProvenance.USER_ENTERED,
                details = "Created environment '$name'"
            )
        )
        return pair
    }

    suspend fun deleteEnvironment(env: EnvironmentEntity) = envDao.deleteEnvironment(env)

    suspend fun addFloor(
        envId: Long,
        name: String,
        levelIndex: Int,
        elevationMeters: Float,
        ceilingHeightMeters: Float,
        widthMeters: Float = 18f,
        heightMeters: Float = 14f
    ): Long {
        return envDao.insertFloor(
            FloorEntity(
                environmentId = envId,
                name = name,
                levelIndex = levelIndex,
                elevationMeters = elevationMeters,
                ceilingHeightMeters = ceilingHeightMeters,
                widthMeters = widthMeters,
                heightMeters = heightMeters
            )
        )
    }

    suspend fun updateFloor(floor: FloorEntity) = envDao.updateFloor(floor)

    suspend fun addWall(wall: WallEntity): Long {
        val id = envDao.insertWall(wall)
        floorPlanEngine.recordAction(FloorPlanAction.AddWall(wall.copy(id = id)))
        return id
    }

    suspend fun addWallsBatch(walls: List<WallEntity>) {
        walls.forEach { addWall(it) }
    }

    suspend fun updateWall(oldWall: WallEntity, newWall: WallEntity) {
        envDao.updateWall(newWall)
        floorPlanEngine.recordAction(FloorPlanAction.UpdateWall(oldWall = oldWall, newWall = newWall))
    }

    suspend fun deleteWall(wall: WallEntity) {
        envDao.deleteWall(wall)
        floorPlanEngine.recordAction(FloorPlanAction.RemoveWall(wall))
    }

    suspend fun addRoom(room: RoomEntity): Long {
        val id = envDao.insertRoom(room)
        floorPlanEngine.recordAction(FloorPlanAction.AddRoom(room.copy(id = id)))
        return id
    }

    suspend fun createRoomWithWalls(room: RoomEntity, walls: List<WallEntity>): Long {
        val roomId = envDao.insertRoom(room)
        val savedRoom = room.copy(id = roomId)
        val savedWalls = walls.map { w ->
            val wid = envDao.insertWall(w)
            w.copy(id = wid)
        }
        floorPlanEngine.recordAction(FloorPlanAction.AddRoomWithWalls(savedRoom, savedWalls))
        return roomId
    }

    suspend fun updateRoomWithWalls(
        oldRoom: RoomEntity,
        newRoom: RoomEntity,
        allFloorWalls: List<WallEntity>
    ) {
        envDao.updateRoom(newRoom)
        val matchingWalls = floorPlanEngine.findRoomPerimeterWalls(oldRoom, allFloorWalls)
        val updates = matchingWalls.map { w ->
            val updated = floorPlanEngine.transformWallForRoomChange(w, oldRoom, newRoom)
            envDao.updateWall(updated)
            w to updated
        }
        floorPlanEngine.recordAction(FloorPlanAction.UpdateRoomAndWalls(oldRoom, newRoom, updates))
    }

    suspend fun deleteRoomWithWalls(room: RoomEntity, allFloorWalls: List<WallEntity>) {
        val matchingWalls = floorPlanEngine.findRoomPerimeterWalls(room, allFloorWalls)
        matchingWalls.forEach { envDao.deleteWall(it) }
        envDao.deleteRoom(room)
        floorPlanEngine.recordAction(FloorPlanAction.RemoveRoomWithWalls(room, matchingWalls))
    }

    suspend fun addDoor(door: DoorEntity): Long {
        val id = envDao.insertDoor(door)
        floorPlanEngine.recordAction(FloorPlanAction.AddDoor(door.copy(id = id)))
        return id
    }

    suspend fun addWindow(window: WindowEntity): Long {
        val id = envDao.insertWindow(window)
        floorPlanEngine.recordAction(FloorPlanAction.AddWindow(window.copy(id = id)))
        return id
    }

    suspend fun undoLastFloorPlanAction() {
        val action = floorPlanEngine.popUndo() ?: return
        applyInverse(action)
    }

    suspend fun redoLastFloorPlanAction() {
        val action = floorPlanEngine.popRedo() ?: return
        applyForward(action)
    }

    private suspend fun applyInverse(action: FloorPlanAction) {
        when (action) {
            is FloorPlanAction.AddWall -> envDao.deleteWall(action.wall)
            is FloorPlanAction.RemoveWall -> envDao.insertWall(action.wall)
            is FloorPlanAction.UpdateWall -> envDao.updateWall(action.oldWall)
            is FloorPlanAction.AddRoom -> envDao.deleteRoom(action.room)
            is FloorPlanAction.RemoveRoom -> envDao.insertRoom(action.room)
            is FloorPlanAction.AddRoomWithWalls -> {
                action.walls.forEach { envDao.deleteWall(it) }
                envDao.deleteRoom(action.room)
            }
            is FloorPlanAction.RemoveRoomWithWalls -> {
                envDao.insertRoom(action.room)
                action.walls.forEach { envDao.insertWall(it) }
            }
            is FloorPlanAction.UpdateRoomAndWalls -> {
                envDao.updateRoom(action.oldRoom)
                action.wallUpdates.forEach { (oldW, _) -> envDao.updateWall(oldW) }
            }
            is FloorPlanAction.AddDoor -> envDao.deleteDoor(action.door)
            is FloorPlanAction.RemoveDoor -> envDao.insertDoor(action.door)
            is FloorPlanAction.AddWindow -> envDao.deleteWindow(action.window)
            is FloorPlanAction.RemoveWindow -> envDao.insertWindow(action.window)
            is FloorPlanAction.MoveCandidateMarker -> {
                devDao.getCandidateById(action.candidateId)?.let { c ->
                    devDao.updateCandidate(
                        c.copy(
                            userAdjustedX = action.oldX,
                            userAdjustedY = action.oldY,
                            userAdjustedZ = action.oldZ
                        )
                    )
                }
            }
        }
    }

    private suspend fun applyForward(action: FloorPlanAction) {
        when (action) {
            is FloorPlanAction.AddWall -> envDao.insertWall(action.wall)
            is FloorPlanAction.RemoveWall -> envDao.deleteWall(action.wall)
            is FloorPlanAction.UpdateWall -> envDao.updateWall(action.newWall)
            is FloorPlanAction.AddRoom -> envDao.insertRoom(action.room)
            is FloorPlanAction.RemoveRoom -> envDao.deleteRoom(action.room)
            is FloorPlanAction.AddRoomWithWalls -> {
                envDao.insertRoom(action.room)
                action.walls.forEach { envDao.insertWall(it) }
            }
            is FloorPlanAction.RemoveRoomWithWalls -> {
                action.walls.forEach { envDao.deleteWall(it) }
                envDao.deleteRoom(action.room)
            }
            is FloorPlanAction.UpdateRoomAndWalls -> {
                envDao.updateRoom(action.newRoom)
                action.wallUpdates.forEach { (_, newW) -> envDao.updateWall(newW) }
            }
            is FloorPlanAction.AddDoor -> envDao.insertDoor(action.door)
            is FloorPlanAction.RemoveDoor -> envDao.deleteDoor(action.door)
            is FloorPlanAction.AddWindow -> envDao.insertWindow(action.window)
            is FloorPlanAction.RemoveWindow -> envDao.deleteWindow(action.window)
            is FloorPlanAction.MoveCandidateMarker -> {
                devDao.getCandidateById(action.candidateId)?.let { c ->
                    devDao.updateCandidate(
                        c.copy(
                            userAdjustedX = action.newX,
                            userAdjustedY = action.newY,
                            userAdjustedZ = action.newZ
                        )
                    )
                }
            }
        }
    }

    suspend fun moveCandidateMarker(
        environmentId: Long,
        candidateId: Long,
        newX: Float,
        newY: Float,
        newZ: Float? = null,
        recordUndo: Boolean = true
    ) {
        val c = devDao.getCandidateById(candidateId) ?: return
        if (c.positionLocked) return
        if (recordUndo) {
            floorPlanEngine.recordAction(
                FloorPlanAction.MoveCandidateMarker(
                    candidateId = candidateId,
                    oldX = c.userAdjustedX,
                    oldY = c.userAdjustedY,
                    oldZ = c.userAdjustedZ,
                    newX = newX,
                    newY = newY,
                    newZ = newZ
                )
            )
        }
        // Strictly preserve estimatedX/Y/Z untouched!
        devDao.updateCandidate(
            c.copy(
                userAdjustedX = newX,
                userAdjustedY = newY,
                userAdjustedZ = newZ ?: c.userAdjustedZ
            )
        )
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = candidateId,
                actionType = "USER_MOVE_MARKER",
                actor = "USER",
                provenance = DataProvenance.USER_ENTERED,
                details = "Adjusted marker position to (%.2f, %.2f); algorithmic estimate preserved.".format(newX, newY)
            )
        )
    }

    suspend fun restoreEstimatedPosition(environmentId: Long, candidateId: Long) {
        val c = devDao.getCandidateById(candidateId) ?: return
        devDao.updateCandidate(
            c.copy(
                userAdjustedX = null,
                userAdjustedY = null,
                userAdjustedZ = null,
                userConfirmedX = null,
                userConfirmedY = null,
                userConfirmedZ = null,
                isUserConfirmed = false
            )
        )
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = candidateId,
                actionType = "RESTORE_ESTIMATED_POS",
                actor = "USER",
                provenance = DataProvenance.ALGORITHMIC_INFERENCE,
                details = "Cleared manual position override and restored algorithmic estimate."
            )
        )
    }

    suspend fun confirmCandidatePosition(environmentId: Long, candidateId: Long) {
        val c = devDao.getCandidateById(candidateId) ?: return
        val px = c.userAdjustedX ?: c.estimatedX ?: return
        val py = c.userAdjustedY ?: c.estimatedY ?: return
        val pz = c.userAdjustedZ ?: c.estimatedZ
        devDao.updateCandidate(
            c.copy(
                userConfirmedX = px,
                userConfirmedY = py,
                userConfirmedZ = pz,
                isUserConfirmed = true,
                isMarkedUnknown = false
            )
        )
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = candidateId,
                actionType = "CONFIRM_POSITION",
                actor = "USER",
                provenance = DataProvenance.USER_CONFIRMED,
                details = "Confirmed physical device position at (%.2f, %.2f).".format(px, py)
            )
        )
    }

    suspend fun updateCandidateMetadata(
        environmentId: Long,
        candidateId: Long,
        newName: String? = null,
        newCategory: DeviceCategory? = null,
        customCategoryName: String? = null,
        locked: Boolean? = null,
        hidden: Boolean? = null,
        removedFromPlot: Boolean? = null,
        markedUnknown: Boolean? = null,
        assignedFloorId: Long? = null,
        assignedRoomId: Long? = null,
        groupTag: String? = null
    ) {
        val c = devDao.getCandidateById(candidateId) ?: return
        val updated = c.copy(
            displayName = newName ?: c.displayName,
            category = newCategory ?: c.category,
            customCategoryName = if (newCategory != null) customCategoryName else c.customCategoryName,
            categoryProvenance = if (newCategory != null) DataProvenance.USER_ENTERED else c.categoryProvenance,
            positionLocked = locked ?: c.positionLocked,
            markerHidden = hidden ?: c.markerHidden,
            markerRemovedFromPlot = removedFromPlot ?: c.markerRemovedFromPlot,
            isMarkedUnknown = markedUnknown ?: c.isMarkedUnknown,
            assignedFloorId = assignedFloorId ?: c.assignedFloorId,
            assignedRoomId = assignedRoomId ?: c.assignedRoomId,
            groupTag = groupTag ?: c.groupTag
        )
        devDao.updateCandidate(updated)
        if (newCategory != null) {
            devDao.insertClassification(
                DeviceClassificationEntity(
                    candidateId = candidateId,
                    category = newCategory,
                    customName = customCategoryName,
                    provenance = DataProvenance.USER_ENTERED,
                    rationale = "User classification selection"
                )
            )
        }
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = candidateId,
                actionType = "UPDATE_CANDIDATE_META",
                actor = "USER",
                provenance = DataProvenance.USER_ENTERED,
                details = "Updated candidate '${updated.displayName}' (hidden=${updated.markerHidden}, removedFromPlot=${updated.markerRemovedFromPlot}, locked=${updated.positionLocked})"
            )
        )
    }

    suspend fun permanentlyDeleteCandidate(environmentId: Long, candidateId: Long) {
        val c = devDao.getCandidateById(candidateId) ?: return
        devDao.deleteCandidate(c)
        survDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = null,
                actionType = "PERMANENT_DELETE_CANDIDATE",
                actor = "USER",
                provenance = DataProvenance.USER_CONFIRMED,
                details = "Permanently deleted candidate #${c.id} ('${c.displayName}') and its observations."
            )
        )
    }

    suspend fun recomputeLocationEstimates(
        environmentId: Long,
        floorId: Long,
        algorithm: LocationAlgorithm
    ): List<LocationEstimateResult> {
        val floors = envDao.getFloorsOnce(environmentId)
        val targetFloor = floors.find { it.id == floorId } ?: floors.firstOrNull() ?: return emptyList()
        val walls = envDao.getWallsOnce(targetFloor.id)
        val rooms = envDao.getRoomsOnce(targetFloor.id)
        val cal = envDao.getCalibrationOnce(environmentId) ?: CalibrationSettingsEntity(environmentId = environmentId)
        val candidates = devDao.getCandidatesOnce(environmentId)
        val results = mutableListOf<LocationEstimateResult>()

        for (c in candidates) {
            val obs = devDao.getObservationsForCandidateOnce(c.id)
            if (obs.isEmpty()) continue
            val est = locationEstimator.estimateLocation(
                candidateId = c.id,
                targetFloor = targetFloor,
                allFloors = floors,
                observations = obs,
                walls = walls,
                calibration = cal,
                algorithm = algorithm
            ) ?: continue

            results.add(est)
            val containingRoom = floorPlanEngine.findContainingRoom(est.estimatedPosition, rooms)

            // Update ONLY estimatedX/Y/Z and uncertainty; NEVER overwrite userAdjusted or userConfirmed!
            devDao.updateCandidate(
                c.copy(
                    estimatedX = est.estimatedPosition.x,
                    estimatedY = est.estimatedPosition.y,
                    estimatedZ = if (est.verticalHeightKnown) est.estimatedPosition.z else null,
                    estimatedUncertaintyMeters = est.uncertaintyRadiusMeters,
                    assignedFloorId = c.assignedFloorId ?: est.floorId,
                    assignedRoomId = c.assignedRoomId ?: containingRoom?.id
                )
            )
            survDao.insertSpatialEstimate(
                SpatialEstimateEntity(
                    candidateId = c.id,
                    floorId = est.floorId,
                    algorithm = est.algorithm,
                    estimatedX = est.estimatedPosition.x,
                    estimatedY = est.estimatedPosition.y,
                    estimatedZ = if (est.verticalHeightKnown) est.estimatedPosition.z else null,
                    uncertaintyRadiusMeters = est.uncertaintyRadiusMeters,
                    verticalHeightKnown = est.verticalHeightKnown,
                    confidenceLabel = est.confidenceLabel,
                    sampleCount = est.sampleCount,
                    residualErrorMeters = est.residualErrorMeters,
                    limitationNote = est.limitationNote
                )
            )
        }
        return results
    }

    suspend fun startSurveySession(
        environmentId: Long,
        floorId: Long,
        name: String,
        mode: String,
        phoneHeightMeters: Float,
        isMounted: Boolean
    ): Long {
        return survDao.insertSession(
            SurveySessionEntity(
                environmentId = environmentId,
                floorId = floorId,
                name = name,
                surveyMode = mode,
                phoneHeightMeters = phoneHeightMeters,
                isMounted = isMounted
            )
        )
    }

    suspend fun endSurveySession(sessionId: Long) {
        val s = survDao.getSessionById(sessionId) ?: return
        survDao.updateSession(s.copy(endedAtMs = System.currentTimeMillis()))
    }

    suspend fun addSurveyPosition(pos: SurveyPositionEntity): Long = survDao.insertSurveyPosition(pos)

    suspend fun addAnnotation(annotation: UserAnnotationEntity): Long = survDao.insertAnnotation(annotation)
    suspend fun deleteAnnotation(annotation: UserAnnotationEntity) = survDao.deleteAnnotation(annotation)
    suspend fun addReconFinding(finding: ReconFindingEntity): Long = survDao.insertReconFinding(finding)
    suspend fun upsertCalibration(cal: CalibrationSettingsEntity) = envDao.upsertCalibration(cal)
    suspend fun upsertHeatmapConfig(config: HeatmapConfigurationEntity) = survDao.upsertHeatmapConfig(config)
    suspend fun searchExtractedStrings(query: String) = devDao.searchExtractedStrings(query)

    suspend fun applyScaleCalibration(floorId: Long, factor: Float) {
        val walls = envDao.getWallsOnce(floorId)
        walls.forEach { w ->
            envDao.updateWall(
                w.copy(
                    startX = w.startX * factor,
                    startY = w.startY * factor,
                    endX = w.endX * factor,
                    endY = w.endY * factor
                )
            )
        }
        val rooms = envDao.getRoomsOnce(floorId)
        rooms.forEach { r ->
            envDao.updateRoom(
                r.copy(
                    minX = r.minX * factor,
                    minY = r.minY * factor,
                    maxX = r.maxX * factor,
                    maxY = r.maxY * factor
                )
            )
        }
    }

    suspend fun runCorrelations(environmentId: Long) =
        correlationEngine.runEnvironmentCorrelationPass(environmentId)
}
