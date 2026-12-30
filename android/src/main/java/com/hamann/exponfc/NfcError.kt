package com.hamann.exponfc

sealed class NfcError(
    val code: String,
    message: String
) : Exception(message) {

    class NotSupported : NfcError(
        "NFC_NOT_SUPPORTED",
        "NFC is not supported on this device"
    )

    class NotEnabled : NfcError(
        "NFC_NOT_ENABLED",
        "NFC is disabled"
    )

    class NoActiveActivity : NfcError(
        "NFC_NO_ACTIVE_ACTIVITY",
        "No active Android activity"
    )

    class SessionAlreadyActive : NfcError(
        "NFC_SESSION_ALREADY_ACTIVE",
        "An NFC session is already active"
    )

    class SessionCancelled : NfcError(
        "NFC_SESSION_CANCELLED",
        "The NFC session was cancelled"
    )

    class NdefNotSupported : NfcError(
        "NFC_NDEF_NOT_SUPPORTED",
        "Tag does not support NDEF"
    )

    class TagReadOnly : NfcError(
        "NFC_TAG_READ_ONLY",
        "Tag is read-only"
    )

    class InsufficientCapacity(
        required: Int,
        available: Int
    ) : NfcError(
        "NFC_INSUFFICIENT_CAPACITY",
        "Message requires $required bytes, but tag supports $available bytes"
    )

    class InvalidNdefMessage : NfcError(
        "NFC_INVALID_NDEF_MESSAGE",
        "Invalid NDEF message"
    )

    class InvalidNdefRecord : NfcError(
        "NFC_INVALID_NDEF_RECORD",
        "Invalid NDEF record"
    )

    class UnexpectedSessionResult : NfcError(
        "NFC_UNEXPECTED_SESSION_RESULT",
        "Unexpected NFC session result"
    )

    class NoNdefMessage : NfcError(
        "NFC_NO_NDEF_MESSAGE",
        "Tag contains no NDEF message"
    )
}