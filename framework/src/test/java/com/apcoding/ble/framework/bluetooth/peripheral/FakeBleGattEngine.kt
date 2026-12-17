/*
 * Created by AmOL-PiNGALE on 16/12/26, 10:59 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import com.apcoding.ble.framework.bluetooth.errors.BleError
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class FakeBleGattEngine : BleGattEngine {

    class FakeGattHandle(
        val id: Int,
        val deviceId: String,
        val autoConnect: Boolean,
        val listener: BleGattEngine.GattListener,
        private val discoverServicesResult: Boolean = true,
        private val throwOnDiscoverServices: Throwable? = null,
        private val throwOnClose: Throwable? = null,
        private val onClose: (FakeGattHandle) -> Unit
    ) : BleGattEngine.GattHandle {

        private val discoverCalls = AtomicInteger(0)
        private val closeCalls = AtomicInteger(0)
        private val closedFlag = AtomicBoolean(false)

        val discoverServicesCallCount: Int get() = discoverCalls.get()
        val closeCount: Int get() = closeCalls.get()
        val isClosed: Boolean get() = closedFlag.get()

        override fun discoverServices(): Boolean {
            discoverCalls.incrementAndGet()
            throwOnDiscoverServices?.let { throw it }
            return discoverServicesResult
        }

        override fun close() {
            closeCalls.incrementAndGet()
            if (closedFlag.compareAndSet(false, true)) {
                onClose(this)
            }
            throwOnClose?.let { throw it }
        }
    }

    var availabilityError: BleError? = null
    var throwOnConnect: Throwable? = null
    var throwOnDiscoverServices: Throwable? = null
    var throwOnClose: Throwable? = null
    var discoverServicesResult: Boolean = true
    var onConnectHook: ((FakeGattHandle) -> Unit)? = null

    private val handleIdGenerator = AtomicInteger(0)
    private val currentActiveCount = AtomicInteger(0)

    val startedHandles = CopyOnWriteArrayList<FakeGattHandle>()
    val connectCallCount: Int get() = startedHandles.size
    val activeConnectionCount: Int get() = currentActiveCount.get()

    override fun checkAvailabilityError(): BleError? = availabilityError

    override fun connect(
        deviceId: String,
        autoConnect: Boolean,
        listener: BleGattEngine.GattListener
    ): BleGattEngine.GattHandle {
        throwOnConnect?.let { throw it }

        currentActiveCount.incrementAndGet()
        val handle = FakeGattHandle(
            id = handleIdGenerator.incrementAndGet(),
            deviceId = deviceId,
            autoConnect = autoConnect,
            listener = listener,
            discoverServicesResult = discoverServicesResult,
            throwOnDiscoverServices = throwOnDiscoverServices,
            throwOnClose = throwOnClose,
            onClose = {
                currentActiveCount.decrementAndGet()
            }
        )
        startedHandles.add(handle)
        onConnectHook?.invoke(handle)
        return handle
    }
}
