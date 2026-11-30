package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.GeometryOrigin
import com.example.ui.components.CameraMappingDialog
import com.example.ui.components.DeviceInspectorSheet
import com.example.ui.components.TutorialOverlayDialog
import com.example.ui.screens.AnomaliesScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.FloorPlanWorkspaceScreen
import com.example.ui.screens.HeatmapScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.RfScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SurveyScreen
import com.example.ui.theme.RfAtlasTheme
import com.example.ui.viewmodel.MainViewModel

object RfRoutes {
    const val PROJECTS = "projects"
    const val FLOOR_PLAN = "floor_plan"
    const val RF_SCANNER = "rf_scanner"
    const val SURVEY = "survey"
    const val DEVICES = "devices"
    const val HEATMAP = "heatmap"
    const val ANOMALIES = "anomalies"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
}

data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val primaryBar: Boolean
)

val ALL_DESTINATIONS = listOf(
    NavDestinationItem(RfRoutes.PROJECTS, "Projects", Icons.Default.FolderOpen, true),
    NavDestinationItem(RfRoutes.FLOOR_PLAN, "Floor Plan", Icons.Default.Map, true),
    NavDestinationItem(RfRoutes.RF_SCANNER, "RF Scan", Icons.Default.Radar, true),
    NavDestinationItem(RfRoutes.SURVEY, "Survey", Icons.Default.Explore, true),
    NavDestinationItem(RfRoutes.DEVICES, "Devices", Icons.Default.DevicesOther, true),
    NavDestinationItem(RfRoutes.HEATMAP, "Heatmap", Icons.Default.Whatshot, false),
    NavDestinationItem(RfRoutes.ANOMALIES, "Anomalies", Icons.Default.WarningAmber, false),
    NavDestinationItem(RfRoutes.REPORTS, "Reports", Icons.Default.Description, false),
    NavDestinationItem(RfRoutes.SETTINGS, "Settings", Icons.Default.Settings, false)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RfAtlasApp(viewModel: MainViewModel) {
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val environments by viewModel.environments.collectAsStateWithLifecycle()
    val activeEnvId by viewModel.activeEnvironmentId.collectAsStateWithLifecycle()
    val floors by viewModel.floors.collectAsStateWithLifecycle()
    val activeFloorId by viewModel.activeFloorId.collectAsStateWithLifecycle()
    val rooms by viewModel.rooms.collectAsStateWithLifecycle()
    val walls by viewModel.walls.collectAsStateWithLifecycle()
    val doors by viewModel.doors.collectAsStateWithLifecycle()
    val windows by viewModel.windows.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()
    val addresses by viewModel.addressIdentities.collectAsStateWithLifecycle()
    val observations by viewModel.observations.collectAsStateWithLifecycle()
    val correlations by viewModel.correlations.collectAsStateWithLifecycle()
    val correlationEvidence by viewModel.correlationEvidence.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val surveyPositions by viewModel.surveyPositions.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.collectAsStateWithLifecycle()
    val reconFindings by viewModel.reconFindings.collectAsStateWithLifecycle()
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val anomalies by viewModel.anomalies.collectAsStateWithLifecycle()

    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
    val activeWallMaterial by viewModel.activeWallMaterial.collectAsStateWithLifecycle()
    val layers by viewModel.layers.collectAsStateWithLifecycle()
    val selectedCandidateIds by viewModel.selectedCandidateIds.collectAsStateWithLifecycle()
    val selectedWallId by viewModel.selectedWallId.collectAsStateWithLifecycle()
    val selectedRoomId by viewModel.selectedRoomId.collectAsStateWithLifecycle()
    val showTutorial by viewModel.showTutorial.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    val handsetPosition by viewModel.handsetPosition.collectAsStateWithLifecycle()
    val phoneHeightMeters by viewModel.phoneHeightMeters.collectAsStateWithLifecycle()
    val isMountedMode by viewModel.isMountedMode.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val wifiEnabledInScan by viewModel.wifiEnabledInScan.collectAsStateWithLifecycle()
    val bleEnabledInScan by viewModel.bleEnabledInScan.collectAsStateWithLifecycle()
    val btClassicEnabledInScan by viewModel.btClassicEnabledInScan.collectAsStateWithLifecycle()
    val wifiBatchStatus by viewModel.wifiBatchStatus.collectAsStateWithLifecycle()
    val bleStatusMessage by viewModel.bleStatusMessage.collectAsStateWithLifecycle()
    val rttStatus by viewModel.rttStatus.collectAsStateWithLifecycle()
    val rttResults by viewModel.rttResults.collectAsStateWithLifecycle()

    val sensorTelemetry by viewModel.sensorTelemetry.collectAsStateWithLifecycle()
    val arMappingState by viewModel.arMappingState.collectAsStateWithLifecycle()
    val opticalState by viewModel.opticalState.collectAsStateWithLifecycle()
    val acousticSpectrum by viewModel.acousticSpectrum.collectAsStateWithLifecycle()
    val acousticRunning by viewModel.acousticRunning.collectAsStateWithLifecycle()

    val selectedAlgorithm by viewModel.selectedAlgorithm.collectAsStateWithLifecycle()
    val heatmapMetric by viewModel.heatmapMetric.collectAsStateWithLifecycle()
    val heatmapTargetCandidateId by viewModel.heatmapTargetCandidateId.collectAsStateWithLifecycle()
    val heatmapSessionId by viewModel.heatmapSessionId.collectAsStateWithLifecycle()
    val heatmapGrid by viewModel.heatmapGrid.collectAsStateWithLifecycle()

    val deviceSearchQuery by viewModel.deviceSearchQuery.collectAsStateWithLifecycle()
    val asciiSearchResults by viewModel.asciiSearchResults.collectAsStateWithLifecycle()
    val deviceSortOption by viewModel.deviceSortOption.collectAsStateWithLifecycle()
    val deviceRadioFilter by viewModel.deviceRadioFilter.collectAsStateWithLifecycle()

    val hardwareDiagnostics by viewModel.hardwareDiagnostics.collectAsStateWithLifecycle()
    val permissionDiagnostics by viewModel.permissionDiagnostics.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val lastExportedFile by viewModel.lastExportedFile.collectAsStateWithLifecycle()

    // Inspector flows
    val inspectedCandidate by viewModel.inspectedCandidate.collectAsStateWithLifecycle()
    val inspectedAddresses by viewModel.inspectedAddresses.collectAsStateWithLifecycle()
    val inspectedObservations by viewModel.inspectedObservations.collectAsStateWithLifecycle()
    val inspectedRawMetadata by viewModel.inspectedRawMetadata.collectAsStateWithLifecycle()
    val inspectedExtractedStrings by viewModel.inspectedExtractedStrings.collectAsStateWithLifecycle()
    val inspectedUserAnswers by viewModel.inspectedUserAnswers.collectAsStateWithLifecycle()
    val inspectedSpatialEstimates by viewModel.inspectedSpatialEstimates.collectAsStateWithLifecycle()
    val inspectedAuditHistory by viewModel.inspectedAuditHistory.collectAsStateWithLifecycle()

    val activeEnvironment = remember(environments, activeEnvId) { environments.find { it.id == activeEnvId } }
    val activeFloor = remember(floors, activeFloorId) { floors.find { it.id == activeFloorId } }

    var showCameraDialog by remember { mutableStateOf(false) }
    var isOpticalDialogMode by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: RfRoutes.PROJECTS

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    RfAtlasTheme(darkTheme = appSettings.darkThemeEnabled) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        title = {
                            Column {
                                Text(
                                    text = "RF Atlas",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(activeEnvironment?.name, activeFloor?.name)
                                        .joinToString(" • ")
                                        .ifEmpty { "No Environment Selected" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = viewModel::openTutorial,
                                modifier = Modifier.testTag("tutorial_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                    contentDescription = "Interactive Tutorial",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!useRail) {
                                ALL_DESTINATIONS.filter { !it.primaryBar }.forEach { item ->
                                    IconButton(
                                        onClick = { navigateTo(item.route) },
                                        modifier = Modifier.testTag("top_nav_${item.route}")
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.label,
                                            tint = if (currentRoute == item.route) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Box {
                                    IconButton(
                                        onClick = { moreMenuOpen = true },
                                        modifier = Modifier.testTag("top_nav_more_button")
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "All Views")
                                    }
                                    DropdownMenu(
                                        expanded = moreMenuOpen,
                                        onDismissRequest = { moreMenuOpen = false }
                                    ) {
                                        ALL_DESTINATIONS.filter { !it.primaryBar }.forEach { item ->
                                            DropdownMenuItem(
                                                text = { Text(item.label) },
                                                leadingIcon = { Icon(item.icon, contentDescription = null) },
                                                onClick = {
                                                    moreMenuOpen = false
                                                    navigateTo(item.route)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            ALL_DESTINATIONS.filter { it.primaryBar }.forEach { item ->
                                NavigationBarItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${item.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                        ) {
                            ALL_DESTINATIONS.forEach { item ->
                                NavigationRailItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_nav_${item.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = RfRoutes.PROJECTS
                        ) {
                            composable(RfRoutes.PROJECTS) {
                                ProjectsScreen(
                                    environments = environments,
                                    activeEnvironmentId = activeEnvId,
                                    floors = floors,
                                    activeFloorId = activeFloorId,
                                    onSelectEnvironment = viewModel::selectEnvironment,
                                    onCreateEnvironment = viewModel::createEnvironment,
                                    onDeleteEnvironment = viewModel::deleteEnvironment,
                                    onSelectFloor = viewModel::selectFloor,
                                    onAddFloor = viewModel::addFloor,
                                    onRestoreBackupUri = viewModel::restoreProjectBackupFromUri,
                                    onOpenFloorPlan = { navigateTo(RfRoutes.FLOOR_PLAN) },
                                    onOpenScanner = { navigateTo(RfRoutes.RF_SCANNER) }
                                )
                            }

                            composable(RfRoutes.FLOOR_PLAN) {
                                FloorPlanWorkspaceScreen(
                                    floors = floors,
                                    activeFloor = activeFloor,
                                    rooms = rooms,
                                    walls = walls,
                                    doors = doors,
                                    windows = windows,
                                    candidates = candidates,
                                    surveyPositions = surveyPositions,
                                    annotations = annotations,
                                    reconFindings = reconFindings,
                                    heatmapGrid = heatmapGrid,
                                    layers = layers,
                                    viewMode = viewMode,
                                    activeTool = activeTool,
                                    activeWallMaterial = activeWallMaterial,
                                    handsetPosition = handsetPosition,
                                    handsetHeadingDeg = sensorTelemetry.headingDeg,
                                    phoneHeightMeters = phoneHeightMeters,
                                    selectedCandidateIds = selectedCandidateIds,
                                    selectedWallId = selectedWallId,
                                    selectedRoomId = selectedRoomId,
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    scanState = scanState,
                                    onSelectFloor = viewModel::selectFloor,
                                    onSetViewMode = viewModel::setViewMode,
                                    onSetActiveTool = viewModel::setActiveTool,
                                    onSetWallMaterial = viewModel::setActiveWallMaterial,
                                    onUpdateLayers = viewModel::updateLayers,
                                    onDrawWall = { s, e -> viewModel.addWall(s, e) },
                                    onSelectWall = viewModel::selectWall,
                                    onUpdateWall = viewModel::updateWall,
                                    onDeleteWall = viewModel::deleteWall,
                                    onSelectRoom = viewModel::selectRoom,
                                    onUpdateRoomBounds = viewModel::updateRoomBounds,
                                    onRenameRoom = viewModel::renameRoom,
                                    onDeleteRoom = viewModel::deleteRoom,
                                    onCreateQuickRoomBox = { name, w, l, dir ->
                                        viewModel.createQuickRoomBox(name, w, l, attachDirection = dir)
                                    },
                                    onAddRoom = { name, minX, minY, maxX, maxY ->
                                        viewModel.addRoom(name, minX, minY, maxX, maxY)
                                    },
                                    onAddDoor = { pos -> viewModel.addDoor(pos) },
                                    onAddWindow = { pos -> viewModel.addWindow(pos) },
                                    onAddAnnotation = { title, body, pos ->
                                        viewModel.addAnnotation(title, body, pos)
                                    },
                                    onCalibrateScale = viewModel::applyScaleCalibration,
                                    onSetHandsetPosition = viewModel::setHandsetPosition,
                                    onRecordSurveyCheckpoint = viewModel::recordSurveyCheckpoint,
                                    onSelectCandidate = { id -> viewModel.openDeviceInspector(id) },
                                    onDragCandidate = viewModel::moveCandidateMarker,
                                    onUndo = viewModel::undoFloorPlan,
                                    onRedo = viewModel::redoFloorPlan,
                                    onUpdateBackground = { uri, opacity ->
                                        viewModel.updateFloorBackground(
                                            uri = uri,
                                            opacity = opacity,
                                            scaleMetersPerPx = activeFloor?.backgroundScaleMetersPerPx ?: 0.02f,
                                            offsetX = activeFloor?.backgroundOffsetX ?: 0f,
                                            offsetY = activeFloor?.backgroundOffsetY ?: 0f,
                                            rotationDeg = activeFloor?.backgroundRotationDeg ?: 0f
                                        )
                                    },
                                    onOpenCameraMapping = {
                                        isOpticalDialogMode = false
                                        showCameraDialog = true
                                    },
                                    onRecomputeLocations = { viewModel.runLocationEstimation() }
                                )
                            }

                            composable(RfRoutes.RF_SCANNER) {
                                RfScannerScreen(
                                    scanState = scanState,
                                    wifiEnabled = wifiEnabledInScan,
                                    bleEnabled = bleEnabledInScan,
                                    btClassicEnabled = btClassicEnabledInScan,
                                    wifiStatus = wifiBatchStatus,
                                    bleStatusMessage = bleStatusMessage,
                                    rttStatus = rttStatus,
                                    rttResults = rttResults,
                                    permissions = permissionDiagnostics,
                                    candidates = candidates,
                                    addresses = addresses,
                                    observations = observations,
                                    onSetRadioToggles = viewModel::setRadioToggles,
                                    onStartScan = { viewModel.startScanningSession() },
                                    onPauseScan = viewModel::pauseScanningSession,
                                    onResumeScan = viewModel::resumeScanningSession,
                                    onStopScan = viewModel::stopScanningSession,
                                    onManualWifiRescan = viewModel::triggerManualWifiRescan,
                                    onRunRtt = viewModel::runWifiRttRanging,
                                    onRefreshPermissions = viewModel::refreshDiagnostics,
                                    onInspectCandidate = viewModel::openDeviceInspector
                                )
                            }

                            composable(RfRoutes.SURVEY) {
                                SurveyScreen(
                                    handsetPosition = handsetPosition,
                                    phoneHeightMeters = phoneHeightMeters,
                                    isMountedMode = isMountedMode,
                                    telemetry = sensorTelemetry,
                                    sessions = sessions,
                                    candidates = candidates,
                                    observations = observations,
                                    reconFindings = reconFindings,
                                    selectedAlgorithm = selectedAlgorithm,
                                    acousticSpectrum = acousticSpectrum,
                                    acousticRunning = acousticRunning,
                                    thermalNotice = viewModel.getThermalNotice(),
                                    sdrNotice = viewModel.getSdrNotice(),
                                    computePolarBins = viewModel::computeDirectionalBins,
                                    onPhoneHeightChange = viewModel::setPhoneHeight,
                                    onMountedModeChange = viewModel::setMountedMode,
                                    onMarkCheckpoint = viewModel::recordSurveyCheckpoint,
                                    onStartDirectionalSession = {
                                        viewModel.startScanningSession("Directional 360°", "STATIONARY")
                                    },
                                    onSelectAlgorithm = viewModel::runLocationEstimation,
                                    onComputeLocations = viewModel::runLocationEstimation,
                                    onCalibrateMagnetometer = viewModel::calibrateMagnetometerBaseline,
                                    onRecordMagnetometer = viewModel::recordMagnetometerSample,
                                    onOpenOpticalInspection = {
                                        isOpticalDialogMode = true
                                        showCameraDialog = true
                                    },
                                    onToggleAcoustic = viewModel::toggleAcousticAnalysis
                                )
                            }

                            composable(RfRoutes.DEVICES) {
                                DevicesScreen(
                                    candidates = candidates,
                                    addresses = addresses,
                                    observations = observations,
                                    correlations = correlations,
                                    correlationEvidence = correlationEvidence,
                                    searchQuery = deviceSearchQuery,
                                    asciiSearchResults = asciiSearchResults,
                                    sortOption = deviceSortOption,
                                    radioFilter = deviceRadioFilter,
                                    onSearchChange = viewModel::setDeviceSearchQuery,
                                    onSortChange = viewModel::setDeviceSortOption,
                                    onRadioFilterChange = viewModel::setDeviceRadioFilter,
                                    onRunCorrelationPass = viewModel::runCorrelationAnalysis,
                                    onMergeCandidates = { p, s, corrId ->
                                        viewModel.confirmAndMergeCandidates(p, s, corrId)
                                    },
                                    onRejectCorrelation = viewModel::rejectCorrelation,
                                    onInspectCandidate = viewModel::openDeviceInspector,
                                    onHighlightOnMap = { candId ->
                                        viewModel.toggleCandidateSelection(candId, multiSelect = false)
                                        navigateTo(RfRoutes.FLOOR_PLAN)
                                    }
                                )
                            }

                            composable(RfRoutes.HEATMAP) {
                                HeatmapScreen(
                                    floor = activeFloor,
                                    rooms = rooms,
                                    walls = walls,
                                    doors = doors,
                                    windows = windows,
                                    candidates = candidates,
                                    sessions = sessions,
                                    surveyPositions = surveyPositions,
                                    annotations = annotations,
                                    reconFindings = reconFindings,
                                    heatmapGrid = heatmapGrid,
                                    selectedMetric = heatmapMetric,
                                    targetCandidateId = heatmapTargetCandidateId,
                                    targetSessionId = heatmapSessionId,
                                    handsetPosition = handsetPosition,
                                    handsetHeadingDeg = sensorTelemetry.headingDeg,
                                    phoneHeightMeters = phoneHeightMeters,
                                    onSelectMetric = viewModel::setHeatmapMetric,
                                    onSelectTargetCandidate = viewModel::setHeatmapTargetCandidate,
                                    onSelectSession = viewModel::setHeatmapSession,
                                    onInspectCandidate = viewModel::openDeviceInspector
                                )
                            }

                            composable(RfRoutes.ANOMALIES) {
                                AnomaliesScreen(
                                    anomalies = anomalies,
                                    onInspectCandidate = viewModel::openDeviceInspector
                                )
                            }

                            composable(RfRoutes.REPORTS) {
                                ReportsScreen(
                                    activeEnvironment = activeEnvironment,
                                    reports = reports,
                                    selectedCandidateCount = selectedCandidateIds.size,
                                    lastExportedFile = lastExportedFile,
                                    onExportReport = viewModel::exportReport,
                                    onExportJsonBackupUri = viewModel::exportProjectBackupToUri,
                                    onRestoreJsonBackupUri = viewModel::restoreProjectBackupFromUri
                                )
                            }

                            composable(RfRoutes.SETTINGS) {
                                SettingsScreen(
                                    appSettings = appSettings,
                                    calibration = calibration,
                                    ouiEntryCount = viewModel.getOuiEntryCount(),
                                    hardwareDiagnostics = hardwareDiagnostics,
                                    permissionDiagnostics = permissionDiagnostics,
                                    onDarkThemeChange = viewModel::setDarkTheme,
                                    onBatteryAwareChange = viewModel::setBatteryAware,
                                    onWifiIntervalChange = viewModel::setWifiInterval,
                                    onUpdateCalibration = viewModel::updateCalibration,
                                    onImportOuiText = viewModel::importOuiRegistry,
                                    onRefreshDiagnostics = viewModel::refreshDiagnostics,
                                    onOpenTutorial = viewModel::openTutorial
                                )
                            }
                        }
                    }
                }
            }

            // Device Inspector Bottom Sheet Modal
            inspectedCandidate?.let { cand ->
                DeviceInspectorSheet(
                    candidate = cand,
                    allCandidates = candidates,
                    addresses = inspectedAddresses,
                    observations = inspectedObservations,
                    rawMetadata = inspectedRawMetadata,
                    extractedStrings = inspectedExtractedStrings,
                    userAnswers = inspectedUserAnswers,
                    spatialEstimates = inspectedSpatialEstimates,
                    auditHistory = inspectedAuditHistory,
                    annotations = annotations.filter { it.candidateId == cand.id },
                    floors = floors,
                    rooms = rooms,
                    rssiStats = remember(inspectedObservations, activeFloor) {
                        viewModel.computeStats(inspectedObservations)
                    },
                    polarBins = remember(inspectedObservations) {
                        viewModel.computeDirectionalBins(inspectedObservations)
                    },
                    questions = viewModel.getStandardQuestions(),
                    analyzeMac = viewModel::analyzeMac,
                    onRename = { name -> viewModel.updateCandidateMetadata(cand.id, newName = name) },
                    onChangeCategory = { cat, custom ->
                        viewModel.updateCandidateMetadata(cand.id, newCategory = cat, customCategoryName = custom)
                    },
                    onToggleLock = { locked -> viewModel.updateCandidateMetadata(cand.id, locked = locked) },
                    onToggleHide = { hidden -> viewModel.updateCandidateMetadata(cand.id, hidden = hidden) },
                    onMarkUnknown = { unknown -> viewModel.updateCandidateMetadata(cand.id, markedUnknown = unknown) },
                    onRemoveFromPlot = {
                        viewModel.updateCandidateMetadata(cand.id, removedFromPlot = true)
                        viewModel.closeDeviceInspector()
                    },
                    onPermanentDelete = { viewModel.permanentlyDeleteCandidate(cand.id) },
                    onUpdateManualCoordinates = { pos -> viewModel.moveCandidateMarker(cand.id, pos) },
                    onConfirmPosition = { viewModel.confirmCandidatePosition(cand.id) },
                    onRestoreEstimatedPosition = { viewModel.restoreCandidateEstimatedPosition(cand.id) },
                    onAssignFloorRoom = { fid, rid ->
                        viewModel.updateCandidateMetadata(cand.id, assignedFloorId = fid, assignedRoomId = rid)
                    },
                    onAnswerQuestion = { q, ans -> viewModel.saveUserQuestionAnswer(cand.id, q, ans) },
                    onAddAnnotation = { title, body, pos ->
                        viewModel.addAnnotation(title, body, pos, candidateId = cand.id, category = "DEVICE")
                    },
                    onSeparateAddress = viewModel::separateAddressIdentity,
                    onMergeWithCandidate = { otherId ->
                        viewModel.confirmAndMergeCandidates(cand.id, otherId, null)
                    },
                    onDismiss = viewModel::closeDeviceInspector
                )
            }

            // CameraX + Camera Tape Measure + Optional ARCore / IMU Mapping & Optical Inspection Dialog
            if (showCameraDialog) {
                CameraMappingDialog(
                    arState = arMappingState,
                    opticalState = opticalState,
                    opticalAnalyzer = viewModel.opticalAnalyzer,
                    isOpticalMode = isOpticalDialogMode,
                    nextRoomIndex = rooms.size + 1,
                    onStartAr = viewModel::startArMapping,
                    onPollAr = viewModel::pollArMapping,
                    onStopAr = viewModel::stopArMapping,
                    onUpdateViewport = viewModel::updateCameraViewport,
                    onSetCameraHoldHeight = viewModel::setCameraMeasureHeight,
                    onPinMeasureA = viewModel::pinCameraMeasureA,
                    onPinMeasureB = viewModel::pinCameraMeasureB,
                    onCaptureFromFeet = viewModel::captureWallSpanFromFeet,
                    onClearMeasure = viewModel::clearCameraMeasure,
                    onCreateMeasuredRoom = { name, w, l ->
                        viewModel.createQuickRoomBox(
                            roomName = name,
                            widthMeters = w,
                            heightMeters = l,
                            origin = GeometryOrigin.ARCORE_ASSISTED
                        )
                    },
                    onBuildMeasuredWall = viewModel::buildSingleWallFromCameraMeasure,
                    onCaptureCorner = viewModel::captureArCorner,
                    onUndoCorner = viewModel::undoArCorner,
                    onClearCorners = viewModel::clearArCorners,
                    onNudgeForward = viewModel::nudgeArPoseForward,
                    onNudgeCartesian = viewModel::nudgeArPoseCartesian,
                    onResetOrigin = viewModel::resetArOrigin,
                    onCommitWalls = viewModel::commitArWalls,
                    onAcceptDiscoveredWalls = viewModel::commitDiscoveredPlaneWalls,
                    onLogOpticalFinding = viewModel::logOpticalAnnotation,
                    onDismiss = { showCameraDialog = false }
                )
            }

            // Interactive Guided Tutorial Mode
            if (showTutorial) {
                TutorialOverlayDialog(
                    onNavigateAndClose = { route, openCamera ->
                        navigateTo(route)
                        if (openCamera) {
                            isOpticalDialogMode = false
                            showCameraDialog = true
                        }
                    },
                    onDismiss = viewModel::dismissTutorial
                )
            }
        }
    }
}
