package com.hamann.exponfc

import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record

class NdefRecordInput : Record {
    @Field
    val tnf: Int = 0

    @Field
    val type: List<Int> = emptyList()

    @Field
    val id: List<Int> = emptyList()

    @Field
    val payload: List<Int> = emptyList()
}

class NdefMessageInput : Record {
    @Field
    val records: List<NdefRecordInput> = emptyList()
}