package com.example.domain.model

enum class MacAdministrationType(val label: String) {
    UNIVERSALLY_ADMINISTERED("Universally Administered (U/L=0)"),
    LOCALLY_ADMINISTERED("Locally Administered (U/L=1)"),
    INVALID("Invalid MAC Format")
}

enum class MacTransmissionType(val label: String) {
    UNICAST("Individual / Unicast (I/G=0)"),
    MULTICAST("Group / Multicast (I/G=1)"),
    INVALID("Invalid MAC Format")
}

enum class OuiProvenance(val label: String) {
    IEEE_BUNDLED("Bundled IEEE MA-L Registry"),
    USER_IMPORTED("User-Imported OUI Registry"),
    LOCALLY_ADMINISTERED_NOT_APPLICABLE("Not Applicable (Locally Administered U/L=1)"),
    UNKNOWN_PREFIX("Prefix Not Found in Local OUI Registry")
}

data class OuiLookupResult(
    val ouiHex: String,
    val manufacturerName: String?,
    val registryId: String?,
    val provenance: OuiProvenance,
    val confidenceNote: String
)

/**
 * Full 48-bit MAC analysis exposing every octet and IEEE 802 bit field.
 * Note: Locally administered (U/L = 1) does NOT automatically imply randomized.
 */
data class MacAddressAnalysis(
    val normalizedAddress: String,
    val isValid: Boolean,
    val octets: List<Int>,
    val octetHexStrings: List<String>,
    val igBit: Int,
    val ulBit: Int,
    val administrationType: MacAdministrationType,
    val transmissionType: MacTransmissionType,
    val ouiHex: String,
    val nicSpecificHex: String,
    val ouiResult: OuiLookupResult,
    val classificationNote: String
)

data class MacComparisonResult(
    val addressA: String,
    val addressB: String,
    val exactMatch: Boolean,
    val ouiMatch: Boolean,
    val prefixMatchingBits: Int,
    val suffixMatchingBits: Int,
    val hammingDistanceBits: Int,
    val bothLocallyAdministered: Boolean,
    val observationTimeDeltaMs: Long?,
    val evidenceStrengthNote: String
)

data class ExtractedStringRecord(
    val id: Long = 0,
    val observationId: Long = 0,
    val candidateId: Long = 0,
    val sourceField: String,
    val decodingMethod: String,
    val decodingStatus: String,
    val rawHex: String,
    val decodedText: String,
    val byteOffset: Int,
    val byteLength: Int,
    val isPrintableAscii: Boolean,
    val isValidUtf8: Boolean
)
