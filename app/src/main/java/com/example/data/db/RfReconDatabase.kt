package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.db.dao.DeviceDao
import com.example.data.db.dao.EnvironmentDao
import com.example.data.db.dao.SurveyDao
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.CorrelationEvidenceEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceClassificationEntity
import com.example.data.db.entities.DeviceCorrelationEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.HeatmapConfigurationEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.ReportEntity
import com.example.data.db.entities.RfMeasurementEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SpatialEstimateEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.UserQuestionAnswerEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity

@Database(
    entities = [
        EnvironmentEntity::class,
        FloorEntity::class,
        RoomEntity::class,
        WallEntity::class,
        DoorEntity::class,
        WindowEntity::class,
        CalibrationSettingsEntity::class,
        SurveySessionEntity::class,
        SurveyPositionEntity::class,
        DeviceCandidateEntity::class,
        AddressIdentityEntity::class,
        DeviceObservationEntity::class,
        RfMeasurementEntity::class,
        RawMetadataEntity::class,
        ExtractedStringEntity::class,
        DeviceCorrelationEntity::class,
        CorrelationEvidenceEntity::class,
        DeviceClassificationEntity::class,
        UserQuestionAnswerEntity::class,
        UserAnnotationEntity::class,
        SpatialEstimateEntity::class,
        HeatmapConfigurationEntity::class,
        ReconFindingEntity::class,
        ReportEntity::class,
        AuditHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(DbConverters::class)
abstract class RfReconDatabase : RoomDatabase() {
    abstract fun environmentDao(): EnvironmentDao
    abstract fun deviceDao(): DeviceDao
    abstract fun surveyDao(): SurveyDao

    companion object {
        /**
         * Explicit database migration from v1 to v2 ensuring non-destructive index creation
         * and schema evolution support.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_device_observations_floorId ON device_observations(floorId)"
                )
            }
        }

        @Volatile
        private var INSTANCE: RfReconDatabase? = null

        fun getInstance(context: Context): RfReconDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RfReconDatabase::class.java,
                    "rf_atlas_recon.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
