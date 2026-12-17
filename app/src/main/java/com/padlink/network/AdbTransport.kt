package com.padlink.network

enum class AdbFailureReason {
    INVALID_INPUT,
    TIMEOUT,
    AUTH_REFUSED,
    ADB_OFF,
    PAIRING_REQUIRED,
    PUSH_FAILED,
    UNKNOWN
}

sealed interface AdbStartResult {
    data class Success(val serverDeviceId: Int) : AdbStartResult
    data class Failure(
        val reason: AdbFailureReason,
        val userMessage: String,
        val technicalDetail: String
    ) : AdbStartResult
}

interface AdbTransport {
    val transportName: String
    val supportsPairing: Boolean

    suspend fun startServer(host: String, adbPort: Int, deviceId: Int): AdbStartResult
    suspend fun stopServer(host: String, adbPort: Int?)
}
