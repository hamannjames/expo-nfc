package com.hamann.exponfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord

private const val MAX_TYPE_LENGTH = 255
private const val MAX_ID_LENGTH = 255

private fun List<Int>.toNdefByteArray(): ByteArray {
    return map { value ->
        if (value !in 0..255) {
            throw NfcError.InvalidNdefRecord()
        }

        value.toByte()
    }.toByteArray()
}

fun NdefRecordInput.toNativeRecord(): NdefRecord {
    if (tnf !in 0..5) {
        throw NfcError.InvalidNdefRecord()
    }

    if (type.size > MAX_TYPE_LENGTH) {
        throw NfcError.InvalidNdefRecord()
    }

    if (id.size > MAX_ID_LENGTH) {
        throw NfcError.InvalidNdefRecord()
    }

    val nativeType = type.toNdefByteArray()
    val nativeId = id.toNdefByteArray()
    val nativePayload = payload.toNdefByteArray()

    return try {
        NdefRecord(
            tnf.toShort(),
            nativeType,
            nativeId,
            nativePayload
        )
    } catch (e: Exception) {
        throw NfcError.InvalidNdefRecord()
    }
}

fun NdefMessageInput.toNativeMessage(): NdefMessage {
    if (records.isEmpty()) {
        throw NfcError.InvalidNdefMessage()
    }

    val nativeRecords = records
        .map { it.toNativeRecord() }
        .toTypedArray()

    return try {
        NdefMessage(nativeRecords)
    } catch (e: Exception) {
        throw NfcError.InvalidNdefMessage()
    }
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