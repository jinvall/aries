package com.example.data.oui

import android.content.Context
import com.example.domain.model.OuiLookupResult
import com.example.domain.model.OuiProvenance
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline-capable IEEE OUI (MA-L) lookup database supporting runtime updates from CSV/IEEE oui.txt.
 * Enforces Section 8.2: never attributes hardware manufacturer to locally administered (U/L=1) addresses.
 */
class OuiDatabase(private val context: Context? = null) {

    private val userImportedMap = ConcurrentHashMap<String, String>()
    private val overrideFile: File? = context?.let { File(it.filesDir, "user_oui_registry.tsv") }

    init {
        loadPersistedOverrides()
    }

    fun lookup(ouiColonHex: String, isLocallyAdministered: Boolean): OuiLookupResult {
        val cleanKey = ouiColonHex.uppercase().replace("-", ":").take(8)
        if (isLocallyAdministered) {
            return OuiLookupResult(
                ouiHex = cleanKey,
                manufacturerName = null,
                registryId = null,
                provenance = OuiProvenance.LOCALLY_ADMINISTERED_NOT_APPLICABLE,
                confidenceNote = "U/L bit = 1 (locally administered). Registered hardware OUI cannot be assumed."
            )
        }

        val userVendor = userImportedMap[cleanKey]
        if (userVendor != null) {
            return OuiLookupResult(
                ouiHex = cleanKey,
                manufacturerName = userVendor,
                registryId = cleanKey.replace(":", ""),
                provenance = OuiProvenance.USER_IMPORTED,
                confidenceNote = "Matched in user-imported OUI registry (U/L=0 universal address)."
            )
        }

        val bundledVendor = BUNDLED_OUIS[cleanKey]
        if (bundledVendor != null) {
            return OuiLookupResult(
                ouiHex = cleanKey,
                manufacturerName = bundledVendor,
                registryId = cleanKey.replace(":", ""),
                provenance = OuiProvenance.IEEE_BUNDLED,
                confidenceNote = "Matched in bundled offline IEEE MA-L OUI table (U/L=0 universal address)."
            )
        }

        return OuiLookupResult(
            ouiHex = cleanKey,
            manufacturerName = null,
            registryId = cleanKey.replace(":", ""),
            provenance = OuiProvenance.UNKNOWN_PREFIX,
            confidenceNote = "Universal address prefix $cleanKey is not in the local OUI subset; import an updated IEEE OUI list in Settings."
        )
    }

