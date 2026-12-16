/*
 * Created by AmOL-PiNGALE on 15/12/26, 11:22 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.scanner

import app.cash.turbine.test
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleDevice
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BleScannerTest {

    private fun createSubject(
        scanEngine: FakeBleScanEngine = FakeBleScanEngine(),
        permissionChecker: FakePermissionChecker = FakePermissionChecker(),
        adapterState: MutableStateFlow<BleAdapterState> = MutableStateFlow(BleAdapterState.On)
    ): BleScanner = BleScanner(
        scanEngine = scanEngine,
        permissionChecker = permissionChecker,
        adapterState = adapterState,
        logger = NoOpLogger
    )

    @Test
    fun `zero timeout emits ScanError and never starts platform scan`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan(timeout = 0.seconds).test {
            val error = awaitItem() as BleScanResult.ScanError
            assertTrue(error.error is BleError.ScanFailed)
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `negative timeout emits ScanError and never starts platform scan`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan(timeout = (-5).seconds).test {
            val error = awaitItem() as BleScanResult.ScanError
            assertTrue(error.error is BleError.ScanFailed)
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `empty serviceUUIDs starts unfiltered platform scan`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan(serviceUUIDs = emptyList()).test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            assertEquals(emptyList<String>(), engine.startedHandles.single().serviceUuids)
            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `mixed valid and invalid serviceUUIDs filters invalid entries and scans valid UUIDs`() = runTest {
        val validUuid = "0000180d-0000-1000-8000-00805f9b34fb"
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan(serviceUUIDs = listOf("not-a-uuid", validUuid, "1234")).test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            assertEquals(listOf(validUuid), engine.startedHandles.single().serviceUuids)
            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `all invalid serviceUUIDs emits ScanError and does not start unfiltered scan`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan(serviceUUIDs = listOf("bad-1", "bad-2")).test {
            val error = awaitItem() as BleScanResult.ScanError
            assertTrue(error.error is BleError.ScanFailed)
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `missing bluetooth scan permission emits NoBluetoothPermission and does not start scan`() = runTest {
        val engine = FakeBleScanEngine()
        val permissions = FakePermissionChecker(scanPermissionError = BleError.NoBluetoothPermission)
        val scanner = createSubject(scanEngine = engine, permissionChecker = permissions)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanError(BleError.NoBluetoothPermission), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `missing location permission emits NoLocationPermission and does not start scan`() = runTest {
        val engine = FakeBleScanEngine()
        val permissions = FakePermissionChecker(scanPermissionError = BleError.NoLocationPermission)
        val scanner = createSubject(scanEngine = engine, permissionChecker = permissions)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanError(BleError.NoLocationPermission), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `disabled location services emits LocationDisabled and does not start scan`() = runTest {
        val engine = FakeBleScanEngine()
        val permissions = FakePermissionChecker(scanPermissionError = BleError.LocationDisabled)
        val scanner = createSubject(scanEngine = engine, permissionChecker = permissions)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanError(BleError.LocationDisabled), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `adapter initially Off emits BluetoothDisabled and never starts scan`() = runTest {
        val engine = FakeBleScanEngine()
        val adapterState = MutableStateFlow(BleAdapterState.Off)
        val scanner = createSubject(scanEngine = engine, adapterState = adapterState)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanError(BleError.BluetoothDisabled), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `adapter initially Unavailable emits BluetoothUnavailable and never starts scan`() = runTest {
        val engine = FakeBleScanEngine()
        val adapterState = MutableStateFlow(BleAdapterState.Unavailable)
        val scanner = createSubject(scanEngine = engine, adapterState = adapterState)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanError(BleError.BluetoothUnavailable), awaitItem())
            awaitComplete()
        }

        assertEquals(0, engine.startCallCount)
    }

    @Test
    fun `engine startScan exception emits Unknown error and completes Flow`() = runTest {
        val engine = FakeBleScanEngine().apply {
            throwOnStartScan = SecurityException("Missing runtime permission")
        }
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            val result = awaitItem() as BleScanResult.ScanError
            assertTrue(result.error is BleError.Unknown)
            awaitComplete()
        }
    }

    @Test
    fun `deviceFound and devicesDiscovered deduplicate devices by address`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)
        val firstSighting = BleDevice(name = "Sensor", address = "AA:BB:CC:11:22:33", rssi = -70)
        val updatedSighting = BleDevice(name = "Sensor", address = "AA:BB:CC:11:22:33", rssi = -52)
        val secondDevice = BleDevice(name = "Beacon", address = "AA:BB:CC:44:55:66", rssi = -61)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val listener = engine.startedHandles.single().listener

            listener.onDeviceFound(firstSighting)
            assertEquals(BleScanResult.DeviceFound(firstSighting), awaitItem())
            assertEquals(BleScanResult.DevicesDiscovered(listOf(firstSighting)), awaitItem())

            listener.onDeviceFound(updatedSighting)
            assertEquals(BleScanResult.DeviceFound(updatedSighting), awaitItem())
            val afterUpdate = awaitItem() as BleScanResult.DevicesDiscovered
            assertEquals(1, afterUpdate.devices.size)
            assertEquals(-52, afterUpdate.devices.single().rssi)

            listener.onBatchDevicesFound(listOf(secondDevice))
            assertEquals(BleScanResult.DeviceFound(secondDevice), awaitItem())
            val afterBatch = awaitItem() as BleScanResult.DevicesDiscovered
            assertEquals(2, afterBatch.devices.size)

            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `connect permission availability is propagated to scan engine`() = runTest {
        val engine = FakeBleScanEngine()
        val permissions = FakePermissionChecker(connectPermissionGranted = false)
        val scanner = createSubject(scanEngine = engine, permissionChecker = permissions)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            assertFalse(engine.startedHandles.single().canReadConnectedDeviceName)
            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `manual stopScan terminates exactly once and releases platform handle once`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val handle = engine.startedHandles.single()

            scanner.stopScan()
            scanner.stopScan()

            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()

            assertEquals(1, handle.stopCount)
            assertEquals(0, engine.activePlatformScanCount)
        }
    }

    @Test
    fun `default 30s timeout terminates scan cleanly and releases handle`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val handle = engine.startedHandles.single()

            advanceTimeBy(29.seconds)
            runCurrent()
            expectNoEvents()
            assertEquals(1, engine.activePlatformScanCount)

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()

            assertEquals(1, handle.stopCount)
            assertEquals(0, engine.activePlatformScanCount)
        }
    }

    @Test
    fun `adapter transitioning On to Off terminates active scan and releases handle`() = runTest {
        val engine = FakeBleScanEngine()
        val adapterState = MutableStateFlow(BleAdapterState.On)
        val scanner = createSubject(scanEngine = engine, adapterState = adapterState)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val handle = engine.startedHandles.single()

            adapterState.value = BleAdapterState.Off
            runCurrent()

            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
            assertEquals(1, handle.stopCount)
            assertEquals(0, engine.activePlatformScanCount)
        }
    }

    @Test
    fun `platform onScanFailed emits ScanError without ScanStopped and releases handle`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val handle = engine.startedHandles.single()

            handle.listener.onScanFailed("Internal error")

            assertEquals(BleScanResult.ScanError(BleError.ScanFailed("Internal error")), awaitItem())
            awaitComplete()
            assertEquals(1, handle.stopCount)
            assertEquals(0, engine.activePlatformScanCount)
        }
    }

    @Test
    fun `collector cancellation releases platform handle once without terminal event`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val handle = engine.startedHandles.single()
        assertEquals(1, handle.stopCount)
        assertEquals(0, engine.activePlatformScanCount)
    }

    @Test
    fun `late callbacks after termination emit no new events`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)
        lateinit var capturedListener: BleScanEngine.ScanListener

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            capturedListener = engine.startedHandles.single().listener
            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        capturedListener.onDeviceFound(BleDevice(name = "Late", address = "11:22:33:44:55:66", rssi = -80))
        capturedListener.onScanFailed("Late error")

        assertEquals(1, engine.startedHandles.single().stopCount)
    }

    @Test
    fun `starting second scan terminates first session and releases first handle before starting second`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)
        val firstResults = mutableListOf<BleScanResult>()

        val firstJob = launch {
            scanner.startScan().toList(firstResults)
        }
        runCurrent()

        assertEquals(1, engine.startCallCount)
        val firstHandle = engine.startedHandles[0]

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            assertEquals(2, engine.startCallCount)
            assertEquals(1, firstHandle.stopCount)
            assertEquals(1, engine.maxConcurrentPlatformScans)
            assertEquals(1, engine.activePlatformScanCount)

            firstJob.join()
            assertEquals(
                listOf(BleScanResult.ScanStarted, BleScanResult.ScanStopped),
                firstResults
            )

            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        assertEquals(1, engine.startedHandles[0].stopCount)
        assertEquals(1, engine.startedHandles[1].stopCount)
        assertEquals(0, engine.activePlatformScanCount)
    }

    @Test
    fun `invalid new scan request while active scan is running leaves existing valid scan active`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            val activeHandle = engine.startedHandles.single()

            scanner.startScan(timeout = 0.seconds).test {
                val error = awaitItem() as BleScanResult.ScanError
                assertTrue(error.error is BleError.ScanFailed)
                awaitComplete()
            }

            assertTrue(activeHandle.isActive)
            assertEquals(0, activeHandle.stopCount)
            assertEquals(1, engine.activePlatformScanCount)

            val device = BleDevice(name = "StillRunning", address = "AA:BB:CC:77:88:99", rssi = -60)
            activeHandle.listener.onDeviceFound(device)
            assertEquals(BleScanResult.DeviceFound(device), awaitItem())
            assertEquals(BleScanResult.DevicesDiscovered(listOf(device)), awaitItem())

            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `two concurrent startScan calls never leave multiple active platform scans`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)

        val firstDeferred = async { scanner.startScan(timeout = 5.seconds).toList() }
        val secondDeferred = async { scanner.startScan(timeout = 5.seconds).toList() }

        advanceTimeBy(5.seconds)
        runCurrent()

        val firstEvents = firstDeferred.await()
        val secondEvents = secondDeferred.await()

        assertEquals(2, engine.startCallCount)
        assertEquals(1, engine.maxConcurrentPlatformScans)
        assertEquals(0, engine.activePlatformScanCount)
        assertEquals(1, engine.startedHandles[0].stopCount)
        assertEquals(1, engine.startedHandles[1].stopCount)
        assertEquals(listOf(BleScanResult.ScanStarted, BleScanResult.ScanStopped), firstEvents)
        assertEquals(listOf(BleScanResult.ScanStarted, BleScanResult.ScanStopped), secondEvents)
    }

    @Test
    fun `scanHandle returned after session termination is stopped immediately`() = runTest {
        val engine = FakeBleScanEngine()
        val scanner = createSubject(scanEngine = engine)
        engine.onStartScanHook = {
            // Simulate stopScan() winning before startScan() returns its ScanHandle
            scanner.stopScan()
        }

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        val handle = engine.startedHandles.single()
        assertEquals(1, handle.stopCount)
        assertEquals(0, engine.activePlatformScanCount)
    }

    @Test
    fun `scanHandle stop throwing still terminates Flow and cleans up safely`() = runTest {
        val engine = FakeBleScanEngine().apply {
            throwOnStopScan = IllegalStateException("Binder died")
        }
        val scanner = createSubject(scanEngine = engine)

        scanner.startScan().test {
            assertEquals(BleScanResult.ScanStarted, awaitItem())
            scanner.stopScan()
            assertEquals(BleScanResult.ScanStopped, awaitItem())
            awaitComplete()
        }

        val handle = engine.startedHandles.single()
        assertEquals(1, handle.stopCount)
        assertEquals(0, engine.activePlatformScanCount)
    }
}
