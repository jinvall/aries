package com.example.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EnvironmentDao {
    @Query("SELECT * FROM environments ORDER BY updatedAtMs DESC")
    fun observeAllEnvironments(): Flow<List<EnvironmentEntity>>

    @Query("SELECT * FROM environments ORDER BY updatedAtMs DESC")
    suspend fun getAllEnvironmentsOnce(): List<EnvironmentEntity>

    @Query("SELECT * FROM environments WHERE id = :id")
    suspend fun getEnvironmentById(id: Long): EnvironmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnvironment(env: EnvironmentEntity): Long

    @Update
    suspend fun updateEnvironment(env: EnvironmentEntity)

    @Delete
    suspend fun deleteEnvironment(env: EnvironmentEntity)

    @Query("SELECT * FROM floors WHERE environmentId = :envId ORDER BY levelIndex ASC")
    fun observeFloors(envId: Long): Flow<List<FloorEntity>>

    @Query("SELECT * FROM floors WHERE environmentId = :envId ORDER BY levelIndex ASC")
    suspend fun getFloorsOnce(envId: Long): List<FloorEntity>

    @Query("SELECT * FROM floors WHERE id = :floorId")
    suspend fun getFloorById(floorId: Long): FloorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFloor(floor: FloorEntity): Long

    @Update
    suspend fun updateFloor(floor: FloorEntity)

    @Delete
    suspend fun deleteFloor(floor: FloorEntity)

    @Query("SELECT * FROM rooms WHERE floorId = :floorId ORDER BY id ASC")
    fun observeRooms(floorId: Long): Flow<List<RoomEntity>>

    @Query("SELECT * FROM rooms WHERE floorId = :floorId ORDER BY id ASC")
    suspend fun getRoomsOnce(floorId: Long): List<RoomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: RoomEntity): Long

    @Update
    suspend fun updateRoom(room: RoomEntity)

    @Delete
    suspend fun deleteRoom(room: RoomEntity)

    @Query("SELECT * FROM walls WHERE floorId = :floorId ORDER BY id ASC")
    fun observeWalls(floorId: Long): Flow<List<WallEntity>>

    @Query("SELECT * FROM walls WHERE floorId = :floorId ORDER BY id ASC")
    suspend fun getWallsOnce(floorId: Long): List<WallEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWall(wall: WallEntity): Long

    @Update
    suspend fun updateWall(wall: WallEntity)

    @Delete
    suspend fun deleteWall(wall: WallEntity)

    @Query("DELETE FROM walls WHERE id = :wallId")
    suspend fun deleteWallById(wallId: Long)

    @Query("SELECT * FROM doors WHERE floorId = :floorId ORDER BY id ASC")
    fun observeDoors(floorId: Long): Flow<List<DoorEntity>>

    @Query("SELECT * FROM doors WHERE floorId = :floorId ORDER BY id ASC")
    suspend fun getDoorsOnce(floorId: Long): List<DoorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDoor(door: DoorEntity): Long

    @Delete
    suspend fun deleteDoor(door: DoorEntity)

    @Query("SELECT * FROM windows WHERE floorId = :floorId ORDER BY id ASC")
    fun observeWindows(floorId: Long): Flow<List<WindowEntity>>

    @Query("SELECT * FROM windows WHERE floorId = :floorId ORDER BY id ASC")
    suspend fun getWindowsOnce(floorId: Long): List<WindowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWindow(window: WindowEntity): Long

    @Delete
    suspend fun deleteWindow(window: WindowEntity)

    @Query("SELECT * FROM calibration_settings WHERE environmentId = :envId")
    fun observeCalibration(envId: Long): Flow<CalibrationSettingsEntity?>

    @Query("SELECT * FROM calibration_settings WHERE environmentId = :envId")
    suspend fun getCalibrationOnce(envId: Long): CalibrationSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalibration(settings: CalibrationSettingsEntity): Long

    @Transaction
    suspend fun createEnvironmentWithDefaultFloor(env: EnvironmentEntity): Pair<Long, Long> {
        val envId = insertEnvironment(env)
        val floorId = insertFloor(
            FloorEntity(
                environmentId = envId,
                name = "Ground Floor (L1)",
                levelIndex = 0,
                elevationMeters = 0f,
                ceilingHeightMeters = 2.8f,
                widthMeters = 18f,
                heightMeters = 14f
            )
        )
        upsertCalibration(CalibrationSettingsEntity(environmentId = envId))
        return envId to floorId
    }
}
