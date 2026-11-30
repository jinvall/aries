package com.example.domain.model

import kotlin.math.hypot

data class Coordinate3D(
    val x: Float,
    val y: Float,
    val z: Float = 0f
) {
    fun distance2D(other: Coordinate3D): Float = hypot(x - other.x, y - other.y)
    fun distance3D(other: Coordinate3D): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }
}

enum class WallMaterial(val label: String, val attenuationDb24Ghz: Float, val attenuationDb5Ghz: Float) {
    DRYWALL("Drywall / Partition", 3.0f, 4.5f),
    WOOD("Wood / Hollow Door", 4.0f, 5.5f),
    BRICK("Brick / Masonry", 8.0f, 12.0f),
    CONCRETE("Reinforced Concrete", 12.0f, 18.0f),
    GLASS("Architectural Glass", 2.0f, 3.5f),
    METAL("Metal / Elevator Core", 18.0f, 25.0f)
}

enum class FloorPlanTool {
    SELECT,
    EDIT_ROOM,
    DRAW_WALL,
    EDIT_WALL,
    ADD_ROOM,
    ADD_DOOR,
    ADD_WINDOW,
    ADD_ANNOTATION,
    CALIBRATE_SCALE,
    MARK_SURVEY_POINT,
    DRAG_MARKER
}

enum class GeometryOrigin {
    MANUAL_EDITOR,
    ARCORE_ASSISTED,
    REFERENCE_TRACED
}

data class FloorPlanLayerVisibility(
    val structuralGeometry: Boolean = true,
    val wifiDevices: Boolean = true,
    val bluetoothDevices: Boolean = true,
    val unknownTransmitters: Boolean = true,
    val correlatedCandidates: Boolean = true,
    val surveyPositions: Boolean = true,
    val signalHeatmaps: Boolean = false,
    val uncertaintyRegions: Boolean = true,
    val annotations: Boolean = true,
    val magneticAnomalies: Boolean = false,
    val opticalFindings: Boolean = false
)

enum class SpatialViewMode {
    MODE_2D,
    MODE_2_5D
}
