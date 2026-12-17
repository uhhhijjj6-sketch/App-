package com.padlink.network

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class PadSender(
    host: String,
    private val port: Int = ClassicAdbTransport.UDP_PORT
) {
    private val socket = DatagramSocket()
    private val addr = InetAddress.getByName(host)
    private val exec = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "PadSender-UDP").apply { isDaemon = true }
    }

    private val stateLock = Any()
    private var buttons = 0

    private var touchLx = 0f
    private var touchLy = 0f
    private var touchRx = 0f
    private var touchRy = 0f
    private var gyroLx = 0f
    private var gyroLy = 0f
    private var gyroRx = 0f
    private var gyroRy = 0f
    private var triggerL = 0f
    private var triggerR = 0f

    private val txStateBuf = ByteArray(10)
    private val txStatePkt = DatagramPacket(txStateBuf, txStateBuf.size, addr, port)
    private val txKeyBuf = ByteArray(4)
    private val txKeyPkt = DatagramPacket(txKeyBuf, txKeyBuf.size, addr, port)
    private val quitPkt = DatagramPacket(byteArrayOf(-1), 1, addr, port)

    private var seq = 0
    private val closed = AtomicBoolean(false)
    private val packetsSentThisSecond = AtomicInteger(0)
    private val sendStateTask = Runnable { sendStateNow() }
    private val heartbeatFuture: ScheduledFuture<*>

    @Volatile
    var lastPacketsPerSecond: Int = 0
        private set

    init {
        heartbeatFuture = exec.scheduleAtFixedRate(sendStateTask, 100, 100, TimeUnit.MILLISECONDS)
        exec.scheduleAtFixedRate({
            lastPacketsPerSecond = packetsSentThisSecond.getAndSet(0)
        }, 1, 1, TimeUnit.SECONDS)
    }

    fun isButtonDown(bit: Int): Boolean = synchronized(stateLock) {
        ((buttons ushr bit) and 1) != 0
    }

    fun setButton(bit: Int, down: Boolean) {
        if (closed.get()) return
        synchronized(stateLock) {
            buttons = if (down) buttons or (1 shl bit) else buttons and (1 shl bit).inv()
        }
        exec.execute(sendStateTask)
    }

    fun setDpad(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
        if (closed.get()) return
        synchronized(stateLock) {
            val mask = (1 shl com.padlink.model.Btn.UP) or
                (1 shl com.padlink.model.Btn.DOWN) or
                (1 shl com.padlink.model.Btn.LEFT) or
                (1 shl com.padlink.model.Btn.RIGHT)
            var next = buttons and mask.inv()
            if (up) next = next or (1 shl com.padlink.model.Btn.UP)
            if (down) next = next or (1 shl com.padlink.model.Btn.DOWN)
            if (left) next = next or (1 shl com.padlink.model.Btn.LEFT)
            if (right) next = next or (1 shl com.padlink.model.Btn.RIGHT)
            buttons = next
        }
        exec.execute(sendStateTask)
    }

    fun setLeftStick(x: Float, y: Float) {
        if (closed.get()) return
        synchronized(stateLock) {
            touchLx = x
            touchLy = y
        }
        exec.execute(sendStateTask)
    }

    fun setRightStick(x: Float, y: Float) {
        if (closed.get()) return
        synchronized(stateLock) {
            touchRx = x
            touchRy = y
        }
        exec.execute(sendStateTask)
    }

    fun setGyroOffset(leftStick: Boolean, x: Float, y: Float) {
        if (closed.get()) return
        synchronized(stateLock) {
            if (leftStick) {
                gyroLx = x
                gyroLy = y
            } else {
                gyroRx = x
                gyroRy = y
            }
        }
        exec.execute(sendStateTask)
    }

    fun clearGyroOffsets() {
        if (closed.get()) return
        synchronized(stateLock) {
            gyroLx = 0f
            gyroLy = 0f
            gyroRx = 0f
            gyroRy = 0f
        }
        exec.execute(sendStateTask)
    }

    fun setTrigger(left: Boolean, value: Float) {
        if (closed.get()) return
        val clamped = value.coerceIn(0f, 1f)
        synchronized(stateLock) {
            if (left) triggerL = clamped else triggerR = clamped
        }
        exec.execute(sendStateTask)
    }

    fun sendKey(keyCode: Int, down: Boolean) {
        if (closed.get() || keyCode <= 0) return
        exec.execute {
            sendKeyNow(keyCode, down)
        }
    }

    fun sendMacroCombo(keyCodes: List<Int>, down: Boolean) {
        if (closed.get() || keyCodes.isEmpty()) return
        exec.execute {
            if (down) {
                for (i in keyCodes.indices) {
                    sendKeyNow(keyCodes[i], true)
                }
            } else {
                for (i in keyCodes.indices.reversed()) {
                    sendKeyNow(keyCodes[i], false)
                }
            }
        }
    }

    private fun sendKeyNow(keyCode: Int, down: Boolean) {
        if (closed.get()) return
        try {
            txKeyBuf[0] = 0x02
            txKeyBuf[1] = ((keyCode ushr 8) and 0xFF).toByte()
            txKeyBuf[2] = (keyCode and 0xFF).toByte()
            txKeyBuf[3] = if (down) 1 else 0
            socket.send(txKeyPkt)
            packetsSentThisSecond.incrementAndGet()
        } catch (_: Exception) {
        }
    }

    private fun sendStateNow() {
        if (closed.get()) return
        val b: Int
        val lx: Float
        val ly: Float
        val rx: Float
        val ry: Float
        val lt: Float
        val rt: Float

        synchronized(stateLock) {
            b = buttons
            lx = (touchLx + gyroLx).coerceIn(-1f, 1f)
            ly = (touchLy + gyroLy).coerceIn(-1f, 1f)
            rx = (touchRx + gyroRx).coerceIn(-1f, 1f)
            ry = (touchRy + gyroRy).coerceIn(-1f, 1f)
            lt = triggerL
            rt = triggerR
        }

        val currentSeq = seq
        seq = (seq + 1) and 0xFFFF

        txStateBuf[0] = ((currentSeq ushr 8) and 0xFF).toByte()
        txStateBuf[1] = (currentSeq and 0xFF).toByte()
        txStateBuf[2] = ((b ushr 8) and 0xFF).toByte()
        txStateBuf[3] = (b and 0xFF).toByte()
        txStateBuf[4] = (lx * 127f).roundToInt().toByte()
        txStateBuf[5] = (ly * 127f).roundToInt().toByte()
        txStateBuf[6] = (rx * 127f).roundToInt().toByte()
        txStateBuf[7] = (ry * 127f).roundToInt().toByte()
        txStateBuf[8] = (lt * 255f).roundToInt().toByte()
        txStateBuf[9] = (rt * 255f).roundToInt().toByte()

        try {
            socket.send(txStatePkt)
            packetsSentThisSecond.incrementAndGet()
        } catch (_: Exception) {
        }
    }

    fun disconnect() {
        if (!closed.compareAndSet(false, true)) return
        heartbeatFuture.cancel(false)
        exec.execute {
            try {
                repeat(3) {
                    socket.send(quitPkt)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
        exec.shutdown()
    }
}
