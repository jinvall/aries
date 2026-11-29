package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.RfReconDatabase
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.WallEntity
import com.example.data.oui.OuiDatabase
import com.example.data.repository.RfAtlasRepository
import com.example.domain.model.Coordinate3D
import com.example.domain.model.CorrelationConfidence
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.RadioTechnology
import com.example.domain.model.WallMaterial
import com.example.engine.intelligence.DeviceCorrelationEngine
import com.example.engine.mac.AsciiRawExtractor
import com.example.engine.mac.MacAddressAnalyzer
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.reporting.ReportExportEngine
import com.example.engine.reporting.ReportScope
import com.example.engine.rf.ObservedBlePacket
import com.example.engine.rf.ObservedWifiAp
import com.example.engine.rf.RawInformationElement
import com.example.engine.rf.RfIngestionPipeline
import com.example.engine.spatial.LocationEstimator
import com.example.ui.screens.ProjectsScreen
import com.example.ui.theme.RfAtlasTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersistenceAndRobolectricCujTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RfReconDatabase
    private lateinit var repo: RfAtlasRepository
    private lateinit var pipeline: RfIngestionPipeline
    private lateinit var correlationEngine: DeviceCorrelationEngine
    private lateinit var reportEngine: ReportExportEngine

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RfReconDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val macAnalyzer = MacAddressAnalyzer(OuiDatabase(context))
        val floorPlanEngine = FloorPlanEngine()
        val estimator = LocationEstimator(floorPlanEngine)
        correlationEngine = DeviceCorrelationEngine(db.deviceDao(), db.surveyDao(), macAnalyzer)
        repo = RfAtlasRepository(db, floorPlanEngine, estimator, correlationEngine)
        pipeline = RfIngestionPipeline(db.deviceDao(), db.surveyDao(), macAnalyzer, AsciiRawExtractor())
        reportEngine = ReportExportEngine(context, db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `ingestion persists 3-tier identity, ascii strings, non-destructive marker edits, and json roundtrip`() = runBlocking {
        val (envId, floorId) = repo.createEnvironment("Lab Building", "Recon floor", "Suite 200")
        repo.addWall(WallEntity(floorId = floorId, startX = 0f, startY = 0f, endX = 8f, endY = 0f, material = WallMaterial.DRYWALL))
        repo.upsertCalibration(CalibrationSettingsEntity(environmentId = envId))

        val sessId = repo.startSurveySession(envId, floorId, "Walk 1", "WALKTHROUGH", 1.25f, false)

        val candId = pipeline.ingestWifiObservation(
            environmentId = envId,
            floorId = floorId,
            sessionId = sessId,
            surveyPositionId = null,
            ap = ObservedWifiAp(
                bssid = "00:1A:11:22:33:44",
                ssid = "Corp-Lab-5G",
                rssi = -52,
                frequencyMhz = 5180,
                channel = 36,
                channelWidthMhz = 80,
                capabilities = "[WPA2-PSK-CCMP][ESS]",
                securitySummary = "WPA2/WPA3",
                wifiStandardLabel = "Wi-Fi 6",
                scanResultTimestampUs = 1000L,
                observedAtMs = 1_700_000_000_000L,
                isCachedResult = false,
                scanFreshnessMs = 50L,
                informationElements = listOf(RawInformationElement(0, 0, "Corp-Lab-5G".toByteArray())),
                is80211mcResponder = false
            ),
            handsetPos = Coordinate3D(3f, 4f, 0f),
            phoneHeightMeters = 1.25f,
            headingDeg = 45f
        )

        // Compute spatial estimate, then move & hide marker -> historical observations must remain intact
        repo.recomputeLocationEstimates(envId, floorId, LocationAlgorithm.WEIGHTED_LEAST_SQUARES)
        val beforeEst = db.deviceDao().getCandidateById(candId)!!
        assertNotNull(beforeEst.estimatedX)

        repo.moveCandidateMarker(envId, candId, 6.5f, 7.5f, 0f)
        repo.updateCandidateMetadata(envId, candId, hidden = true, removedFromPlot = true)

        val afterEdit = db.deviceDao().getCandidateById(candId)!!
        assertEquals(beforeEst.estimatedX, afterEdit.estimatedX)
        assertEquals(6.5f, afterEdit.userAdjustedX)
        assertTrue(afterEdit.markerHidden)
        assertTrue(afterEdit.markerRemovedFromPlot)
        assertEquals(1, db.deviceDao().getObservationsForCandidateOnce(candId).size)
        assertTrue(db.deviceDao().getAllExtractedStringsForEnvOnce(envId).any { it.decodedText == "Corp-Lab-5G" })

        // Export CSV, PDF, and JSON backup, then restore into a fresh environment
        val csvFile = reportEngine.exportCsv(envId, ReportScope.COMPLETE_ENVIRONMENT, floorId)
        assertTrue(csvFile.exists() && csvFile.readText().contains("Corp-Lab-5G"))

        val pdfFile = reportEngine.exportPdfReport(envId, ReportScope.COMPLETE_ENVIRONMENT, floorId)
        assertTrue(pdfFile.exists() && pdfFile.length() > 500L)

        val jsonBackup = reportEngine.exportProjectJson(envId)
        val restoredEnvId = reportEngine.importProjectJson(jsonBackup)
        val restoredCandidates = db.deviceDao().getCandidatesOnce(restoredEnvId)
        assertEquals(1, restoredCandidates.size)
        assertEquals(1, db.deviceDao().getAllObservationsOnce(restoredEnvId).size)
        assertEquals(1, db.environmentDao().getWallsOnce(db.environmentDao().getFloorsOnce(restoredEnvId).first().id).size)
    }

    @Test
    fun `correlation engine suggests but never auto-merges, and auditable merge + separate preserve addresses`() = runBlocking {
        val (envId, floorId) = repo.createEnvironment("Corr Env", "", "")
        val now = 2_000_000L

        val bleA = pipeline.ingestBleObservation(
            envId, floorId, null, null,
            ObservedBlePacket(
                address = "42:11:22:33:44:01",
                deviceName = "BeaconAlpha",
                technology = RadioTechnology.BLE,
                rssi = -60,
                txPowerDbm = -59,
                advertiseFlags = 6,
                serviceUuids = listOf("0000feaa-0000-1000-8000-00805f9b34fb"),
                manufacturerData = mapOf(0x004C to byteArrayOf(0x10, 0x05, 0x01, 0x02)),
                serviceData = emptyMap(),
                rawAdvertisementBytes = "BeaconAlpha".toByteArray(),
                observedAtMs = now,
                isConnectable = true,
                apiOrigin = "BLE Test"
            ),
            Coordinate3D(2f, 2f, 0f), 1.2f, 0f
        )

        val bleB = pipeline.ingestBleObservation(
            envId, floorId, null, null,
            ObservedBlePacket(
                address = "46:11:22:33:44:02",
                deviceName = "BeaconAlpha",
                technology = RadioTechnology.BLE,
                rssi = -61,
                txPowerDbm = -59,
                advertiseFlags = 6,
                serviceUuids = listOf("0000feaa-0000-1000-8000-00805f9b34fb"),
                manufacturerData = mapOf(0x004C to byteArrayOf(0x10, 0x05, 0x01, 0x02)),
                serviceData = emptyMap(),
                rawAdvertisementBytes = "BeaconAlpha".toByteArray(),
                observedAtMs = now + 15_000L,
                isConnectable = true,
                apiOrigin = "BLE Test"
            ),
            Coordinate3D(2.1f, 2.0f, 0f), 1.2f, 0f
        )

        val correlations = correlationEngine.runEnvironmentCorrelationPass(envId)
        assertTrue(correlations.isNotEmpty())
        assertTrue(correlations.first().confidence.rank >= CorrelationConfidence.POSSIBLE.rank)
        // Rule: Never auto-merge
        assertEquals(2, db.deviceDao().getCandidatesOnce(envId).size)

        // Confirm merge -> preserves BOTH addresses under primary candidate and marks secondary removed from plot
        correlationEngine.confirmAndMergeCandidates(envId, bleA, bleB, correlations.first().id)
        assertEquals(1, db.deviceDao().getCandidatesOnce(envId).count { !it.markerRemovedFromPlot })
        val mergedAddrs = db.deviceDao().getAddressesForCandidateOnce(bleA)
        assertEquals(2, mergedAddrs.size)

        // Separate second address back into its own candidate
        val splitCandId = correlationEngine.separateAddressToNewCandidate(envId, mergedAddrs[1].id)
        assertNotNull(splitCandId)
        assertEquals(2, db.deviceDao().getCandidatesOnce(envId).count { !it.markerRemovedFromPlot })
    }

    @Test
    fun `database migration 1 to 2 executes cleanly`() {
        val dbFile = context.getDatabasePath("migration_check.db")
        dbFile.delete()
        val sqliteDb = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS device_observations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, floorId INTEGER)")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        ).writableDatabase

        RfReconDatabase.MIGRATION_1_2.migrate(sqliteDb)
        val cursor = sqliteDb.query("PRAGMA index_list('device_observations')")
        var hasFloorIndex = false
        while (cursor.moveToNext()) {
            if (cursor.getString(1) == "index_device_observations_floorId") hasFloorIndex = true
        }
        cursor.close()
        sqliteDb.close()
        assertTrue(hasFloorIndex)
    }

    @Test
    fun `compose projects screen creates environment via UI CUJ`() {
        var createdName: String? = null
        composeRule.setContent {
            RfAtlasTheme(darkTheme = true) {
                ProjectsScreen(
                    environments = listOf(
                        EnvironmentEntity(id = 1, name = "Office HQ", description = "West Wing", locationLabel = "Floor 3")
                    ),
                    activeEnvironmentId = 1L,
                    floors = emptyList(),
                    activeFloorId = null,
                    onSelectEnvironment = {},
                    onCreateEnvironment = { name, _, _ -> createdName = name },
                    onDeleteEnvironment = {},
                    onSelectFloor = {},
                    onAddFloor = { _, _, _, _, _, _ -> },
                    onRestoreBackupUri = {},
                    onOpenFloorPlan = {},
                    onOpenScanner = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Office HQ").assertIsDisplayed()
        composeRule.onNodeWithTag("new_environment_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("env_name_input").performTextInput("Field Site A")
        composeRule.onNodeWithTag("confirm_create_env_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Field Site A", createdName)
    }
}
