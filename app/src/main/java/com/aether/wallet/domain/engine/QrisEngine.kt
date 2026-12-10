package com.aether.wallet.domain.engine

import java.util.Locale

data class TlvNode(
    val tag: String,
    val value: String
) {
    fun encode(): String {
        val len = value.length.toString().padStart(2, '0')
        return "$tag$len$value"
    }
}

data class ParsedQris(
    val raw: String,
    val isValidEmv: Boolean,
    val isCrcValid: Boolean,
    val isDynamic: Boolean,
    val merchantName: String,
    val merchantCity: String,
    val amountIdr: Long?,
    val nmid: String?,
    val acquirerDomain: String?
)

/**
 * Authentic EMVCo / Bank Indonesia QRIS TLV engine with CRC-16/CCITT-FALSE verification
 * and Static-to-Dynamic QRIS conversion for OrderKuota / OkeConnect deposits.
 */
object QrisEngine {

    /**
     * Valid EMVCo-formatted static QRIS payload for Sandbox testing before Operator pastes
     * their live OrderKuota merchant static QRIS string.
     */
    val DEFAULT_SANDBOX_STATIC_QRIS: String by lazy {
        val body = buildString {
            append(TlvNode("00", "01").encode()) // Payload Format Indicator
            append(TlvNode("01", "11").encode()) // 11 = Static QRIS
            val mai = TlvNode("00", "ID.CO.ORDERKUOTA.WWW").encode() +
                TlvNode("01", "936009143000123456").encode() +
                TlvNode("02", "ID1026000088123").encode() +
                TlvNode("03", "UMI").encode()
            append(TlvNode("26", mai).encode())
            val nmid = TlvNode("00", "ID.CO.QRIS.WWW").encode() +
                TlvNode("02", "ID1026000088123").encode() +
                TlvNode("03", "UMI").encode()
            append(TlvNode("51", nmid).encode())
            append(TlvNode("52", "5999").encode()) // MCC
            append(TlvNode("53", "360").encode())  // IDR ISO 4217
            append(TlvNode("58", "ID").encode())   // Country
            append(TlvNode("59", "AETHER ORDERKUOTA").encode())
            append(TlvNode("60", "JAKARTA").encode())
            append(TlvNode("61", "10110").encode())
            append("6304")
        }
        body + computeCrc16Ccitt(body)
    }

    /**
     * CRC-16/CCITT-FALSE: poly = 0x1021, init = 0xFFFF, no reflection, xorOut = 0x0000.
     * Matches Bank Indonesia QRIS & EMVCo Merchant-Presented Mode specification.
     */
    fun computeCrc16Ccitt(input: String): String {
        var crc = 0xFFFF
        val bytes = input.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return String.format(Locale.US, "%04X", crc and 0xFFFF)
    }

    fun verifyCrc(qris: String): Boolean {
        val trimmed = qris.trim()
        if (trimmed.length < 12) return false
        val crcTagIndex = trimmed.length - 8
        if (trimmed.substring(crcTagIndex, crcTagIndex + 4) != "6304") return false
        val bodyWithTag = trimmed.substring(0, trimmed.length - 4)
        val expected = trimmed.substring(trimmed.length - 4).uppercase(Locale.US)
        return computeCrc16Ccitt(bodyWithTag) == expected
    }

    fun parseTlv(payload: String): List<TlvNode> {
        val result = mutableListOf<TlvNode>()
        var idx = 0
        val clean = payload.trim()
        while (idx + 4 <= clean.length) {
            val tag = clean.substring(idx, idx + 2)
            val lenStr = clean.substring(idx + 2, idx + 4)
            val len = lenStr.toIntOrNull() ?: break
            val valueStart = idx + 4
            val valueEnd = valueStart + len
            if (valueEnd > clean.length) break
            val value = clean.substring(valueStart, valueEnd)
            result.add(TlvNode(tag, value))
            idx = valueEnd
        }
        return result
    }

