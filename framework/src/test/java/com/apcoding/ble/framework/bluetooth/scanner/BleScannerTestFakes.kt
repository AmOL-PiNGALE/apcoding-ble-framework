/*
 * Created by AmOL-PiNGALE on 15/12/26, 11:22 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.scanner

import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.utils.PermissionChecker
import com.apcoding.logger.api.Logger
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class FakePermissionChecker(
    var scanPermissionError: BleError? = null,
    var connectPermissionError: BleError? = null,
    var connectPermissionGranted: Boolean = true
) : PermissionChecker {
    override fun checkScanPermissionError(): BleError? = scanPermissionError

    override fun checkConnectPermissionError(): BleError? = connectPermissionError

    override fun hasConnectPermission(): Boolean = connectPermissionGranted
}

internal class FakeBleScanEngine : BleScanEngine {

    class FakeScanHandle(
        val id: Int,
        val serviceUuids: List<String>,
        val canReadConnectedDeviceName: Boolean,
        val listener: BleScanEngine.ScanListener,
        private val onStop: (FakeScanHandle) -> Unit,
        private val throwOnStop: Throwable? = null
    ) : BleScanEngine.ScanHandle {

        private val stopCalls = AtomicInteger(0)
        private val activeFlag = AtomicBoolean(true)

        val stopCount: Int get() = stopCalls.get()
        val isActive: Boolean get() = activeFlag.get()

        override fun stop() {
            stopCalls.incrementAndGet()
            activeFlag.set(false)
            onStop(this)
            throwOnStop?.let { throw it }
        }
    }

    var availabilityError: BleError? = null
    var throwOnStartScan: Throwable? = null
    var throwOnStopScan: Throwable? = null
    var onStartScanHook: ((FakeScanHandle) -> Unit)? = null

    private val handleIdGenerator = AtomicInteger(0)
    private val currentActiveCount = AtomicInteger(0)
    private val maxConcurrentCount = AtomicInteger(0)

    val startedHandles = CopyOnWriteArrayList<FakeScanHandle>()
    val startCallCount: Int get() = startedHandles.size
    val activePlatformScanCount: Int get() = currentActiveCount.get()
    val maxConcurrentPlatformScans: Int get() = maxConcurrentCount.get()

    override fun checkAvailabilityError(): BleError? = availabilityError

    override fun startScan(
        serviceUuids: List<String>,
        canReadConnectedDeviceName: Boolean,
        listener: BleScanEngine.ScanListener
    ): BleScanEngine.ScanHandle {
        throwOnStartScan?.let { throw it }

        val activeNow = currentActiveCount.incrementAndGet()
        maxConcurrentCount.updateAndGet { prev -> maxOf(prev, activeNow) }

        val handle = FakeScanHandle(
            id = handleIdGenerator.incrementAndGet(),
            serviceUuids = serviceUuids,
            canReadConnectedDeviceName = canReadConnectedDeviceName,
            listener = listener,
            onStop = {
                currentActiveCount.decrementAndGet()
            },
            throwOnStop = throwOnStopScan
        )
        startedHandles.add(handle)
        onStartScanHook?.invoke(handle)
        return handle
    }
}

internal object NoOpLogger : Logger {
    override fun v(tag: String, message: String) = Unit
    override fun d(tag: String, message: String) = Unit
    override fun i(tag: String, message: String) = Unit
    override fun w(tag: String, message: String) = Unit
    override fun e(tag: String, throwable: Throwable?, message: String?) = Unit
    override fun wtf(tag: String, message: String) = Unit
    override fun v(message: String) = Unit
    override fun d(message: String) = Unit
    override fun i(message: String) = Unit
    override fun w(message: String) = Unit
    override fun e(throwable: Throwable?, message: String?) = Unit
    override fun wtf(message: String) = Unit
}
