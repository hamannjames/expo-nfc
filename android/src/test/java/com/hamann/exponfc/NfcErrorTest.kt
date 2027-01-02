package com.hamann.exponfc

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.assertTrue
import kotlin.reflect.full.primaryConstructor

class NfcErrorTest {

    private fun assertError(
        error: NfcError,
        expectedCode: String,
        expectedMessage: String
    ) {
        assertEquals(expectedCode, error.code)
        assertEquals(expectedMessage, error.message)
    }

    @Test
    fun `not supported error`() {
        assertError(
            NfcError.NotSupported(),
            "NFC_NOT_SUPPORTED",
            "NFC is not supported on this device"
        )
    }

    @Test
    fun `not enabled error`() {
        assertError(
            NfcError.NotEnabled(),
            "NFC_NOT_ENABLED",
            "NFC is disabled"
        )
    }

    @Test
    fun `no active activity error`() {
        assertError(
            NfcError.NoActiveActivity(),
            "NFC_NO_ACTIVE_ACTIVITY",
            "No active Android activity"
        )
    }

    @Test
    fun `session already active error`() {
        assertError(
            NfcError.SessionAlreadyActive(),
            "NFC_SESSION_ALREADY_ACTIVE",
            "An NFC session is already active"
        )
    }

    @Test
    fun `session cancelled error`() {
        assertError(
            NfcError.SessionCancelled(),
            "NFC_SESSION_CANCELLED",
            "The NFC session was cancelled"
        )
    }

    @Test
    fun `ndef not supported error`() {
        assertError(
            NfcError.NdefNotSupported(),
            "NFC_NDEF_NOT_SUPPORTED",
            "Tag does not support NDEF"
        )
    }

    @Test
    fun `tag read only error`() {
        assertError(
            NfcError.TagReadOnly(),
            "NFC_TAG_READ_ONLY",
            "Tag is read-only"
        )
    }

    @Test
    fun `insufficient capacity error`() {
        assertError(
            NfcError.InsufficientCapacity(256, 128),
            "NFC_INSUFFICIENT_CAPACITY",
            "Message requires 256 bytes, but tag supports 128 bytes"
        )
    }

    @Test
    fun `insufficient capacity error with zero available bytes`() {
        assertError(
            NfcError.InsufficientCapacity(128, 0),
            "NFC_INSUFFICIENT_CAPACITY",
            "Message requires 128 bytes, but tag supports 0 bytes"
        )
    }

    @Test
    fun `insufficient capacity error with large values`() {
        assertError(
            NfcError.InsufficientCapacity(65536, 32768),
            "NFC_INSUFFICIENT_CAPACITY",
            "Message requires 65536 bytes, but tag supports 32768 bytes"
        )
    }

    @Test
    fun `invalid ndef message error`() {
        assertError(
            NfcError.InvalidNdefMessage(),
            "NFC_INVALID_NDEF_MESSAGE",
            "Invalid NDEF message"
        )
    }

    @Test
    fun `invalid ndef record error`() {
        assertError(
            NfcError.InvalidNdefRecord(),
            "NFC_INVALID_NDEF_RECORD",
            "Invalid NDEF record"
        )
    }

    @Test
    fun `unexpected session result error`() {
        assertError(
            NfcError.UnexpectedSessionResult(),
            "NFC_UNEXPECTED_SESSION_RESULT",
            "Unexpected NFC session result"
        )
    }

    @Test
    fun `no ndef message error`() {
        assertError(
            NfcError.NoNdefMessage(),
            "NFC_NO_NDEF_MESSAGE",
            "Tag contains no NDEF message"
        )
    }

    @Test
    fun `all error codes are unique`() {
        val errors = NfcError::class.sealedSubclasses.map { subclass ->
            when (subclass) {
                NfcError.InsufficientCapacity::class ->
                    NfcError.InsufficientCapacity(256, 128)

                else -> {
                    val constructor = requireNotNull(
                        subclass.primaryConstructor
                    )

                    constructor.call()
                }
            }
        }

        val duplicates = errors
            .groupBy { it.code }
            .filterValues { it.size > 1 }

        assertTrue(
            "Duplicate NFC error codes: ${duplicates.keys}",
            duplicates.isEmpty()
        )
    }
}