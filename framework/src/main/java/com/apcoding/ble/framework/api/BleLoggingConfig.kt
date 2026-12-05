/*
 * Created by AmOL-PiNGALE on 05/12/26, 10:32 am
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import com.apcoding.logger.api.LogFileConfig
import com.apcoding.logger.api.LogFormat
import com.apcoding.logger.api.LogLevel
import com.apcoding.logger.api.LoggerConfig

/**
 * Minimum priority levels for APCoding BLE framework logging.
 */
enum class BleLogLevel {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
    ASSERT
}

/**
 * Supported file output formats when file logging is enabled.
 */
enum class BleLogFormat {
    TXT,
    HTML
}

/**
 * Configuration flags controlling APCoding BLE framework logging behavior.
 *
 * @property isEnabled Master switch for console and file logging.
 * @property consoleMinLogLevel Minimum level sent to Logcat in debug builds.
 * @property isFileLoggingEnabled Enables asynchronous sandboxed file logging.
 * @property fileMinLogLevel Minimum level written to log files when file logging is enabled.
 * @property fileFormat Output format for log files. Defaults to [BleLogFormat.HTML] when
 *   [isFileLoggingEnabled] is `true`, otherwise [BleLogFormat.TXT].
 * @property fileNamePrefix Prefix used for generated log files.
 */
data class BleLoggingConfig(
    val isEnabled: Boolean = true,
    val consoleMinLogLevel: BleLogLevel = BleLogLevel.DEBUG,
    val isFileLoggingEnabled: Boolean = false,
    val fileMinLogLevel: BleLogLevel = BleLogLevel.DEBUG,
    val fileFormat: BleLogFormat = if (isFileLoggingEnabled) BleLogFormat.HTML else BleLogFormat.TXT,
    val fileNamePrefix: String = "APCodingBLE"
) {
    internal fun toLoggerConfig(): LoggerConfig = LoggerConfig(
        isEnabled = isEnabled,
        consoleMinLogLevel = consoleMinLogLevel.toLogLevel(),
        isFileLoggingEnabled = isFileLoggingEnabled,
        fileMinLogLevel = fileMinLogLevel.toLogLevel(),
        fileConfig = LogFileConfig(
            fileNamePrefix = fileNamePrefix,
            format = fileFormat.toLogFormat()
        )
    )
}

private fun BleLogLevel.toLogLevel(): LogLevel = when (this) {
    BleLogLevel.VERBOSE -> LogLevel.VERBOSE
    BleLogLevel.DEBUG -> LogLevel.DEBUG
    BleLogLevel.INFO -> LogLevel.INFO
    BleLogLevel.WARN -> LogLevel.WARN
    BleLogLevel.ERROR -> LogLevel.ERROR
    BleLogLevel.ASSERT -> LogLevel.ASSERT
}

private fun BleLogFormat.toLogFormat(): LogFormat = when (this) {
    BleLogFormat.TXT -> LogFormat.TXT
    BleLogFormat.HTML -> LogFormat.HTML
}
