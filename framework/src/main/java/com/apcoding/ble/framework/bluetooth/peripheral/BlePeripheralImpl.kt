/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:49 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.utils.PermissionChecker
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Implementation of [BlePeripheral] coordinating GATT connection, service discovery, timeouts, and cleanup.
 */
internal class BlePeripheralImpl(
    override val deviceId: String,
    private val gattEngine: BleGattEngine,
    private val permissionChecker: PermissionChecker,
    private val logger: Logger = APCodingLogger
) : BlePeripheral {

    private val sessionLock = Any()
    private var activeSession: ConnectionSession? = null
    private var hasStarted = false
    private var pendingDisposition: PendingDisposition? = null

    override fun connectGatt(timeout: Duration, onTerminated: () -> Unit): Flow<BleConnectionResult> = callbackFlow {
        val validationError = validatePrerequisites(timeout)
        if (validationError != null) {
            trySend(BleConnectionResult.Error(deviceId, validationError))
            close()
            invokeSafely(onTerminated)
            return@callbackFlow
        }

        val session = ConnectionSession(scope = this, onTerminated = onTerminated)
        val preTerminalResult = registerOrRejectSession(session)
        if (preTerminalResult != null) {
            trySend(preTerminalResult)
            close()
            invokeSafely(onTerminated)
            return@callbackFlow
        }

        if (!isActive) {
            terminate(session)
            return@callbackFlow
        }

        trySend(BleConnectionResult.Connecting(deviceId))

        val handle = try {
            gattEngine.connect(deviceId, autoConnect = false, session)
        } catch (e: IllegalArgumentException) {
            logger.e(TAG, e, "Invalid Bluetooth device address: $deviceId")
            terminate(
                session = session,
                terminalResult = BleConnectionResult.Error(
                    deviceId,
                    BleError.DeviceNotFound("Invalid device address: $deviceId")
                ),
                closePlatformHandle = false
            )
            return@callbackFlow
        } catch (e: CancellationException) {
            terminate(session)
            throw e
        } catch (e: Exception) {
            logger.e(TAG, e, "Failed to connect GATT for $deviceId")
            terminate(
                session = session,
                terminalResult = BleConnectionResult.Error(
                    deviceId,
                    BleError.ConnectionFailed("Failed to connect GATT: ${e.message ?: "Unknown error"}")
                ),
                closePlatformHandle = false
            )
            return@callbackFlow
        }

        session.registerHandle(handle)
        if (session.isTerminated.get()) {
            return@callbackFlow
        }

        val timeoutJob = launch {
            delay(timeout)
            session.onTimeout(timeout)
        }
        session.registerTimeoutJob(timeoutJob)

        awaitClose {
            terminate(session)
        }
    }

    override fun disconnectGatt(error: BleError?) {
        val sessionToTerminate = synchronized(sessionLock) {
            val current = activeSession
            if (current == null && pendingDisposition == null) {
                pendingDisposition = error?.let(PendingDisposition::Failed)
                    ?: PendingDisposition.Disconnected
            }
            current
        } ?: return

        val terminalResult = error?.let { BleConnectionResult.Error(deviceId, it) }
            ?: BleConnectionResult.Disconnected(deviceId)
        terminate(sessionToTerminate, terminalResult)
    }

    private fun validatePrerequisites(timeout: Duration): BleError? {
        if (timeout <= Duration.ZERO) {
            logger.e(TAG, message = "Invalid connection timeout: $timeout")
            return BleError.ConnectionFailed("Connection timeout must be greater than zero")
        }

        permissionChecker.checkConnectPermissionError()?.let { return it }
        gattEngine.checkAvailabilityError()?.let { return it }
        return null
    }

    private fun registerOrRejectSession(session: ConnectionSession): BleConnectionResult? = synchronized(sessionLock) {
        when (val disposition = pendingDisposition) {
            is PendingDisposition.Failed -> {
                hasStarted = true
                BleConnectionResult.Error(deviceId, disposition.error)
            }

            PendingDisposition.Disconnected -> {
                hasStarted = true
                BleConnectionResult.Disconnected(deviceId)
            }

            null -> {
                if (hasStarted) {
                    BleConnectionResult.Error(
                        deviceId,
                        BleError.ConnectionFailed("Connection session already used for $deviceId")
                    )
                } else {
                    hasStarted = true
                    activeSession = session
                    null
                }
            }
        }
    }

    private fun terminate(
        session: ConnectionSession,
        terminalResult: BleConnectionResult? = null,
        closePlatformHandle: Boolean = true
    ) {
        if (!session.isTerminated.compareAndSet(false, true)) return

        synchronized(sessionLock) {
            if (activeSession === session) {
                activeSession = null
            }
        }

        session.cancelTimeoutJob()
        if (closePlatformHandle) {
            session.closeHandle()
        }
        if (terminalResult != null) {
            session.scope.trySend(terminalResult)
            session.scope.close()
        }
        session.notifyTerminated()
    }

    private fun invokeSafely(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            logger.e(TAG, e, "Error in termination callback for $deviceId")
        }
    }

    private sealed interface PendingDisposition {
        data object Disconnected : PendingDisposition
        data class Failed(val error: BleError) : PendingDisposition
    }

    private inner class ConnectionSession(
        val scope: ProducerScope<BleConnectionResult>,
        private val onTerminated: () -> Unit
    ) : BleGattEngine.GattListener {

        private val stateLock = Any()
        private var isConnected = false
        private val handleRef = AtomicReference<BleGattEngine.GattHandle?>(null)
        private val timeoutJobRef = AtomicReference<Job?>(null)
        private val notifiedTermination = AtomicBoolean(false)
        val isTerminated = AtomicBoolean(false)

        fun registerHandle(handle: BleGattEngine.GattHandle) {
            handleRef.set(handle)
            if (isTerminated.get()) {
                closeHandle()
            }
        }

        fun registerTimeoutJob(job: Job) {
            timeoutJobRef.set(job)
            val shouldCancel = synchronized(stateLock) {
                isConnected || isTerminated.get()
            }
            if (shouldCancel) {
                cancelTimeoutJob()
            }
        }

        fun cancelTimeoutJob() {
            timeoutJobRef.getAndSet(null)?.cancel()
        }

        fun closeHandle() {
            val handle = handleRef.getAndSet(null) ?: return
            try {
                handle.close()
            } catch (e: Exception) {
                logger.e(TAG, e, "Error closing GATT handle for $deviceId")
            }
        }

        fun notifyTerminated() {
            if (notifiedTermination.compareAndSet(false, true)) {
                invokeSafely(onTerminated)
            }
        }

        fun onTimeout(timeout: Duration) {
            val shouldTimeout = synchronized(stateLock) {
                !isConnected && !isTerminated.get()
            }
            if (!shouldTimeout) return

            logger.e(TAG, message = "Connection timeout reached after $timeout for $deviceId")
            terminate(
                session = this,
                terminalResult = BleConnectionResult.Error(deviceId, BleError.ConnectionTimeout)
            )
        }

        override fun onConnected() {
            if (isTerminated.get()) return
            logger.d(TAG, "Connected to $deviceId, discovering services...")
            val started = try {
                handleRef.get()?.discoverServices() ?: false
            } catch (e: Exception) {
                logger.e(TAG, e, "Exception starting service discovery for $deviceId")
                false
            }
            if (!started) {
                logger.e(TAG, message = "Failed to start service discovery for $deviceId")
                terminate(
                    session = this,
                    terminalResult = BleConnectionResult.Error(
                        deviceId,
                        BleError.GattOperationFailed("Failed to start service discovery")
                    )
                )
            }
        }

        override fun onDisconnecting() {
            if (isTerminated.get()) return
            scope.trySend(BleConnectionResult.Disconnecting(deviceId))
        }

        override fun onDisconnected(status: Int) {
            logger.d(TAG, "Disconnected from $deviceId (status=$status)")
            terminate(
                session = this,
                terminalResult = BleConnectionResult.Disconnected(deviceId)
            )
        }

        override fun onConnectionFailed(status: Int) {
            val wasConnected = synchronized(stateLock) { isConnected }
            val error = if (wasConnected) {
                logger.e(TAG, message = "Connection lost with GATT status $status for $deviceId")
                BleError.ConnectionLost
            } else {
                logger.e(TAG, message = "GATT connection failed with status $status for $deviceId")
                BleError.ConnectionFailed("GATT status error: $status")
            }
            terminate(
                session = this,
                terminalResult = BleConnectionResult.Error(deviceId, error)
            )
        }

        override fun onServicesDiscovered(isSuccess: Boolean, status: Int) {
            if (isSuccess) {
                val markedConnected = synchronized(stateLock) {
                    if (isTerminated.get()) {
                        false
                    } else {
                        isConnected = true
                        true
                    }
                }
                if (!markedConnected) return
                cancelTimeoutJob()
                logger.d(TAG, "Services discovered successfully for $deviceId")
                scope.trySend(BleConnectionResult.Connected(deviceId))
            } else {
                logger.e(TAG, message = "Service discovery failed with status $status for $deviceId")
                terminate(
                    session = this,
                    terminalResult = BleConnectionResult.Error(
                        deviceId,
                        BleError.GattOperationFailed("Service discovery failed with status: $status")
                    )
                )
            }
        }
    }

    companion object {
        private const val TAG = "BlePeripheral"
    }
}
