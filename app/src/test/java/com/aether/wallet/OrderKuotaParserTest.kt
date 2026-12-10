package com.aether.wallet

import com.aether.wallet.data.orderkuota.OrderKuotaMutasiParser
import org.junit.Assert.*
import org.junit.Test

class OrderKuotaParserTest {

    @Test
    fun parsesOkeConnectGatewayPayload() {
        val sampleJson = """
            {
              "status": "success",
              "data": [
                {
                  "date": "2026-12-10 14:22:10",
                  "amount": "50347",
                  "type": "CR",
                  "issuer_reff": "20261210998877",
                  "buyer_reff": "AETHER USER",
                  "brand_name": "BCA MOBILE"
                },
                {
                  "date": "2026-12-10 14:00:00",
                  "amount": "15000.00",
                  "type": "DB",
                  "issuer_reff": "20261210111111",
                  "brand_name": "WITHDRAW"
                }
              ]
            }
        """.trimIndent()

        val items = OrderKuotaMutasiParser.parse(sampleJson)
        assertEquals(2, items.size)
        assertEquals(50347L, items[0].amountIdr)
        assertTrue(items[0].isCredit)
        assertEquals("20261210998877", items[0].issuerReff)
        assertEquals("BCA MOBILE", items[0].issuerName)

        assertEquals(15000L, items[1].amountIdr)
        assertFalse(items[1].isCredit)
    }

    @Test
    fun parsesOrderKuotaDirectV2PayloadWithDotSeparators() {
        val sampleJson = """
            {
              "success": true,
              "qris_history": {
                "results": [
                  {
                    "id": "OKV2-88412",
                    "kredit": "100.412",
                    "jenis": "kredit",
                    "tanggal": "10/12/2026 15:10",
                    "keterangan": "GOPAY CUSTOMER",
                    "brand": { "name": "GoPay" }
                  }
                ]
              }
            }
        """.trimIndent()

        val items = OrderKuotaMutasiParser.parse(sampleJson)
        assertEquals(1, items.size)
        assertEquals(100412L, items[0].amountIdr)
        assertTrue(items[0].isCredit)
        assertEquals("OKV2-88412", items[0].issuerReff)
        assertEquals("GoPay", items[0].issuerName)
    }
}
