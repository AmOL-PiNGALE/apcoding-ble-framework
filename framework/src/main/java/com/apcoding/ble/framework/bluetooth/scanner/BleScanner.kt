/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:06 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.scanner

import android.content.Context
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleDevice
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import com.apcoding.ble.framework.utils.BlePermissionChecker
import com.apcoding.ble.framework.utils.PermissionChecker
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Manages Bluetooth Low Energy (BLE) scanning, reporting discovered devices and scan states.
 */
internal class BleScanner(
    private val scanEngine: BleScanEngine,
    private val permissionChecker: PermissionChecker,
    private val adapterState: StateFlow<BleAdapterState>? = null,
    private val logger: Logger = APCodingLogger
) {

    constructor(
        context: Context,
        adapterState: StateFlow<BleAdapterState>? = null,
        logger: Logger = APCodingLogger
    ) : this(
        scanEngine = AndroidBleScanEngine(context, logger),
        permissionChecker = BlePermissionChecker(context, logger),
        adapterState = adapterState,
        logger = logger
    )

    private val activeSession = AtomicReference<ScanSession?>(null)
    private val startScanMutex = Mutex()

    /**
     * Starts scanning for BLE devices matching the optional [serviceUUIDs] and returns a [Flow] emitting [BleScanResult]s.
     *
     * @param serviceUUIDs Optional list of service UUID strings to filter discovered devices.
     * @param timeout Duration after which scanning stops automatically. Default is 30 seconds.
     * @return A [Flow] emitting [BleScanResult] events during the scan session.
     */
    fun startScan(serviceUUIDs: List<String> = emptyList(), timeout: Duration = 30.seconds): Flow<BleScanResult> =
        callbackFlow {
            val validUuids = validateAndParseUuids(serviceUUIDs, timeout) ?: return@callbackFlow
            val session = ScanSession(scope = this)

            if (!startSession(session, validUuids)) {
                return@callbackFlow
            }

            scheduleStopScan(session, timeout)
            observeAdapterOff(session)

            awaitClose {
                terminate(session)
            }
        }

    /**
     * Stops the currently active BLE scan manually.
     */
    fun stopScan() {
        activeSession.get()?.let { session ->
            terminate(session, BleScanResult.ScanStopped)
        }
    }

    private fun ProducerScope<BleScanResult>.validateAndParseUuids(
        serviceUUIDs: List<String>,
        timeout: Duration
    ): List<String>? {
        val error: BleError? = when {
            timeout <= Duration.ZERO -> {
                logger.e(TAG, message = "Invalid scan timeout: $timeout")
                BleError.ScanFailed("Scan timeout must be greater than zero")
            }

            else -> {
                permissionChecker.checkScanPermissionError()
            }
        }
        if (error != null) {
            trySend(BleScanResult.ScanError(error))
            close()
            return null
        }

        val validUuids = serviceUUIDs.mapNotNull { uuidString ->
            try {
                UUID.fromString(uuidString)
                uuidString
            } catch (e: IllegalArgumentException) {
                logger.e(TAG, e, "Invalid service UUID format: $uuidString")
                null
            }
        }

        if (serviceUUIDs.isNotEmpty() && validUuids.isEmpty()) {
            logger.e(TAG, message = "All provided service UUIDs are invalid")
            trySend(BleScanResult.ScanError(BleError.ScanFailed("No valid service UUIDs provided")))
            close()
            return null
        }

        return validUuids
    }

    private suspend fun startSession(session: ScanSession, validUuids: List<String>): Boolean =
        startScanMutex.withLock {
            if (!session.scope.isActive || session.isTerminated.get()) {
                return@withLock false
            }

            val adapterError = adapterState?.value?.toUnavailableOrDisabledError()
                ?: scanEngine.checkAvailabilityError()
            if (adapterError != null) {
                terminate(session, BleScanResult.ScanError(adapterError), stopPlatformHandle = false)
                return@withLock false
            }

            activeSession.getAndSet(session)?.let { previous ->
                terminate(previous, BleScanResult.ScanStopped)
            }

            try {
                val handle = scanEngine.startScan(
                    serviceUuids = validUuids,
                    canReadConnectedDeviceName = permissionChecker.hasConnectPermission(),
                    listener = session
                )
                session.registerHandle(handle)
                if (session.isTerminated.get()) return@withLock false

                session.scope.trySend(BleScanResult.ScanStarted)
                logger.d(TAG, "BLE scan started successfully")
                true
            } catch (e: CancellationException) {
                terminate(session)
                throw e
            } catch (e: Exception) {
                logger.e(TAG, e, "Failed to start BLE scan")
                val error = BleError.Unknown("Failed to start BLE scan: ${e.message ?: "Unknown error"}", e)
                terminate(session, BleScanResult.ScanError(error), stopPlatformHandle = false)
                false
            }
        }

    private fun scheduleStopScan(session: ScanSession, timeout: Duration) {
        session.scope.launch {
            logger.d(TAG, "Scheduled scan stop will be triggered after $timeout")
            delay(timeout)
            logger.d(TAG, "Scheduled scan timeout reached after $timeout")
            terminate(session, BleScanResult.ScanStopped)
        }
    }

    private fun observeAdapterOff(session: ScanSession) {
        val stateFlow = adapterState ?: return
        session.scope.launch {
            stateFlow.first { it != BleAdapterState.On }
            logger.d(TAG, "Bluetooth adapter left On state; stopping active scan")
            terminate(session, BleScanResult.ScanStopped)
        }
    }

    private fun terminate(
        session: ScanSession,
        terminalResult: BleScanResult? = null,
        stopPlatformHandle: Boolean = true
    ) {
        if (!session.isTerminated.compareAndSet(false, true)) return
        activeSession.compareAndSet(session, null)
        if (stopPlatformHandle) {
            session.stopHandle()
        }
        if (terminalResult != null) {
            session.scope.trySend(terminalResult)
            session.scope.close()
        }
    }

    private fun BleAdapterState.toUnavailableOrDisabledError(): BleError? = when (this) {
        BleAdapterState.On -> {
            null
        }

        BleAdapterState.Unavailable -> {
            logger.e(TAG, message = "Bluetooth adapter is unavailable")
            BleError.BluetoothUnavailable
        }

        BleAdapterState.Off, BleAdapterState.TurningOn, BleAdapterState.TurningOff -> {
            logger.e(TAG, message = "Bluetooth adapter is not enabled ($this)")
            BleError.BluetoothDisabled
        }
    }

    private inner class ScanSession(val scope: ProducerScope<BleScanResult>) : BleScanEngine.ScanListener {
        private val discoveredDevices = ConcurrentHashMap<String, BleDevice>()
        private val handleRef = AtomicReference<BleScanEngine.ScanHandle?>(null)
        val isTerminated = AtomicBoolean(false)

        fun registerHandle(handle: BleScanEngine.ScanHandle) {
            handleRef.set(handle)
            if (isTerminated.get()) {
                stopHandle()
            }
        }

        fun stopHandle() {
            val handle = handleRef.getAndSet(null) ?: return
            try {
                handle.stop()
            } catch (e: Exception) {
                logger.e(TAG, e, "Error stopping scan handle")
            }
        }

        override fun onDeviceFound(device: BleDevice) {
            emitDevices(listOf(device))
        }

        override fun onBatchDevicesFound(devices: List<BleDevice>) {
            if (devices.isEmpty()) return
            emitDevices(devices)
        }

        override fun onScanFailed(errorMessage: String) {
            terminate(this@ScanSession, BleScanResult.ScanError(BleError.ScanFailed(errorMessage)))
        }

        private fun emitDevices(devices: List<BleDevice>) {
            if (isTerminated.get()) return
            devices.forEach { device ->
                discoveredDevices[device.address] = device
                scope.trySend(BleScanResult.DeviceFound(device))
            }
            scope.trySend(BleScanResult.DevicesDiscovered(discoveredDevices.values.toList()))
        }
    }

    companion object {
        private const val TAG = "BleScanner"
    }
}
