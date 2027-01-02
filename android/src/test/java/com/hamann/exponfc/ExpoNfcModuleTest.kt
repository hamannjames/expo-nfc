package com.hamann.exponfc

import expo.modules.kotlin.events.EventName
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import expo.modules.kotlin.Promise
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import java.io.IOException

import io.mockk.*
import org.junit.Before
import org.junit.After

import expo.modules.kotlin.ModuleHolder
import android.os.Bundle

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ExpoNfcModuleTest {

    private lateinit var manager: NfcSessionManager
    private lateinit var module: ExpoNfcModule
    private lateinit var promise: Promise

    @Before
    fun setUp() {
        manager = mockk(relaxed = true)
        module = ExpoNfcModule(manager)
        promise = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun callSyncFunction(name: String): Any? {
        return module.definition()
            .syncFunctions
            .getValue(name)
            .callUserImplementation(emptyArray())
    }

    private fun validMessageInput(): NdefMessageInput {
        val record = mockk<NdefRecordInput>()

        every { record.tnf } returns 1
        every { record.type } returns listOf(84)
        every { record.id } returns emptyList()
        every { record.payload } returns listOf(2, 101, 110, 72, 105)

        val input = mockk<NdefMessageInput>()

        every { input.records } returns listOf(record)

        return input
    }

    @Test
    fun `module has expected name`() {
        val definition = module.definition()

        assertEquals("ExpoNfc", definition.name)
    }

    @Test
    fun `module registers expected async functions`() {
        val definition = module.definition()

        val functions = definition.objectDefinition.asyncFunctions

        assertTrue(functions.containsKey("startSession"))
        assertTrue(functions.containsKey("stopSession"))
        assertTrue(functions.containsKey("readNdef"))
        assertTrue(functions.containsKey("writeNdef"))
    }

    @Test
    fun `module registers expected lifecycle callbacks`() {
        val definition = module.definition()

        val listeners = definition.eventListeners

        assertNotNull(listeners[EventName.MODULE_CREATE])
        assertNotNull(listeners[EventName.MODULE_DESTROY])
        assertNotNull(listeners[EventName.ACTIVITY_ENTERS_BACKGROUND])
        assertNotNull(listeners[EventName.ACTIVITY_DESTROYS])
    }

    @Test
    fun `module does not automatically resume sessions on foreground`() {
        val definition = module.definition()

        assertNull(
            definition.eventListeners[
                EventName.ACTIVITY_ENTERS_FOREGROUND
            ]
        )
    }

    @Test
    fun `module registers expected sync functions`() {
        val functions = module.definition().syncFunctions

        assertEquals(
            setOf(
                "isSupported",
                "isEnabled",
                "isSessionActive"
            ),
            functions.keys
        )
    }

    @Test
    fun `isSupported returns true when NFC is supported`() {
        every { manager.isSupported } returns true

        assertEquals(true, callSyncFunction("isSupported"))

        verify(exactly = 1) { manager.isSupported }
    }

    @Test
    fun `isSupported returns false when NFC is unsupported`() {
        every { manager.isSupported } returns false

        assertEquals(false, callSyncFunction("isSupported"))

        verify(exactly = 1) { manager.isSupported }
    }

    @Test
    fun `isEnabled returns true when NFC is enabled`() {
        every { manager.isEnabled } returns true

        assertEquals(true, callSyncFunction("isEnabled"))

        verify(exactly = 1) { manager.isEnabled }
    }

    @Test
    fun `isEnabled returns false when NFC is disabled`() {
        every { manager.isEnabled } returns false

        assertEquals(false, callSyncFunction("isEnabled"))

        verify(exactly = 1) { manager.isEnabled }
    }

    @Test
    fun `isSessionActive returns true when session is active`() {
        every { manager.isSessionActive } returns true

        assertEquals(true, callSyncFunction("isSessionActive"))

        verify(exactly = 1) { manager.isSessionActive }
    }

    @Test
    fun `isSessionActive returns false when session is inactive`() {
        every { manager.isSessionActive } returns false

        assertEquals(false, callSyncFunction("isSessionActive"))

        verify(exactly = 1) { manager.isSessionActive }
    }

    @Test
    fun `isSessionActive reflects changing session state`() {
        every { manager.isSessionActive } returnsMany
            listOf(false, true, false)

        assertEquals(false, callSyncFunction("isSessionActive"))
        assertEquals(true, callSyncFunction("isSessionActive"))
        assertEquals(false, callSyncFunction("isSessionActive"))

        verify(exactly = 3) { manager.isSessionActive }
    }

    @Test
    fun `module destruction destroys session manager`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.MODULE_DESTROY)

        verify(exactly = 1) { manager.destroy() }
    }

    @Test
    fun `entering background stops session`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.ACTIVITY_ENTERS_BACKGROUND)

        verify(exactly = 1) { manager.stopSession() }
    }

    @Test
    fun `activity destruction stops session`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.ACTIVITY_DESTROYS)

        verify(exactly = 1) { manager.stopSession() }
    }

    @Test
    fun `module creation registers tag discovery callback`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.MODULE_CREATE)

        verify(exactly = 1) {
            manager.setOnTagDiscovered(any())
        }
    }

    @Test
    fun `module creation registers session state callback`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.MODULE_CREATE)

        verify(exactly = 1) {
            manager.setOnSessionStateChanged(any())
        }
    }

    @Test
    fun `module creation registers session started callback`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.MODULE_CREATE)

        verify(exactly = 1) {
            manager.onSessionStarted = any()
        }
    }

    @Test
    fun `module creation registers session ended callback`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.MODULE_CREATE)

        verify(exactly = 1) {
            manager.onSessionEnded = any()
        }
    }

    @Test
    fun `module definition does not register session callbacks`() {
        module.definition()

        verify(exactly = 0) {
            manager.setOnTagDiscovered(any())
            manager.setOnSessionStateChanged(any())
            manager.onSessionStarted = any()
            manager.onSessionEnded = any()
        }
    }

    @Test
    fun `entering foreground does not start session`() {
        val holder = ModuleHolder(module, "ExpoNfc")

        holder.post(EventName.ACTIVITY_ENTERS_FOREGROUND)

        verify(exactly = 0) {
            manager.startSession(any())
        }
    }

    @Test
    fun `tag discovery callback emits onTagDiscovered event`() {
        val moduleSpy = spyk(module)
        val callback = slot<(Map<String, Any>) -> Unit>()

        every {
            manager.setOnTagDiscovered(capture(callback))
        } just Runs

        every {
            moduleSpy.sendEvent(
                any<String>(),
                any<Map<String, Any?>>()
            )
        } just Runs

        val holder = ModuleHolder(moduleSpy, "ExpoNfc")
        holder.post(EventName.MODULE_CREATE)

        val tag = mapOf(
            "id" to "01020304",
            "technologies" to listOf(
                "android.nfc.tech.NfcA",
                "android.nfc.tech.Ndef"
            )
        )

        callback.captured.invoke(tag)

        verify(exactly = 1) {
            moduleSpy.sendEvent("onTagDiscovered", tag)
        }
    }

    @Test
    fun `session state callback emits onSessionStateChanged event`() {
        val moduleSpy = spyk(module)
        val callback = slot<() -> Unit>()

        every {
            manager.setOnSessionStateChanged(capture(callback))
        } just Runs

        every {
            moduleSpy.sendEvent(any<String>(), any<Bundle>())
        } just Runs

        val holder = ModuleHolder(moduleSpy, "ExpoNfc")
        holder.post(EventName.MODULE_CREATE)

        callback.captured.invoke()

        verify(exactly = 1) {
            moduleSpy.sendEvent(
                "onSessionStateChanged",
                Bundle.EMPTY
            )
        }
    }

    @Test
    fun `session started callback emits onSessionStarted event`() {
        val moduleSpy = spyk(module)
        val callback = slot<() -> Unit>()

        every {
            manager.onSessionStarted = capture(callback)
        } just Runs

        every {
            moduleSpy.sendEvent(any<String>(), any<Bundle>())
        } just Runs

        val holder = ModuleHolder(moduleSpy, "ExpoNfc")
        holder.post(EventName.MODULE_CREATE)

        callback.captured.invoke()

        verify(exactly = 1) {
            moduleSpy.sendEvent(
                "onSessionStarted",
                Bundle.EMPTY
            )
        }
    }

    @Test
    fun `session ended callback emits onSessionStopped event`() {
        val moduleSpy = spyk(module)
        val callback = slot<() -> Unit>()

        every {
            manager.onSessionEnded = capture(callback)
        } just Runs

        every {
            moduleSpy.sendEvent(any<String>(), any<Bundle>())
        } just Runs

        val holder = ModuleHolder(moduleSpy, "ExpoNfc")
        holder.post(EventName.MODULE_CREATE)

        callback.captured.invoke()

        verify(exactly = 1) {
            moduleSpy.sendEvent(
                "onSessionStopped",
                Bundle.EMPTY
            )
        }
    }

    @Test
    fun `module registers expected events`() {
        val events = requireNotNull(
            module.definition().eventsDefinition
        )

        assertEquals(
            setOf(
                "onTagDiscovered",
                "onSessionStarted",
                "onSessionStopped",
                "onSessionStateChanged"
            ),
            events.names.toSet()
        )

        assertEquals(4, events.names.size)
    }

    @Test
    fun `startSession delegates to manager and resolves promise`() {
        module.startSession(promise)

        verifyOrder {
            manager.startSession()
            promise.resolve(null)
        }

        verify(exactly = 1) {
            promise.resolve(null)
        }

        verify(exactly = 0) {
            promise.reject(any(), any(), any())
        }
    }

    @Test
    fun `startSession rejects with native NFC error code`() {
        val error = NfcError.NotSupported()

        every {
            manager.startSession()
        } throws error

        module.startSession(promise)

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `startSession rejects unexpected error with fallback code`() {
        val error = IllegalStateException("Unexpected error")

        every {
            manager.startSession()
        } throws error

        module.startSession(promise)

        verify(exactly = 1) {
            promise.reject(
                "NFC_START_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `stopSession delegates to manager and resolves promise`() {
        module.stopSession(promise)

        verifyOrder {
            manager.stopSession()
            promise.resolve(null)
        }

        verify(exactly = 1) {
            promise.resolve(null)
        }

        verify(exactly = 0) {
            promise.reject(any(), any(), any())
        }
    }

    @Test
    fun `stopSession rejects with native NFC error code`() {
        val error = NfcError.NotSupported()

        every {
            manager.stopSession()
        } throws error

        module.stopSession(promise)

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `stopSession rejects unexpected error with fallback code`() {
        val error = IllegalStateException("Unexpected error")

        every {
            manager.stopSession()
        } throws error

        module.stopSession(promise)

        verify(exactly = 1) {
            promise.reject(
                "NFC_STOP_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `readNdef resolves with converted native message`() {
        val record = NdefRecord(
            NdefRecord.TNF_WELL_KNOWN,
            byteArrayOf(0x54),
            byteArrayOf(),
            byteArrayOf(2, 101, 110, 72, 105)
        )

        val message = NdefMessage(arrayOf(record))

        val callback = slot<(Result<NdefMessage>) -> Unit>()

        every {
            manager.readNdef(capture(callback))
        } just Runs

        module.readNdef(promise)

        callback.captured.invoke(Result.success(message))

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

        verify(exactly = 1) {
            promise.resolve(expected)
        }

        verify(exactly = 0) {
            promise.reject(any(), any(), any())
        }
    }

    @Test
    fun `readNdef leaves promise pending until completion`() {
        val callback = slot<(Result<NdefMessage>) -> Unit>()

        every {
            manager.readNdef(capture(callback))
        } just Runs

        module.readNdef(promise)

        verify(exactly = 1) {
            manager.readNdef(any())
        }

        verify {
            promise wasNot Called
        }
    }

    @Test
    fun `readNdef rejects asynchronous NFC error with native code`() {
        val error = NfcError.NdefNotSupported()
        val callback = slot<(Result<NdefMessage>) -> Unit>()

        every {
            manager.readNdef(capture(callback))
        } just Runs

        module.readNdef(promise)

        callback.captured.invoke(Result.failure(error))

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `readNdef rejects asynchronous unexpected error with fallback code`() {
        val error = IOException("Failed to read tag")
        val callback = slot<(Result<NdefMessage>) -> Unit>()

        every {
            manager.readNdef(capture(callback))
        } just Runs

        module.readNdef(promise)

        callback.captured.invoke(Result.failure(error))

        verify(exactly = 1) {
            promise.reject(
                "NFC_READ_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `readNdef rejects synchronous NFC error with native code`() {
        val error = NfcError.SessionAlreadyActive()

        every {
            manager.readNdef(any())
        } throws error

        module.readNdef(promise)

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `readNdef rejects synchronous unexpected error with fallback code`() {
        val error = IllegalStateException("Unexpected error")

        every {
            manager.readNdef(any())
        } throws error

        module.readNdef(promise)

        verify(exactly = 1) {
            promise.reject(
                "NFC_READ_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef converts input and delegates native message to manager`() {
        val input = validMessageInput()
        val message = slot<NdefMessage>()
        val callback = slot<(Result<Unit>) -> Unit>()

        every {
            manager.writeNdef(
                capture(message),
                capture(callback)
            )
        } just Runs

        module.writeNdef(input, promise)

        val records = message.captured.records

        assertEquals(1, records.size)
        assertEquals(NdefRecord.TNF_WELL_KNOWN, records[0].tnf)
        assertArrayEquals(byteArrayOf(84), records[0].type)
        assertArrayEquals(byteArrayOf(), records[0].id)
        assertArrayEquals(
            byteArrayOf(2, 101, 110, 72, 105),
            records[0].payload
        )

        verify(exactly = 1) {
            manager.writeNdef(any(), any())
        }

        callback.captured.invoke(Result.success(Unit))

        verify(exactly = 1) {
            promise.resolve(null)
        }

        verify(exactly = 0) {
            promise.reject(any(), any(), any())
        }
    }

    @Test
    fun `writeNdef leaves promise pending until completion`() {
        val input = validMessageInput()
        val callback = slot<(Result<Unit>) -> Unit>()

        every {
            manager.writeNdef(any(), capture(callback))
        } just Runs

        module.writeNdef(input, promise)

        verify(exactly = 1) {
            manager.writeNdef(any(), any())
        }

        verify {
            promise wasNot Called
        }
    }

    @Test
    fun `writeNdef rejects asynchronous NFC error with native code`() {
        val input = validMessageInput()
        val error = NfcError.TagReadOnly()
        val callback = slot<(Result<Unit>) -> Unit>()

        every {
            manager.writeNdef(any(), capture(callback))
        } just Runs

        module.writeNdef(input, promise)

        callback.captured.invoke(Result.failure(error))

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef rejects asynchronous unexpected error with fallback code`() {
        val input = validMessageInput()
        val error = IOException("Failed to write tag")
        val callback = slot<(Result<Unit>) -> Unit>()

        every {
            manager.writeNdef(any(), capture(callback))
        } just Runs

        module.writeNdef(input, promise)

        callback.captured.invoke(Result.failure(error))

        verify(exactly = 1) {
            promise.reject(
                "NFC_WRITE_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef rejects synchronous NFC error with native code`() {
        val input = validMessageInput()
        val error = NfcError.SessionAlreadyActive()

        every {
            manager.writeNdef(any(), any())
        } throws error

        module.writeNdef(input, promise)

        verify(exactly = 1) {
            promise.reject(
                error.code,
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef rejects synchronous unexpected error with fallback code`() {
        val input = validMessageInput()
        val error = IllegalStateException("Unexpected error")

        every {
            manager.writeNdef(any(), any())
        } throws error

        module.writeNdef(input, promise)

        verify(exactly = 1) {
            promise.reject(
                "NFC_WRITE_FAILED",
                error.message,
                error
            )
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef rejects invalid record without invoking manager`() {
        val record = mockk<NdefRecordInput>()

        every { record.tnf } returns 99
        every { record.type } returns emptyList()
        every { record.id } returns emptyList()
        every { record.payload } returns emptyList()

        val input = mockk<NdefMessageInput>()

        every { input.records } returns listOf(record)

        module.writeNdef(input, promise)

        verify(exactly = 1) {
            promise.reject(
                NfcError.InvalidNdefRecord().code,
                any(),
                any<NfcError.InvalidNdefRecord>()
            )
        }

        verify(exactly = 0) {
            manager.writeNdef(any(), any())
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }

    @Test
    fun `writeNdef rejects empty message without invoking manager`() {
        val input = mockk<NdefMessageInput>()

        every { input.records } returns emptyList()

        module.writeNdef(input, promise)

        verify(exactly = 1) {
            promise.reject(
                NfcError.InvalidNdefMessage().code,
                any(),
                any<NfcError.InvalidNdefMessage>()
            )
        }

        verify(exactly = 0) {
            manager.writeNdef(any(), any())
        }

        verify(exactly = 0) {
            promise.resolve(any<Any>())
        }
    }
}