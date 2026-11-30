package com.example.engine.mapping

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.LiveSensorTelemetry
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
    val autoDiscoveredWalls: List<DiscoveredWallCandidate> = emptyList(),
    // Camera Tape Measure state (ARCore hitTest or Optical Floor-Plane Trig)
    val cameraHoldHeightMeters: Float = 1.35f,
    val cameraDownTiltDeg: Float = 0f,
    val liveAimFloorPoint: Coordinate3D? = null,
    val liveAimDistanceFromPhoneM: Float? = null,
    val measurePointA: Coordinate3D? = null,
    val measurePointB: Coordinate3D? = null,
    val liveSpanABMeters: Float? = null,
    val measuredWidthMeters: Float? = null,
    val measuredLengthMeters: Float? = null,
    val measureSourceLabel: String = "Optical Floor-Plane Trig"
)

/**
 * Camera-Assisted Tape Measure & ARCore Mapping Controller (Section 4.1).
 *
 * - Guards `ArCoreApk.checkAvailability()` so devices/emulators lacking Google Play
 *   Services for AR (`com.google.ar.core`) never trigger Play Store `ARCore-InstallService` errors.
 * - Provides a genuine phone-only Camera Tape Measure:
 *   - Uses ARCore 3D plane `hitTest` raycasting when ARCore is active.
 *   - Uses CameraX + IMU RotationVector optical floor-plane trigonometry (`h / tan(tilt)`)
 *     on all standard Android handsets without needing ARCore or physical tape measures.
 * - Also supports AR vertical-plane auto-wall extraction & corner perimeter plotting.
 */
class ArMappingController(private val context: Context) {

    private val _state = MutableStateFlow(ArMappingState())
    val state: StateFlow<ArMappingState> = _state.asStateFlow()

    private var arSession: Session? = null
    private var viewportWidthPx: Int = 1080
    private var viewportHeightPx: Int = 1920
    private val discoveredWallMap = LinkedHashMap<String, DiscoveredWallCandidate>()

