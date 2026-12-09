package dev.scrcpydroid.core.adb.usb

import okio.Buffer
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

private const val HEADER_SIZE = 24
private const val MAX_PAYLOAD = 1024 * 1024
private const val TRANSFER_SIZE = 16 * 1024

internal interface AdbUsbBulk {
    val maxOutputPacketSize: Int
    fun read(buffer: ByteArray, offset: Int, length: Int): Int
    fun write(buffer: ByteArray, offset: Int, length: Int): Int
}

private fun payloadSize(command: Int, size: Int, magic: Int): Int {
    if (magic != command.inv() || size !in 0..MAX_PAYLOAD) {
        throw IOException("Invalid USB ADB packet header")
    }
    return size
}

private fun ByteArray.getIntLeAt(index: Int): Int {
    var result = 0
    repeat(4) { byte -> result = result or ((this[index + byte].toInt() and 0xff) shl (byte * 8)) }
    return result
}

private fun Buffer.getIntLeAt(index: Int): Int {
    var result = 0
    repeat(4) { byte -> result = result or ((this[index.toLong() + byte].toInt() and 0xff) shl (byte * 8)) }
    return result
}

internal class AdbUsbInput(private val bulk: AdbUsbBulk) : InputStream() {
    private val header = ByteArray(HEADER_SIZE)
    private val chunk = ByteArray(TRANSFER_SIZE)
    private var current = header
    private var cursor = HEADER_SIZE
    private var end = HEADER_SIZE
    private var remaining = 0
    private var ended = false

    override fun read(): Int {
        val byte = ByteArray(1)
        return if (read(byte, 0, 1) == -1) -1 else byte[0].toInt() and 0xff
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
        if (length == 0) return 0
        if (ended) return -1
        if (cursor == end) {
            cursor = 0
            if (remaining == 0) {
                current = header
                end = HEADER_SIZE
                if (!readBlock(header, end)) {
                    ended = true
                    return -1
                }
                remaining = payloadSize(header.getIntLeAt(0), header.getIntLeAt(12), header.getIntLeAt(20))
            } else {
                current = chunk
                end = minOf(remaining, chunk.size)
                if (!readBlock(chunk, end)) throw IOException("USB ADB payload was interrupted")
                remaining -= end
            }
        }
        val count = minOf(length, end - cursor)
        current.copyInto(buffer, offset, cursor, cursor + count)
        cursor += count
        return count
    }

    private fun readBlock(buffer: ByteArray, size: Int): Boolean {
        var offset = 0
        while (offset < size) {
            val count = bulk.read(buffer, offset, size - offset)
            if (count < 0) {
                if (offset == 0) return false
                throw IOException("USB ADB packet was interrupted")
            }
            if (count == 0 || count > size - offset) throw IOException("Invalid USB ADB read length")
            offset += count
        }
        return true
    }
}

internal class AdbUsbOutput(private val bulk: AdbUsbBulk) : OutputStream() {
    private val pending = Buffer()
    private val emptyPacket = ByteArray(1)

    override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

    @Synchronized
    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        pending.write(buffer, offset, length)
        while (pending.size >= HEADER_SIZE) {
            val payload = payloadSize(pending.getIntLeAt(0), pending.getIntLeAt(12), pending.getIntLeAt(20))
            if (pending.size < HEADER_SIZE + payload) return
            send(pending.readByteArray(HEADER_SIZE.toLong()))
            if (payload != 0) send(pending.readByteArray(payload.toLong()))
        }
    }

    private fun send(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val length = minOf(TRANSFER_SIZE, bytes.size - offset)
            val count = bulk.write(bytes, offset, length)
            if (count != length) throw IOException("USB ADB write was interrupted")
            offset += count
        }
        if (bytes.size % bulk.maxOutputPacketSize == 0 && bulk.write(emptyPacket, 0, 0) != 0) {
            throw IOException("USB ADB transfer could not be terminated")
        }
    }
}
