/*
 * Created by AmOL-PiNGALE on 16/12/26, 11:00 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import app.cash.turbine.test
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.connection.BleConnectionManager
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BleConnectionCoordinatorImplTest {

    @Suppress("IgnoredReturnValue")
    @Test
    fun `coordinator registers adapter listener on creation and delegates operations`() = runTest {
        val adapterStateFlow = MutableStateFlow(BleAdapterState.On)
        val manager = mockk<BleConnectionManager>(relaxUnitFun = true)
        val deviceId = "AA:BB:CC:DD:EE:FF"

        every { manager.adapterState } returns adapterStateFlow
        every { manager.startScan(any(), any()) } returns flowOf(BleScanResult.ScanStarted, BleScanResult.ScanStopped)
        every { manager.connect(deviceId, 10.seconds) } returns flowOf(
            BleConnectionResult.Connecting(deviceId),
            BleConnectionResult.Connected(deviceId)
        )

        val coordinator: BleConnectionCoordinator = BleConnectionCoordinatorImpl(manager)

        verify(exactly = 1) { manager.registerAdapterListener() }
        assertEquals(BleAdapterState.On, coordinator.adapterState.value)

        coordinator.startScan(serviceUUIDs = listOf("180D"), timeout = 15.seconds).test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        coordinator.stopScan()

        coordinator.connect(deviceId).test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())
            assertEquals(BleConnectionResult.Connected(deviceId), awaitItem())
            awaitComplete()
        }

        coordinator.disconnect(deviceId)
        coordinator.disconnectAll()
        coordinator.release()

        verify(exactly = 1) { manager.startScan(listOf("180D"), 15.seconds) }
        verify(exactly = 1) { manager.stopScan() }
        verify(exactly = 1) { manager.connect(deviceId, 10.seconds) }
        verify(exactly = 1) { manager.disconnect(deviceId) }
        verify(exactly = 1) { manager.disconnectAll() }
        verify(exactly = 1) { manager.release() }
    }
}