    /**
     * Converts a Static OrderKuota QRIS string into a Dynamic QRIS string locked to [amountIdr].
     * Updates Tag 01 (11 -> 12), sets Tag 54 (Amount), optionally sets Tag 55/56 fee, and recalculates Tag 63 CRC-16.
     */
    fun convertStaticToDynamic(
        staticQris: String,
        amountIdr: Long,
        convenienceFeeIdr: Long = 0L
    ): String {
        require(amountIdr > 0L) { "Amount must be greater than 0" }
        val basePayload = staticQris.trim().ifBlank { DEFAULT_SANDBOX_STATIC_QRIS }
        val nodes = parseTlv(basePayload)
        if (nodes.isEmpty() || nodes.none { it.tag == "00" }) {
            throw IllegalArgumentException("Payload QRIS tidak valid (format EMVCo TLV tidak ditemukan).")
        }

        val filtered = nodes.filterNot {
            it.tag == "54" || it.tag == "55" || it.tag == "56" || it.tag == "57" || it.tag == "63"
        }.map { node ->
            if (node.tag == "01") TlvNode("01", "12") else node
        }.toMutableList()

        // Ensure Tag 01 exists and is set to Dynamic (12)
        if (filtered.none { it.tag == "01" }) {
            val insertPos = if (filtered.isNotEmpty() && filtered[0].tag == "00") 1 else 0
            filtered.add(insertPos, TlvNode("01", "12"))
        }

        // Insert Tag 54 (Amount) right before Tag 58 (Country) or at the end
        val amountNode = TlvNode("54", amountIdr.toString())
        val insertIndex = filtered.indexOfFirst { it.tag == "58" }.let { if (it >= 0) it else filtered.size }
        filtered.add(insertIndex, amountNode)

        if (convenienceFeeIdr > 0L) {
            filtered.add(insertIndex + 1, TlvNode("55", "02"))
            filtered.add(insertIndex + 2, TlvNode("56", convenienceFeeIdr.toString()))
        }

        val bodyWithoutCrc = buildString {
            filtered.forEach { append(it.encode()) }
            append("6304")
        }
        val crc = computeCrc16Ccitt(bodyWithoutCrc)
        return bodyWithoutCrc + crc
    }

    fun parseQris(rawPayload: String): ParsedQris {
        val clean = rawPayload.trim()
        val nodes = parseTlv(clean)
        val hasFormatIndicator = nodes.any { it.tag == "00" && it.value == "01" }
        val isCrcOk = verifyCrc(clean)
        val pointOfInit = nodes.firstOrNull { it.tag == "01" }?.value
        val merchantName = nodes.firstOrNull { it.tag == "59" }?.value?.ifBlank { "Merchant QRIS" } ?: "Unknown Merchant"
        val merchantCity = nodes.firstOrNull { it.tag == "60" }?.value?.ifBlank { "Indonesia" } ?: "Indonesia"
        val amountLong = nodes.firstOrNull { it.tag == "54" }?.value?.toDoubleOrNull()?.toLong()

        var nmid: String? = null
        var acquirer: String? = null
        val maiTags = nodes.filter { it.tag.toIntOrNull() in 26..51 }
        for (mai in maiTags) {
            val subNodes = parseTlv(mai.value)
            if (acquirer == null) {
                acquirer = subNodes.firstOrNull { it.tag == "00" }?.value
            }
            val sub02 = subNodes.firstOrNull { it.tag == "02" }?.value
            if (sub02 != null && sub02.startsWith("ID", ignoreCase = true)) {
                nmid = sub02
            }
        }

        return ParsedQris(
            raw = clean,
            isValidEmv = hasFormatIndicator && nodes.size >= 5,
            isCrcValid = isCrcOk,
            isDynamic = pointOfInit == "12",
            merchantName = merchantName,
            merchantCity = merchantCity,
            amountIdr = amountLong,
            nmid = nmid,
            acquirerDomain = acquirer
        )
    }
}
