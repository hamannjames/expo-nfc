package com.hamann.exponfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord

private fun List<Int>.toNdefByteArray(): ByteArray {
    return map { value ->
        if (value !in 0..255) {
            throw NfcError.InvalidNdefRecord()
        }

        value.toByte()
    }.toByteArray()
}

fun NdefRecordInput.toNativeRecord(): NdefRecord {
    if (tnf !in 0..6) {
        throw NfcError.InvalidNdefRecord()
    }

    return NdefRecord(
        tnf.toShort(),
        type.toNdefByteArray(),
        id.toNdefByteArray(),
        payload.toNdefByteArray()
    )
}

fun NdefMessageInput.toNativeMessage(): NdefMessage {
    if (records.isEmpty()) {
        throw NfcError.InvalidNdefRecord()
    }

    return NdefMessage(
        records.map { it.toNativeRecord() }.toTypedArray()
    )
}

private fun ByteArray.toUnsignedList(): List<Int> {
    return map { it.toInt() and 0xFF }
}

fun NdefRecord.toMap(): Map<String, Any> {
    return mapOf(
        "tnf" to tnf.toInt(),
        "type" to type.toUnsignedList(),
        "id" to id.toUnsignedList(),
        "payload" to payload.toUnsignedList()
    )
}

fun NdefMessage.toMap(): Map<String, Any> {
    return mapOf(
        "records" to records.map { it.toMap() }
    )
}