package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RfAtlasApplication
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.CorrelationEvidenceEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceCorrelationEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.ReportEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SpatialEstimateEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.UserQuestionAnswerEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.data.preferences.AppSettings
import com.example.domain.model.AnomalyRecord
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.DeviceSortOption
import com.example.domain.model.FloorPlanLayerVisibility
import com.example.domain.model.FloorPlanTool
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.HardwareDiagnostics
import com.example.domain.model.HeatmapGrid
import com.example.domain.model.HeatmapMetric
import com.example.domain.model.LiveSensorTelemetry
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.MacAddressAnalysis
import com.example.domain.model.PermissionDiagnostic
import com.example.domain.model.RadioTechnology
import com.example.domain.model.RssiStats
import com.example.domain.model.ScanSessionState
import com.example.domain.model.SpatialViewMode
import com.example.domain.model.WallMaterial
import com.example.engine.intelligence.IdentificationQuestion
import com.example.engine.mapping.ArMappingState
import com.example.engine.recon.OpticalInspectionState
import com.example.engine.reporting.ReportScope
import com.example.engine.rf.SurveyForegroundService
import com.example.engine.rf.WifiRttMeasurement
import com.example.engine.rf.WifiScanBatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RfAtlasApplication
    private val repo = app.repository
    private val settingsStore = app.settingsStore

    val appSettings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val environments: StateFlow<List<EnvironmentEntity>> = repo.observeEnvironments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeEnvironmentId = MutableStateFlow<Long?>(null)
    val activeEnvironmentId: StateFlow<Long?> = _activeEnvironmentId.asStateFlow()

    private val _activeFloorId = MutableStateFlow<Long?>(null)
    val activeFloorId: StateFlow<Long?> = _activeFloorId.asStateFlow()

    val floors: StateFlow<List<FloorEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeFloors(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val walls: StateFlow<List<WallEntity>> = _activeFloorId.flatMapLatest { fid ->
        if (fid == null) flowOf(emptyList()) else repo.observeWalls(fid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rooms: StateFlow<List<RoomEntity>> = _activeFloorId.flatMapLatest { fid ->
        if (fid == null) flowOf(emptyList()) else repo.observeRooms(fid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val doors: StateFlow<List<DoorEntity>> = _activeFloorId.flatMapLatest { fid ->
        if (fid == null) flowOf(emptyList()) else repo.observeDoors(fid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val windows: StateFlow<List<WindowEntity>> = _activeFloorId.flatMapLatest { fid ->
        if (fid == null) flowOf(emptyList()) else repo.observeWindows(fid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calibration: StateFlow<CalibrationSettingsEntity?> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(null) else repo.observeCalibration(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val candidates: StateFlow<List<DeviceCandidateEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeCandidates(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val addressIdentities: StateFlow<List<AddressIdentityEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeAddressIdentities(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val observations: StateFlow<List<DeviceObservationEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeObservations(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val correlations: StateFlow<List<DeviceCorrelationEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeCorrelations(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val correlationEvidence: StateFlow<List<CorrelationEvidenceEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeCorrelationEvidence(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<SurveySessionEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeSessions(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val surveyPositions: StateFlow<List<SurveyPositionEntity>> = _activeFloorId.flatMapLatest { fid ->
        if (fid == null) flowOf(emptyList()) else repo.observePositionsForFloor(fid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val annotations: StateFlow<List<UserAnnotationEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeAnnotations(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reconFindings: StateFlow<List<ReconFindingEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeReconFindings(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<ReportEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeReports(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditHistory: StateFlow<List<AuditHistoryEntity>> = _activeEnvironmentId.flatMapLatest { envId ->
        if (envId == null) flowOf(emptyList()) else repo.observeAuditHistory(envId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Selected Device Inspector flows
    private val _inspectedCandidateId = MutableStateFlow<Long?>(null)
    val inspectedCandidateId: StateFlow<Long?> = _inspectedCandidateId.asStateFlow()

    val inspectedCandidate: StateFlow<DeviceCandidateEntity?> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repo.observeCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val inspectedAddresses: StateFlow<List<AddressIdentityEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeAddressesForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedObservations: StateFlow<List<DeviceObservationEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeObservationsForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedRawMetadata: StateFlow<List<RawMetadataEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeRawMetadataForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedExtractedStrings: StateFlow<List<ExtractedStringEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeExtractedStringsForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedUserAnswers: StateFlow<List<UserQuestionAnswerEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeUserAnswers(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedSpatialEstimates: StateFlow<List<SpatialEstimateEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeSpatialEstimatesForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedAuditHistory: StateFlow<List<AuditHistoryEntity>> = _inspectedCandidateId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeAuditForCandidate(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Workspace UI & Map controls
    private val _viewMode = MutableStateFlow(SpatialViewMode.MODE_2D)
    val viewMode: StateFlow<SpatialViewMode> = _viewMode.asStateFlow()

    private val _activeTool = MutableStateFlow(FloorPlanTool.SELECT)
    val activeTool: StateFlow<FloorPlanTool> = _activeTool.asStateFlow()

    private val _activeWallMaterial = MutableStateFlow(WallMaterial.DRYWALL)
    val activeWallMaterial: StateFlow<WallMaterial> = _activeWallMaterial.asStateFlow()

    private val _layers = MutableStateFlow(FloorPlanLayerVisibility())
    val layers: StateFlow<FloorPlanLayerVisibility> = _layers.asStateFlow()

    private val _selectedCandidateIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedCandidateIds: StateFlow<Set<Long>> = _selectedCandidateIds.asStateFlow()

    private val _selectedWallId = MutableStateFlow<Long?>(null)
    val selectedWallId: StateFlow<Long?> = _selectedWallId.asStateFlow()

    private val _selectedRoomId = MutableStateFlow<Long?>(null)
    val selectedRoomId: StateFlow<Long?> = _selectedRoomId.asStateFlow()

    private val _showTutorial = MutableStateFlow(false)
    val showTutorial: StateFlow<Boolean> = _showTutorial.asStateFlow()
    private var initialTutorialChecked = false

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    // Live handset survey cursor & height
    private val _handsetPosition = MutableStateFlow(Coordinate3D(4.0f, 4.0f, 0f))
    val handsetPosition: StateFlow<Coordinate3D> = _handsetPosition.asStateFlow()

    private val _phoneHeightMeters = MutableStateFlow(1.25f)
    val phoneHeightMeters: StateFlow<Float> = _phoneHeightMeters.asStateFlow()

    private val _isMountedMode = MutableStateFlow(false)
    val isMountedMode: StateFlow<Boolean> = _isMountedMode.asStateFlow()

    // RF Scanner & Active Survey Session State
    private val _scanState = MutableStateFlow(ScanSessionState.IDLE)
    val scanState: StateFlow<ScanSessionState> = _scanState.asStateFlow()

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    private val _wifiEnabledInScan = MutableStateFlow(true)
    val wifiEnabledInScan: StateFlow<Boolean> = _wifiEnabledInScan.asStateFlow()

    private val _bleEnabledInScan = MutableStateFlow(true)
    val bleEnabledInScan: StateFlow<Boolean> = _bleEnabledInScan.asStateFlow()

    private val _btClassicEnabledInScan = MutableStateFlow(false)
    val btClassicEnabledInScan: StateFlow<Boolean> = _btClassicEnabledInScan.asStateFlow()

    val wifiBatchStatus: StateFlow<WifiScanBatchStatus> = app.wifiEngine.batchStatus
    val bleStatusMessage: StateFlow<String> = app.bleEngine.statusMessage
    val sensorTelemetry: StateFlow<LiveSensorTelemetry> = app.sensorEngine.telemetry
    val arMappingState: StateFlow<ArMappingState> = app.arController.state
    val opticalState: StateFlow<OpticalInspectionState> = app.opticalAnalyzer.state
    val opticalAnalyzer get() = app.opticalAnalyzer
    val acousticSpectrum = app.acousticEngine.spectrum
    val acousticRunning = app.acousticEngine.isRunning

    private val _rttResults = MutableStateFlow<List<WifiRttMeasurement>>(emptyList())
    val rttResults: StateFlow<List<WifiRttMeasurement>> = _rttResults.asStateFlow()

    private val _rttStatus = MutableStateFlow("Wi-Fi RTT idle.")
    val rttStatus: StateFlow<String> = _rttStatus.asStateFlow()

    // Algorithm & Heatmap
    private val _selectedAlgorithm = MutableStateFlow(LocationAlgorithm.WEIGHTED_LEAST_SQUARES)
    val selectedAlgorithm: StateFlow<LocationAlgorithm> = _selectedAlgorithm.asStateFlow()

    private val _heatmapMetric = MutableStateFlow(HeatmapMetric.SIGNAL_STRENGTH)
    val heatmapMetric: StateFlow<HeatmapMetric> = _heatmapMetric.asStateFlow()

    private val _heatmapTargetCandidateId = MutableStateFlow<Long?>(null)
    val heatmapTargetCandidateId: StateFlow<Long?> = _heatmapTargetCandidateId.asStateFlow()

    private val _heatmapSessionId = MutableStateFlow<Long?>(null)
    val heatmapSessionId: StateFlow<Long?> = _heatmapSessionId.asStateFlow()

    val heatmapGrid: StateFlow<HeatmapGrid?> = combine(
        floors,
        _activeFloorId,
        observations,
        walls,
        reconFindings,
        _heatmapMetric,
        _heatmapTargetCandidateId,
        _heatmapSessionId
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val floorList = arr[0] as List<FloorEntity>
        val fid = arr[1] as Long?
        @Suppress("UNCHECKED_CAST")
        val obsList = arr[2] as List<DeviceObservationEntity>
        @Suppress("UNCHECKED_CAST")
        val wallList = arr[3] as List<WallEntity>
        @Suppress("UNCHECKED_CAST")
        val reconList = arr[4] as List<ReconFindingEntity>
        val metric = arr[5] as HeatmapMetric
        val targetCand = arr[6] as Long?
        val targetSess = arr[7] as Long?

        val floor = floorList.find { it.id == fid } ?: return@combine null
        val filteredObs = obsList.filter { o ->
            (targetCand == null || o.candidateId == targetCand) &&
                (targetSess == null || o.sessionId == targetSess)
        }
        app.heatmapEngine.generateHeatmap(floor, filteredObs, wallList, reconList, metric)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val anomalies: StateFlow<List<AnomalyRecord>> = combine(
        candidates,
        addressIdentities,
        observations,
        sessions
    ) { cands, addrs, obs, sess ->
        app.anomalyDetector.analyzeEnvironment(cands, addrs, obs, sess)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Search & Sorting for Devices inventory
    private val _deviceSearchQuery = MutableStateFlow("")
    val deviceSearchQuery: StateFlow<String> = _deviceSearchQuery.asStateFlow()

    private val _deviceSortOption = MutableStateFlow(DeviceSortOption.LAST_OBSERVED)
    val deviceSortOption: StateFlow<DeviceSortOption> = _deviceSortOption.asStateFlow()

    private val _deviceRadioFilter = MutableStateFlow<RadioTechnology?>(null)
    val deviceRadioFilter: StateFlow<RadioTechnology?> = _deviceRadioFilter.asStateFlow()

    private val _asciiSearchResults = MutableStateFlow<List<ExtractedStringEntity>>(emptyList())
    val asciiSearchResults: StateFlow<List<ExtractedStringEntity>> = _asciiSearchResults.asStateFlow()

    private val _hardwareDiagnostics = MutableStateFlow<HardwareDiagnostics?>(null)
    val hardwareDiagnostics: StateFlow<HardwareDiagnostics?> = _hardwareDiagnostics.asStateFlow()

    private val _permissionDiagnostics = MutableStateFlow<List<PermissionDiagnostic>>(emptyList())
    val permissionDiagnostics: StateFlow<List<PermissionDiagnostic>> = _permissionDiagnostics.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _lastExportedFile = MutableStateFlow<File?>(null)
    val lastExportedFile: StateFlow<File?> = _lastExportedFile.asStateFlow()

    private var scanLoopJob: Job? = null

    init {
        app.sensorEngine.start()
        refreshDiagnostics()

        viewModelScope.launch {
            settingsStore.settingsFlow.collect { s ->
                _phoneHeightMeters.value = s.defaultPhoneHeightMeters
                if (_activeEnvironmentId.value == null && s.activeEnvironmentId != null) {
                    selectEnvironment(s.activeEnvironmentId)
                }
                if (!initialTutorialChecked) {
                    initialTutorialChecked = true
                    if (!s.hasCompletedTutorial) {
                        _showTutorial.value = true
                    }
                }
            }
        }

        // Auto-select first environment if none selected yet
        viewModelScope.launch {
            environments.collect { envs ->
                if (_activeEnvironmentId.value == null && envs.isNotEmpty()) {
                    selectEnvironment(envs.first().id)
                }
            }
        }

        // Auto-select first floor when floors list changes
        viewModelScope.launch {
            floors.collect { floorList ->
                if (floorList.isNotEmpty() && floorList.none { it.id == _activeFloorId.value }) {
                    _activeFloorId.value = floorList.first().id
                }
            }
        }

        // Keep AR/IMU mapping heading & optical tape-measure aim synchronized with live telemetry
        viewModelScope.launch {
            app.sensorEngine.telemetry.collect { tel ->
                app.arController.updateHeading(tel.headingDeg)
                app.arController.updateOpticalAim(tel)
            }
        }

        // Integrate step detector displacement for both active survey and IMU corner mapping
        viewModelScope.launch {
            app.sensorEngine.stepDisplacementDelta.collect { delta ->
                val tel = app.sensorEngine.telemetry.value
                if (app.arController.state.value.trackingActive) {
                    app.arController.applyImuStep(delta.first, delta.second, tel.headingDeg)
                }
                if (_scanState.value == ScanSessionState.SCANNING) {
                    val curr = _handsetPosition.value
                    val floor = floors.value.find { it.id == _activeFloorId.value }
                    val maxX = floor?.widthMeters ?: 25f
                    val maxY = floor?.heightMeters ?: 20f
                    _handsetPosition.value = Coordinate3D(
                        x = (curr.x + delta.first).coerceIn(0f, maxX),
                        y = (curr.y + delta.second).coerceIn(0f, maxY),
                        z = floor?.elevationMeters ?: 0f
                    )
                }
            }
        }
    }

    override fun onCleared() {
        stopScanningSession()
        app.sensorEngine.stop()
        app.arController.stopArSession()
        app.acousticEngine.stop()
        super.onCleared()
    }

    fun refreshDiagnostics() {
        _hardwareDiagnostics.value = app.diagnosticsInspector.inspectHardware()
        _permissionDiagnostics.value = app.diagnosticsInspector.inspectPermissions()
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun selectEnvironment(envId: Long) {
        _activeEnvironmentId.value = envId
        _activeFloorId.value = null
        _selectedCandidateIds.value = emptySet()
        _inspectedCandidateId.value = null
        viewModelScope.launch { settingsStore.setActiveEnvironmentId(envId) }
    }

    fun selectFloor(floorId: Long) {
        _activeFloorId.value = floorId
        val f = floors.value.find { it.id == floorId }
        if (f != null) {
            _handsetPosition.value = _handsetPosition.value.copy(z = f.elevationMeters)
        }
    }

    fun createEnvironment(name: String, description: String, locationLabel: String) {
        viewModelScope.launch {
            val (envId, floorId) = repo.createEnvironment(name.trim(), description.trim(), locationLabel.trim())
            _activeEnvironmentId.value = envId
            _activeFloorId.value = floorId
            settingsStore.setActiveEnvironmentId(envId)
            _statusBanner.value = "Created environment '$name'."
        }
    }

    fun deleteEnvironment(env: EnvironmentEntity) {
        viewModelScope.launch {
            repo.deleteEnvironment(env)
            if (_activeEnvironmentId.value == env.id) {
                _activeEnvironmentId.value = null
                _activeFloorId.value = null
            }
        }
    }

    fun addFloor(name: String, levelIndex: Int, elevationMeters: Float, ceilingHeightMeters: Float, widthM: Float, heightM: Float) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            val fid = repo.addFloor(envId, name, levelIndex, elevationMeters, ceilingHeightMeters, widthM, heightM)
            _activeFloorId.value = fid
        }
    }

    fun updateFloorBackground(uri: Uri?, opacity: Float, scaleMetersPerPx: Float, offsetX: Float, offsetY: Float, rotationDeg: Float) {
        val floor = floors.value.find { it.id == _activeFloorId.value } ?: return
        viewModelScope.launch {
            repo.updateFloor(
                floor.copy(
                    backgroundImageUri = uri?.toString() ?: floor.backgroundImageUri,
                    backgroundOpacity = opacity,
                    backgroundScaleMetersPerPx = scaleMetersPerPx,
                    backgroundOffsetX = offsetX,
                    backgroundOffsetY = offsetY,
                    backgroundRotationDeg = rotationDeg
                )
            )
        }
    }

    fun setViewMode(mode: SpatialViewMode) { _viewMode.value = mode }
    fun setActiveTool(tool: FloorPlanTool) {
        _activeTool.value = tool
        if (tool != FloorPlanTool.EDIT_WALL) {
            _selectedWallId.value = null
        }
        if (tool != FloorPlanTool.EDIT_ROOM && tool != FloorPlanTool.SELECT) {
            _selectedRoomId.value = null
        }
    }
    fun setActiveWallMaterial(mat: WallMaterial) { _activeWallMaterial.value = mat }
    fun selectWall(wallId: Long?) { _selectedWallId.value = wallId }
    fun selectRoom(roomId: Long?) { _selectedRoomId.value = roomId }
    fun updateLayers(transform: (FloorPlanLayerVisibility) -> FloorPlanLayerVisibility) {
        _layers.value = transform(_layers.value)
    }

    fun openTutorial() { _showTutorial.value = true }
    fun dismissTutorial(markCompleted: Boolean) {
        _showTutorial.value = false
        if (markCompleted) {
            viewModelScope.launch { settingsStore.setTutorialCompleted(true) }
        }
    }

    fun addWall(start: Coordinate3D, end: Coordinate3D, thicknessM: Float = 0.15f, origin: GeometryOrigin = GeometryOrigin.MANUAL_EDITOR) {
        val fid = _activeFloorId.value ?: return
        val floor = floors.value.find { it.id == fid }
        viewModelScope.launch {
            repo.addWall(
                WallEntity(
                    floorId = fid,
                    startX = start.x,
                    startY = start.y,
                    endX = end.x,
                    endY = end.y,
                    thicknessMeters = thicknessM,
                    heightMeters = floor?.ceilingHeightMeters ?: 2.8f,
                    material = _activeWallMaterial.value,
                    origin = origin
                )
            )
            syncUndoRedoFlags()
        }
    }

    fun updateWall(oldWall: WallEntity, newWall: WallEntity) {
        viewModelScope.launch {
            repo.updateWall(oldWall, newWall)
            syncUndoRedoFlags()
        }
    }

    fun deleteWall(wall: WallEntity) {
        viewModelScope.launch {
            repo.deleteWall(wall)
            if (_selectedWallId.value == wall.id) _selectedWallId.value = null
            syncUndoRedoFlags()
            _statusBanner.value = "Removed wall segment (Undo available)."
        }
    }

    fun createQuickRoomBox(
        roomName: String,
        widthMeters: Float,
        heightMeters: Float,
        attachDirection: String? = null,
        origin: GeometryOrigin = GeometryOrigin.MANUAL_EDITOR
    ) {
        val fid = _activeFloorId.value ?: return
        val floor = floors.value.find { it.id == fid }
        val floorRooms = rooms.value
        val anchor = floorRooms.find { it.id == _selectedRoomId.value }
        val w = widthMeters.coerceIn(1.2f, 40f)
        val h = heightMeters.coerceIn(1.2f, 40f)

        val bounds = if (anchor != null && attachDirection != null) {
            when (attachDirection) {
                "E" -> com.example.engine.mapping.RoomSnapResult(anchor.maxX, anchor.minY, anchor.maxX + w, anchor.minY + h)
                "W" -> com.example.engine.mapping.RoomSnapResult(anchor.minX - w, anchor.minY, anchor.minX, anchor.minY + h)
                "N" -> com.example.engine.mapping.RoomSnapResult(anchor.minX, anchor.minY - h, anchor.minX + w, anchor.minY)
                "S" -> com.example.engine.mapping.RoomSnapResult(anchor.minX, anchor.maxY, anchor.minX + w, anchor.maxY + h)
                else -> app.floorPlanEngine.suggestNextRoomBounds(w, h, floorRooms, anchor)
            }
        } else {
            app.floorPlanEngine.suggestNextRoomBounds(w, h, floorRooms, anchor)
        }

        val ch = floor?.ceilingHeightMeters ?: 2.8f
        val mat = _activeWallMaterial.value
        viewModelScope.launch {
            val boxWalls = listOf(
                WallEntity(floorId = fid, startX = bounds.minX, startY = bounds.minY, endX = bounds.maxX, endY = bounds.minY, heightMeters = ch, material = mat, origin = origin),
                WallEntity(floorId = fid, startX = bounds.maxX, startY = bounds.minY, endX = bounds.maxX, endY = bounds.maxY, heightMeters = ch, material = mat, origin = origin),
                WallEntity(floorId = fid, startX = bounds.maxX, startY = bounds.maxY, endX = bounds.minX, endY = bounds.maxY, heightMeters = ch, material = mat, origin = origin),
                WallEntity(floorId = fid, startX = bounds.minX, startY = bounds.maxY, endX = bounds.minX, endY = bounds.minY, heightMeters = ch, material = mat, origin = origin)
            )
            val newRoomId = repo.createRoomWithWalls(
                RoomEntity(
                    floorId = fid,
                    name = roomName.ifBlank { "Room ${floorRooms.size + 1}" },
                    roomType = "Room",
                    minX = bounds.minX,
                    minY = bounds.minY,
                    maxX = bounds.maxX,
                    maxY = bounds.maxY,
                    origin = origin
                ),
                boxWalls
            )
            _selectedRoomId.value = newRoomId
            _activeTool.value = FloorPlanTool.EDIT_ROOM
            syncUndoRedoFlags()
            _statusBanner.value = "Added '${roomName.ifBlank { "Room" }}' (%.1fm × %.1fm). Drag room to snap-attach to neighbors.".format(w, h)
        }
    }

    fun updateRoomBounds(oldRoom: RoomEntity, newRoom: RoomEntity) {
        viewModelScope.launch {
            repo.updateRoomWithWalls(oldRoom, newRoom, walls.value)
            syncUndoRedoFlags()
        }
    }

    fun renameRoom(room: RoomEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repo.updateRoomWithWalls(room, room.copy(name = newName.trim()), walls.value)
            syncUndoRedoFlags()
        }
    }

    fun deleteRoom(room: RoomEntity) {
        viewModelScope.launch {
            repo.deleteRoomWithWalls(room, walls.value)
            if (_selectedRoomId.value == room.id) _selectedRoomId.value = null
            syncUndoRedoFlags()
            _statusBanner.value = "Removed '${room.name}' and its perimeter walls (Undo available)."
        }
    }

    fun addRoom(name: String, minX: Float, minY: Float, maxX: Float, maxY: Float, roomType: String = "Room") {
        val fid = _activeFloorId.value ?: return
        viewModelScope.launch {
            repo.addRoom(RoomEntity(floorId = fid, name = name, roomType = roomType, minX = minX, minY = minY, maxX = maxX, maxY = maxY))
            syncUndoRedoFlags()
        }
    }

    fun addDoor(pos: Coordinate3D, angleDeg: Float = 0f) {
        val fid = _activeFloorId.value ?: return
        viewModelScope.launch {
            repo.addDoor(DoorEntity(floorId = fid, x = pos.x, y = pos.y, angleDeg = angleDeg))
            syncUndoRedoFlags()
        }
    }

    fun addWindow(pos: Coordinate3D, angleDeg: Float = 0f) {
        val fid = _activeFloorId.value ?: return
        viewModelScope.launch {
            repo.addWindow(WindowEntity(floorId = fid, x = pos.x, y = pos.y, angleDeg = angleDeg))
            syncUndoRedoFlags()
        }
    }

    fun applyScaleCalibration(p1: Coordinate3D, p2: Coordinate3D, knownDistanceMeters: Float) {
        val fid = _activeFloorId.value ?: return
        val factor = app.floorPlanEngine.scaleCalibrationFactor(p1, p2, knownDistanceMeters)
        viewModelScope.launch {
            repo.applyScaleCalibration(fid, factor)
            _statusBanner.value = "Scale calibrated (factor %.3fx).".format(factor)
        }
    }

    fun undoFloorPlan() {
        viewModelScope.launch {
            repo.undoLastFloorPlanAction()
            syncUndoRedoFlags()
        }
    }

    fun redoFloorPlan() {
        viewModelScope.launch {
            repo.redoLastFloorPlanAction()
            syncUndoRedoFlags()
        }
    }

    private fun syncUndoRedoFlags() {
        _canUndo.value = app.floorPlanEngine.canUndo()
        _canRedo.value = app.floorPlanEngine.canRedo()
    }

    fun setHandsetPosition(pos: Coordinate3D) {
        _handsetPosition.value = pos
    }

    fun setPhoneHeight(meters: Float) {
        val clamped = meters.coerceIn(0.1f, 3.5f)
        _phoneHeightMeters.value = clamped
        viewModelScope.launch { settingsStore.setDefaultPhoneHeight(clamped) }
    }

    fun setMountedMode(mounted: Boolean) { _isMountedMode.value = mounted }

    fun toggleCandidateSelection(candidateId: Long, multiSelect: Boolean = false) {
        if (multiSelect) {
            val curr = _selectedCandidateIds.value
            _selectedCandidateIds.value = if (candidateId in curr) curr - candidateId else curr + candidateId
        } else {
            _selectedCandidateIds.value = setOf(candidateId)
        }
    }

    fun openDeviceInspector(candidateId: Long) {
        _inspectedCandidateId.value = candidateId
        _selectedCandidateIds.value = setOf(candidateId)
    }

    fun closeDeviceInspector() {
        _inspectedCandidateId.value = null
    }

    fun moveCandidateMarker(candidateId: Long, newPos: Coordinate3D) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            repo.moveCandidateMarker(envId, candidateId, newPos.x, newPos.y, newPos.z)
            syncUndoRedoFlags()
        }
    }

    fun restoreCandidateEstimatedPosition(candidateId: Long) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            repo.restoreEstimatedPosition(envId, candidateId)
            _statusBanner.value = "Restored algorithmic estimated position."
        }
    }

    fun confirmCandidatePosition(candidateId: Long) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            repo.confirmCandidatePosition(envId, candidateId)
            _statusBanner.value = "Position marked as User-Confirmed."
        }
    }

    fun updateCandidateMetadata(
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
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            repo.updateCandidateMetadata(
                envId, candidateId, newName, newCategory, customCategoryName,
                locked, hidden, removedFromPlot, markedUnknown, assignedFloorId, assignedRoomId, groupTag
            )
        }
    }

    fun permanentlyDeleteCandidate(candidateId: Long) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            repo.permanentlyDeleteCandidate(envId, candidateId)
            if (_inspectedCandidateId.value == candidateId) _inspectedCandidateId.value = null
            _selectedCandidateIds.value = _selectedCandidateIds.value - candidateId
        }
    }

    // RF Discovery & Survey Session Controls
    fun setRadioToggles(wifi: Boolean, ble: Boolean, btClassic: Boolean) {
        _wifiEnabledInScan.value = wifi
        _bleEnabledInScan.value = ble
        _btClassicEnabledInScan.value = btClassic
    }

    fun startScanningSession(sessionName: String = "Survey ${System.currentTimeMillis() % 10000}", mode: String = "WALKTHROUGH") {
        val envId = _activeEnvironmentId.value
        val fid = _activeFloorId.value
        if (envId == null || fid == null) {
            _statusBanner.value = "Select or create an Environment first."
            return
        }
        refreshDiagnostics()

        viewModelScope.launch {
            val sessId = _activeSessionId.value ?: repo.startSurveySession(
                environmentId = envId,
                floorId = fid,
                name = sessionName,
                mode = mode,
                phoneHeightMeters = _phoneHeightMeters.value,
                isMounted = _isMountedMode.value
            )
            _activeSessionId.value = sessId
            _scanState.value = ScanSessionState.SCANNING

            startForegroundNotificationService()

            if (_wifiEnabledInScan.value) {
                app.wifiEngine.startListening { aps, status ->
                    viewModelScope.launch(Dispatchers.IO) {
                        val pos = _handsetPosition.value
                        val h = _phoneHeightMeters.value
                        val tel = sensorTelemetry.value
                        aps.forEach { ap ->
                            app.ingestionPipeline.ingestWifiObservation(
                                environmentId = envId,
                                floorId = fid,
                                sessionId = sessId,
                                surveyPositionId = null,
                                ap = ap,
                                handsetPos = pos,
                                phoneHeightMeters = h,
                                headingDeg = tel.headingDeg,
                                pitchDeg = tel.pitchDeg,
                                rollDeg = tel.rollDeg
                            )
                        }
                        if (status.isThrottled) {
                            _scanState.value = ScanSessionState.THROTTLED
                        }
                    }
                }
                val initStatus = app.wifiEngine.triggerScan()
                if (initStatus.isThrottled) _scanState.value = ScanSessionState.THROTTLED
            }

            if (_bleEnabledInScan.value) {
                app.bleEngine.startScan(includeClassicDiscovery = _btClassicEnabledInScan.value) { pkt ->
                    viewModelScope.launch(Dispatchers.IO) {
                        val pos = _handsetPosition.value
                        val h = _phoneHeightMeters.value
                        val tel = sensorTelemetry.value
                        app.ingestionPipeline.ingestBleObservation(
                            environmentId = envId,
                            floorId = fid,
                            sessionId = sessId,
                            surveyPositionId = null,
                            packet = pkt,
                            handsetPos = pos,
                            phoneHeightMeters = h,
                            headingDeg = tel.headingDeg,
                            pitchDeg = tel.pitchDeg,
                            rollDeg = tel.rollDeg
                        )
                    }
                }
            }

            // Periodic Wi-Fi polling loop honoring battery-aware setting
            scanLoopJob?.cancel()
            scanLoopJob = viewModelScope.launch {
                while (isActive && (_scanState.value == ScanSessionState.SCANNING || _scanState.value == ScanSessionState.THROTTLED)) {
                    delay(appSettings.value.wifiScanIntervalSec * 1000L)
                    if (_wifiEnabledInScan.value && _scanState.value != ScanSessionState.PAUSED) {
                        app.wifiEngine.triggerScan()
                    }
                }
            }
        }
    }

    fun triggerManualWifiRescan() {
        if (_activeEnvironmentId.value == null) return
        val status = app.wifiEngine.triggerScan()
        _statusBanner.value = status.diagnosticMessage
    }

    fun pauseScanningSession() {
        _scanState.value = ScanSessionState.PAUSED
        app.bleEngine.stopScan()
        val intent = Intent(app, SurveyForegroundService::class.java).apply { action = SurveyForegroundService.ACTION_PAUSE }
        runCatching { app.startService(intent) }
    }

    fun resumeScanningSession() {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        val sessId = _activeSessionId.value ?: return
        _scanState.value = ScanSessionState.SCANNING
        if (_bleEnabledInScan.value) {
            app.bleEngine.startScan(_btClassicEnabledInScan.value) { pkt ->
                viewModelScope.launch(Dispatchers.IO) {
                    val pos = _handsetPosition.value
                    val h = _phoneHeightMeters.value
                    val tel = sensorTelemetry.value
                    app.ingestionPipeline.ingestBleObservation(
                        envId, fid, sessId, null, pkt, pos, h, tel.headingDeg, tel.pitchDeg, tel.rollDeg
                    )
                }
            }
        }
        if (_wifiEnabledInScan.value) app.wifiEngine.triggerScan()
        val intent = Intent(app, SurveyForegroundService::class.java).apply { action = SurveyForegroundService.ACTION_RESUME }
        runCatching { app.startService(intent) }
    }

    fun stopScanningSession() {
        scanLoopJob?.cancel()
        scanLoopJob = null
        app.wifiEngine.stopListening()
        app.bleEngine.stopScan()
        _scanState.value = ScanSessionState.STOPPED
        val sessId = _activeSessionId.value
        _activeSessionId.value = null
        if (sessId != null) {
            viewModelScope.launch { repo.endSurveySession(sessId) }
        }
        val intent = Intent(app, SurveyForegroundService::class.java).apply { action = SurveyForegroundService.ACTION_STOP }
        runCatching { app.startService(intent) }
    }

    private fun startForegroundNotificationService() {
        val intent = Intent(app, SurveyForegroundService::class.java).apply {
            action = SurveyForegroundService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(intent)
            } else {
                app.startService(intent)
            }
        }
    }

    fun recordSurveyCheckpoint(label: String = "Point") {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        val pos = _handsetPosition.value
        val tel = sensorTelemetry.value
        val h = _phoneHeightMeters.value
        viewModelScope.launch {
            val sessId = _activeSessionId.value ?: repo.startSurveySession(
                envId, fid, "Manual Survey", "STATIONARY", h, _isMountedMode.value
            ).also { _activeSessionId.value = it }

            repo.addSurveyPosition(
                SurveyPositionEntity(
                    sessionId = sessId,
                    floorId = fid,
                    x = pos.x,
                    y = pos.y,
                    z = pos.z,
                    phoneHeightMeters = h,
                    headingDeg = tel.headingDeg,
                    accuracyMeters = 0.8f,
                    label = label
                )
            )
            if (_wifiEnabledInScan.value) app.wifiEngine.triggerScan()
            _statusBanner.value = "Marked survey position at (%.1fm, %.1fm) h=%.2fm hdg=%.0f°".format(pos.x, pos.y, h, tel.headingDeg)
        }
    }

    fun runLocationEstimation(algorithm: LocationAlgorithm = _selectedAlgorithm.value) {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        _selectedAlgorithm.value = algorithm
        viewModelScope.launch(Dispatchers.Default) {
            val res = repo.recomputeLocationEstimates(envId, fid, algorithm)
            _statusBanner.value = "Updated spatial estimates for ${res.size} device(s) using ${algorithm.label}."
        }
    }

    fun runCorrelationAnalysis() {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val found = repo.runCorrelations(envId)
            _statusBanner.value = "Correlation pass finished: ${found.size} new relationship suggestion(s)."
        }
    }

    fun confirmAndMergeCandidates(primaryId: Long, secondaryId: Long, correlationId: Long? = null) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            app.correlationEngine.confirmAndMergeCandidates(envId, primaryId, secondaryId, correlationId)
            _statusBanner.value = "Merged candidate #$secondaryId into #$primaryId (historical addresses preserved)."
        }
    }

    fun separateAddressIdentity(addressIdentityId: Long) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            val newId = app.correlationEngine.separateAddressToNewCandidate(envId, addressIdentityId)
            if (newId != null) {
                _statusBanner.value = "Separated address into new candidate #$newId."
            }
        }
    }

    fun rejectCorrelation(correlationId: Long) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            app.correlationEngine.rejectCorrelation(envId, correlationId)
        }
    }

    fun saveUserQuestionAnswer(candidateId: Long, question: IdentificationQuestion, answer: String) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch {
            app.userIdEngine.saveAnswer(envId, candidateId, question, answer)
        }
    }

    fun addAnnotation(title: String, body: String, pos: Coordinate3D, candidateId: Long? = null, category: String = "GENERAL") {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        viewModelScope.launch {
            repo.addAnnotation(
                UserAnnotationEntity(
                    environmentId = envId,
                    floorId = fid,
                    candidateId = candidateId,
                    x = pos.x,
                    y = pos.y,
                    z = pos.z,
                    title = title,
                    body = body,
                    category = category
                )
            )
        }
    }

    // Heatmap & Search controls
    fun setHeatmapMetric(metric: HeatmapMetric) { _heatmapMetric.value = metric }
    fun setHeatmapTargetCandidate(candidateId: Long?) { _heatmapTargetCandidateId.value = candidateId }
    fun setHeatmapSession(sessionId: Long?) { _heatmapSessionId.value = sessionId }
    fun setDeviceSearchQuery(q: String) {
        _deviceSearchQuery.value = q
        viewModelScope.launch {
            _asciiSearchResults.value = if (q.length >= 2) repo.searchExtractedStrings(q) else emptyList()
        }
    }
    fun setDeviceSortOption(opt: DeviceSortOption) { _deviceSortOption.value = opt }
    fun setDeviceRadioFilter(tech: RadioTechnology?) { _deviceRadioFilter.value = tech }

    // Calibration & Settings
    fun updateCalibration(updated: CalibrationSettingsEntity) {
        viewModelScope.launch {
            repo.upsertCalibration(updated.copy(updatedAtMs = System.currentTimeMillis()))
            app.sensorEngine.setCompassCorrectionDeg(updated.compassDeclinationDeg)
            _statusBanner.value = "Calibration settings saved."
        }
    }

    fun importOuiRegistry(rawText: String) {
        val count = app.ouiDatabase.importOuiData(rawText)
        _statusBanner.value = "Imported $count OUI vendor mapping(s) into local registry."
    }

    fun setDarkTheme(enabled: Boolean) { viewModelScope.launch { settingsStore.setDarkTheme(enabled) } }
    fun setBatteryAware(enabled: Boolean) { viewModelScope.launch { settingsStore.setBatteryAwareScanning(enabled) } }
    fun setWifiInterval(sec: Int) { viewModelScope.launch { settingsStore.setWifiIntervalSec(sec) } }

    // Additional Reconnaissance Modules
    fun recordMagnetometerSample() {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        val tel = sensorTelemetry.value
        val pos = _handsetPosition.value
        val delta = tel.magneticFieldUt - tel.baselineMagneticUt
        viewModelScope.launch {
            repo.addReconFinding(
                ReconFindingEntity(
                    environmentId = envId,
                    floorId = fid,
                    moduleType = "MAGNETOMETER",
                    x = pos.x,
                    y = pos.y,
                    z = pos.z,
                    measuredValue = tel.magneticFieldUt,
                    unit = "µT",
                    summary = "Field %.1f µT (Δ %+.1f µT vs baseline %.1f µT)".format(tel.magneticFieldUt, delta, tel.baselineMagneticUt),
                    limitationNote = "Magnetic anomalies reflect ferromagnetic metal or DC/AC currents; NOT a definitive electronic device detection."
                )
            )
            _statusBanner.value = "Logged magnetometer sample: %.1f µT".format(tel.magneticFieldUt)
        }
    }

    fun calibrateMagnetometerBaseline() {
        app.sensorEngine.calibrateMagneticBaseline()
        _statusBanner.value = "Magnetometer baseline calibrated to %.1f µT.".format(sensorTelemetry.value.magneticFieldUt)
    }

    fun logOpticalAnnotation(summary: String) {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        val pos = _handsetPosition.value
        viewModelScope.launch {
            repo.addReconFinding(
                ReconFindingEntity(
                    environmentId = envId,
                    floorId = fid,
                    moduleType = "OPTICAL",
                    x = pos.x,
                    y = pos.y,
                    z = pos.z,
                    measuredValue = opticalState.value.hotspots.size.toFloat(),
                    unit = "hotspots",
                    summary = summary,
                    limitationNote = opticalState.value.disclaimer
                )
            )
            _statusBanner.value = "Logged optical inspection note."
        }
    }

    fun runWifiRttRanging() {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value ?: return
        val pos = _handsetPosition.value
        app.wifiRttEngine.rangeResponderAps { results, msg ->
            _rttResults.value = results
            _rttStatus.value = msg
            viewModelScope.launch {
                results.filter { it.statusSuccess }.forEach { r ->
                    repo.addReconFinding(
                        ReconFindingEntity(
                            environmentId = envId,
                            floorId = fid,
                            moduleType = "WIFI_RTT",
                            x = pos.x,
                            y = pos.y,
                            z = pos.z,
                            measuredValue = (r.distanceMm ?: 0) / 1000f,
                            unit = "m",
                            summary = "RTT ${r.bssid}: ${(r.distanceMm ?: 0) / 1000f}m ± ${(r.distanceStdDevMm ?: 0) / 1000f}m",
                            limitationNote = "Requires IEEE 802.11mc/az responder APs."
                        )
                    )
                }
            }
        }
    }

    fun toggleAcousticAnalysis(enable: Boolean) {
        if (enable) {
            val started = app.acousticEngine.start(viewModelScope)
            if (!started) _statusBanner.value = "Microphone permission required for optional Acoustic FFT."
        } else {
            app.acousticEngine.stop()
        }
    }

    // ARCore & IMU Camera-Assisted Mapping helpers
    fun startArMapping(): Boolean {
        val started = app.arController.startArSessionIfSupported()
        if (!started) {
            val pos = _handsetPosition.value
            app.arController.startFallbackSession(
                initialPose = Coordinate3D(pos.x, pos.y, _phoneHeightMeters.value),
                headingDeg = sensorTelemetry.value.headingDeg
            )
        }
        return started
    }

    fun pollArMapping() = app.arController.pollArFrame()
    fun stopArMapping() = app.arController.stopArSession()
    fun captureArCorner() = app.arController.captureAnchorPoint(app.arController.state.value.currentPose)
    fun undoArCorner() = app.arController.undoLastCapturedCorner()
    fun clearArCorners() = app.arController.clearCapturedCorners()
    fun nudgeArPoseForward(meters: Float) = app.arController.nudgePoseForward(meters, sensorTelemetry.value.headingDeg)
    fun nudgeArPoseCartesian(dx: Float, dy: Float) = app.arController.nudgePoseCartesian(dx, dy)
    fun resetArOrigin() {
        val pos = _handsetPosition.value
        app.arController.resetPoseOrigin(Coordinate3D(pos.x, pos.y, _phoneHeightMeters.value))
    }

    fun commitArWalls(closeLoop: Boolean) {
        val fid = _activeFloorId.value ?: return
        val built = app.arController.buildWallsFromCapturedCorners(fid, closeLoop)
        if (built.isNotEmpty()) {
            viewModelScope.launch {
                repo.addWallsBatch(built)
                app.arController.clearCapturedCorners()
                syncUndoRedoFlags()
                _activeTool.value = FloorPlanTool.EDIT_WALL
                _statusBanner.value = "Built ${built.size} corner-plotted wall(s). Drag handles to fine-tune."
            }
        }
    }

    fun commitDiscoveredPlaneWalls() {
        val fid = _activeFloorId.value ?: return
        val built = app.arController.buildWallsFromDiscoveredPlanes(fid)
        if (built.isNotEmpty()) {
            viewModelScope.launch {
                repo.addWallsBatch(built)
                app.arController.clearDiscoveredWalls()
                syncUndoRedoFlags()
                _activeTool.value = FloorPlanTool.EDIT_WALL
                _statusBanner.value = "Added ${built.size} AR-discovered vertical wall(s) to floor plan."
            }
        }
    }

    // Camera Tape Measure controls
    fun setCameraMeasureHeight(meters: Float) {
        app.sensorEngine.setOpticalCameraHoldHeight(meters)
        app.arController.setCameraHoldHeight(meters)
    }

    fun updateCameraViewport(w: Int, h: Int) = app.arController.updateViewportSize(w, h)
    fun pinCameraMeasureA() { app.arController.pinMeasurePointA() }
    fun pinCameraMeasureB(assignToWidth: Boolean? = null) { app.arController.pinMeasurePointB(assignToWidth) }
    fun captureWallSpanFromFeet(assignToWidth: Boolean? = null) { app.arController.captureSpanFromFeet(assignToWidth) }
    fun setManualMeasuredDimensions(w: Float?, l: Float?) = app.arController.setMeasuredDimensions(w, l)
    fun clearCameraMeasure() = app.arController.clearMeasurePoints()

    fun buildSingleWallFromCameraMeasure(lengthMeters: Float) {
        val pos = _handsetPosition.value
        val rad = Math.toRadians(sensorTelemetry.value.headingDeg.toDouble())
        val endX = pos.x + (kotlin.math.sin(rad) * lengthMeters).toFloat()
        val endY = pos.y - (kotlin.math.cos(rad) * lengthMeters).toFloat()
        addWall(
            start = pos,
            end = Coordinate3D(endX, endY, pos.z),
            origin = GeometryOrigin.ARCORE_ASSISTED
        )
        _activeTool.value = FloorPlanTool.EDIT_WALL
        _statusBanner.value = "Added %.2fm camera-measured wall segment.".format(lengthMeters)
    }

    // Reporting & Backup
    fun exportReport(scope: ReportScope, format: String) {
        val envId = _activeEnvironmentId.value ?: return
        val fid = _activeFloorId.value
        viewModelScope.launch(Dispatchers.IO) {
            val file = if (format == "PDF") {
                app.reportExportEngine.exportPdfReport(envId, scope, fid, _selectedCandidateIds.value, anomalies.value)
            } else {
                app.reportExportEngine.exportCsv(envId, scope, fid, _selectedCandidateIds.value, _activeSessionId.value, anomalies.value)
            }
            _lastExportedFile.value = file
            _statusBanner.value = "Generated $format report: ${file.name}"
        }
    }

    fun exportProjectBackupToUri(uri: Uri) {
        val envId = _activeEnvironmentId.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = app.reportExportEngine.exportProjectJson(envId)
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                _statusBanner.value = "Complete project JSON backup saved."
            }.onFailure { err ->
                _statusBanner.value = "Backup export failed: ${err.localizedMessage}"
            }
        }
    }

    fun restoreProjectBackupFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = app.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    ?: error("Cannot read selected file.")
                val newEnvId = app.reportExportEngine.importProjectJson(json)
                selectEnvironment(newEnvId)
                _statusBanner.value = "Restored complete project backup (#$newEnvId)."
            }.onFailure { err ->
                _statusBanner.value = "Restore failed: ${err.localizedMessage}"
            }
        }
    }

    // Pure calculation helpers exposed to UI
    fun analyzeMac(address: String): MacAddressAnalysis = app.macAnalyzer.analyze(address)

    fun computeStats(obs: List<DeviceObservationEntity>): RssiStats? {
        val floor = floors.value.find { it.id == _activeFloorId.value }
        val area = (floor?.widthMeters ?: 18f) * (floor?.heightMeters ?: 14f)
        return app.locationEstimator.computeRssiStats(obs, area)
    }

    fun computeDirectionalBins(obs: List<DeviceObservationEntity>) =
        app.locationEstimator.computeDirectionalPolarBins(obs, 30f)

    fun getStandardQuestions() = app.userIdEngine.standardQuestions
    fun getOuiEntryCount() = app.ouiDatabase.getRegistryEntryCount()
    fun getThermalNotice() = app.thermalAdapter.getLimitationNotice()
    fun getSdrNotice() = app.sdrAdapter.getLimitationNotice()
}
