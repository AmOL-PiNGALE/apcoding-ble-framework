/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:06 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.connection

import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterMonitor
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import com.apcoding.ble.framework.bluetooth.scanner.BleScanner
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

internal class BleConnectionManager(
    private val adapterMonitor: BleAdapterMonitor,
    private val bleScanner: BleScanner,
    private val connectionFactory: BleConnection.Factory,
    private val logger: Logger = APCodingLogger,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    val adapterState: StateFlow<BleAdapterState>
        get() = adapterMonitor.adapterState

    private val managerScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val stateLock = Any()
    private var isReleased = false
    private val activeConnections = mutableMapOf<String, BleConnection>()

    init {
        managerScope.launch {
            adapterState
                .filter { it != BleAdapterState.On }
                .collect { state ->
                    val error = if (state == BleAdapterState.Unavailable) {
                        BleError.BluetoothUnavailable
                    } else {
                        BleError.BluetoothDisabled
                    }
                    disconnectAllWithError(error)
                }
        }
    }

    fun registerAdapterListener() {
        val shouldRegister = synchronized(stateLock) { !isReleased }
        if (shouldRegister) {
            adapterMonitor.register()
        }
    }

    fun startScan(serviceUUIDs: List<String> = emptyList(), timeout: Duration = 30.seconds): Flow<BleScanResult> =
        flow {
            if (isCoordinatorReleased()) {
                logger.e(TAG, message = "Cannot start scan: BleConnectionCoordinator has been released")
                emit(BleScanResult.ScanError(BleError.ScanFailed("Coordinator has been released")))
                return@flow
            }
            emitAll(bleScanner.startScan(serviceUUIDs, timeout))
        }

    fun stopScan() {
        if (isCoordinatorReleased()) return
        bleScanner.stopScan()
    }

    fun connect(deviceId: String, timeout: Duration = 10.seconds): Flow<BleConnectionResult> {
        val connection = synchronized(stateLock) {
            val rejectionError = validateConnectLocked(deviceId)
            if (rejectionError != null) {
                return flowOf(BleConnectionResult.Error(deviceId, rejectionError))
            }

            connectionFactory.create(deviceId).also {
                activeConnections[deviceId] = it
            }
        }

        return connection.connect(timeout = timeout) {
            synchronized(stateLock) {
                activeConnections.remove(deviceId, connection)
            }
        }
    }

    private fun validateConnectLocked(deviceId: String): BleError? = when {
        isReleased -> {
            logger.e(TAG, message = "Cannot connect to $deviceId: BleConnectionCoordinator has been released")
            BleError.ConnectionFailed("Coordinator has been released")
        }

        adapterState.value == BleAdapterState.Unavailable -> {
            logger.e(TAG, message = "Cannot connect to $deviceId: Bluetooth adapter is unavailable")
            BleError.BluetoothUnavailable
        }

        adapterState.value != BleAdapterState.On -> {
            logger.e(
                TAG,
                message = "Cannot connect to $deviceId: Bluetooth adapter is not enabled (${adapterState.value})"
            )
            BleError.BluetoothDisabled
        }

        activeConnections.containsKey(deviceId) -> {
            logger.e(TAG, message = "Cannot connect to $deviceId: Connection already active")
            BleError.ConnectionFailed("Connection already active for device: $deviceId")
        }

        else -> {
            null
        }
    }

    fun disconnect(deviceId: String) {
        val connection = synchronized(stateLock) {
            if (isReleased) return
            activeConnections.remove(deviceId)
        }
        connection?.disconnect()
    }

    fun disconnectAll() {
        val connections = synchronized(stateLock) {
            if (isReleased) return
            drainActiveConnectionsLocked()
        }
        disconnectConnectionsBestEffort(connections, error = null)
    }

    fun release() {
        val connections = synchronized(stateLock) {
            if (isReleased) return
            isReleased = true
            drainActiveConnectionsLocked()
        }

        runCatching { bleScanner.stopScan() }
            .onFailure { logger.e(TAG, it, "Error stopping active scan during release") }

        disconnectConnectionsBestEffort(connections, error = null)

        runCatching { adapterMonitor.unregister() }
            .onFailure { logger.e(TAG, it, "Error unregistering adapter listener during release") }

        managerScope.cancel()
    }

    private fun isCoordinatorReleased(): Boolean = synchronized(stateLock) { isReleased }

    private fun drainActiveConnectionsLocked(): List<BleConnection> = activeConnections.values.toList().also {
        activeConnections.clear()
    }

    private fun disconnectAllWithError(error: BleError) {
        val connections = synchronized(stateLock) {
            if (isReleased) return
            drainActiveConnectionsLocked()
        }
        disconnectConnectionsBestEffort(connections, error = error)
    }

    private fun disconnectConnectionsBestEffort(connections: List<BleConnection>, error: BleError?) {
        connections.forEach { connection ->
            try {
                connection.disconnect(error)
            } catch (e: Exception) {
                logger.e(TAG, e, "Error disconnecting device ${connection.deviceId}")
            }
        }
    }

    companion object {
        private const val TAG = "BleConnectionManager"
    }
}
