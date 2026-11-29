package com.example.engine.mapping

import android.content.Context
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
import kotlin.math.hypot

data class ArMappingState(
    val arCoreAvailable: Boolean = false,
    val arCoreStatusMessage: String = "Checking ARCore availability...",
    val trackingActive: Boolean = false,
    val detectedPlaneCount: Int = 0,
    val verticalPlaneCount: Int = 0,
    val horizontalPlaneCount: Int = 0,
    val depthApiSupported: Boolean = false,
    val currentPose: Coordinate3D = Coordinate3D(0f, 0f, 1.25f),
    val estimatedDriftMeters: Float = 0.05f,
    val capturedCorners: List<Coordinate3D> = emptyList()
)

/**
 * Camera-Assisted & ARCore Mapping Controller (Section 4.1).
 * Uses ARCore visual-inertial tracking, plane detection, and Depth API when supported;
 * gracefully degrades to CameraX + IMU step/heading dead reckoning when unavailable.
 * Always tracks positioning uncertainty and drift.
 */
class ArMappingController(private val context: Context) {

    private val _state = MutableStateFlow(ArMappingState())
    val state: StateFlow<ArMappingState> = _state.asStateFlow()

    private var arSession: Session? = null

    fun checkAvailability(): ArMappingState {
        val result = runCatching {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            when {
                availability.isSupported -> {
                    _state.value.copy(
                        arCoreAvailable = true,
                        arCoreStatusMessage = "ARCore supported (Visual-Inertial + Plane Detection ready)."
                    )
                }
                availability.isTransient -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        arCoreStatusMessage = "ARCore availability check in progress; CameraX + IMU fallback ready."
                    )
                }
                else -> {
                    _state.value.copy(
                        arCoreAvailable = false,
                        arCoreStatusMessage = "ARCore unsupported on this handset ($availability). Using CameraX + Sensor IMU + Manual Editor fallback."
                    )
                }
            }
        }.getOrElse { err ->
            _state.value.copy(
                arCoreAvailable = false,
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
                arCoreStatusMessage = "ARCore session active (Depth API=${if (depthSupported) "Enabled" else "Unsupported"})."
            )
            true
        }.getOrElse { err ->
            _state.value = _state.value.copy(
                trackingActive = false,
                arCoreStatusMessage = "ARCore session start failed (${err.localizedMessage}); using CameraX fallback."
            )
            false
        }
    }

    fun pollArFrame() {
        val session = arSession ?: return
        runCatching {
            val frame = session.update()
            val camera = frame.camera
            if (camera.trackingState == TrackingState.TRACKING) {
                val pose = camera.pose
                val planes = session.getAllTrackables(Plane::class.java)
                val horiz = planes.count { it.type == Plane.Type.HORIZONTAL_UPWARD_FACING || it.type == Plane.Type.HORIZONTAL_DOWNWARD_FACING }
                val vert = planes.count { it.type == Plane.Type.VERTICAL }
                val prev = _state.value.currentPose
                val next = Coordinate3D(pose.tx(), -pose.tz(), pose.ty())
                val step = hypot(next.x - prev.x, next.y - prev.y)
                val drift = (_state.value.estimatedDriftMeters + step * 0.015f).coerceAtMost(2.5f)
                _state.value = _state.value.copy(
                    trackingActive = true,
                    currentPose = next,
                    detectedPlaneCount = planes.size,
                    horizontalPlaneCount = horiz,
                    verticalPlaneCount = vert,
                    estimatedDriftMeters = drift
                )
            }
        }
    }

    fun captureAnchorPoint(point: Coordinate3D) {
        val updated = _state.value.capturedCorners + point
        _state.value = _state.value.copy(capturedCorners = updated)
    }

    fun clearCapturedCorners() {
        _state.value = _state.value.copy(capturedCorners = emptyList())
    }

    fun buildWallsFromCapturedCorners(floorId: Long, closeLoop: Boolean): List<WallEntity> {
        val pts = _state.value.capturedCorners
        if (pts.size < 2) return emptyList()
        val drift = _state.value.estimatedDriftMeters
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
                    origin = GeometryOrigin.ARCORE_ASSISTED,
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
                    origin = GeometryOrigin.ARCORE_ASSISTED,
                    uncertaintyMeters = drift
                )
            )
        }
        return walls
    }

    fun stopArSession() {
        runCatching {
            arSession?.pause()
            arSession?.close()
        }
        arSession = null
        _state.value = _state.value.copy(trackingActive = false)
    }
}
