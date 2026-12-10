package com.aether.wallet

import com.aether.wallet.domain.engine.QrisEngine
import org.junit.Assert.*
import org.junit.Test

class QrisEngineTest {

    @Test
    fun defaultSandboxQrisHasValidCrcAndMetadata() {
        val parsed = QrisEngine.parseQris(QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS)
        assertTrue(parsed.isValidEmv)
        assertTrue(parsed.isCrcValid)
        assertFalse(parsed.isDynamic)
        assertEquals("AETHER ORDERKUOTA", parsed.merchantName)
        assertEquals("JAKARTA", parsed.merchantCity)
        assertEquals("ID1026000088123", parsed.nmid)
    }

    @Test
    fun staticToDynamicInjectsAmountFlipsPointOfInitiationAndRecalculatesCrc() {
        val dynamic = QrisEngine.convertStaticToDynamic(
            staticQris = QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS,
            amountIdr = 50_347L
        )
        val parsed = QrisEngine.parseQris(dynamic)
        assertTrue(parsed.isValidEmv)
        assertTrue(parsed.isCrcValid)
        assertTrue(parsed.isDynamic)
        assertEquals(50_347L, parsed.amountIdr)
        assertEquals("AETHER ORDERKUOTA", parsed.merchantName)
    }

    @Test
    fun tamperedQrisPayloadFailsCrcVerification() {
        val dynamic = QrisEngine.convertStaticToDynamic(QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS, 25_000L)
        val tampered = dynamic.replace("25000", "95000")
        assertFalse(QrisEngine.verifyCrc(tampered))
    }
}
