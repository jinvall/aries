package com.example

import com.example.data.oui.OuiDatabase
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiProvenance
import com.example.engine.mac.AsciiRawExtractor
import com.example.engine.mac.MacAddressAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MacAndAsciiTests {

    private val ouiDb = OuiDatabase(context = null)
    private val analyzer = MacAddressAnalyzer(ouiDb)
    private val extractor = AsciiRawExtractor()

    @Test
    fun `parses all four IG and UL bit combinations accurately`() {
        // 0x00 = 0000 0000 -> I/G=0 (Unicast), U/L=0 (Universal)
        val u0 = analyzer.analyze("00:1A:11:AA:BB:CC")
        assertTrue(u0.isValid)
        assertEquals(0, u0.igBit)
        assertEquals(0, u0.ulBit)
        assertEquals(MacTransmissionType.UNICAST, u0.transmissionType)
        assertEquals(MacAdministrationType.UNIVERSALLY_ADMINISTERED, u0.administrationType)
        assertEquals("Google, Inc.", u0.ouiResult.manufacturerName)
        assertEquals(OuiProvenance.IEEE_BUNDLED, u0.ouiResult.provenance)

        // 0x02 = 0000 0010 -> I/G=0 (Unicast), U/L=1 (Locally Administered)
        val u1 = analyzer.analyze("02:1A:11:AA:BB:CC")
        assertTrue(u1.isValid)
        assertEquals(0, u1.igBit)
        assertEquals(1, u1.ulBit)
        assertEquals(MacTransmissionType.UNICAST, u1.transmissionType)
        assertEquals(MacAdministrationType.LOCALLY_ADMINISTERED, u1.administrationType)
        // Rule 8.2: U/L=1 must NEVER resolve a hardware vendor OUI
        assertNull(u1.ouiResult.manufacturerName)
        assertEquals(OuiProvenance.LOCALLY_ADMINISTERED_NOT_APPLICABLE, u1.ouiResult.provenance)

        // 0x01 = 0000 0001 -> I/G=1 (Multicast), U/L=0 (Universal)
        val m0 = analyzer.analyze("01:00:5E:00:00:FB")
        assertTrue(m0.isValid)
        assertEquals(1, m0.igBit)
        assertEquals(0, m0.ulBit)
        assertEquals(MacTransmissionType.MULTICAST, m0.transmissionType)
        assertEquals(MacAdministrationType.UNIVERSALLY_ADMINISTERED, m0.administrationType)

        // 0x03 = 0000 0011 -> I/G=1 (Multicast), U/L=1 (Locally Administered)
        val m1 = analyzer.analyze("03:11:22:33:44:55")
        assertTrue(m1.isValid)
        assertEquals(1, m1.igBit)
        assertEquals(1, m1.ulBit)
        assertEquals(MacTransmissionType.MULTICAST, m1.transmissionType)
        assertEquals(MacAdministrationType.LOCALLY_ADMINISTERED, m1.administrationType)
        assertNull(m1.ouiResult.manufacturerName)
    }

    @Test
    fun `rejects invalid mac strings cleanly`() {
        val bad1 = analyzer.analyze("not-a-mac")
        val bad2 = analyzer.analyze("AA:BB:CC:DD:EE")
        val bad3 = analyzer.analyze("GG:11:22:33:44:55")

        assertFalse(bad1.isValid)
        assertEquals(MacAdministrationType.INVALID, bad1.administrationType)
        assertFalse(bad2.isValid)
        assertFalse(bad3.isValid)
    }

    @Test
    fun `supports importing custom oui csv and ieee hex entries`() {
        val added = ouiDb.importOuiData(
            """
            # Custom lab OUI entries
            A8-40-41 (hex) Dragino Technology Co., Limited
            B0:B2:1C,Espressif Testing Lab
            """.trimIndent()
        )
        assertEquals(2, added)

        val res1 = analyzer.analyze("A8:40:41:01:02:03")
        assertEquals("Dragino Technology Co., Limited", res1.ouiResult.manufacturerName)
        assertEquals(OuiProvenance.USER_IMPORTED, res1.ouiResult.provenance)

        val res2 = analyzer.analyze("B0-B2-1C-FF-EE-DD")
        assertEquals("Espressif Testing Lab", res2.ouiResult.manufacturerName)
        assertEquals(OuiProvenance.USER_IMPORTED, res2.ouiResult.provenance)
    }

    @Test
    fun `mac comparison notes weak suffix and prefix similarity without claiming identity`() {
        val cmp = analyzer.compare("DA:A1:19:12:34:56", "DE:A1:19:12:34:56", 5_000L)
        assertFalse(cmp.exactMatch)
        assertTrue(cmp.bothLocallyAdministered)
        assertFalse(cmp.ouiMatch)
        assertEquals(42, cmp.suffixMatchingBits)
        assertTrue(cmp.evidenceStrengthNote.contains("weak", ignoreCase = true))
    }

    @Test
    fun `extracts printable ascii runs with exact offsets and preserves binary fallback`() {
        val payload = byteArrayOf(0x02, 0x01, 0x06) +
            "RF-Sensor-42".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0xFF.toByte(), 0x7F)

        val extracted = extractor.extractFromBytes(payload, "BLE Raw Adv", minAsciiRunLength = 4)
        assertEquals(1, extracted.size)
        assertEquals("RF-Sensor-42", extracted.first().decodedText)
        assertEquals(3, extracted.first().byteOffset)
        assertEquals(12, extracted.first().byteLength)
        assertTrue(extracted.first().isPrintableAscii)

        val binaryOnly = byteArrayOf(0x01, 0xFF.toByte(), 0x80.toByte(), 0x10)
        val binRes = extractor.extractFromBytes(binaryOnly, "Manufacturer Data")
        assertEquals(1, binRes.size)
        assertEquals("BINARY_ONLY_NO_ASCII", binRes.first().decodingStatus)
        assertEquals("", binRes.first().decodedText)
        assertFalse(binRes.first().isPrintableAscii)
    }
}
