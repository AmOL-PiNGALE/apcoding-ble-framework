/*
 * Created by AmOL-PiNGALE on 16/12/26, 11:23 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import android.content.Context
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterListener
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterMonitor
import com.apcoding.ble.framework.bluetooth.connection.BleConnection
import com.apcoding.ble.framework.bluetooth.connection.BleConnectionManager
import com.apcoding.ble.framework.bluetooth.peripheral.AndroidBleGattEngine
import com.apcoding.ble.framework.bluetooth.peripheral.BleGattEngine
import com.apcoding.ble.framework.bluetooth.peripheral.BlePeripheralImpl
import com.apcoding.ble.framework.bluetooth.scanner.AndroidBleScanEngine
import com.apcoding.ble.framework.bluetooth.scanner.BleScanEngine
import com.apcoding.ble.framework.bluetooth.scanner.BleScanner
import com.apcoding.ble.framework.utils.BlePermissionChecker
import com.apcoding.ble.framework.utils.PermissionChecker
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger

/**
 * Internal composition root wiring platform BLE collaborators for a [BleConnectionCoordinator] instance.
 */
internal class BleFrameworkComponent(context: Context, logger: Logger = APCodingLogger) {

    private val appContext = context.applicationContext
    private val permissionChecker: PermissionChecker = BlePermissionChecker(appContext, logger)
    private val adapterMonitor: BleAdapterMonitor = BleAdapterListener(appContext, logger)
    private val scanEngine: BleScanEngine = AndroidBleScanEngine(appContext, logger)
    private val gattEngine: BleGattEngine = AndroidBleGattEngine(appContext, logger)

    private val bleScanner: BleScanner = BleScanner(
        scanEngine = scanEngine,
        permissionChecker = permissionChecker,
        adapterState = adapterMonitor.adapterState,
        logger = logger
    )

    private val connectionFactory = BleConnection.Factory { deviceId ->
        BleConnection(
            BlePeripheralImpl(
                deviceId = deviceId,
                gattEngine = gattEngine,
                permissionChecker = permissionChecker,
                logger = logger
            )
        )
    }

    private val connectionManager = BleConnectionManager(
        adapterMonitor = adapterMonitor,
        bleScanner = bleScanner,
        connectionFactory = connectionFactory,
        logger = logger
    )

    fun createCoordinator(): BleConnectionCoordinator = BleConnectionCoordinatorImpl(connectionManager)
}
