/*
 * Created by AmOL-PiNGALE on 16/12/26, 11:00 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import app.cash.turbine.test
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.scanner.FakePermissionChecker
import com.apcoding.ble.framework.bluetooth.scanner.NoOpLogger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlePeripheralImplTest {

    private val deviceId = "AA:BB:CC:DD:EE:FF"

    private fun createSubject(
        gattEngine: FakeBleGattEngine = FakeBleGattEngine(),
        permissionChecker: FakePermissionChecker = FakePermissionChecker()
    ): BlePeripheralImpl = BlePeripheralImpl(
        deviceId = deviceId,
        gattEngine = gattEngine,
        permissionChecker = permissionChecker,
        logger = NoOpLogger
    )

    @Test
    fun `zero timeout emits ConnectionFailed and never starts GATT`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)
        var terminatedCalls = 0

        peripheral.connectGatt(timeout = 0.seconds, onTerminated = { terminatedCalls++ }).test {
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(deviceId, error.deviceId)
            assertTrue(error.error is BleError.ConnectionFailed)
            awaitComplete()
        }

        assertEquals(0, engine.connectCallCount)
        assertEquals(1, terminatedCalls)
    }

    @Test
    fun `negative timeout emits ConnectionFailed and never starts GATT`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt(timeout = (-5).seconds).test {
            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.ConnectionFailed)
            awaitComplete()
        }

        assertEquals(0, engine.connectCallCount)
    }

    @Test
    fun `missing connect permission emits NoBluetoothPermission and does not connect`() = runTest {
        val engine = FakeBleGattEngine()
        val permissions = FakePermissionChecker(connectPermissionError = BleError.NoBluetoothPermission)
        val peripheral = createSubject(gattEngine = engine, permissionChecker = permissions)

        peripheral.connectGatt().test {
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.NoBluetoothPermission, error.error)
            awaitComplete()
        }

        assertEquals(0, engine.connectCallCount)
    }

    @Test
    fun `unavailable adapter emits BluetoothUnavailable and does not connect`() = runTest {
        val engine = FakeBleGattEngine().apply { availabilityError = BleError.BluetoothUnavailable }
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.BluetoothUnavailable, error.error)
            awaitComplete()
        }

        assertEquals(0, engine.connectCallCount)
    }

    @Test
    fun `invalid device address emits DeviceNotFound and does not leak handle`() = runTest {
        val engine = FakeBleGattEngine().apply {
            throwOnConnect = IllegalArgumentException("Invalid address")
        }
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())
            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.DeviceNotFound)
            awaitComplete()
        }

        assertEquals(0, engine.activeConnectionCount)
    }

    @Test
    fun `successful connection emits Connecting then Connected and cancels timeout`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt(timeout = 10.seconds).test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            handle.listener.onConnected()
            assertEquals(1, handle.discoverServicesCallCount)

            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceId), awaitItem())

            advanceTimeBy(20.seconds)
            runCurrent()
            expectNoEvents()

            peripheral.disconnectGatt()
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.activeConnectionCount)
    }

    @Test
    fun `connection timeout emits ConnectionTimeout and closes GATT handle`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)
        var terminatedCalls = 0

        peripheral.connectGatt(timeout = 10.seconds, onTerminated = { terminatedCalls++ }).test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            advanceTimeBy(10.seconds)
            runCurrent()

            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.ConnectionTimeout, error.error)
            awaitComplete()
        }

        val handle = engine.startedHandles.single()
        assertTrue(handle.isClosed)
        assertEquals(0, engine.activeConnectionCount)
        assertEquals(1, terminatedCalls)
    }

    @Test
    fun `connectGatt always passes autoConnect false to gattEngine`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            assertEquals(false, handle.autoConnect)

            peripheral.disconnectGatt()
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `connection failure before connected emits Error only without Disconnected`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            handle.listener.onConnectionFailed(status = 133)

            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.ConnectionFailed)
            awaitComplete()
        }

        assertTrue(engine.startedHandles.single().isClosed)
        assertEquals(0, engine.activeConnectionCount)
    }

    @Test
    fun `discoverServices returning false emits GattOperationFailed and closes handle`() = runTest {
        val engine = FakeBleGattEngine().apply { discoverServicesResult = false }
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            engine.startedHandles.single().listener.onConnected()

            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.GattOperationFailed)
            awaitComplete()
        }

        assertTrue(engine.startedHandles.single().isClosed)
    }

    @Test
    fun `service discovery failure emits GattOperationFailed and closes handle`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = false, status = 257)

            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.GattOperationFailed)
            awaitComplete()
        }

        assertTrue(engine.startedHandles.single().isClosed)
    }

    @Test
    fun `normal remote disconnect emits Disconnected and closes handle`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceId), awaitItem())

            handle.listener.onDisconnecting()
            assertEquals(BleConnectionResult.Disconnecting(deviceId), awaitItem())

            handle.listener.onDisconnected(status = 0)
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }

        assertTrue(engine.startedHandles.single().isClosed)
    }

    @Test
    fun `unexpected remote disconnect after Connected emits ConnectionLost and closes handle`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())

            val handle = engine.startedHandles.single()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceId), awaitItem())

            handle.listener.onConnectionFailed(status = 8)

            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.ConnectionLost, error.error)
            awaitComplete()
        }

        assertTrue(engine.startedHandles.single().isClosed)
    }

    @Test
    fun `manual disconnectGatt is idempotent and ignores late callbacks`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())
            val handle = engine.startedHandles.single()

            peripheral.disconnectGatt()
            peripheral.disconnectGatt()

            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()

            handle.listener.onConnected()
            handle.listener.onDisconnected(status = 0)
        }

        val handle = engine.startedHandles.single()
        assertEquals(1, handle.closeCount)
        assertTrue(handle.isClosed)
    }

    @Test
    fun `disconnectGatt called before collection prevents GATT connect`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)
        var terminatedCalls = 0

        peripheral.disconnectGatt()

        peripheral.connectGatt(onTerminated = { terminatedCalls++ }).test {
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.connectCallCount)
        assertEquals(1, terminatedCalls)
    }

    @Test
    fun `collector cancellation closes GATT handle and invokes onTerminated`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)
        var terminatedCalls = 0

        val job = launch {
            peripheral.connectGatt(onTerminated = { terminatedCalls++ }).collect {}
        }
        runCurrent()

        assertEquals(1, engine.connectCallCount)
        assertEquals(1, engine.activeConnectionCount)

        job.cancel()
        runCurrent()

        assertTrue(engine.startedHandles.single().isClosed)
        assertEquals(0, engine.activeConnectionCount)
        assertEquals(1, terminatedCalls)
    }

    @Test
    fun `handle returned after early termination inside onConnectHook is closed immediately`() = runTest {
        val engine = FakeBleGattEngine()
        val peripheral = createSubject(gattEngine = engine)
        engine.onConnectHook = {
            peripheral.disconnectGatt()
        }

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }

        val handle = engine.startedHandles.single()
        assertTrue(handle.isClosed)
        assertEquals(0, engine.activeConnectionCount)
    }

    @Test
    fun `close throwing during cleanup does not prevent flow completion`() = runTest {
        val engine = FakeBleGattEngine().apply {
            throwOnClose = IllegalStateException("GATT close failed")
        }
        val peripheral = createSubject(gattEngine = engine)

        peripheral.connectGatt().test {
            assertEquals(BleConnectionResult.Connecting(deviceId), awaitItem())
            peripheral.disconnectGatt()
            assertEquals(BleConnectionResult.Disconnected(deviceId), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.activeConnectionCount)
    }
}
