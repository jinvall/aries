package com.example.data.db

import androidx.room.TypeConverter
import com.example.domain.model.CorrelationConfidence
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.EvidenceType
import com.example.domain.model.GeometryOrigin
import com.example.domain.model.HeatmapMetric
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiProvenance
import com.example.domain.model.RadioTechnology
import com.example.domain.model.WallMaterial

class DbConverters {
    @TypeConverter fun fromWallMaterial(v: WallMaterial): String = v.name
    @TypeConverter fun toWallMaterial(v: String): WallMaterial = WallMaterial.valueOf(v)

    @TypeConverter fun fromGeometryOrigin(v: GeometryOrigin): String = v.name
    @TypeConverter fun toGeometryOrigin(v: String): GeometryOrigin = GeometryOrigin.valueOf(v)

    @TypeConverter fun fromRadioTech(v: RadioTechnology): String = v.name
    @TypeConverter fun toRadioTech(v: String): RadioTechnology = RadioTechnology.valueOf(v)

    @TypeConverter fun fromDeviceCategory(v: DeviceCategory): String = v.name
    @TypeConverter fun toDeviceCategory(v: String): DeviceCategory = DeviceCategory.valueOf(v)

    @TypeConverter fun fromProvenance(v: DataProvenance): String = v.name
    @TypeConverter fun toProvenance(v: String): DataProvenance = DataProvenance.valueOf(v)

    @TypeConverter fun fromMacAdmin(v: MacAdministrationType): String = v.name
    @TypeConverter fun toMacAdmin(v: String): MacAdministrationType = MacAdministrationType.valueOf(v)

    @TypeConverter fun fromMacTx(v: MacTransmissionType): String = v.name
    @TypeConverter fun toMacTx(v: String): MacTransmissionType = MacTransmissionType.valueOf(v)

    @TypeConverter fun fromOuiProv(v: OuiProvenance): String = v.name
    @TypeConverter fun toOuiProv(v: String): OuiProvenance = OuiProvenance.valueOf(v)

    @TypeConverter fun fromConfidence(v: CorrelationConfidence): String = v.name
    @TypeConverter fun toConfidence(v: String): CorrelationConfidence = CorrelationConfidence.valueOf(v)

    @TypeConverter fun fromEvidenceType(v: EvidenceType): String = v.name
    @TypeConverter fun toEvidenceType(v: String): EvidenceType = EvidenceType.valueOf(v)

    @TypeConverter fun fromLocAlg(v: LocationAlgorithm): String = v.name
    @TypeConverter fun toLocAlg(v: String): LocationAlgorithm = LocationAlgorithm.valueOf(v)

    @TypeConverter fun fromHeatmapMetric(v: HeatmapMetric): String = v.name
    @TypeConverter fun toHeatmapMetric(v: String): HeatmapMetric = HeatmapMetric.valueOf(v)
}
