package com.example.engine.mapping

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.WallMaterial
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class DiscoveredWallCandidate(
    val id: String,
    val start: Coordinate3D,
    val end: Coordinate3D,
    val lengthMeters: Float,
    val confidenceLabel: String = "AR Vertical Plane"
)

data class ArMappingState(
    val arCoreAvailable: Boolean = false,
    val arCoreStatusMessage: String = "Checking ARCore availability...",
    val poseSourceLabel: String = "Standby",
    val trackingActive: Boolean = false,
    val detectedPlaneCount: Int = 0,
    val verticalPlaneCount: Int = 0,
    val horizontalPlaneCount: Int = 0,
    val depthApiSupported: Boolean = false,
    val currentPose: Coordinate3D = Coordinate3D(2f, 2f, 1.25f),
    val currentHeadingDeg: Float = 0f,
    val stepCountInSession: Int = 0,
    val estimatedDriftMeters: Float = 0.05f,
    val capturedCorners: List<Coordinate3D> = emptyList(),
    val autoDiscoveredWalls: List<DiscoveredWallCandidate> = emptyList()
)

/**
 * Camera-Assisted & ARCore Mapping Controller (Section 4.1).
 *
 * - Guards `ArCoreApk.checkAvailability()` so devices/emulators lacking Google Play
 *   Services for AR (`com.google.ar.core`) or Play Store (`com.android.vending`) never
 *   trigger `E/ARCore-InstallService: Play Store install service could not be bound.`
 * - When ARCore is installed and supported, activates Visual-Inertial pose tracking and
 *   automatically extracts wall segment candidates from detected `Plane.Type.VERTICAL`.
 * - When ARCore is unavailable, smoothly provides CameraX + IMU Step/Compass dead-reckoning
 *   plus manual meter-step nudges for automated corner-by-corner perimeter plotting.
 */
class ArMappingController(private val context: Context) {

    private val _state = MutableStateFlow(ArMappingState())
    val state: StateFlow<ArMappingState> = _state.asStateFlow()

    private var arSession: Session? = null
    private val discoveredWallMap = LinkedHashMap<String, DiscoveredWallCandidate>()

