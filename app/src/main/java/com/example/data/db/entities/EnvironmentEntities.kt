package com.example.data.db.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.WallMaterial

@Entity(tableName = "environments")
data class EnvironmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val locationLabel: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "floors",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId")]
)
data class FloorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val name: String,
    val levelIndex: Int = 0,
    val elevationMeters: Float = 0f,
    val ceilingHeightMeters: Float = 2.8f,
    val widthMeters: Float = 20f,
    val heightMeters: Float = 15f,
    val backgroundImageUri: String? = null,
    val backgroundScaleMetersPerPx: Float = 0.02f,
    val backgroundOffsetX: Float = 0f,
    val backgroundOffsetY: Float = 0f,
    val backgroundRotationDeg: Float = 0f,
    val backgroundOpacity: Float = 0.45f,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rooms",
    foreignKeys = [
        ForeignKey(
            entity = FloorEntity::class,
            parentColumns = ["id"],
            childColumns = ["floorId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("floorId")]
)
data class RoomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val floorId: Long,
    val name: String,
    val roomType: String = "Room",
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val ceilingHeightMeters: Float? = null,
    val origin: GeometryOrigin = GeometryOrigin.MANUAL_EDITOR
)

@Entity(
    tableName = "walls",
    foreignKeys = [
        ForeignKey(
            entity = FloorEntity::class,
            parentColumns = ["id"],
            childColumns = ["floorId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("floorId")]
)
data class WallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val floorId: Long,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val thicknessMeters: Float = 0.15f,
    val heightMeters: Float = 2.8f,
    val material: WallMaterial = WallMaterial.DRYWALL,
    val origin: GeometryOrigin = GeometryOrigin.MANUAL_EDITOR,
    val uncertaintyMeters: Float = 0.05f
)

@Entity(
    tableName = "doors",
    foreignKeys = [
        ForeignKey(
            entity = FloorEntity::class,
            parentColumns = ["id"],
            childColumns = ["floorId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("floorId")]
)
data class DoorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val widthMeters: Float = 0.9f,
    val angleDeg: Float = 0f,
    val isOpen: Boolean = false
)

@Entity(
    tableName = "windows",
    foreignKeys = [
        ForeignKey(
            entity = FloorEntity::class,
            parentColumns = ["id"],
            childColumns = ["floorId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("floorId")]
)
data class WindowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val floorId: Long,
    val x: Float,
    val y: Float,
    val widthMeters: Float = 1.2f,
    val sillHeightMeters: Float = 0.9f,
    val angleDeg: Float = 0f
)

@Entity(
    tableName = "calibration_settings",
    foreignKeys = [
        ForeignKey(
            entity = EnvironmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["environmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("environmentId", unique = true)]
)
data class CalibrationSettingsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val environmentId: Long,
    val pathLossExponent24Ghz: Float = 2.7f,
    val pathLossExponent5Ghz: Float = 3.2f,
    val pathLossExponentBle: Float = 2.5f,
    val referenceRssiAt1mWifi: Float = -42f,
    val referenceRssiAt1mBle: Float = -59f,
    val defaultPhoneHeightMeters: Float = 1.25f,
    val compassDeclinationDeg: Float = 0f,
    val magneticBaselineUt: Float = 48.0f,
    val floorAttenuationDb: Float = 15.0f,
    val updatedAtMs: Long = System.currentTimeMillis()
)
