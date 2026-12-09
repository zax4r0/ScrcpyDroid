package dev.scrcpydroid.core.adb.usb

import dadb.AdbKeyPair
import dev.scrcpydroid.core.adb.DeviceAdb
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class UsbAdbFramingTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test fun splitsHeaderAndAlignedPayloadAndSendsZeroLengthPacket() {
        val cable = FakeCable()
        val output = AdbUsbOutput(cable)
        val payload = ByteArray(512) { 1 }
        val bytes = packet(WRTE, 2, 1, payload)
        output.write(bytes, 0, 20)
        output.write(bytes, 20, bytes.size - 20)
        assertEquals(listOf(24, 512, 0), cable.writes.map(ByteArray::size))
        assertArrayEquals(payload, cable.writes[1])
    }

    @Test fun readsHeaderAndLargePayloadWithoutMixingUsbTransferBoundaries() {
        val cable = FakeCable(maxRead = 8_192)
        val bytes = packet(WRTE, 2, 1, ByteArray(30_000) { (it % 251).toByte() })
        cable.reply(bytes)
        cable.incoming.add(ByteArray(0))
        assertArrayEquals(bytes, AdbUsbInput(cable).readBytes())
        assertEquals(listOf(24, 16_384, 8_192, 13_616, 5_424, 24), cable.readRequests.toList())
    }

    @Test(expected = IOException::class)
    fun rejectsOversizedAdbPayloadBeforeReadingIt() {
        val cable = FakeCable()
        cable.incoming.add(Buffer().writeIntLe(WRTE).writeIntLe(1).writeIntLe(2)
            .writeIntLe(Int.MAX_VALUE).writeIntLe(0).writeIntLe(WRTE.inv()).readByteArray())
        AdbUsbInput(cable).read()
    }

    @Test fun authorizesAndRunsAShellCommandThroughTheActualAdbAdapter() {
        val cable = FakeCable(emulateDevice = true)
        val socket = object : Socket() {
            val source = AdbUsbInput(cable)
            val sink = AdbUsbOutput(cable)
            override fun getInputStream() = source
            override fun getOutputStream() = sink
            override fun close() {
                cable.incoming.offer(ByteArray(0))
            }
        }
        val privateFile = temporary.root.resolve("adbkey")
        val publicFile = temporary.root.resolve("adbkey.pub")
        AdbKeyPair.generate(privateFile, publicFile)
        val connection = UsbAdbConnection(socket, AdbKeyPair.read(privateFile, publicFile))
        DeviceAdb(connection::open, connection::close).use { adb ->
            val response = adb.shell("getprop ro.product.model")
            assertEquals("USB Target", response.output.trim())
            assertEquals(0, response.exitCode)
            assertEquals(256, cable.authSignatureSize)
            assertTrue(cable.receivedPublicKey)
        }
    }

    private class FakeCable(private val emulateDevice: Boolean = false, private val maxRead: Int = Int.MAX_VALUE) : AdbUsbBulk {
        override val maxOutputPacketSize = 512
        val writes = mutableListOf<ByteArray>()
        val readRequests = mutableListOf<Int>()
        val incoming = LinkedBlockingQueue<ByteArray>()
        var authSignatureSize = 0
        var receivedPublicKey = false
        private var unread = Buffer()
        private var command = 0
        private var id = 0
        private var expectedPayload = 0
        private val payload = Buffer()

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            readRequests.add(length)
            if (unread.size == 0L) {
                val next = incoming.poll(2, TimeUnit.SECONDS) ?: throw IOException("Missing simulated USB reply")
                if (next.isEmpty()) return -1
                unread = Buffer().write(next)
            }
            val count = minOf(length, unread.size.toInt(), maxRead)
            unread.readByteArray(count.toLong()).copyInto(buffer, offset)
            return count
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int): Int {
            val bytes = buffer.copyOfRange(offset, offset + length)
            writes.add(bytes)
            if (!emulateDevice || length == 0) return length
            if (expectedPayload == 0) {
                val header = Buffer().write(bytes)
                command = header.readIntLe()
                id = header.readIntLe()
                header.readIntLe()
                expectedPayload = header.readIntLe()
                if (expectedPayload == 0) respond(ByteArray(0))
            } else {
                payload.write(bytes)
                if (payload.size == expectedPayload.toLong()) {
                    expectedPayload = 0
                    respond(payload.readByteArray())
                }
            }
            return length
        }

        private fun respond(data: ByteArray) {
            when (command) {
                CNXN -> reply(packet(AUTH, 1, 0, ByteArray(20) { (it + 1).toByte() }))
                AUTH -> when (id) {
                    2 -> {
                        authSignatureSize = data.size
                        reply(packet(AUTH, 1, 0, ByteArray(20) { (it + 2).toByte() }))
                    }
                    3 -> {
                        receivedPublicKey = data.size > 256
                        reply(packet(CNXN, 0x01000000, 1_048_576, "device::features=shell_v2;".toByteArray()))
                    }
                    else -> throw IOException("Unexpected ADB authorization command")
                }
                OPEN -> {
                    reply(packet(OKAY, 42, id))
                    reply(packet(WRTE, 42, id, "USB Target\n\n__scrcpydroid_exit__0\n".toByteArray()))
                }
            }
        }

        fun reply(bytes: ByteArray) {
            incoming.add(bytes.copyOfRange(0, 24))
            if (bytes.size > 24) incoming.add(bytes.copyOfRange(24, bytes.size))
        }
    }

    private companion object {
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val WRTE = 0x45545257

        fun packet(command: Int, first: Int, second: Int, data: ByteArray = byteArrayOf()): ByteArray =
            Buffer().writeIntLe(command).writeIntLe(first).writeIntLe(second).writeIntLe(data.size)
                .writeIntLe(data.sumOf { it.toInt() and 0xff }).writeIntLe(command.inv()).write(data)
                .readByteArray()
    }
}