    fun checkAvailability(): ArMappingState {
        val arPkgInstalled = isPackageInstalled(ARCORE_PACKAGE)
        val playStoreEnabled = isPackageInstalledAndEnabled(PLAY_STORE_PACKAGE)

        if (!arPkgInstalled) {
            val detail = if (!playStoreEnabled) {
                "Google Play Services for AR unavailable on this device. Camera Optical Tape Measure + IMU fallback ready."
            } else {
                "Google Play Services for AR not installed. Camera Optical Tape Measure + IMU fallback ready."
            }
            val next = _state.value.copy(
                arCoreAvailable = false,
                poseSourceLabel = "Camera Optical Measure + IMU",
                measureSourceLabel = "Optical Floor-Plane Trig (h=%.2fm)".format(_state.value.cameraHoldHeightMeters),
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
                        measureSourceLabel = "ARCore 3D Plane Raycast",
                        arCoreStatusMessage = "ARCore ready (3D HitTest Tape Measure + Vertical Plane Discovery)."
                    )
                }
                availability.isTransient -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        poseSourceLabel = "Camera Optical Measure + IMU",
                        arCoreStatusMessage = "ARCore check pending; Optical Tape Measure ready."
                    )
                }
                else -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        poseSourceLabel = "Camera Optical Measure + IMU",
                        arCoreStatusMessage = "ARCore status: $availability. Optical Tape Measure active."
                    )
                }
            }
        }.getOrElse { err ->
            _state.value.copy(
                arCoreAvailable = false,
                poseSourceLabel = "Camera Optical Measure + IMU",
                arCoreStatusMessage = "ARCore unavailable (${err.javaClass.simpleName}). Optical Tape Measure active."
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
                measureSourceLabel = "ARCore 3D Plane Raycast",
                arCoreStatusMessage = "ARCore active (Depth=${if (depthSupported) "On" else "N/A"} | Aim crosshair at baseboard)."
            )
            true
        }.getOrElse { err ->
            _state.value = _state.value.copy(
                trackingActive = false,
                poseSourceLabel = "Camera Optical Measure + IMU",
                arCoreStatusMessage = "ARCore session error (${err.localizedMessage}); Optical Tape Measure active."
            )
            false
        }
    }

    fun startFallbackSession(initialPose: Coordinate3D = Coordinate3D(2f, 2f, 1.25f), headingDeg: Float = 0f) {
        if (_state.value.arCoreAvailable && arSession != null) return
        _state.value = _state.value.copy(
            trackingActive = true,
            poseSourceLabel = "Camera Optical Measure + IMU",
            measureSourceLabel = "Optical Floor-Plane Trig (h=%.2fm)".format(_state.value.cameraHoldHeightMeters),
            currentPose = initialPose,
            currentHeadingDeg = headingDeg,
            estimatedDriftMeters = 0.25f,
            arCoreStatusMessage = "Aim crosshair at wall-floor baseboard to measure distance without a tape measure."
        )
    }

    fun updateViewportSize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            viewportWidthPx = widthPx
            viewportHeightPx = heightPx
        }
    }

    fun setCameraHoldHeight(heightMeters: Float) {
        val clamped = heightMeters.coerceIn(0.4f, 2.4f)
        _state.value = _state.value.copy(
            cameraHoldHeightMeters = clamped,
            measureSourceLabel = if (arSession != null) {
                "ARCore 3D Plane Raycast"
            } else {
                "Optical Floor-Plane Trig (h=%.2fm)".format(clamped)
            }
        )
    }

    fun updateOpticalAim(telemetry: LiveSensorTelemetry) {
        if (arSession != null) return
        val dist = telemetry.opticalFloorDistanceM
        val east = telemetry.opticalAimEastM
        val north = telemetry.opticalAimNorthM
        val aimPt = if (dist != null && east != null && north != null) {
            // Map world East/North relative to user's standing spot into floor-plan 2D axes (X=East, Y=-North)
            Coordinate3D(east, -north, 0f)
        } else null
        val spanAB = if (aimPt != null && _state.value.measurePointA != null && _state.value.measurePointB == null) {
            _state.value.measurePointA!!.distance2D(aimPt)
        } else if (_state.value.measurePointA != null && _state.value.measurePointB != null) {
            _state.value.measurePointA!!.distance2D(_state.value.measurePointB!!)
        } else null

        _state.value = _state.value.copy(
            currentHeadingDeg = telemetry.headingDeg,
            cameraDownTiltDeg = telemetry.cameraDownTiltDeg,
            liveAimFloorPoint = aimPt,
            liveAimDistanceFromPhoneM = dist,
            liveSpanABMeters = spanAB
        )
    }

    fun pinMeasurePointA(): Boolean {
        val aim = _state.value.liveAimFloorPoint ?: return false
        _state.value = _state.value.copy(
            measurePointA = aim,
            measurePointB = null,
            liveSpanABMeters = 0f
        )
        return true
    }

    fun pinMeasurePointB(assignToWidth: Boolean? = null): Float? {
        val a = _state.value.measurePointA ?: return null
        val b = _state.value.liveAimFloorPoint ?: return null
        val dist = a.distance2D(b).coerceIn(0.2f, 50f)
        val curW = _state.value.measuredWidthMeters
        val curL = _state.value.measuredLengthMeters
        val useWidth = assignToWidth ?: (curW == null)
        _state.value = _state.value.copy(
            measurePointB = b,
            liveSpanABMeters = dist,
            measuredWidthMeters = if (useWidth) dist else curW,
            measuredLengthMeters = if (!useWidth) dist else curL
        )
        return dist
    }

    fun captureSpanFromFeet(assignToWidth: Boolean? = null): Float? {
        val dist = _state.value.liveAimDistanceFromPhoneM?.coerceIn(0.2f, 40f) ?: return null
        val curW = _state.value.measuredWidthMeters
        val curL = _state.value.measuredLengthMeters
        val useWidth = assignToWidth ?: (curW == null)
        _state.value = _state.value.copy(
            measuredWidthMeters = if (useWidth) dist else curW,
            measuredLengthMeters = if (!useWidth) dist else curL
        )
        return dist
    }

    fun setMeasuredDimensions(widthMeters: Float?, lengthMeters: Float?) {
        _state.value = _state.value.copy(
            measuredWidthMeters = widthMeters?.coerceIn(0.5f, 50f),
            measuredLengthMeters = lengthMeters?.coerceIn(0.5f, 50f)
        )
    }

    fun clearMeasurePoints() {
        _state.value = _state.value.copy(
            measurePointA = null,
            measurePointB = null,
            liveSpanABMeters = null
        )
    }

    fun updateHeading(headingDeg: Float) {
        if (_state.value.currentHeadingDeg != headingDeg) {
            _state.value = _state.value.copy(currentHeadingDeg = headingDeg)
        }
    }

    fun applyImuStep(dxMeters: Float, dyMeters: Float, headingDeg: Float) {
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

                // ARCore 3D HitTest at viewport center for exact tape measuring
                val hits = frame.hitTest(viewportWidthPx * 0.5f, viewportHeightPx * 0.5f)
                val planeHit = hits.firstOrNull { result ->
                    val trackable = result.trackable
                    trackable is Plane && trackable.isPoseInPolygon(result.hitPose)
                }
                val nextPose = Coordinate3D(pose.tx(), -pose.tz(), pose.ty())
                val aimPt = planeHit?.hitPose?.let { hp ->
                    Coordinate3D(hp.tx(), -hp.tz(), hp.ty())
                }
                val distFromPhone = aimPt?.distance2D(nextPose)
                val spanAB = if (aimPt != null && _state.value.measurePointA != null && _state.value.measurePointB == null) {
                    _state.value.measurePointA!!.distance2D(aimPt)
                } else _state.value.liveSpanABMeters

                val prev = _state.value.currentPose
                val step = hypot(nextPose.x - prev.x, nextPose.y - prev.y)
                val drift = (_state.value.estimatedDriftMeters + step * 0.015f).coerceAtMost(2.5f)
                _state.value = _state.value.copy(
                    trackingActive = true,
                    currentPose = nextPose,
                    detectedPlaneCount = planes.size,
                    horizontalPlaneCount = horiz,
                    verticalPlaneCount = verticalPlanes.size,
                    estimatedDriftMeters = drift,
                    autoDiscoveredWalls = discoveredWallMap.values.toList(),
                    liveAimFloorPoint = aimPt ?: _state.value.liveAimFloorPoint,
                    liveAimDistanceFromPhoneM = distFromPhone ?: _state.value.liveAimDistanceFromPhoneM,
                    liveSpanABMeters = spanAB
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
