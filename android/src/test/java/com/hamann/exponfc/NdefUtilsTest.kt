package com.hamann.exponfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class NdefUtilsTest {

    private fun recordInput(
        tnf: Int = 0,
        type: List<Int> = emptyList(),
        id: List<Int> = emptyList(),
        payload: List<Int> = emptyList()
    ): NdefRecordInput {
        val input = mockk<NdefRecordInput>()

        every { input.tnf } returns tnf
        every { input.type } returns type
        every { input.id } returns id
        every { input.payload } returns payload

        return input
    }

    private fun messageInput(
        records: List<NdefRecordInput> = emptyList()
    ): NdefMessageInput {
        val input = mockk<NdefMessageInput>()

        every { input.records } returns records

        return input
    }

    private fun textRecord(
        payload: List<Int> = listOf(2, 101, 110, 72, 105)
    ): NdefRecordInput {
        return recordInput(
            tnf = NdefRecord.TNF_WELL_KNOWN.toInt(),
            type = listOf(84),
            payload = payload
        )
    }

    @Test
    fun `record input has expected defaults`() {
        val input = NdefRecordInput()

        assertEquals(0, input.tnf)
        assertTrue(input.type.isEmpty())
        assertTrue(input.id.isEmpty())
        assertTrue(input.payload.isEmpty())
    }

    @Test
    fun `message input has expected defaults`() {
        val input = NdefMessageInput()

        assertTrue(input.records.isEmpty())
    }

    @Test
    fun `record converts to native record`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = listOf(1, 2, 3),
            payload = listOf(2, 101, 110, 72, 105)
        )

        val record = input.toNativeRecord()

        assertEquals(1, record.tnf.toInt())

        assertArrayEquals(
            byteArrayOf(84),
            record.type
        )

        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            record.id
        )

        assertArrayEquals(
            byteArrayOf(2, 101, 110, 72, 105),
            record.payload
        )
    }

    @Test
    fun `empty record converts successfully`() {
        val record = NdefRecordInput().toNativeRecord()

        assertEquals(NdefRecord.TNF_EMPTY, record.tnf)
        assertTrue(record.type.isEmpty())
        assertTrue(record.id.isEmpty())
        assertTrue(record.payload.isEmpty())
    }

    @Test
    fun `record with empty id converts successfully`() {
        val record = textRecord().toNativeRecord()

        assertTrue(record.id.isEmpty())
    }

    @Test
    fun `record with empty payload converts successfully`() {
        val record = textRecord(
            payload = emptyList()
        ).toNativeRecord()

        assertTrue(record.payload.isEmpty())
    }

    @Test
    fun `all unsigned payload bytes convert correctly`() {
        val values = (0..255).toList()

        val record = textRecord(
            payload = values
        ).toNativeRecord()

        assertArrayEquals(
            ByteArray(256) { it.toByte() },
            record.payload
        )
    }

    @Test
    fun `unsigned type bytes convert correctly`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(0, 127, 128, 255)
        )

        val record = input.toNativeRecord()

        assertArrayEquals(
            byteArrayOf(0, 127, -128, -1),
            record.type
        )
    }

    @Test
    fun `unsigned id bytes convert correctly`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = listOf(0, 127, 128, 255)
        )

        val record = input.toNativeRecord()

        assertArrayEquals(
            byteArrayOf(0, 127, -128, -1),
            record.id
        )
    }

    @Test
    fun `negative type byte is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(-1)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `type byte above 255 is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(256)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `negative id byte is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = listOf(-1)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `id byte above 255 is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = listOf(256)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `negative payload byte is rejected`() {
        val input = textRecord(
            payload = listOf(-1)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `payload byte above 255 is rejected`() {
        val input = textRecord(
            payload = listOf(256)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `invalid byte among valid bytes is rejected`() {
        val input = textRecord(
            payload = listOf(0, 127, 256, 255)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `extreme integer byte values are rejected`() {
        for (value in listOf(Int.MIN_VALUE, Int.MAX_VALUE)) {
            val input = textRecord(
                payload = listOf(value)
            )

            assertThrows(NfcError.InvalidNdefRecord::class.java) {
                input.toNativeRecord()
            }
        }
    }

    @Test
    fun `negative TNF is rejected`() {
        val input = recordInput(tnf = -1)

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `reserved TNF is rejected`() {
        val input = recordInput(tnf = 7)

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `TNF above reserved value is rejected`() {
        val input = recordInput(tnf = 8)

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `extreme TNF values are rejected`() {
        for (value in listOf(Int.MIN_VALUE, Int.MAX_VALUE)) {
            val input = recordInput(tnf = value)

            assertThrows(NfcError.InvalidNdefRecord::class.java) {
                input.toNativeRecord()
            }
        }
    }

    @Test
    fun `single record converts to native message`() {
        val input = messageInput(
            records = listOf(textRecord())
        )

        val message = input.toNativeMessage()

        assertEquals(1, message.records.size)

        assertArrayEquals(
            byteArrayOf(84),
            message.records[0].type
        )
    }

    @Test
    fun `multiple records convert to native message`() {
        val input = messageInput(
            records = listOf(
                textRecord(listOf(1)),
                textRecord(listOf(2)),
                textRecord(listOf(3))
            )
        )

        val message = input.toNativeMessage()

        assertEquals(3, message.records.size)
    }

    @Test
    fun `native message preserves record order`() {
        val input = messageInput(
            records = listOf(
                textRecord(listOf(10)),
                textRecord(listOf(20)),
                textRecord(listOf(30))
            )
        )

        val message = input.toNativeMessage()

        assertArrayEquals(
            byteArrayOf(10),
            message.records[0].payload
        )

        assertArrayEquals(
            byteArrayOf(20),
            message.records[1].payload
        )

        assertArrayEquals(
            byteArrayOf(30),
            message.records[2].payload
        )
    }

    @Test
    fun `empty message is rejected`() {
        val input = NdefMessageInput()

        assertThrows(NfcError.InvalidNdefMessage::class.java) {
            input.toNativeMessage()
        }
    }

    @Test
    fun `message containing invalid record is rejected`() {
        val input = messageInput(
            records = listOf(
                textRecord(),
                textRecord(listOf(256)),
                textRecord()
            )
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeMessage()
        }
    }

    @Test
    fun `native record converts to expected map`() {
        val record = NdefRecord(
            NdefRecord.TNF_WELL_KNOWN,
            byteArrayOf(84),
            byteArrayOf(1, 2),
            byteArrayOf(2, 101, 110, 72, 105)
        )

        val expected = mapOf(
            "tnf" to 1,
            "type" to listOf(84),
            "id" to listOf(1, 2),
            "payload" to listOf(2, 101, 110, 72, 105)
        )

        assertEquals(expected, record.toMap())
    }

    @Test
    fun `signed bytes convert to unsigned integers`() {
        val record = NdefRecord(
            NdefRecord.TNF_WELL_KNOWN,
            byteArrayOf(127, -128, -1),
            byteArrayOf(-1),
            byteArrayOf(0, 127, -128, -1)
        )

        val result = record.toMap()

        assertEquals(
            listOf(127, 128, 255),
            result["type"]
        )

        assertEquals(
            listOf(255),
            result["id"]
        )

        assertEquals(
            listOf(0, 127, 128, 255),
            result["payload"]
        )
    }

    @Test
    fun `all signed bytes convert to unsigned integers`() {
        val record = NdefRecord(
            NdefRecord.TNF_WELL_KNOWN,
            byteArrayOf(84),
            byteArrayOf(),
            ByteArray(256) { it.toByte() }
        )

        assertEquals(
            (0..255).toList(),
            record.toMap()["payload"]
        )
    }

    @Test
    fun `empty native record converts to expected map`() {
        val record = NdefRecord(
            NdefRecord.TNF_EMPTY,
            byteArrayOf(),
            byteArrayOf(),
            byteArrayOf()
        )

        val expected = mapOf(
            "tnf" to 0,
            "type" to emptyList<Int>(),
            "id" to emptyList<Int>(),
            "payload" to emptyList<Int>()
        )

        assertEquals(expected, record.toMap())
    }

    @Test
    fun `native message converts to expected map`() {
        val record = textRecord().toNativeRecord()

        val message = NdefMessage(
            arrayOf(record)
        )

        val expected = mapOf(
            "records" to listOf(
                mapOf(
                    "tnf" to 1,
                    "type" to listOf(84),
                    "id" to emptyList<Int>(),
                    "payload" to listOf(2, 101, 110, 72, 105)
                )
            )
        )

        assertEquals(expected, message.toMap())
    }

    @Test
    fun `message map preserves record order`() {
        val first = textRecord(listOf(1)).toNativeRecord()
        val second = textRecord(listOf(2)).toNativeRecord()
        val third = textRecord(listOf(3)).toNativeRecord()

        val message = NdefMessage(
            arrayOf(first, second, third)
        )

        val expected = (1..3).map { value ->
            mapOf(
                "tnf" to 1,
                "type" to listOf(84),
                "id" to emptyList<Int>(),
                "payload" to listOf(value)
            )
        }

        assertEquals(
            expected,
            message.toMap()["records"]
        )
    }

    @Test
    fun `record round trip preserves all fields`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = listOf(0, 128, 255),
            payload = (0..255).toList()
        )

        val result = input.toNativeRecord().toMap()

        assertEquals(input.tnf, result["tnf"])
        assertEquals(input.type, result["type"])
        assertEquals(input.id, result["id"])
        assertEquals(input.payload, result["payload"])
    }

    @Test
    fun `message round trip preserves all records`() {
        val inputs = listOf(
            textRecord(listOf(0, 128, 255)),
            textRecord(listOf(1, 2, 3)),
            NdefRecordInput()
        )

        val message = messageInput(
            records = inputs
        )

        val expected = mapOf(
            "records" to inputs.map {
                mapOf(
                    "tnf" to it.tnf,
                    "type" to it.type,
                    "id" to it.id,
                    "payload" to it.payload
                )
            }
        )

        assertEquals(
            expected,
            message.toNativeMessage().toMap()
        )
    }

    @Test
    fun `serialized message round trip preserves records`() {
        val inputs = listOf(
            textRecord((0..255).toList()),
            textRecord(listOf(1, 2, 3))
        )

        val input = messageInput(records = inputs)

        val original = input.toNativeMessage()
        val serialized = original.toByteArray()
        val reconstructed = NdefMessage(serialized)

        val expected = mapOf(
            "records" to inputs.map {
                mapOf(
                    "tnf" to it.tnf,
                    "type" to it.type,
                    "id" to it.id,
                    "payload" to it.payload
                )
            }
        )

        assertEquals(expected, reconstructed.toMap())
    }

    @Test
    fun `native record rejects standalone TNF unchanged`() {
        assertThrows(IllegalArgumentException::class.java) {
            NdefRecord(
                NdefRecord.TNF_UNCHANGED,
                byteArrayOf(),
                byteArrayOf(),
                byteArrayOf()
            )
        }
    }

    @Test
    fun `standalone TNF unchanged is rejected`() {
        val input = recordInput(tnf = 6)

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `empty TNF rejects nonempty type`() {
        val input = recordInput(
            tnf = 0,
            type = listOf(84)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `empty TNF rejects nonempty id`() {
        val input = recordInput(
            tnf = 0,
            id = listOf(1)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `empty TNF rejects nonempty payload`() {
        val input = recordInput(
            tnf = 0,
            payload = listOf(1)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `unknown TNF accepts empty type`() {
        val input = recordInput(
            tnf = 5,
            id = listOf(1, 2),
            payload = listOf(128, 255)
        )

        val record = input.toNativeRecord()

        assertEquals(NdefRecord.TNF_UNKNOWN, record.tnf)
        assertTrue(record.type.isEmpty())
        assertArrayEquals(byteArrayOf(1, 2), record.id)
        assertArrayEquals(byteArrayOf(-128, -1), record.payload)
    }

    @Test
    fun `unknown TNF rejects nonempty type`() {
        val input = recordInput(
            tnf = 5,
            type = listOf(84)
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `MIME media record converts successfully`() {
        val input = recordInput(
            tnf = 2,
            type = "application/json".encodeToByteArray()
                .map { it.toInt() and 0xFF },
            payload = listOf(123, 125)
        )

        val record = input.toNativeRecord()

        assertEquals(NdefRecord.TNF_MIME_MEDIA, record.tnf)
        assertEquals("application/json", String(record.type))
    }

    @Test
    fun `absolute URI record converts successfully`() {
        val input = recordInput(
            tnf = 3,
            type = "https://example.com".encodeToByteArray()
                .map { it.toInt() and 0xFF }
        )

        val record = input.toNativeRecord()

        assertEquals(NdefRecord.TNF_ABSOLUTE_URI, record.tnf)
        assertEquals("https://example.com", String(record.type))
    }

    @Test
    fun `external type record converts successfully`() {
        val input = recordInput(
            tnf = 4,
            type = "example.com:custom".encodeToByteArray()
                .map { it.toInt() and 0xFF },
            payload = listOf(1, 2, 3)
        )

        val record = input.toNativeRecord()

        assertEquals(NdefRecord.TNF_EXTERNAL_TYPE, record.tnf)
        assertEquals("example.com:custom", String(record.type))
    }

    @Test
    fun `type with 255 bytes survives serialization`() {
        val input = recordInput(
            tnf = 1,
            type = List(255) { 84 }
        )

        val original = input.toNativeRecord()
        val message = NdefMessage(arrayOf(original))
        val reconstructed = NdefMessage(message.toByteArray())

        assertArrayEquals(
            original.type,
            reconstructed.records[0].type
        )
    }

    @Test
    fun `id with 255 bytes survives serialization`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = List(255) { it }
        )

        val original = input.toNativeRecord()
        val message = NdefMessage(arrayOf(original))
        val reconstructed = NdefMessage(message.toByteArray())

        assertArrayEquals(
            original.id,
            reconstructed.records[0].id
        )
    }

    @Test
    fun `payload with 256 bytes survives serialization`() {
        val input = textRecord(
            payload = (0..255).toList()
        )

        val original = input.toNativeRecord()
        val message = NdefMessage(arrayOf(original))
        val reconstructed = NdefMessage(message.toByteArray())

        assertArrayEquals(
            original.payload,
            reconstructed.records[0].payload
        )
    }

    @Test
    fun `type with 256 bytes is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = List(256) { 84 }
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `id with 256 bytes is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = List(256) { it }
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `type significantly exceeding maximum length is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = List(1024) { 84 }
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `id significantly exceeding maximum length is rejected`() {
        val input = recordInput(
            tnf = 1,
            type = listOf(84),
            id = List(1024) { 1 }
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeRecord()
        }
    }

    @Test
    fun `payload length boundaries survive serialization`() {
        for (size in listOf(0, 1, 254, 255, 256, 257, 1024, 4096)) {
            val payload = List(size) { it % 256 }

            val input = textRecord(payload = payload)

            val original = messageInput(
                records = listOf(input)
            ).toNativeMessage()

            val reconstructed = NdefMessage(
                original.toByteArray()
            )

            assertEquals(
                "Payload length mismatch for size $size",
                size,
                reconstructed.records[0].payload.size
            )

            assertArrayEquals(
                "Payload content mismatch for size $size",
                ByteArray(size) { (it % 256).toByte() },
                reconstructed.records[0].payload
            )
        }
    }

    @Test
    fun `message containing oversized type rejects invalid record`() {
        val input = messageInput(
            records = listOf(
                textRecord(),
                recordInput(
                    tnf = 1,
                    type = List(256) { 84 }
                )
            )
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeMessage()
        }
    }

    @Test
    fun `message containing oversized id rejects invalid record`() {
        val input = messageInput(
            records = listOf(
                textRecord(),
                recordInput(
                    tnf = 1,
                    type = listOf(84),
                    id = List(256) { 1 }
                )
            )
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeMessage()
        }
    }

    @Test
    fun `message containing structurally invalid record preserves record error`() {
        val input = messageInput(
            records = listOf(
                textRecord(),
                recordInput(
                    tnf = 0,
                    payload = listOf(1)
                )
            )
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeMessage()
        }
    }

    @Test
    fun `message containing unchanged TNF rejects invalid record`() {
        val input = messageInput(
            records = listOf(
                textRecord(),
                recordInput(tnf = 6)
            )
        )

        assertThrows(NfcError.InvalidNdefRecord::class.java) {
            input.toNativeMessage()
        }
    }
}