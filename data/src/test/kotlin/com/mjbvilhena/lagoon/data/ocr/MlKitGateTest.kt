package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MlKitGateTest {
    @Test
    fun initializeIsNotCalledBeforeAcceptanceAndOnlyOnceAfter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val acceptance = MemoryOcrAcceptance(false)
        val gate = MlKitGate(context, acceptance)
        assertFalse(gate.ensureInitialized())
        assertEquals(0, gate.initializeCalls())
        acceptance.setAccepted(true)
        assertTrue(gate.ensureInitialized())
        assertEquals(1, gate.initializeCalls())
        gate.ensureInitialized()
        assertEquals(1, gate.initializeCalls())
        acceptance.setAccepted(false)
        assertFalse(gate.ensureInitialized())
        assertEquals(1, gate.initializeCalls())
    }

    @Test
    fun aColdStartAfterWithdrawalDoesNotInitialize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val acceptance = MemoryOcrAcceptance(false)
        val gate = MlKitGate(context, acceptance)
        assertFalse(gate.ensureInitialized())
        assertEquals(0, gate.initializeCalls())
    }
}
