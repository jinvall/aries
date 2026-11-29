package com.example.engine.rf

import com.example.data.db.dao.DeviceDao
import com.example.data.db.dao.SurveyDao
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.RfMeasurementEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.RadioTechnology
import com.example.engine.mac.AsciiRawExtractor
import com.example.engine.mac.MacAddressAnalyzer

/**
 * Ingests real Wi-Fi and BLE discoveries into the 3-tier identity model:
 * DeviceCandidateEntity -> AddressIdentityEntity -> DeviceObservationEntity.
 * Preserves every historical address record and raw payload without destructive replacement.
 */
class RfIngestionPipeline(
    private val deviceDao: DeviceDao,
    private val surveyDao: SurveyDao,
    private val macAnalyzer: MacAddressAnalyzer,
    private val asciiExtractor: AsciiRawExtractor
) {

    suspend fun ingestWifiObservation(
        environmentId: Long,
        floorId: Long,
        sessionId: Long?,
        surveyPositionId: Long?,
        ap: ObservedWifiAp,
        handsetPos: Coordinate3D,
        phoneHeightMeters: Float,
        headingDeg: Float,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        positionAccuracyMeters: Float = 1.0f
    ): Long {
        val analysis = macAnalyzer.analyze(ap.bssid)
        val normalizedMac = analysis.normalizedAddress.ifEmpty { ap.bssid.uppercase() }
        val now = ap.observedAtMs

        var addressIdentity = deviceDao.findAddressIdentity(environmentId, normalizedMac, RadioTechnology.WIFI)
        val candidateId: Long
        val addressId: Long

        if (addressIdentity == null) {
            // Do NOT auto-classify physical category from OUI alone (Rule 16).
            // Wi-Fi AP scanning observes beacon/probe-response transmitters -> WIFI_ACCESS_POINT as inferred starting point if SSID/capabilities indicate AP.
            val inferredCategory = if (ap.capabilities.contains("ESS") || ap.ssid.isNotBlank()) {
                DeviceCategory.WIFI_ACCESS_POINT
            } else {
                DeviceCategory.UNKNOWN_TRANSMITTER
            }
            val displayName = ap.ssid.takeIf { it.isNotBlank() } ?: "Wi-Fi ${normalizedMac.takeLast(8)}"
            candidateId = deviceDao.insertCandidate(
                DeviceCandidateEntity(
                    environmentId = environmentId,
                    displayName = displayName,
                    primaryTechnology = RadioTechnology.WIFI,
                    category = inferredCategory,
                    categoryProvenance = DataProvenance.ALGORITHMIC_INFERENCE,
                    manufacturerHint = analysis.ouiResult.manufacturerName,
                    assignedFloorId = floorId,
                    firstObservedMs = now,
                    lastObservedMs = now,
                    totalObservations = 1
                )
            )
            addressId = deviceDao.insertAddressIdentity(
                AddressIdentityEntity(
                    environmentId = environmentId,
                    candidateId = candidateId,
                    macAddress = normalizedMac,
                    technology = RadioTechnology.WIFI,
                    ulBit = analysis.ulBit,
                    igBit = analysis.igBit,
                    administrationType = analysis.administrationType,
                    transmissionType = analysis.transmissionType,
                    ouiHex = analysis.ouiHex,
                    nicHex = analysis.nicSpecificHex,
                    resolvedManufacturer = analysis.ouiResult.manufacturerName,
                    ouiProvenance = analysis.ouiResult.provenance,
                    observedSsid = ap.ssid.takeIf { it.isNotBlank() },
                    firstObservedMs = now,
                    lastObservedMs = now,
                    observationCount = 1
                )
            )
            surveyDao.insertAuditEntry(
                AuditHistoryEntity(
                    environmentId = environmentId,
                    candidateId = candidateId,
                    actionType = "DISCOVERED_WIFI_ADDRESS",
                    actor = "RF_ENGINE",
                    provenance = DataProvenance.OBSERVED_TECHNICAL,
                    details = "Observed Wi-Fi BSSID $normalizedMac (SSID='${ap.ssid}', RSSI=${ap.rssi} dBm, ${analysis.administrationType.label})"
                )
            )
        } else {
            addressId = addressIdentity.id
            candidateId = addressIdentity.candidateId
            deviceDao.updateAddressIdentity(
                addressIdentity.copy(
                    lastObservedMs = maxOf(addressIdentity.lastObservedMs, now),
                    observationCount = addressIdentity.observationCount + 1,
                    observedSsid = ap.ssid.takeIf { it.isNotBlank() } ?: addressIdentity.observedSsid
                )
            )
            deviceDao.getCandidateById(candidateId)?.let { cand ->
                deviceDao.updateCandidate(
                    cand.copy(
                        lastObservedMs = maxOf(cand.lastObservedMs, now),
                        totalObservations = cand.totalObservations + 1
                    )
                )
            }
        }

        val qualityTag = if (ap.isCachedResult) "CACHED" else "FRESH"
        val obsId = deviceDao.insertObservation(
            DeviceObservationEntity(
                environmentId = environmentId,
                sessionId = sessionId,
                surveyPositionId = surveyPositionId,
                addressIdentityId = addressId,
                candidateId = candidateId,
                floorId = floorId,
                technology = RadioTechnology.WIFI,
                rssi = ap.rssi,
                frequencyMhz = ap.frequencyMhz,
                channel = ap.channel,
                ssid = ap.ssid.takeIf { it.isNotBlank() },
                capabilities = ap.capabilities,
                posX = handsetPos.x,
                posY = handsetPos.y,
                posZ = handsetPos.z,
                phoneHeightMeters = phoneHeightMeters,
                headingDeg = headingDeg,
                pitchDeg = pitchDeg,
                rollDeg = rollDeg,
                positionAccuracyMeters = positionAccuracyMeters,
                isCachedScan = ap.isCachedResult,
                scanFreshnessMs = ap.scanFreshnessMs,
                observationQuality = qualityTag,
                timestampMs = now
            )
        )

        deviceDao.insertRfMeasurement(
            RfMeasurementEntity(
                observationId = obsId,
                candidateId = candidateId,
                rssi = ap.rssi,
                frequencyMhz = ap.frequencyMhz,
                channel = ap.channel,
                bandwidthMhz = ap.channelWidthMhz,
                timestampMs = now
            )
        )

        // Persist raw metadata & extracted strings
        val extractedEntities = mutableListOf<ExtractedStringEntity>()
        if (ap.ssid.isNotEmpty()) {
            val ssidStrings = asciiExtractor.extractFromTextField(ap.ssid, "Wi-Fi SSID")
            ssidStrings.forEach { rec ->
                extractedEntities.add(
                    ExtractedStringEntity(
                        observationId = obsId,
                        candidateId = candidateId,
                        sourceField = rec.sourceField,
                        decodingMethod = rec.decodingMethod,
                        decodingStatus = rec.decodingStatus,
                        rawHex = rec.rawHex,
                        decodedText = rec.decodedText,
                        byteOffset = rec.byteOffset,
                        byteLength = rec.byteLength,
                        isPrintableAscii = rec.isPrintableAscii,
                        isValidUtf8 = rec.isValidUtf8
                    )
                )
            }
        }

        deviceDao.insertRawMetadata(
            RawMetadataEntity(
                observationId = obsId,
                candidateId = candidateId,
                sourceField = "Wi-Fi Capabilities & Standard",
                apiOrigin = ap.apiOrigin,
                rawHex = asciiExtractor.bytesToHex(ap.capabilities.toByteArray(Charsets.UTF_8)),
                decodedSummary = "${ap.wifiStandardLabel} | ${ap.securitySummary} | ${ap.capabilities} | RTT=${ap.is80211mcResponder}",
                byteCount = ap.capabilities.length,
                capturedAtMs = now
            )
        )

        ap.informationElements.forEach { ie ->
            val ieHex = asciiExtractor.bytesToHex(ie.bytes)
            val fieldName = "Wi-Fi IE id=${ie.id}${if (ie.idExt > 0) " ext=${ie.idExt}" else ""}"
            deviceDao.insertRawMetadata(
                RawMetadataEntity(
                    observationId = obsId,
                    candidateId = candidateId,
                    sourceField = fieldName,
                    apiOrigin = "ScanResult.InformationElement",
                    rawHex = ieHex,
                    decodedSummary = "${ie.bytes.size} bytes",
                    byteCount = ie.bytes.size,
                    capturedAtMs = now
                )
            )
            asciiExtractor.extractFromBytes(ie.bytes, fieldName).forEach { rec ->
                if (rec.decodedText.isNotEmpty()) {
                    extractedEntities.add(
                        ExtractedStringEntity(
                            observationId = obsId,
                            candidateId = candidateId,
                            sourceField = rec.sourceField,
                            decodingMethod = rec.decodingMethod,
                            decodingStatus = rec.decodingStatus,
                            rawHex = rec.rawHex,
                            decodedText = rec.decodedText,
                            byteOffset = rec.byteOffset,
                            byteLength = rec.byteLength,
                            isPrintableAscii = rec.isPrintableAscii,
                            isValidUtf8 = rec.isValidUtf8
                        )
                    )
                }
            }
        }

        if (extractedEntities.isNotEmpty()) {
            deviceDao.insertExtractedStrings(extractedEntities)
        }

        return candidateId
    }

    suspend fun ingestBleObservation(
        environmentId: Long,
        floorId: Long,
        sessionId: Long?,
        surveyPositionId: Long?,
        packet: ObservedBlePacket,
        handsetPos: Coordinate3D,
        phoneHeightMeters: Float,
        headingDeg: Float,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        positionAccuracyMeters: Float = 1.0f
    ): Long {
        val analysis = macAnalyzer.analyze(packet.address)
        val normalizedMac = analysis.normalizedAddress.ifEmpty { packet.address.uppercase() }
        val now = packet.observedAtMs

        val existingAddr = deviceDao.findAddressIdentity(environmentId, normalizedMac, packet.technology)
        val candidateId: Long
        val addressId: Long

        if (existingAddr == null) {
            val inferredCategory = when {
                packet.technology == RadioTechnology.BLE && packet.serviceUuids.isNotEmpty() -> DeviceCategory.BLE_BEACON
                packet.technology == RadioTechnology.BLUETOOTH_CLASSIC -> DeviceCategory.BLUETOOTH_DEVICE
                else -> DeviceCategory.BLUETOOTH_DEVICE
            }
            val displayName = packet.deviceName?.takeIf { it.isNotBlank() }
                ?: "${packet.technology.label} ${normalizedMac.takeLast(8)}"

            candidateId = deviceDao.insertCandidate(
                DeviceCandidateEntity(
                    environmentId = environmentId,
                    displayName = displayName,
                    primaryTechnology = packet.technology,
                    category = inferredCategory,
                    categoryProvenance = DataProvenance.ALGORITHMIC_INFERENCE,
                    manufacturerHint = analysis.ouiResult.manufacturerName,
                    assignedFloorId = floorId,
                    firstObservedMs = now,
                    lastObservedMs = now,
                    totalObservations = 1
                )
            )
            addressId = deviceDao.insertAddressIdentity(
                AddressIdentityEntity(
                    environmentId = environmentId,
                    candidateId = candidateId,
                    macAddress = normalizedMac,
                    technology = packet.technology,
                    ulBit = analysis.ulBit,
                    igBit = analysis.igBit,
                    administrationType = analysis.administrationType,
                    transmissionType = analysis.transmissionType,
                    ouiHex = analysis.ouiHex,
                    nicHex = analysis.nicSpecificHex,
                    resolvedManufacturer = analysis.ouiResult.manufacturerName,
                    ouiProvenance = analysis.ouiResult.provenance,
                    observedLocalName = packet.deviceName?.takeIf { it.isNotBlank() },
                    firstObservedMs = now,
                    lastObservedMs = now,
                    observationCount = 1
                )
            )
            surveyDao.insertAuditEntry(
                AuditHistoryEntity(
                    environmentId = environmentId,
                    candidateId = candidateId,
                    actionType = "DISCOVERED_BT_ADDRESS",
                    actor = "RF_ENGINE",
                    provenance = DataProvenance.OBSERVED_TECHNICAL,
                    details = "Observed ${packet.technology.label} address $normalizedMac (name='${packet.deviceName.orEmpty()}', RSSI=${packet.rssi} dBm, ${analysis.administrationType.label})"
                )
            )
        } else {
            addressId = existingAddr.id
            candidateId = existingAddr.candidateId
            deviceDao.updateAddressIdentity(
                existingAddr.copy(
                    lastObservedMs = maxOf(existingAddr.lastObservedMs, now),
                    observationCount = existingAddr.observationCount + 1,
                    observedLocalName = packet.deviceName?.takeIf { it.isNotBlank() } ?: existingAddr.observedLocalName
                )
            )
            deviceDao.getCandidateById(candidateId)?.let { cand ->
                deviceDao.updateCandidate(
                    cand.copy(
                        lastObservedMs = maxOf(cand.lastObservedMs, now),
                        totalObservations = cand.totalObservations + 1
                    )
                )
            }
        }

        val obsId = deviceDao.insertObservation(
            DeviceObservationEntity(
                environmentId = environmentId,
                sessionId = sessionId,
                surveyPositionId = surveyPositionId,
                addressIdentityId = addressId,
                candidateId = candidateId,
                floorId = floorId,
                technology = packet.technology,
                rssi = packet.rssi,
                frequencyMhz = 2402,
                channel = 37,
                deviceName = packet.deviceName?.takeIf { it.isNotBlank() },
                capabilities = buildString {
                    packet.advertiseFlags?.let { append("flags=0x${it.toString(16)} ") }
                    if (packet.serviceUuids.isNotEmpty()) append("uuids=${packet.serviceUuids.joinToString(",")}")
                }.trim(),
                txPowerDbm = packet.txPowerDbm,
                posX = handsetPos.x,
                posY = handsetPos.y,
                posZ = handsetPos.z,
                phoneHeightMeters = phoneHeightMeters,
                headingDeg = headingDeg,
                pitchDeg = pitchDeg,
                rollDeg = rollDeg,
                positionAccuracyMeters = positionAccuracyMeters,
                isCachedScan = false,
                scanFreshnessMs = 0L,
                observationQuality = "FRESH",
                timestampMs = now
            )
        )

        deviceDao.insertRfMeasurement(
            RfMeasurementEntity(
                observationId = obsId,
                candidateId = candidateId,
                rssi = packet.rssi,
                frequencyMhz = 2402,
                channel = 37,
                timestampMs = now
            )
        )

        val extracted = mutableListOf<ExtractedStringEntity>()
        packet.deviceName?.let { name ->
            asciiExtractor.extractFromTextField(name, "BLE Local Name").forEach { rec ->
                extracted.add(
                    ExtractedStringEntity(
                        observationId = obsId,
                        candidateId = candidateId,
                        sourceField = rec.sourceField,
                        decodingMethod = rec.decodingMethod,
                        decodingStatus = rec.decodingStatus,
                        rawHex = rec.rawHex,
                        decodedText = rec.decodedText,
                        byteOffset = rec.byteOffset,
                        byteLength = rec.byteLength,
                        isPrintableAscii = rec.isPrintableAscii,
                        isValidUtf8 = rec.isValidUtf8
                    )
                )
            }
        }

        packet.rawAdvertisementBytes?.let { rawBytes ->
            deviceDao.insertRawMetadata(
                RawMetadataEntity(
                    observationId = obsId,
                    candidateId = candidateId,
                    sourceField = "BLE Raw Advertisement Frame",
                    apiOrigin = packet.apiOrigin,
                    rawHex = asciiExtractor.bytesToHex(rawBytes),
                    decodedSummary = "flags=${packet.advertiseFlags ?: "N/A"}, txPower=${packet.txPowerDbm ?: "N/A"}, uuids=${packet.serviceUuids.size}",
                    byteCount = rawBytes.size,
                    capturedAtMs = now
                )
            )
            asciiExtractor.extractFromBytes(rawBytes, "BLE Raw Advertisement Frame").forEach { rec ->
                if (rec.decodedText.isNotEmpty()) {
                    extracted.add(
                        ExtractedStringEntity(
                            observationId = obsId,
                            candidateId = candidateId,
                            sourceField = rec.sourceField,
                            decodingMethod = rec.decodingMethod,
                            decodingStatus = rec.decodingStatus,
                            rawHex = rec.rawHex,
                            decodedText = rec.decodedText,
                            byteOffset = rec.byteOffset,
                            byteLength = rec.byteLength,
                            isPrintableAscii = rec.isPrintableAscii,
                            isValidUtf8 = rec.isValidUtf8
                        )
                    )
                }
            }
        }

        packet.manufacturerData.forEach { (companyId, bytes) ->
            val field = "BLE Manufacturer Data (0x${companyId.toString(16).uppercase().padStart(4, '0')})"
            deviceDao.insertRawMetadata(
                RawMetadataEntity(
                    observationId = obsId,
                    candidateId = candidateId,
                    sourceField = field,
                    apiOrigin = "ScanRecord.manufacturerSpecificData",
                    rawHex = asciiExtractor.bytesToHex(bytes),
                    decodedSummary = "${bytes.size} bytes",
                    byteCount = bytes.size,
                    capturedAtMs = now
                )
            )
            asciiExtractor.extractFromBytes(bytes, field).forEach { rec ->
                if (rec.decodedText.isNotEmpty()) {
                    extracted.add(
                        ExtractedStringEntity(
                            observationId = obsId,
                            candidateId = candidateId,
                            sourceField = rec.sourceField,
                            decodingMethod = rec.decodingMethod,
                            decodingStatus = rec.decodingStatus,
                            rawHex = rec.rawHex,
                            decodedText = rec.decodedText,
                            byteOffset = rec.byteOffset,
                            byteLength = rec.byteLength,
                            isPrintableAscii = rec.isPrintableAscii,
                            isValidUtf8 = rec.isValidUtf8
                        )
                    )
                }
            }
        }

        packet.serviceData.forEach { (uuid, bytes) ->
            val field = "BLE Service Data ($uuid)"
            deviceDao.insertRawMetadata(
                RawMetadataEntity(
                    observationId = obsId,
                    candidateId = candidateId,
                    sourceField = field,
                    apiOrigin = "ScanRecord.serviceData",
                    rawHex = asciiExtractor.bytesToHex(bytes),
                    decodedSummary = "${bytes.size} bytes",
                    byteCount = bytes.size,
                    capturedAtMs = now
                )
            )
            asciiExtractor.extractFromBytes(bytes, field).forEach { rec ->
                if (rec.decodedText.isNotEmpty()) {
                    extracted.add(
                        ExtractedStringEntity(
                            observationId = obsId,
                            candidateId = candidateId,
                            sourceField = rec.sourceField,
                            decodingMethod = rec.decodingMethod,
                            decodingStatus = rec.decodingStatus,
                            rawHex = rec.rawHex,
                            decodedText = rec.decodedText,
                            byteOffset = rec.byteOffset,
                            byteLength = rec.byteLength,
                            isPrintableAscii = rec.isPrintableAscii,
                            isValidUtf8 = rec.isValidUtf8
                        )
                    )
                }
            }
        }

        if (extracted.isNotEmpty()) {
            deviceDao.insertExtractedStrings(extracted)
        }

        return candidateId
    }
}
