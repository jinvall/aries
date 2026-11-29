package com.example

import android.app.Application
import com.example.data.db.RfReconDatabase
import com.example.data.oui.OuiDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.RfAtlasRepository
import com.example.engine.intelligence.AnomalyDetector
import com.example.engine.intelligence.DeviceCorrelationEngine
import com.example.engine.intelligence.UserIdentificationEngine
import com.example.engine.mac.AsciiRawExtractor
import com.example.engine.mac.MacAddressAnalyzer
import com.example.engine.mapping.ArMappingController
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.recon.AcousticSpectrumEngine
import com.example.engine.recon.DiagnosticsInspector
import com.example.engine.recon.OpticalInspectionAnalyzer
import com.example.engine.recon.UnattachedSdrAdapter
import com.example.engine.recon.UnattachedThermalCameraAdapter
import com.example.engine.reporting.ReportExportEngine
import com.example.engine.rf.BleDiscoveryEngine
import com.example.engine.rf.RfIngestionPipeline
import com.example.engine.rf.WifiDiscoveryEngine
import com.example.engine.rf.WifiRttEngine
import com.example.engine.spatial.HeatmapEngine
import com.example.engine.spatial.LocationEstimator
import com.example.engine.spatial.SensorFusionEngine

class RfAtlasApplication : Application() {
    val database by lazy { RfReconDatabase.getInstance(this) }
    val settingsStore by lazy { SettingsDataStore(this) }
    val ouiDatabase by lazy { OuiDatabase(this) }
    val macAnalyzer by lazy { MacAddressAnalyzer(ouiDatabase) }
    val asciiExtractor by lazy { AsciiRawExtractor() }
    val floorPlanEngine by lazy { FloorPlanEngine() }
    val locationEstimator by lazy { LocationEstimator(floorPlanEngine) }
    val heatmapEngine by lazy { HeatmapEngine(floorPlanEngine) }
    val anomalyDetector by lazy { AnomalyDetector() }

    val wifiEngine by lazy { WifiDiscoveryEngine(this) }
    val bleEngine by lazy { BleDiscoveryEngine(this) }
    val wifiRttEngine by lazy { WifiRttEngine(this) }
    val sensorEngine by lazy { SensorFusionEngine(this) }
    val arController by lazy { ArMappingController(this) }
    val opticalAnalyzer by lazy { OpticalInspectionAnalyzer() }
    val acousticEngine by lazy { AcousticSpectrumEngine(this) }
    val thermalAdapter by lazy { UnattachedThermalCameraAdapter() }
    val sdrAdapter by lazy { UnattachedSdrAdapter() }

    val diagnosticsInspector by lazy {
        DiagnosticsInspector(this, sensorEngine, arController, wifiRttEngine)
    }

    val ingestionPipeline by lazy {
        RfIngestionPipeline(
            deviceDao = database.deviceDao(),
            surveyDao = database.surveyDao(),
            macAnalyzer = macAnalyzer,
            asciiExtractor = asciiExtractor
        )
    }

    val correlationEngine by lazy {
        DeviceCorrelationEngine(
            deviceDao = database.deviceDao(),
            surveyDao = database.surveyDao(),
            macAnalyzer = macAnalyzer
        )
    }

    val userIdEngine by lazy {
        UserIdentificationEngine(
            deviceDao = database.deviceDao(),
            surveyDao = database.surveyDao()
        )
    }

    val reportExportEngine by lazy {
        ReportExportEngine(this, database)
    }

    val repository by lazy {
        RfAtlasRepository(
            db = database,
            floorPlanEngine = floorPlanEngine,
            locationEstimator = locationEstimator,
            correlationEngine = correlationEngine
        )
    }
}
