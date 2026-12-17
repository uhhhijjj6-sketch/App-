package com.padlink.network

import android.content.Context
import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.io.File
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ClassicAdbTransport(private val appContext: Context) : AdbTransport {

    override val transportName: String = "Classic Network ADB (dadb)"
    override val supportsPairing: Boolean = false

    companion object {
        const val UDP_PORT = 7777
        private const val REMOTE_APK = "/data/local/tmp/padlink.apk"
        private const val SERVER_CLASS = "com.padlink.server.Server"
    }

    private fun getOrCreateKeyPair(): AdbKeyPair {
        val priv = File(appContext.filesDir, "adbkey")
        val pub = File(appContext.filesDir, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) {
            AdbKeyPair.generate(priv, pub)
        }
        return AdbKeyPair.read(priv, pub)
    }

    override suspend fun startServer(host: String, adbPort: Int, deviceId: Int): AdbStartResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty() || adbPort !in 1..65535) {
                return@withContext AdbStartResult.Failure(
                    reason = AdbFailureReason.INVALID_INPUT,
                    userMessage = "Enter a valid IP address and ADB port (1–65535).",
                    technicalDetail = "host='$cleanHost', port=$adbPort"
                )
            }

            sendUdpQuit(cleanHost)
            Thread.sleep(200)

            try {
                val apkFile = File(appContext.applicationInfo.sourceDir)
                if (!apkFile.exists()) {
                    return@withContext AdbStartResult.Failure(
                        reason = AdbFailureReason.PUSH_FAILED,
                        userMessage = "Could not locate app APK to push to the TV.",
                        technicalDetail = "Missing sourceDir: ${apkFile.absolutePath}"
                    )
                }

                Dadb.create(cleanHost, adbPort, getOrCreateKeyPair()).use { adb ->
                    adb.shell("pkill -f $SERVER_CLASS >/dev/null 2>&1 || true")
                    adb.shell("rm -f $REMOTE_APK")
                    adb.push(apkFile, REMOTE_APK)
                    adb.shell("chmod 444 $REMOTE_APK")
                    adb.shell(
                        "CLASSPATH=$REMOTE_APK nohup app_process / $SERVER_CLASS $deviceId " +
                            "</dev/null >/dev/null 2>&1 &"
                    )
                }

                Thread.sleep(750)
                AdbStartResult.Success(deviceId)
            } catch (t: Throwable) {
                classifyException(t, adbPort)
            }
        }

    override suspend fun stopServer(host: String, adbPort: Int?) {
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty()) return@withContext
            sendUdpQuit(cleanHost)
            if (adbPort != null && adbPort in 1..65535) {
                try {
                    Dadb.create(cleanHost, adbPort, getOrCreateKeyPair()).use { adb ->
                        adb.shell("pkill -f $SERVER_CLASS >/dev/null 2>&1 || true")
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun sendUdpQuit(host: String) {
        try {
            DatagramSocket().use { socket ->
                val addr = InetAddress.getByName(host)
                val pkt = DatagramPacket(byteArrayOf(-1), 1, addr, UDP_PORT)
                repeat(2) {
                    socket.send(pkt)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun classifyException(t: Throwable, port: Int): AdbStartResult.Failure {
        val msg = (t.message ?: t.javaClass.simpleName).lowercase()
        val detail = "${t.javaClass.simpleName}: ${t.message ?: "no detail"}"

        return when {
            t is UnknownHostException -> AdbStartResult.Failure(
                reason = AdbFailureReason.INVALID_INPUT,
                userMessage = "Invalid IP address or hostname.",
                technicalDetail = detail
            )

            t is SocketTimeoutException || "timeout" in msg || "timed out" in msg -> AdbStartResult.Failure(
                reason = AdbFailureReason.TIMEOUT,
                userMessage = "Connection timed out. Are the phone and TV on the same Wi-Fi network, and is the IP correct?",
                technicalDetail = detail
            )

            t is ConnectException || "refused" in msg || "econnrefused" in msg -> AdbStartResult.Failure(
                reason = AdbFailureReason.ADB_OFF,
                userMessage = "Connection refused on port $port. Make sure Network/ADB debugging is enabled on the TV (usually port 5555).",
                technicalDetail = detail
            )

            "auth" in msg || "signature" in msg || "public" in msg || "denied" in msg -> AdbStartResult.Failure(
                reason = AdbFailureReason.AUTH_REFUSED,
                userMessage = "ADB authorization was refused or timed out. Look at the TV screen, tick \"Always allow from this computer\", and tap Allow.",
                technicalDetail = detail
            )

            (t is EOFException || "tls" in msg || "ssl" in msg || "closed" in msg) && port != 5555 -> AdbStartResult.Failure(
                reason = AdbFailureReason.PAIRING_REQUIRED,
                userMessage = "Your TV appears to use Android 11+ pairing-based Wireless Debugging (random port $port). PadLink currently supports classic Network ADB (port 5555 without pairing).",
                technicalDetail = detail
            )

            t is EOFException -> AdbStartResult.Failure(
                reason = AdbFailureReason.AUTH_REFUSED,
                userMessage = "The TV closed the ADB handshake. Accept the \"Allow USB debugging\" prompt on the TV (tick Always allow) and retry.",
                technicalDetail = detail
            )

            else -> AdbStartResult.Failure(
                reason = AdbFailureReason.UNKNOWN,
                userMessage = "Could not start PadLink on the TV: ${t.message ?: t.javaClass.simpleName}",
                technicalDetail = detail
            )
        }
    }
}
