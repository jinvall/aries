package com.example.engine.intelligence

import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.domain.model.AnomalyRecord
import com.example.domain.model.AnomalySeverity
import com.example.domain.model.AnomalyType
import com.example.domain.model.MacAdministrationType
import kotlin.math.abs

/**
 * RF Anomaly Detection Engine (Section 12).
 * Strictly distinguishes a measured signal/observation change from any suspected explanation,
 * and NEVER classifies an unknown transmitter as a hidden surveillance device.
 */
class AnomalyDetector {

    fun analyzeEnvironment(
        candidates: List<DeviceCandidateEntity>,
        addresses: List<AddressIdentityEntity>,
        observations: List<DeviceObservationEntity>,
        sessions: List<SurveySessionEntity>
    ): List<AnomalyRecord> {
        val anomalies = mutableListOf<AnomalyRecord>()
        val now = System.currentTimeMillis()
        val sortedSessions = sessions.sortedBy { it.startedAtMs }
        val latestSession = sortedSessions.lastOrNull()
        val priorSessions = if (sortedSessions.size >= 2) sortedSessions.dropLast(1) else emptyList()

        val obsByCandidate = observations.groupBy { it.candidateId }
        val addrsByCandidate = addresses.groupBy { it.candidateId }

        for (candidate in candidates) {
            if (candidate.markerRemovedFromPlot) continue
            val candObs = obsByCandidate[candidate.id].orEmpty().sortedBy { it.timestampMs }
            val candAddrs = addrsByCandidate[candidate.id].orEmpty()

            // 1. Multiple MAC addresses associated with one candidate -> possible address rotation
            if (candAddrs.size > 1) {
                anomalies.add(
                    AnomalyRecord(
                        id = "rot_${candidate.id}",
                        candidateId = candidate.id,
                        address = candAddrs.lastOrNull()?.macAddress,
                        type = AnomalyType.POSSIBLE_ADDRESS_ROTATION,
                        severity = AnomalySeverity.MEDIUM,
                        measuredChange = "Candidate '${candidate.displayName}' has ${candAddrs.size} distinct observed MAC addresses.",
                        suspectedExplanation = "May reflect MAC randomization rotation or multi-radio interface; verify evidence in Device Inspector.",
                        provenanceNote = "Observed address count + correlation grouping",
                        detectedAtMs = candAddrs.maxOf { it.lastObservedMs },
                        floorId = candidate.assignedFloorId
                    )
                )
            }

            // 2. Sudden RSSI shift within short time window
            for (i in 1 until candObs.size) {
                val prev = candObs[i - 1]
                val curr = candObs[i]
                val dtMs = curr.timestampMs - prev.timestampMs
                val dRssi = curr.rssi - prev.rssi
                if (dtMs in 1L..30_000L && abs(dRssi) >= 22) {
                    anomalies.add(
                        AnomalyRecord(
                            id = "rssi_${candidate.id}_${curr.id}",
                            candidateId = candidate.id,
                            address = candAddrs.firstOrNull()?.macAddress,
                            type = AnomalyType.SUDDEN_SIGNAL_CHANGE,
                            severity = AnomalySeverity.LOW,
                            measuredChange = "RSSI shifted by ${if (dRssi > 0) "+$dRssi" else "$dRssi"} dB (${prev.rssi} -> ${curr.rssi} dBm) in ${dtMs / 1000}s.",
                            suspectedExplanation = "Possible handset/transmitter movement, door closure, multipath fade, or power-level change.",
                            provenanceNote = "Measured RSSI delta across consecutive observations",
                            detectedAtMs = curr.timestampMs,
                            floorId = curr.floorId
                        )
                    )
                    break
                }
            }

            // 3. New MAC address with locally administered bit appearing only in latest session
            if (latestSession != null && priorSessions.isNotEmpty()) {
                val obsInLatest = candObs.any { it.sessionId == latestSession.id }
                val obsInPrior = candObs.any { o -> priorSessions.any { it.id == o.sessionId } }

                if (obsInLatest && !obsInPrior) {
                    val isLocal = candAddrs.any { it.administrationType == MacAdministrationType.LOCALLY_ADMINISTERED }
                    anomalies.add(
                        AnomalyRecord(
                            id = "new_${candidate.id}_${latestSession.id}",
                            candidateId = candidate.id,
                            address = candAddrs.firstOrNull()?.macAddress,
                            type = if (isLocal) AnomalyType.NEW_MAC_ADDRESS else AnomalyType.NEWLY_OBSERVED,
                            severity = AnomalySeverity.INFO,
                            measuredChange = "First observed during session '${latestSession.name}' (${candObs.size} observation(s)).",
                            suspectedExplanation = if (isLocal) {
                                "New locally administered address; could be a visitor device, newly rotated MAC, or newly powered equipment."
                            } else {
                                "Newly active or newly in-range transmitter not seen in earlier sessions."
                            },
                            provenanceNote = "Cross-session presence comparison",
                            detectedAtMs = candidate.firstObservedMs,
                            floorId = candidate.assignedFloorId
                        )
                    )
                } else if (!obsInLatest && obsInPrior) {
                    anomalies.add(
                        AnomalyRecord(
                            id = "gone_${candidate.id}_${latestSession.id}",
                            candidateId = candidate.id,
                            address = candAddrs.firstOrNull()?.macAddress,
                            type = AnomalyType.DISAPPEARED,
                            severity = AnomalySeverity.INFO,
                            measuredChange = "Previously observed in earlier session(s), absent in '${latestSession.name}'.",
                            suspectedExplanation = "Device may have powered off, left range, rotated its MAC address, or paused advertising.",
                            provenanceNote = "Cross-session presence comparison",
                            detectedAtMs = latestSession.startedAtMs,
                            floorId = candidate.assignedFloorId
                        )
                    )
                }
            }

            // 4. Intermittent vs unusually persistent BLE/Wi-Fi observations
            if (candObs.size >= 6) {
                val spanMs = (candObs.last().timestampMs - candObs.first().timestampMs).coerceAtLeast(1L)
                val gaps = candObs.zipWithNext { a, b -> b.timestampMs - a.timestampMs }
                val maxGap = gaps.maxOrNull() ?: 0L
                if (maxGap > 180_000L && spanMs > 300_000L) {
                    anomalies.add(
                        AnomalyRecord(
                            id = "inter_${candidate.id}",
                            candidateId = candidate.id,
                            address = candAddrs.firstOrNull()?.macAddress,
                            type = AnomalyType.INTERMITTENT,
                            severity = AnomalySeverity.LOW,
                            measuredChange = "Observed across ${spanMs / 60_000} min with max absence gap of ${maxGap / 60_000} min.",
                            suspectedExplanation = "Duty-cycled sensor, mobile device entering/leaving range, or periodic sleep beacon.",
                            provenanceNote = "Temporal gap analysis",
                            detectedAtMs = candObs.last().timestampMs,
                            floorId = candidate.assignedFloorId
                        )
                    )
                }
            }

            // 5. Fingerprint drift (channel/SSID/capabilities change)
            val distinctSsids = candObs.mapNotNull { it.ssid?.takeIf { s -> s.isNotBlank() } }.toSet()
            val distinctFreqs = candObs.map { it.frequencyMhz }.filter { it > 0 }.toSet()
            if (distinctSsids.size > 1) {
                anomalies.add(
                    AnomalyRecord(
                        id = "fp_${candidate.id}",
                        candidateId = candidate.id,
                        address = candAddrs.firstOrNull()?.macAddress,
                        type = AnomalyType.FINGERPRINT_DRIFT,
                        severity = AnomalySeverity.MEDIUM,
                        measuredChange = "Observed SSID changed across measurements: ${distinctSsids.joinToString(" -> ")}.",
                        suspectedExplanation = "Access point reconfiguration, multi-SSID broadcast, or address collision.",
                        provenanceNote = "Observed metadata comparison",
                        detectedAtMs = candObs.lastOrNull()?.timestampMs ?: now,
                        floorId = candidate.assignedFloorId
                    )
                )
            } else if (distinctFreqs.size >= 3) {
                anomalies.add(
                    AnomalyRecord(
                        id = "freq_${candidate.id}",
                        candidateId = candidate.id,
                        address = candAddrs.firstOrNull()?.macAddress,
                        type = AnomalyType.UNUSUAL_APPEARANCE_PATTERN,
                        severity = AnomalySeverity.INFO,
                        measuredChange = "Observed on ${distinctFreqs.size} distinct channels/frequencies (${distinctFreqs.take(4).joinToString()} MHz).",
                        suspectedExplanation = "Automatic channel selection (ACS), dual-band steering, or dynamic DFS switch.",
                        provenanceNote = "Frequency/channel observation log",
                        detectedAtMs = candObs.lastOrNull()?.timestampMs ?: now,
                        floorId = candidate.assignedFloorId
                    )
                )
            }
        }

        return anomalies.sortedByDescending { it.detectedAtMs }
    }
}