    fun checkAvailability(): ArMappingState {
        val arPkgInstalled = isPackageInstalled(ARCORE_PACKAGE)
        val playStoreEnabled = isPackageInstalledAndEnabled(PLAY_STORE_PACKAGE)

        if (!arPkgInstalled) {
            val detail = if (!playStoreEnabled) {
                "Google Play Services for AR & Play Store unavailable on this device. CameraX + IMU Step/Compass fallback ready."
            } else {
                "Google Play Services for AR not installed. CameraX + IMU Step/Compass fallback ready."
            }
            val next = _state.value.copy(
                arCoreAvailable = false,
                poseSourceLabel = "IMU Step + Compass Fallback",
                arCoreStatusMessage = detail
            )
            _state.value = next
            return next
        }

        val result = runCatching {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            when {
                availability == ArCoreApk.Availability.SUPPORTED_INSTALLED -> {
                    _state.value.copy(
                        arCoreAvailable = true,
                        poseSourceLabel = "ARCore Visual-Inertial",
                        arCoreStatusMessage = "ARCore ready (Visual-Inertial + Vertical Plane Wall Discovery)."
                    )
                }
                availability.isTransient -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        poseSourceLabel = "IMU Step + Compass Fallback",
                        arCoreStatusMessage = "ARCore check pending; CameraX + IMU fallback ready."
                    )
                }
                else -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        poseSourceLabel = "IMU Step + Compass Fallback",
                        arCoreStatusMessage = "ARCore status: $availability. Using CameraX + IMU Step/Compass fallback."
                    )
                }
            }
        }.getOrElse { err ->
            _state.value.copy(
                arCoreAvailable = false,
                poseSourceLabel = "IMU Step + Compass Fallback",
                arCoreStatusMessage = "ARCore unavailable (${err.javaClass.simpleName}). CameraX + IMU fallback active."
            )
        }
        _state.value = result
        return result
    }

    fun startArSessionIfSupported(): Boolean {
        val avail = checkAvailability()
        if (!avail.arCoreAvailable) return false
        return runCatching {
            val session = Session(context)
            val depthSupported = session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
            val config = Config(session).apply {
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                depthMode = if (depthSupported) Config.DepthMode.AUTOMATIC else Config.DepthMode.DISABLED
                updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            }
            session.configure(config)
            session.resume()
            arSession = session
            _state.value = _state.value.copy(
                trackingActive = true,
                depthApiSupported = depthSupported,
                poseSourceLabel = "ARCore Visual-Inertial",
                arCoreStatusMessage = "ARCore active (Depth=${if (depthSupported) "On" else "N/A"} | Scanning vertical walls)."
            )
            true
        }.getOrElse { err ->
            _state.value = _state.value.copy(
                trackingActive = false,
                poseSourceLabel = "IMU Step + Compass Fallback",
                arCoreStatusMessage = "ARCore session error (${err.localizedMessage}); using CameraX + IMU fallback."
            )
            false
        }
    }

    fun startFallbackSession(initialPose: Coordinate3D = Coordinate3D(2f, 2f, 1.25f), headingDeg: Float = 0f) {
        if (_state.value.arCoreAvailable && arSession != null) return
        _state.value = _state.value.copy(
            trackingActive = true,
            poseSourceLabel = "IMU Step + Compass Fallback",
            currentPose = initialPose,
            currentHeadingDeg = headingDeg,
            estimatedDriftMeters = 0.25f,
            arCoreStatusMessage = "CameraX + IMU Step/Compass active. Walk corner-to-corner or use step nudges, then tap Mark Corner."
        )
    }

    fun updateHeading(headingDeg: Float) {
        if (_state.value.currentHeadingDeg != headingDeg) {
            _state.value = _state.value.copy(currentHeadingDeg = headingDeg)
        }
    }

    fun applyImuStep(dxMeters: Float, dyMeters: Float, headingDeg: Float) {
        // Only integrate IMU steps directly when ARCore VIO is not driving currentPose
        if (arSession != null) return
        val prev = _state.value.currentPose
        val stepDist = hypot(dxMeters, dyMeters)
        val next = prev.copy(
            x = (prev.x + dxMeters).coerceIn(-10f, 100f),
            y = (prev.y + dyMeters).coerceIn(-10f, 100f)
        )
        val drift = (_state.value.estimatedDriftMeters + stepDist * 0.045f).coerceAtMost(3.5f)
        _state.value = _state.value.copy(
            currentPose = next,
            currentHeadingDeg = headingDeg,
            stepCountInSession = _state.value.stepCountInSession + 1,
            estimatedDriftMeters = drift
        )
    }

    fun nudgePoseForward(distanceMeters: Float, headingDeg: Float = _state.value.currentHeadingDeg) {
        val rad = Math.toRadians(headingDeg.toDouble())
        val dx = (sin(rad) * distanceMeters).toFloat()
        val dy = (-cos(rad) * distanceMeters).toFloat()
        nudgePoseCartesian(dx, dy)
    }

    fun nudgePoseCartesian(dxMeters: Float, dyMeters: Float) {
        val prev = _state.value.currentPose
        val stepDist = hypot(dxMeters, dyMeters)
        val next = prev.copy(
            x = (prev.x + dxMeters).coerceIn(-10f, 100f),
            y = (prev.y + dyMeters).coerceIn(-10f, 100f)
        )
        val drift = (_state.value.estimatedDriftMeters + stepDist * 0.03f).coerceAtMost(3.5f)
        _state.value = _state.value.copy(
            currentPose = next,
            stepCountInSession = _state.value.stepCountInSession + 1,
            estimatedDriftMeters = drift
        )
    }

    fun resetPoseOrigin(origin: Coordinate3D = Coordinate3D(2f, 2f, 1.25f)) {
        _state.value = _state.value.copy(
            currentPose = origin,
            stepCountInSession = 0,
            estimatedDriftMeters = if (arSession != null) 0.05f else 0.25f
        )
    }

    fun pollArFrame() {
        val session = arSession ?: return
        runCatching {
            val frame = session.update()
            val camera = frame.camera
            if (camera.trackingState == TrackingState.TRACKING) {
                val pose = camera.pose
                val planes = session.getAllTrackables(Plane::class.java)
                val horiz = planes.count {
                    it.type == Plane.Type.HORIZONTAL_UPWARD_FACING || it.type == Plane.Type.HORIZONTAL_DOWNWARD_FACING
                }
                val verticalPlanes = planes.filter {
                    it.type == Plane.Type.VERTICAL &&
                        it.trackingState == TrackingState.TRACKING &&
                        it.extentX >= 0.45f
                }

                verticalPlanes.forEach { plane ->
                    val cp = plane.centerPose
                    val xAxis = cp.xAxis
                    val candidate = extractWallCandidateFromVerticalPlaneData(
                        id = "plane_${System.identityHashCode(plane)}",
                        centerX = cp.tx(),
                        centerY = cp.ty(),
                        centerZ = cp.tz(),
                        xAxisX = xAxis[0],
                        xAxisZ = xAxis[2],
                        extentX = plane.extentX
                    )
                    if (candidate != null) {
                        mergeDiscoveredWallCandidate(discoveredWallMap, candidate)
                    }
                }

                val prev = _state.value.currentPose
                val next = Coordinate3D(pose.tx(), -pose.tz(), pose.ty())
                val step = hypot(next.x - prev.x, next.y - prev.y)
                val drift = (_state.value.estimatedDriftMeters + step * 0.015f).coerceAtMost(2.5f)
                _state.value = _state.value.copy(
                    trackingActive = true,
                    currentPose = next,
                    detectedPlaneCount = planes.size,
                    horizontalPlaneCount = horiz,
                    verticalPlaneCount = verticalPlanes.size,
                    estimatedDriftMeters = drift,
                    autoDiscoveredWalls = discoveredWallMap.values.toList()
                )
            }
        }
    }

    fun captureAnchorPoint(point: Coordinate3D = _state.value.currentPose) {
        val updated = _state.value.capturedCorners + point
        _state.value = _state.value.copy(capturedCorners = updated)
    }

    fun undoLastCapturedCorner() {
        val curr = _state.value.capturedCorners
        if (curr.isNotEmpty()) {
            _state.value = _state.value.copy(capturedCorners = curr.dropLast(1))
        }
    }

    fun clearCapturedCorners() {
        _state.value = _state.value.copy(capturedCorners = emptyList())
    }

    fun clearDiscoveredWalls() {
        discoveredWallMap.clear()
        _state.value = _state.value.copy(autoDiscoveredWalls = emptyList())
    }

    fun buildWallsFromCapturedCorners(floorId: Long, closeLoop: Boolean): List<WallEntity> {
        val pts = _state.value.capturedCorners
        if (pts.size < 2) return emptyList()
        val drift = _state.value.estimatedDriftMeters
        val origin = GeometryOrigin.ARCORE_ASSISTED
        val walls = mutableListOf<WallEntity>()
        for (i in 0 until pts.size - 1) {
            walls.add(
                WallEntity(
                    floorId = floorId,
                    startX = pts[i].x,
                    startY = pts[i].y,
                    endX = pts[i + 1].x,
                    endY = pts[i + 1].y,
                    material = WallMaterial.DRYWALL,
                    origin = origin,
                    uncertaintyMeters = drift
                )
            )
        }
        if (closeLoop && pts.size >= 3) {
            walls.add(
                WallEntity(
                    floorId = floorId,
                    startX = pts.last().x,
                    startY = pts.last().y,
                    endX = pts.first().x,
                    endY = pts.first().y,
                    material = WallMaterial.DRYWALL,
                    origin = origin,
                    uncertaintyMeters = drift
                )
            )
        }
        return walls
    }

    fun buildWallsFromDiscoveredPlanes(floorId: Long): List<WallEntity> {
        val drift = _state.value.estimatedDriftMeters
        return _state.value.autoDiscoveredWalls.map { w ->
            WallEntity(
                floorId = floorId,
                startX = w.start.x,
                startY = w.start.y,
                endX = w.end.x,
                endY = w.end.y,
                material = WallMaterial.DRYWALL,
                origin = GeometryOrigin.ARCORE_ASSISTED,
                uncertaintyMeters = drift
            )
        }
    }

    fun stopArSession() {
        runCatching {
            arSession?.pause()
            arSession?.close()
        }
        arSession = null
        _state.value = _state.value.copy(trackingActive = false)
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun isPackageInstalledAndEnabled(packageName: String): Boolean {
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(packageName, 0)
            }
            appInfo.enabled
        }.getOrDefault(false)
    }

    companion object {
        private const val ARCORE_PACKAGE = "com.google.ar.core"
        private const val PLAY_STORE_PACKAGE = "com.android.vending"

        /**
         * Pure coordinate projection converting an ARCore vertical plane pose + horizontal extent
         * into a 2D floor-plan wall segment candidate. Exposed for JVM unit testing.
         */
        fun extractWallCandidateFromVerticalPlaneData(
            id: String,
            centerX: Float,
            centerY: Float,
            centerZ: Float,
            xAxisX: Float,
            xAxisZ: Float,
            extentX: Float
        ): DiscoveredWallCandidate? {
            val norm = hypot(xAxisX, xAxisZ)
            if (norm < 0.001f || extentX < 0.45f) return null
            val ux = xAxisX / norm
            val uy = -xAxisZ / norm
            val half = extentX / 2f
            val planCx = centerX
            val planCy = -centerZ
            val start = Coordinate3D(planCx - ux * half, planCy - uy * half, centerY)
            val end = Coordinate3D(planCx + ux * half, planCy + uy * half, centerY)
            return DiscoveredWallCandidate(
                id = id,
                start = start,
                end = end,
                lengthMeters = extentX
            )
        }

        fun mergeDiscoveredWallCandidate(
            map: LinkedHashMap<String, DiscoveredWallCandidate>,
            candidate: DiscoveredWallCandidate
        ) {
            val existing = map[candidate.id]
            if (existing != null) {
                if (candidate.lengthMeters >= existing.lengthMeters) {
                    map[candidate.id] = candidate
                }
                return
            }
            // Deduplicate nearly identical overlapping planes from multiple AR frames
            val midNewX = (candidate.start.x + candidate.end.x) / 2f
            val midNewY = (candidate.start.y + candidate.end.y) / 2f
            val duplicateKey = map.entries.firstOrNull { (_, w) ->
                val midOldX = (w.start.x + w.end.x) / 2f
                val midOldY = (w.start.y + w.end.y) / 2f
                hypot(midNewX - midOldX, midNewY - midOldY) < 0.40f &&
                    abs(w.lengthMeters - candidate.lengthMeters) < 0.40f
            }?.key
            if (duplicateKey != null) {
                val prev = map[duplicateKey]!!
                if (candidate.lengthMeters > prev.lengthMeters) {
                    map[duplicateKey] = candidate.copy(id = duplicateKey)
                }
            } else {
                map[candidate.id] = candidate
            }
        }
    }
}
