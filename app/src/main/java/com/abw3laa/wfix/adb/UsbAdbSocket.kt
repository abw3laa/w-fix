package com.abw3laa.wfix.adb

import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import kotlin.math.min

/**
 * Socket-shaped adapter around USB bulk endpoints. It allows the pure-Java ADB
 * protocol layer to run on an Android USB Host connection without opening a TCP socket.
 */
class UsbAdbSocket(
    private val connection: UsbDeviceConnection,
    private val inputEndpoint: UsbEndpoint,
    private val outputEndpoint: UsbEndpoint
) : Socket() {
    private val input = UsbInputStream(connection, inputEndpoint)
    private val output = UsbOutputStream(connection, outputEndpoint)
    @Volatile private var closed = false

    override fun getInputStream(): InputStream = input
    override fun getOutputStream(): OutputStream = output
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun isConnected(): Boolean = !closed
    override fun isClosed(): Boolean = closed

    override fun close() {
        if (!closed) {
            closed = true
            runCatching { input.close() }
            runCatching { output.close() }
            connection.close()
        }
    }
}

private class UsbInputStream(
    private val connection: UsbDeviceConnection,
    private val endpoint: UsbEndpoint
) : InputStream() {
    @Volatile private var closed = false

    override fun read(): Int {
        val one = ByteArray(1)
        val count = read(one, 0, 1)
        return if (count < 0) -1 else one[0].toInt() and 0xff
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) return -1
        require(offset >= 0 && length >= 0 && offset + length <= buffer.size)
        if (length == 0) return 0

        // ADB's negotiated max payload is 4096 in the bundled protocol layer.
        // Reads remain bounded so larger caller buffers do not overflow USB transfers.
        val requestLength = min(length, 16 * 1024)
        while (!closed) {
            val count = connection.bulkTransfer(endpoint, buffer, offset, requestLength, 30_000)
            if (count > 0) return count
            if (count < 0) throw IOException("USB ADB read failed or timed out")
        }
        return -1
    }

    override fun close() { closed = true }
}

private class UsbOutputStream(
    private val connection: UsbDeviceConnection,
    private val endpoint: UsbEndpoint
) : OutputStream() {
    @Volatile private var closed = false

    override fun write(value: Int) {
        write(byteArrayOf(value.toByte()), 0, 1)
    }

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (closed) throw IOException("USB ADB output is closed")
        require(offset >= 0 && length >= 0 && offset + length <= buffer.size)
        var written = 0
        while (written < length) {
            val count = connection.bulkTransfer(
                endpoint,
                buffer,
                offset + written,
                length - written,
                30_000
            )
            if (count <= 0) throw IOException("USB ADB write failed or timed out")
            written += count
        }
    }

    override fun close() { closed = true }
}
