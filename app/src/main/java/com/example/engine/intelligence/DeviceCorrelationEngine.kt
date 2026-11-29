package com.example.engine.intelligence

import com.example.data.db.dao.DeviceDao
import com.example.data.db.dao.SurveyDao
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.CorrelationEvidenceEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceCorrelationEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.domain.model.CorrelationConfidence
import com.example.domain.model.CorrelationScoreExplanation
import com.example.domain.model.DataProvenance
import com.example.domain.model.EvidenceContribution
import com.example.domain.model.EvidenceType
import com.example.domain.model.MacAdministrationType
import com.example.engine.mac.MacAddressAnalyzer
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Device Identity & Correlation Engine (Section 9).
 * Evaluates independent evidence sources to suggest potential relationships across randomized
 * or multi-radio MAC addresses. Never auto-merges without explicit user review and never
 * represents algorithmic confidence as a statistically calibrated probability.
 */
class DeviceCorrelationEngine(
    private val deviceDao: DeviceDao,
    private val surveyDao: SurveyDao,
    private val macAnalyzer: MacAddressAnalyzer
) {

    fun evaluateCandidatePair(
        candA: DeviceCandidateEntity,
        addrsA: List<AddressIdentityEntity>,
        obsA: List<DeviceObservationEntity>,
        rawA: List<RawMetadataEntity>,
        candB: DeviceCandidateEntity,
        addrsB: List<AddressIdentityEntity>,
        obsB: List<DeviceObservationEntity>,
        rawB: List<RawMetadataEntity>
    ): CorrelationScoreExplanation {
        val evidence = mutableListOf<EvidenceContribution>()
        val caveats = mutableListOf<String>()

        if (candA.primaryTechnology != candB.primaryTechnology) {
            caveats.add("Different radio technologies (${candA.primaryTechnology.label} vs ${candB.primaryTechnology.label}); correlation requires strong spatial/naming/user evidence.")
        }

        val primaryAddrA = addrsA.firstOrNull()
        val primaryAddrB = addrsB.firstOrNull()

        if (primaryAddrA != null && primaryAddrB != null) {
            val macCmp = macAnalyzer.compare(
                primaryAddrA.macAddress,
                primaryAddrB.macAddress,
                abs(candA.lastObservedMs - candB.lastObservedMs)
            )
            if (macCmp.exactMatch) {
                evidence.add(
                    EvidenceContribution(
                        type = EvidenceType.FULL_MAC_MATCH,
                        summary = "Exact MAC match (${macCmp.addressA})",
                        weight = EvidenceType.FULL_MAC_MATCH.baseWeight,
                        provenance = DataProvenance.OBSERVED_TECHNICAL
                    )
                )
            } else {
                if (macCmp.ouiMatch) {
                    evidence.add(
                        EvidenceContribution(
                            type = EvidenceType.OUI_MATCH,
                            summary = "Shared universal OUI ${primaryAddrA.ouiHex} (${primaryAddrA.resolvedManufacturer ?: "Unknown"})",
                            weight = EvidenceType.OUI_MATCH.baseWeight,
                            provenance = DataProvenance.DECODED_METADATA
                        )
                    )
                }
                if (macCmp.prefixMatchingBits >= 24) {
                    evidence.add(
                        EvidenceContribution(
                            type = EvidenceType.PREFIX_SIMILARITY,
                            summary = "Shared ${macCmp.prefixMatchingBits}-bit MAC prefix (weak heuristic only)",
                            weight = EvidenceType.PREFIX_SIMILARITY.baseWeight,
                            provenance = DataProvenance.ALGORITHMIC_INFERENCE
                        )
                    )
                }
                if (macCmp.suffixMatchingBits >= 16) {
                    evidence.add(
                        EvidenceContribution(
                            type = EvidenceType.SUFFIX_SIMILARITY,
                            summary = "Shared ${macCmp.suffixMatchingBits}-bit MAC suffix (weak heuristic only; trailing octets are not persistent guarantees)",
                            weight = EvidenceType.SUFFIX_SIMILARITY.baseWeight,
                            provenance = DataProvenance.ALGORITHMIC_INFERENCE
                        )
                    )
                }
            }

            // Address rotation temporal handoff: A stops right before B starts, both locally administered
            if (primaryAddrA.administrationType == MacAdministrationType.LOCALLY_ADMINISTERED &&
                primaryAddrB.administrationType == MacAdministrationType.LOCALLY_ADMINISTERED
            ) {
                val gapMs = abs(candB.firstObservedMs - candA.lastObservedMs)
                val reverseGapMs = abs(candA.firstObservedMs - candB.lastObservedMs)
                val minHandoff = minOf(gapMs, reverseGapMs)
                if (minHandoff in 0L..120_000L && (candA.lastObservedMs < candB.firstObservedMs || candB.lastObservedMs < candA.firstObservedMs)) {
                    evidence.add(
                        EvidenceContribution(
                            type = EvidenceType.ADDRESS_ROTATION_TIMING,
                            summary = "Sequential locally administered appearance within ${minHandoff / 1000}s handoff window",
                            weight = EvidenceType.ADDRESS_ROTATION_TIMING.baseWeight,
                            provenance = DataProvenance.ALGORITHMIC_INFERENCE
                        )
                    )
                }
            }
        }

        // Shared SSID (weak-to-moderate for multi-BSSID APs or nearby virtual APs)
        val ssidsA = addrsA.mapNotNull { it.observedSsid?.takeIf { s -> s.isNotBlank() } }.toSet()
        val ssidsB = addrsB.mapNotNull { it.observedSsid?.takeIf { s -> s.isNotBlank() } }.toSet()
        val commonSsids = ssidsA.intersect(ssidsB)
        if (commonSsids.isNotEmpty()) {
            evidence.add(
                EvidenceContribution(
                    type = EvidenceType.WIFI_SSID_ASSOCIATION,
                    summary = "Shared SSID(s): ${commonSsids.joinToString(", ")}",
                    weight = EvidenceType.WIFI_SSID_ASSOCIATION.baseWeight,
                    provenance = DataProvenance.OBSERVED_TECHNICAL
                )
            )
        }

        // Device / local name match
        val namesA = addrsA.mapNotNull { it.observedLocalName?.takeIf { n -> n.isNotBlank() } }.toSet()
        val namesB = addrsB.mapNotNull { it.observedLocalName?.takeIf { n -> n.isNotBlank() } }.toSet()
        val commonNames = namesA.intersect(namesB)
        if (commonNames.isNotEmpty()) {
            evidence.add(
                EvidenceContribution(
                    type = EvidenceType.DEVICE_NAME_MATCH,
                    summary = "Shared advertised name: ${commonNames.joinToString(", ")}",
                    weight = EvidenceType.DEVICE_NAME_MATCH.baseWeight,
                    provenance = DataProvenance.OBSERVED_TECHNICAL
                )
            )
        }

        // BLE Manufacturer payload & Service UUID structural fingerprint comparison
        val mfgHexA = rawA.filter { it.sourceField.startsWith("BLE Manufacturer Data") }.map { it.rawHex }.toSet()
        val mfgHexB = rawB.filter { it.sourceField.startsWith("BLE Manufacturer Data") }.map { it.rawHex }.toSet()
        val sharedMfg = mfgHexA.intersect(mfgHexB)
        if (sharedMfg.isNotEmpty()) {
            evidence.add(
                EvidenceContribution(
                    type = EvidenceType.BLE_MANUFACTURER_DATA,
                    summary = "Identical BLE manufacturer payload (${sharedMfg.first().take(23)}...)",
                    weight = EvidenceType.BLE_MANUFACTURER_DATA.baseWeight,
                    provenance = DataProvenance.OBSERVED_TECHNICAL
                )
            )
        }

        val capsA = obsA.mapNotNull { it.capabilities?.takeIf { c -> c.contains("uuids=") } }.toSet()
        val capsB = obsB.mapNotNull { it.capabilities?.takeIf { c -> c.contains("uuids=") } }.toSet()
        if (capsA.isNotEmpty() && capsA.intersect(capsB).isNotEmpty()) {
            evidence.add(
                EvidenceContribution(
                    type = EvidenceType.BLE_SERVICE_UUIDS,
                    summary = "Matching advertised BLE Service UUID set",
                    weight = EvidenceType.BLE_SERVICE_UUIDS.baseWeight,
                    provenance = DataProvenance.OBSERVED_TECHNICAL
                )
            )
        }

        // Spatial proximity of estimated or highest-RSSI observation locations
        val strongestA = obsA.maxByOrNull { it.rssi }
        val strongestB = obsB.maxByOrNull { it.rssi }
        if (strongestA != null && strongestB != null && strongestA.floorId == strongestB.floorId) {
            val dist = hypot(strongestA.posX - strongestB.posX, strongestA.posY - strongestB.posY)
            val rssiDiff = abs(strongestA.rssi - strongestB.rssi)
            if (dist <= 2.5f && rssiDiff <= 6) {
                evidence.add(
                    EvidenceContribution(
                        type = EvidenceType.SPATIAL_PROXIMITY,
                        summary = "Peak RSSI observed within %.1fm and %d dB difference".format(dist, rssiDiff),
                        weight = EvidenceType.SPATIAL_PROXIMITY.baseWeight,
                        provenance = DataProvenance.ALGORITHMIC_INFERENCE
                    )
                )
            }
        }

        val composite = evidence.sumOf { it.weight.toDouble() }.toFloat().coerceIn(0f, 1f)

        // Rule: Never infer physical identity from MAC prefix/suffix/OUI alone!
        val onlyWeakMacEvidence = evidence.isNotEmpty() && evidence.all {
            it.type == EvidenceType.PREFIX_SIMILARITY ||
                it.type == EvidenceType.SUFFIX_SIMILARITY ||
                it.type == EvidenceType.OUI_MATCH
        }

        val confidence = when {
            evidence.isEmpty() -> CorrelationConfidence.UNRELATED
            onlyWeakMacEvidence -> {
                caveats.add("Weak MAC prefix/suffix/OUI commonality alone cannot establish physical identity.")
                CorrelationConfidence.INSUFFICIENT_EVIDENCE
            }
            composite >= 0.75f -> CorrelationConfidence.STRONG
            composite >= 0.48f -> CorrelationConfidence.PROBABLE
            composite >= 0.25f -> CorrelationConfidence.POSSIBLE
            else -> CorrelationConfidence.INSUFFICIENT_EVIDENCE
        }

        caveats.add("Heuristic evidence score (not a calibrated statistical probability).")

        return CorrelationScoreExplanation(
            candidateAId = candA.id,
            candidateBId = candB.id,
            confidence = confidence,
            compositeScore = composite,
            contributingEvidence = evidence,
            caveats = caveats
        )
    }

    suspend fun runEnvironmentCorrelationPass(environmentId: Long): List<DeviceCorrelationEntity> {
        val candidates = deviceDao.getCandidatesOnce(environmentId).filter { !it.markerRemovedFromPlot }
        val existing = deviceDao.getCorrelationsOnce(environmentId)
        val created = mutableListOf<DeviceCorrelationEntity>()

        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                val a = candidates[i]
                val b = candidates[j]
                val alreadyExists = existing.any {
                    (it.primaryCandidateId == a.id && it.secondaryCandidateId == b.id) ||
                        (it.primaryCandidateId == b.id && it.secondaryCandidateId == a.id)
                }
                if (alreadyExists) continue

                val explanation = evaluateCandidatePair(
                    candA = a,
                    addrsA = deviceDao.getAddressesForCandidateOnce(a.id),
                    obsA = deviceDao.getObservationsForCandidateOnce(a.id),
                    rawA = deviceDao.getRawMetadataForCandidateOnce(a.id),
                    candB = b,
                    addrsB = deviceDao.getAddressesForCandidateOnce(b.id),
                    obsB = deviceDao.getObservationsForCandidateOnce(b.id),
                    rawB = deviceDao.getRawMetadataForCandidateOnce(b.id)
                )

                if (explanation.confidence.rank >= CorrelationConfidence.POSSIBLE.rank) {
                    val summary = explanation.contributingEvidence.joinToString("; ") { it.summary }
                    val corrId = deviceDao.insertCorrelation(
                        DeviceCorrelationEntity(
                            environmentId = environmentId,
                            primaryCandidateId = a.id,
                            secondaryCandidateId = b.id,
                            confidence = explanation.confidence,
                            compositeScore = explanation.compositeScore,
                            status = "SUGGESTED",
                            explanationSummary = summary
                        )
                    )
                    deviceDao.insertCorrelationEvidence(
                        explanation.contributingEvidence.map { ev ->
                            CorrelationEvidenceEntity(
                                correlationId = corrId,
                                evidenceType = ev.type,
                                weight = ev.weight,
                                provenance = ev.provenance,
                                details = ev.summary
                            )
                        }
                    )
                    deviceDao.getCorrelationsOnce(environmentId).find { it.id == corrId }?.let {
                        created.add(it)
                    }
                }
            }
        }
        return created
    }

    suspend fun confirmAndMergeCandidates(
        environmentId: Long,
        primaryCandidateId: Long,
        secondaryCandidateId: Long,
        correlationId: Long? = null
    ) {
        deviceDao.reassignAddressesAndObservations(fromCandidateId = secondaryCandidateId, toCandidateId = primaryCandidateId)
        if (correlationId != null) {
            deviceDao.getCorrelationsOnce(environmentId).find { it.id == correlationId }?.let { corr ->
                deviceDao.updateCorrelation(
                    corr.copy(
                        confidence = CorrelationConfidence.USER_CONFIRMED,
                        status = "MERGED",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
        surveyDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = primaryCandidateId,
                actionType = "MERGE_CANDIDATES",
                actor = "USER",
                provenance = DataProvenance.USER_CONFIRMED,
                details = "Merged candidate #$secondaryCandidateId into #$primaryCandidateId while preserving all historical address identities and observations."
            )
        )
    }

    suspend fun separateAddressToNewCandidate(
        environmentId: Long,
        addressIdentityId: Long
    ): Long? {
        val allAddrs = deviceDao.getAllAddressIdentitiesOnce(environmentId)
        val addr = allAddrs.find { it.id == addressIdentityId } ?: return null
        val oldCandidateId = addr.candidateId
        val newCandidateId = deviceDao.insertCandidate(
            DeviceCandidateEntity(
                environmentId = environmentId,
                displayName = addr.observedSsid ?: addr.observedLocalName ?: "${addr.technology.label} ${addr.macAddress.takeLast(8)}",
                primaryTechnology = addr.technology,
                manufacturerHint = addr.resolvedManufacturer,
                firstObservedMs = addr.firstObservedMs,
                lastObservedMs = addr.lastObservedMs,
                totalObservations = addr.observationCount
            )
        )
        deviceDao.updateAddressIdentity(addr.copy(candidateId = newCandidateId))
        val obsToMove = deviceDao.getObservationsForCandidateOnce(oldCandidateId)
            .filter { it.addressIdentityId == addressIdentityId }
        for (obs in obsToMove) {
            deviceDao.insertObservation(obs.copy(candidateId = newCandidateId))
        }
        surveyDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = newCandidateId,
                actionType = "SEPARATE_ADDRESS",
                actor = "USER",
                provenance = DataProvenance.USER_CONFIRMED,
                details = "Separated address ${addr.macAddress} from candidate #$oldCandidateId into new candidate #$newCandidateId."
            )
        )
        return newCandidateId
    }

    suspend fun rejectCorrelation(environmentId: Long, correlationId: Long) {
        val corr = deviceDao.getCorrelationsOnce(environmentId).find { it.id == correlationId } ?: return
        deviceDao.updateCorrelation(
            corr.copy(
                confidence = CorrelationConfidence.UNRELATED,
                status = "REJECTED",
                updatedAtMs = System.currentTimeMillis()
            )
        )
        surveyDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = corr.primaryCandidateId,
                actionType = "REJECT_CORRELATION",
                actor = "USER",
                provenance = DataProvenance.USER_CONFIRMED,
                details = "User rejected correlation between #${corr.primaryCandidateId} and #${corr.secondaryCandidateId}."
            )
        )
    }
}
