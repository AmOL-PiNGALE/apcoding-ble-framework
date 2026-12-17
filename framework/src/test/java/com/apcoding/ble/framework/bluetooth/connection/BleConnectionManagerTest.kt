/*
 * Created by AmOL-PiNGALE on 16/12/26, 11:00 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.connection

import app.cash.turbine.test
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterMonitor
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import com.apcoding.ble.framework.bluetooth.peripheral.BlePeripheralImpl
import com.apcoding.ble.framework.bluetooth.peripheral.FakeBleGattEngine
import com.apcoding.ble.framework.bluetooth.scanner.BleScanner
import com.apcoding.ble.framework.bluetooth.scanner.FakeBleScanEngine
import com.apcoding.ble.framework.bluetooth.scanner.FakePermissionChecker
import com.apcoding.ble.framework.bluetooth.scanner.NoOpLogger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BleConnectionManagerTest {

    private class FakeBleAdapterMonitor(initialState: BleAdapterState = BleAdapterState.On) : BleAdapterMonitor {
        override val adapterState = MutableStateFlow(initialState)
        var registerCount: Int = 0
        var unregisterCount: Int = 0
        var throwOnUnregister: Throwable? = null

        override fun register() {
            registerCount++
        }

        override fun unregister() {
            unregisterCount++
            throwOnUnregister?.let { throw it }
        }
    }

    private class TestEnv(
        val scanEngine: FakeBleScanEngine = FakeBleScanEngine(),
        val gattEngine: FakeBleGattEngine = FakeBleGattEngine(),
        val permissionChecker: FakePermissionChecker = FakePermissionChecker(),
        val adapterMonitor: FakeBleAdapterMonitor = FakeBleAdapterMonitor()
    ) {
        val adapterState: MutableStateFlow<BleAdapterState> get() = adapterMonitor.adapterState
        val registerCount: Int get() = adapterMonitor.registerCount
        val unregisterCount: Int get() = adapterMonitor.unregisterCount
        var throwOnUnregister: Throwable?
            get() = adapterMonitor.throwOnUnregister
            set(value) {
                adapterMonitor.throwOnUnregister = value
            }

        fun createManager(testScope: TestScope): BleConnectionManager {
            val scanner = BleScanner(
                scanEngine = scanEngine,
                permissionChecker = permissionChecker,
                adapterState = adapterMonitor.adapterState,
                logger = NoOpLogger
            )
            val connectionFactory = BleConnection.Factory { deviceId ->
                BleConnection(
                    BlePeripheralImpl(
                        deviceId = deviceId,
                        gattEngine = gattEngine,
                        permissionChecker = permissionChecker,
                        logger = NoOpLogger
                    )
                )
            }
            return BleConnectionManager(
                adapterMonitor = adapterMonitor,
                bleScanner = scanner,
                connectionFactory = connectionFactory,
                logger = NoOpLogger,
                dispatcher = StandardTestDispatcher(testScope.testScheduler)
            )
        }
    }

    private val deviceA = "AA:BB:CC:DD:EE:01"
    private val deviceB = "AA:BB:CC:DD:EE:02"

    @Test
    fun `connect rejects when adapter is disabled or unavailable`() = runTest {
        val env = TestEnv(adapterMonitor = FakeBleAdapterMonitor(BleAdapterState.Off))
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.BluetoothDisabled, error.error)
            awaitComplete()
        }

        env.adapterState.value = BleAdapterState.Unavailable
        manager.connect(deviceA).test {
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.BluetoothUnavailable, error.error)
            awaitComplete()
        }

        assertEquals(0, env.gattEngine.connectCallCount)
        manager.release()
    }

    @Test
    fun `duplicate connect emits ConnectionFailed without disturbing active connection`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

            val handle = env.gattEngine.startedHandles.single()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceA), awaitItem())

            manager.connect(deviceA).test {
                val duplicateError = awaitItem() as BleConnectionResult.Error
                assertTrue(duplicateError.error is BleError.ConnectionFailed)
                awaitComplete()
            }

            assertEquals(1, env.gattEngine.connectCallCount)
            assertEquals(1, env.gattEngine.activeConnectionCount)
            expectNoEvents()

            manager.disconnect(deviceA)
            assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
            awaitComplete()
        }

        manager.release()
    }

    @Test
    fun `stale connection entry is removed after error timeout and cancellation allowing reconnect`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        // 1. Timeout clears entry
        manager.connect(deviceA, timeout = 10.seconds).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())
            advanceTimeBy(10.seconds)
            runCurrent()
            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.ConnectionTimeout, error.error)
            awaitComplete()
        }

        // 2. Collector cancellation clears entry
        val job = launch {
            manager.connect(deviceA).collect {}
        }
        runCurrent()
        assertEquals(2, env.gattEngine.connectCallCount)
        job.cancel()
        runCurrent()
        assertEquals(0, env.gattEngine.activeConnectionCount)

        // 3. Subsequent connect succeeds
        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())
            val handle = env.gattEngine.startedHandles.last()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceA), awaitItem())

            manager.disconnect(deviceA)
            assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
            awaitComplete()
        }

        assertEquals(3, env.gattEngine.connectCallCount)
        manager.release()
    }

    @Test
    fun `disconnect targets only specified device`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

            manager.connect(deviceB).test {
                assertEquals(BleConnectionResult.Connecting(deviceB), awaitItem())

                manager.disconnect(deviceA)
                assertEquals(1, env.gattEngine.activeConnectionCount)

                manager.disconnect(deviceB)
                assertEquals(BleConnectionResult.Disconnected(deviceB), awaitItem())
                awaitComplete()
            }

            assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
            awaitComplete()
        }

        assertEquals(0, env.gattEngine.activeConnectionCount)
        manager.release()
    }

    @Test
    fun `disconnectAll closes all active connections best-effort even if close throws`() = runTest {
        val env = TestEnv().apply {
            gattEngine.throwOnClose = IllegalStateException("GATT close error")
        }
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

            manager.connect(deviceB).test {
                assertEquals(BleConnectionResult.Connecting(deviceB), awaitItem())

                manager.disconnectAll()

                assertEquals(BleConnectionResult.Disconnected(deviceB), awaitItem())
                awaitComplete()
            }

            assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
            awaitComplete()
        }

        assertEquals(0, env.gattEngine.activeConnectionCount)
        manager.release()
    }

    @Test
    fun `adapter leaving On state cleans up active connections with error and allows reconnect when On`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())
            val handle = env.gattEngine.startedHandles.single()
            handle.listener.onConnected()
            handle.listener.onServicesDiscovered(isSuccess = true, status = 0)
            assertEquals(BleConnectionResult.Connected(deviceA), awaitItem())

            env.adapterState.value = BleAdapterState.Off
            runCurrent()

            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.BluetoothDisabled, error.error)
            awaitComplete()
        }

        assertEquals(0, env.gattEngine.activeConnectionCount)
        assertTrue(env.gattEngine.startedHandles.single().isClosed)

        // Turning adapter back On allows new connections without re-creating coordinator
        env.adapterState.value = BleAdapterState.On
        runCurrent()

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())
            manager.disconnect(deviceA)
            assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
            awaitComplete()
        }

        manager.release()
    }

    @Test
    fun `adapter becoming Unavailable cleans up active connections with BluetoothUnavailable`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        manager.connect(deviceA).test {
            assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

            env.adapterState.value = BleAdapterState.Unavailable
            runCurrent()

            val error = awaitItem() as BleConnectionResult.Error
            assertEquals(BleError.BluetoothUnavailable, error.error)
            awaitComplete()
        }

        assertEquals(0, env.gattEngine.activeConnectionCount)
        manager.release()
    }

    @Test
    fun `release stops active scans disconnects active connections unregisters listener and is idempotent`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)
        manager.registerAdapterListener()

        manager.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())

            manager.connect(deviceA).test {
                assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

                manager.release()
                manager.release()

                assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
                awaitComplete()
            }

            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        assertEquals(0, env.scanEngine.activePlatformScanCount)
        assertEquals(0, env.gattEngine.activeConnectionCount)
        assertEquals(1, env.unregisterCount)
    }

    @Test
    fun `release is best-effort when stopScan disconnect and unregister throw`() = runTest {
        val env = TestEnv().apply {
            scanEngine.throwOnStopScan = IllegalStateException("stopScan failure")
            gattEngine.throwOnClose = IllegalStateException("close failure")
            throwOnUnregister = IllegalStateException("unregister failure")
        }
        val manager = env.createManager(this)

        manager.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())

            manager.connect(deviceA).test {
                assertEquals(BleConnectionResult.Connecting(deviceA), awaitItem())

                manager.release()

                assertEquals(BleConnectionResult.Disconnected(deviceA), awaitItem())
                awaitComplete()
            }

            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        assertEquals(0, env.scanEngine.activePlatformScanCount)
        assertEquals(0, env.gattEngine.activeConnectionCount)
        assertEquals(1, env.unregisterCount)
    }

    @Test
    fun `operations after release are rejected cleanly`() = runTest {
        val env = TestEnv()
        val manager = env.createManager(this)

        val deferredScanFlow = manager.startScan()
        manager.release()

        deferredScanFlow.test {
            val error = awaitItem() as BleScanResult.ScanError
            assertTrue(error.error is BleError.ScanFailed)
            awaitComplete()
        }

        manager.startScan().test {
            val error = awaitItem() as BleScanResult.ScanError
            assertTrue(error.error is BleError.ScanFailed)
            awaitComplete()
        }

        manager.connect(deviceA).test {
            val error = awaitItem() as BleConnectionResult.Error
            assertTrue(error.error is BleError.ConnectionFailed)
            awaitComplete()
        }

        manager.registerAdapterListener()
        manager.stopScan()
        manager.disconnect(deviceA)
        manager.disconnectAll()

        assertEquals(0, env.registerCount)
        assertEquals(0, env.scanEngine.startCallCount)
        assertEquals(0, env.gattEngine.connectCallCount)
    }
}
