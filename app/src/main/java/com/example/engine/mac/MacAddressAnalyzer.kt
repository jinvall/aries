package com.example.engine.mac

import com.example.data.oui.OuiDatabase
import com.example.domain.model.MacAddressAnalysis
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacComparisonResult
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiLookupResult
import com.example.domain.model.OuiProvenance

/**
 * Independent 48-bit MAC Address Analysis Engine (Section 8).
 * Strictly enforces:
 * - Bit 0 of first octet = I/G (0 = Individual/Unicast, 1 = Group/Multicast).
 * - Bit 1 of first octet = U/L (0 = Universally Administered, 1 = Locally Administered).
 * - Locally administered addresses are NOT automatically classified as randomized.
 * - Trailing octets are NOT assumed constant under randomization.
 * - Prefix/suffix similarity alone NEVER infers physical device identity.
 */
class MacAddressAnalyzer(
    private val ouiDatabase: OuiDatabase = OuiDatabase()
) {

    fun normalize(rawAddress: String?): String? {
        if (rawAddress.isNullOrBlank()) return null
        val cleaned = rawAddress.trim().replace("-", ":").replace(".", ":").uppercase()
        val hexOnly = cleaned.replace(":", "")
        if (hexOnly.length != 12 || !hexOnly.all { it in '0'..'9' || it in 'A'..'F' }) {
            return null
        }
        return (0 until 6).joinToString(":") { idx ->
            hexOnly.substring(idx * 2, idx * 2 + 2)
        }
    }

    fun analyze(rawAddress: String?): MacAddressAnalysis {
        val normalized = normalize(rawAddress)
        if (normalized == null) {
            return MacAddressAnalysis(
                normalizedAddress = rawAddress?.trim().orEmpty(),
                isValid = false,
                octets = emptyList(),
                octetHexStrings = emptyList(),
                igBit = -1,
                ulBit = -1,
                administrationType = MacAdministrationType.INVALID,
                transmissionType = MacTransmissionType.INVALID,
                ouiHex = "",
                nicSpecificHex = "",
                ouiResult = OuiLookupResult(
                    ouiHex = "",
                    manufacturerName = null,
                    registryId = null,
                    provenance = OuiProvenance.UNKNOWN_PREFIX,
                    confidenceNote = "Invalid 48-bit MAC syntax."
                ),
                classificationNote = "Address does not parse into 6 valid hexadecimal octets."
            )
        }

        val octetHexStrings = normalized.split(":")
        val octets = octetHexStrings.map { it.toInt(16) }
        val firstOctet = octets[0]

        // Bit 0 (LSB of first octet): I/G bit (0 = Unicast/Individual, 1 = Multicast/Group)
        val igBit = firstOctet and 0x01
        // Bit 1 of first octet: U/L bit (0 = Universally Administered, 1 = Locally Administered)
        val ulBit = (firstOctet shr 1) and 0x01

        val adminType = if (ulBit == 1) {
            MacAdministrationType.LOCALLY_ADMINISTERED
        } else {
            MacAdministrationType.UNIVERSALLY_ADMINISTERED
        }

        val txType = if (igBit == 1) {
            MacTransmissionType.MULTICAST
        } else {
            MacTransmissionType.UNICAST
        }

        val ouiHex = "${octetHexStrings[0]}:${octetHexStrings[1]}:${octetHexStrings[2]}"
        val nicHex = "${octetHexStrings[3]}:${octetHexStrings[4]}:${octetHexStrings[5]}"
        val isLocal = ulBit == 1
        val ouiResult = ouiDatabase.lookup(ouiHex, isLocallyAdministered = isLocal)

        val note = buildString {
            append("First octet 0x${octetHexStrings[0]} (bin ${firstOctet.toString(2).padStart(8, '0')}): ")
            append("U/L=$ulBit (${if (isLocal) "Locally Administered" else "Universally Administered"}), ")
            append("I/G=$igBit (${if (igBit == 1) "Multicast/Group" else "Unicast/Individual"}). ")
            if (isLocal) {
                append("Note: Locally administered addresses may be randomized, virtualized, enterprise-assigned, or multi-BSSID VAPs; U/L=1 alone does not prove randomization.")
            }
        }

        return MacAddressAnalysis(
            normalizedAddress = normalized,
            isValid = true,
            octets = octets,
            octetHexStrings = octetHexStrings,
            igBit = igBit,
            ulBit = ulBit,
            administrationType = adminType,
            transmissionType = txType,
            ouiHex = ouiHex,
            nicSpecificHex = nicHex,
            ouiResult = ouiResult,
            classificationNote = note
        )
    }

    fun compare(
        addressA: String,
        addressB: String,
        observationTimeDeltaMs: Long? = null
    ): MacComparisonResult {
        val analysisA = analyze(addressA)
        val analysisB = analyze(addressB)
        if (!analysisA.isValid || !analysisB.isValid) {
            return MacComparisonResult(
                addressA = addressA,
                addressB = addressB,
                exactMatch = false,
                ouiMatch = false,
                prefixMatchingBits = 0,
                suffixMatchingBits = 0,
                hammingDistanceBits = 48,
                bothLocallyAdministered = false,
                observationTimeDeltaMs = observationTimeDeltaMs,
                evidenceStrengthNote = "Invalid MAC format prevents bitwise comparison."
            )
        }

        val exact = analysisA.normalizedAddress == analysisB.normalizedAddress
        val bothLocal = analysisA.ulBit == 1 && analysisB.ulBit == 1
        val ouiMatch = analysisA.ouiHex == analysisB.ouiHex && !bothLocal

        var hamming = 0
        val bitsA = analysisA.octets.flatMap { oct -> (7 downTo 0).map { (oct shr it) and 1 } }
        val bitsB = analysisB.octets.flatMap { oct -> (7 downTo 0).map { (oct shr it) and 1 } }

        for (i in 0 until 48) {
            if (bitsA[i] != bitsB[i]) hamming++
        }

        var prefixBits = 0
        for (i in 0 until 48) {
            if (bitsA[i] == bitsB[i]) prefixBits++ else break
        }

        var suffixBits = 0
        for (i in 47 downTo 0) {
            if (bitsA[i] == bitsB[i]) suffixBits++ else break
        }

        val note = when {
            exact -> "Exact 48-bit MAC match."
            ouiMatch -> "Shared universal OUI (${analysisA.ouiHex}); weak vendor commonality only, not device identity."
            prefixBits >= 24 || suffixBits >= 16 ->
                "Shared bit run (prefix=$prefixBits bits, suffix=$suffixBits bits); weak heuristic evidence only. Trailing or prefix octets cannot confirm physical identity."
            else -> "Distinct 48-bit addresses (Hamming distance $hamming bits)."
        }

        return MacComparisonResult(
            addressA = analysisA.normalizedAddress,
            addressB = analysisB.normalizedAddress,
            exactMatch = exact,
            ouiMatch = ouiMatch,
            prefixMatchingBits = prefixBits,
            suffixMatchingBits = suffixBits,
            hammingDistanceBits = hamming,
            bothLocallyAdministered = bothLocal,
            observationTimeDeltaMs = observationTimeDeltaMs,
            evidenceStrengthNote = note
        )
    }
}