    /**
     * Imports OUI mappings from standard CSV/TSV or IEEE oui.txt format (`XX-XX-XX (hex) Vendor` or `XX:XX:XX,Vendor`).
     * Returns count of imported entries.
     */
    fun importOuiData(rawText: String): Int {
        var added = 0
        val hexRegex = Regex("""^([0-9A-Fa-f]{2}[:\-]?[0-9A-Fa-f]{2}[:\-]?[0-9A-Fa-f]{2})\s*(?:\(hex\)|,|\t|;)\s*(.+)$""")
        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                val match = hexRegex.find(trimmed)
                if (match != null) {
                    val rawPrefix = match.groupValues[1].uppercase().replace(":", "").replace("-", "")
                    val vendor = match.groupValues[2].trim().trim('"')
                    if (rawPrefix.length == 6 && vendor.isNotEmpty()) {
                        val formatted = "${rawPrefix.substring(0, 2)}:${rawPrefix.substring(2, 4)}:${rawPrefix.substring(4, 6)}"
                        userImportedMap[formatted] = vendor
                        added++
                    }
                }
            }
        }
        persistOverrides()
        return added
    }

    fun getRegistryEntryCount(): Int = BUNDLED_OUIS.size + userImportedMap.size
    fun getUserImportedCount(): Int = userImportedMap.size

    private fun loadPersistedOverrides() {
        val file = overrideFile ?: return
        if (!file.exists()) return
        runCatching {
            file.readLines().forEach { line ->
                val parts = line.split('\t', limit = 2)
                if (parts.size == 2) {
                    userImportedMap[parts[0]] = parts[1]
                }
            }
        }
    }

    private fun persistOverrides() {
        val file = overrideFile ?: return
        runCatching {
            file.writeText(userImportedMap.entries.joinToString("\n") { "${it.key}\t${it.value}" })
        }
    }

    companion object {
        // Representative offline IEEE MA-L OUI database for common networking, mobile, IoT, and BLE vendors
        val BUNDLED_OUIS: Map<String, String> = mapOf(
            "00:00:0C" to "Cisco Systems, Inc.",
            "00:03:93" to "Apple, Inc.",
            "00:0C:29" to "VMware, Inc.",
            "00:0E:C6" to "ASIX Electronics Corp.",
            "00:11:22" to "Cimsys Inc.",
            "00:13:74" to "Atheros Communications, Inc.",
            "00:14:22" to "Dell Inc.",
            "00:15:5D" to "Microsoft Corporation",
            "00:16:3E" to "Xensource, Inc.",
            "00:17:88" to "Philips Lighting BV (Signify)",
            "00:18:0A" to "Cisco Meraki",
            "00:1A:11" to "Google, Inc.",
            "00:1B:63" to "Apple, Inc.",
            "00:1C:B3" to "Apple, Inc.",
            "00:1D:0F" to "TP-Link Technologies Co., Ltd.",
            "00:1E:58" to "D-Link Corporation",
            "00:1F:33" to "Netgear",
            "00:21:6A" to "Intel Corporate",
            "00:22:75" to "Belkin International Inc.",
            "00:23:6C" to "Apple, Inc.",
            "00:24:B2" to "Netgear",
            "00:25:00" to "Apple, Inc.",
            "00:25:9C" to "Cisco-Linksys, LLC",
            "00:26:BB" to "Apple, Inc.",
            "00:50:56" to "VMware, Inc.",
            "00:80:41" to "VEB Kombinat Robotron",
            "00:90:4C" to "Epigram, Inc. (Broadcom)",
            "00:A0:C9" to "Intel Corporate",
            "00:E0:4C" to "Realtek Semiconductor Corp.",
            "04:18:D6" to "Ubiquiti Inc.",
            "08:00:27" to "PCS Systemtechnik GmbH (VirtualBox)",
            "08:66:98" to "Apple, Inc.",
            "0C:47:C9" to "Amazon Technologies Inc.",
            "10:08:C1" to "LG Electronics",
            "14:91:82" to "Belkin International Inc.",
            "18:B4:30" to "Nest Labs Inc.",
            "18:E8:29" to "Ubiquiti Inc.",
            "1C:AF:F7" to "D-Link International",
            "20:DF:B9" to "Google, Inc.",
            "24:0A:C4" to "Espressif Inc.",
            "24:5E:BE" to "QNAP Systems, Inc.",
            "24:A4:3C" to "Ubiquiti Inc.",
            "28:6C:07" to "Xiaomi Communications Co Ltd",
            "2C:F0:5D" to "Micro-Star INTL Co., Ltd.",
            "30:AE:A4" to "Espressif Inc.",
            "34:CE:00" to "Xiaomi Communications Co Ltd",
            "38:F7:3D" to "Amazon Technologies Inc.",
            "3C:22:FB" to "Apple, Inc.",
            "3C:5A:B4" to "Google, Inc.",
            "40:B0:34" to "Hewlett Packard",
            "44:65:0D" to "Amazon Technologies Inc.",
            "48:2C:A0" to "Xiaomi Communications Co Ltd",
            "4C:11:BF" to "Zhejiang Dahua Technology Co., Ltd.",
            "50:C7:BF" to "TP-Link Technologies Co., Ltd.",
            "54:60:09" to "Google, Inc.",
            "58:EF:68" to "Belkin International Inc.",
            "5C:CF:7F" to "Espressif Inc.",
            "60:01:94" to "Espressif Inc.",
            "64:16:66" to "Nest Labs Inc.",
            "68:C6:3A" to "Espressif Inc.",
            "6C:29:95" to "Intel Corporate",
            "70:4F:57" to "TP-Link Technologies Co., Ltd.",
            "74:83:C2" to "Ubiquiti Inc.",
            "78:4F:43" to "Apple, Inc.",
            "7C:2E:BD" to "Google, Inc.",
            "80:2A:A8" to "Ubiquiti Inc.",
            "84:0D:8E" to "Espressif Inc.",
            "88:71:B1" to "ARRIS Group, Inc.",
            "8C:85:90" to "Apple, Inc.",
            "90:9A:4A" to "TP-Link Technologies Co., Ltd.",
            "94:10:3E" to "Belkin International Inc.",
            "98:DA:C4" to "TP-Link Technologies Co., Ltd.",
            "9C:8E:CD" to "Amcrest Technologies",
            "A0:20:A6" to "Espressif Inc.",
            "A4:77:33" to "Google, Inc.",
            "A4:83:E7" to "Apple, Inc.",
            "AC:84:C6" to "TP-Link Technologies Co., Ltd.",
            "B0:BE:76" to "TP-Link Technologies Co., Ltd.",
            "B4:E6:2D" to "Espressif Inc.",
            "B8:27:EB" to "Raspberry Pi Foundation",
            "BC:DD:C2" to "Espressif Inc.",
            "C0:25:E9" to "TP-Link Technologies Co., Ltd.",
            "C4:41:1E" to "Belkin International Inc.",
            "C8:2B:96" to "Espressif Inc.",
            "CC:50:E3" to "Espressif Inc.",
            "D0:73:D5" to "LIFI Labs Management Pty Ltd (LIFX)",
            "D4:6A:6A" to "Hewlett Packard",
            "D8:3A:DD" to "Raspberry Pi Trading Ltd",
            "DC:A6:32" to "Raspberry Pi Trading Ltd",
            "E0:5A:1B" to "Espressif Inc.",
            "E4:5F:01" to "Raspberry Pi Trading Ltd",
            "E8:48:B8" to "TP-Link Technologies Co., Ltd.",
            "EC:FA:BC" to "Espressif Inc.",
            "F0:9F:C2" to "Ubiquiti Inc.",
            "F4:F5:D8" to "Google, Inc.",
            "F8:FF:C2" to "Apple, Inc.",
            "FC:EC:DA" to "Ubiquiti Inc."
        )
    }
}
