package com.example.engine.mac

import com.example.domain.model.ExtractedStringRecord

/**
 * Dedicated ASCII & Raw Data Extraction Engine (Section 10).
 * Inspects SSIDs, BLE local names, manufacturer payloads, service data, Wi-Fi IEs,
 * and raw advertisement frames while preserving original raw bytes and offsets.
 */
class AsciiRawExtractor {

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    fun extractFromBytes(
        bytes: ByteArray,
        sourceField: String,
        minAsciiRunLength: Int = 3
    ): List<ExtractedStringRecord> {
        if (bytes.isEmpty()) return emptyList()
        val results = mutableListOf<ExtractedStringRecord>()

        // 1. Scan contiguous printable ASCII runs (0x20..0x7E)
        var start = -1
        for (i in bytes.indices) {
            val b = bytes[i].toInt() and 0xFF
            val isPrintable = b in 0x20..0x7E
            if (isPrintable && start == -1) {
                start = i
            } else if (!isPrintable && start != -1) {
                val len = i - start
                if (len >= minAsciiRunLength) {
                    val slice = bytes.copyOfRange(start, i)
                    results.add(
                        ExtractedStringRecord(
                            sourceField = sourceField,
                            decodingMethod = "US-ASCII Printable Run",
                            decodingStatus = "DECODED_ASCII_RUN",
                            rawHex = bytesToHex(slice),
                            decodedText = String(slice, Charsets.US_ASCII),
                            byteOffset = start,
                            byteLength = len,
                            isPrintableAscii = true,
                            isValidUtf8 = true
                        )
                    )
                }
                start = -1
            }
        }
        if (start != -1) {
            val len = bytes.size - start
            if (len >= minAsciiRunLength) {
                val slice = bytes.copyOfRange(start, bytes.size)
                results.add(
                    ExtractedStringRecord(
                        sourceField = sourceField,
                        decodingMethod = "US-ASCII Printable Run",
                        decodingStatus = "DECODED_ASCII_RUN",
                        rawHex = bytesToHex(slice),
                        decodedText = String(slice, Charsets.US_ASCII),
                        byteOffset = start,
                        byteLength = len,
                        isPrintableAscii = true,
                        isValidUtf8 = true
                    )
                )
            }
        }

        // 2. Check if full payload is clean UTF-8 text (e.g., UTF-8 SSID or local name with non-ASCII chars)
        val fullUtf8Valid = isStrictValidUtf8(bytes)
        if (fullUtf8Valid && results.isEmpty()) {
            val decoded = String(bytes, Charsets.UTF_8)
            if (decoded.any { !it.isISOControl() }) {
                results.add(
                    ExtractedStringRecord(
                        sourceField = sourceField,
                        decodingMethod = "UTF-8 Full Field",
                        decodingStatus = "DECODED_UTF8",
                        rawHex = bytesToHex(bytes),
                        decodedText = decoded,
                        byteOffset = 0,
                        byteLength = bytes.size,
                        isPrintableAscii = decoded.all { it.code in 0x20..0x7E },
                        isValidUtf8 = true
                    )
                )
            }
        }

        // 3. Always preserve binary representation notice when no printable text was found
        if (results.isEmpty()) {
            results.add(
                ExtractedStringRecord(
                    sourceField = sourceField,
                    decodingMethod = "Raw Hexadecimal (Binary / Non-Text)",
                    decodingStatus = "BINARY_ONLY_NO_ASCII",
                    rawHex = bytesToHex(bytes),
                    decodedText = "",
                    byteOffset = 0,
                    byteLength = bytes.size,
                    isPrintableAscii = false,
                    isValidUtf8 = fullUtf8Valid
                )
            )
        }

        return results
    }

    fun extractFromTextField(
        text: String?,
        sourceField: String
    ): List<ExtractedStringRecord> {
        if (text.isNullOrEmpty()) return emptyList()
        val bytes = text.toByteArray(Charsets.UTF_8)
        val printable = text.all { it.code in 0x20..0x7E }
        return listOf(
            ExtractedStringRecord(
                sourceField = sourceField,
                decodingMethod = if (printable) "OS String (US-ASCII)" else "OS String (UTF-8)",
                decodingStatus = "OS_STRING_FIELD",
                rawHex = bytesToHex(bytes),
                decodedText = text,
                byteOffset = 0,
                byteLength = bytes.size,
                isPrintableAscii = printable,
                isValidUtf8 = true
            )
        )
    }

    fun isStrictValidUtf8(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b <= 0x7F -> {
                    if (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D) return false
                    i++
                }
                b in 0xC2..0xDF -> {
                    if (i + 1 >= bytes.size || (bytes[i + 1].toInt() and 0xC0) != 0x80) return false
                    i += 2
                }
                b in 0xE0..0xEF -> {
                    if (i + 2 >= bytes.size) return false
                    val b1 = bytes[i + 1].toInt() and 0xFF
                    val b2 = bytes[i + 2].toInt() and 0xFF
                    if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80) return false
                    if (b == 0xE0 && b1 < 0xA0) return false
                    i += 3
                }
                b in 0xF0..0xF4 -> {
                    if (i + 3 >= bytes.size) return false
                    val b1 = bytes[i + 1].toInt() and 0xFF
                    val b2 = bytes[i + 2].toInt() and 0xFF
                    val b3 = bytes[i + 3].toInt() and 0xFF
                    if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80 || (b3 and 0xC0) != 0x80) return false
                    i += 4
                }
                else -> return false
            }
        }
        return true
    }
}
