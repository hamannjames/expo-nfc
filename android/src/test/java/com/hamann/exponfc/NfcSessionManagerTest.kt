package com.hamann.exponfc

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.nfc.NdefMessage
import android.nfc.tech.Ndef
import android.nfc.Tag

import io.mockk.*

import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutorService
import java.io.IOException
import java.util.concurrent.RejectedExecutionException

import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class NfcSessionManagerTest {

    private lateinit var manager: NfcSessionManager
    private lateinit var context: Context
    private lateinit var activity: Activity
    private lateinit var adapter: NfcAdapter
    private lateinit var mainLooper: Looper
    private lateinit var readerCallback: CapturingSlot<NfcAdapter.ReaderCallback>
    private lateinit var tag: Tag
    private lateinit var executor: ExecutorService
    private lateinit var ndef: Ndef
    private lateinit var message: NdefMessage

    private var currentContext: Context? = null
    private var currentActivity: Activity? = null

    private val pendingIoTasks = ArrayDeque<Runnable>()
    private val pendingMainTasks = ArrayDeque<Runnable>()

    private val baseReaderFlags =
        NfcAdapter.FLAG_READER_NFC_A or
        NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_NFC_F or
        NfcAdapter.FLAG_READER_NFC_V or
        NfcAdapter.FLAG_READER_NFC_BARCODE

    @Before
    fun setUp() {
        context = mockk()
        activity = mockk()
        adapter = mockk(relaxed = true)
        mainLooper = mockk()

        currentContext = context
        currentActivity = activity

        mockkStatic(NfcAdapter::class)
        mockkStatic(Looper::class)
        mockkStatic(Log::class)

        mockkConstructor(Handler::class)

        readerCallback = slot()
        tag = mockk()
        executor = mockk(relaxed = true)
        ndef = mockk(relaxed = true)
        message = mockk()

        mockkStatic(Ndef::class)

        pendingIoTasks.clear()
        pendingMainTasks.clear()

        every {
            adapter.enableReaderMode(
                any(),
                capture(readerCallback),
                any(),
                any()
            )
        } just Runs

        every {
            anyConstructed<Handler>().post(any<Runnable>())
        } answers {
            firstArg<Runnable>().run()
            true
        }

        every {
            tag.id
        } returns byteArrayOf(0x01, 0x02, 0x03, 0x04)

        every {
            tag.techList
        } returns arrayOf(
            "android.nfc.tech.NfcA",
            "android.nfc.tech.Ndef"
        )

        every {
            NfcAdapter.getDefaultAdapter(context)
        } returns adapter

        every {
            Looper.getMainLooper()
        } returns mainLooper

        every {
            Looper.myLooper()
        } returns mainLooper

        every {
            adapter.isEnabled
        } returns true

        every {
            Log.d(any(), any())
        } returns 0

        every {
            executor.execute(any<Runnable>())
        } answers {
            firstArg<Runnable>().run()
        }

        every {
            Ndef.get(tag)
        } returns ndef

        every {
            ndef.ndefMessage
        } returns message

        every {
            adapter.ignore(any(), any(), any(), any())
        } returns false

        every { ndef.isWritable } returns true

        every { ndef.maxSize } returns 256

        every {
            message.toByteArray()
        } returns ByteArray(32)

        every {
            ndef.writeNdefMessage(any())
        } just Runs

        manager = NfcSessionManager(
            contextProvider = { currentContext },
            activityProvider = { currentActivity },
            ioExecutor = executor
        )
    }

    @After
    fun tearDown() {
        try {
            if (::manager.isInitialized) {
                manager.destroy()
            }
        } finally {
            unmockkAll()
        }
    }

    private fun discoverTag(discoveredTag: Tag = tag) {
        readerCallback.captured.onTagDiscovered(discoveredTag)
    }

    private fun pauseIoExecutor() {
        every {
            executor.execute(any<Runnable>())
        } answers {
            pendingIoTasks.addLast(firstArg<Runnable>())
        }
    }

    private fun pauseMainHandler() {
        every {
            anyConstructed<Handler>().post(any<Runnable>())
        } answers {
            pendingMainTasks.addLast(firstArg<Runnable>())
            true
        }
    }

    private fun runNextIoTask() {
        pendingIoTasks.removeFirst().run()
    }

    private fun runNextMainTask() {
        pendingMainTasks.removeFirst().run()
    }

    private fun runAllIoTasks() {
        while (pendingIoTasks.isNotEmpty()) {
            runNextIoTask()
        }
    }

    private fun runAllMainTasks() {
        while (pendingMainTasks.isNotEmpty()) {
            runNextMainTask()
        }
    }

    private fun simulateBackgroundThread() {
        val backgroundLooper = mockk<Looper>()

        every {
            Looper.myLooper()
        } returns backgroundLooper
    }

    private fun simulateMainThread() {
        every {
            Looper.myLooper()
        } returns mainLooper
    }

    @Test
    fun `NFC is supported when adapter exists`() {
        assertTrue(manager.isSupported)
    }

    @Test
    fun `NFC is not supported when adapter is unavailable`() {
        every {
            NfcAdapter.getDefaultAdapter(context)
        } returns null

        assertFalse(manager.isSupported)
    }

    @Test
    fun `NFC is not supported when context is unavailable`() {
        currentContext = null

        assertFalse(manager.isSupported)

        verify(exactly = 0) {
            NfcAdapter.getDefaultAdapter(any())
        }
    }

    @Test
    fun `NFC is enabled when adapter is enabled`() {
        assertTrue(manager.isEnabled)
    }

    @Test
    fun `NFC is disabled when adapter is disabled`() {
        every { adapter.isEnabled } returns false

        assertFalse(manager.isEnabled)
    }

    @Test
    fun `NFC is disabled when adapter is unavailable`() {
        every {
            NfcAdapter.getDefaultAdapter(context)
        } returns null

        assertFalse(manager.isEnabled)
    }

    @Test
    fun `NFC is disabled when context is unavailable`() {
        currentContext = null

        assertFalse(manager.isEnabled)
    }

    @Test
    fun `availability reflects changes to adapter state`() {
        assertTrue(manager.isEnabled)

        every { adapter.isEnabled } returns false

        assertFalse(manager.isEnabled)

        every { adapter.isEnabled } returns true

        assertTrue(manager.isEnabled)
    }

    @Test
    fun `session is initially inactive`() {
        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `session is initially not requested`() {
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `starting session without activity throws NoActiveActivity`() {
        currentActivity = null

        assertThrows(NfcError.NoActiveActivity::class.java) {
            manager.startSession()
        }

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.enableReaderMode(any(), any(), any(), any())
        }
    }

    @Test
    fun `starting session without adapter throws NotSupported`() {
        every {
            NfcAdapter.getDefaultAdapter(context)
        } returns null

        assertThrows(NfcError.NotSupported::class.java) {
            manager.startSession()
        }

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `starting session with NFC disabled throws NotEnabled`() {
        every { adapter.isEnabled } returns false

        assertThrows(NfcError.NotEnabled::class.java) {
            manager.startSession()
        }

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.enableReaderMode(any(), any(), any(), any())
        }
    }

    @Test
    fun `session can start after previous start failure`() {
        every { adapter.isEnabled } returns false

        assertThrows(NfcError.NotEnabled::class.java) {
            manager.startSession()
        }

        every { adapter.isEnabled } returns true

        manager.startSession()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
    }

    @Test
    fun `starting session activates reader mode`() {
        manager.startSession()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                any(),
                null
            )
        }
    }

    @Test
    fun `stopping session deactivates reader mode`() {
        manager.startSession()
        manager.stopSession()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `stopping inactive session does nothing`() {
        manager.stopSession()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.disableReaderMode(any())
        }
    }

    @Test
    fun `starting an already active scan session is idempotent`() {
        manager.startSession()
        manager.startSession()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.enableReaderMode(any(), any(), any(), null)
        }
    }

    @Test
    fun `stopping session multiple times is idempotent`() {
        manager.startSession()

        manager.stopSession()
        manager.stopSession()

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `session can restart after stopping`() {
        manager.startSession()
        manager.stopSession()
        manager.startSession()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 2) {
            adapter.enableReaderMode(any(), any(), any(), null)
        }

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `stopping session uses original reader activity`() {
        manager.startSession()

        currentActivity = mockk<Activity>()

        manager.stopSession()

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `cannot read while scan session is active`() {
        manager.startSession()

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.readNdef {}
        }

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `cannot write while scan session is active`() {
        manager.startSession()

        val message = mockk<NdefMessage>()

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.writeNdef(message) {}
        }

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `cannot scan while read session is active`() {
        manager.readNdef {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.startSession()
        }

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `cannot scan while write session is active`() {
        manager.writeNdef(mockk<NdefMessage>()) {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.startSession()
        }

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `cannot start multiple read sessions`() {
        manager.readNdef {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.readNdef {}
        }
    }

    @Test
    fun `cannot start multiple write sessions`() {
        val message = mockk<NdefMessage>()

        manager.writeNdef(message) {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.writeNdef(message) {}
        }
    }

    @Test
    fun `cannot write while read session is active`() {
        manager.readNdef {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.writeNdef(mockk<NdefMessage>()) {}
        }
    }

    @Test
    fun `cannot read while write session is active`() {
        manager.writeNdef(mockk<NdefMessage>()) {}

        assertThrows(NfcError.SessionAlreadyActive::class.java) {
            manager.readNdef {}
        }
    }

    @Test
    fun `stopping read session cancels pending operation`() {
        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        manager.stopSession()

        assertNotNull(result)
        assertTrue(result!!.isFailure)
        assertTrue(result!!.exceptionOrNull() is NfcError.SessionCancelled)

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `stopping write session cancels pending operation`() {
        var result: Result<Unit>? = null

        manager.writeNdef(mockk<NdefMessage>()) {
            result = it
        }

        manager.stopSession()

        assertNotNull(result)
        assertTrue(result!!.isFailure)
        assertTrue(result!!.exceptionOrNull() is NfcError.SessionCancelled)

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `read cancellation invokes completion only once`() {
        var completionCount = 0

        manager.readNdef {
            completionCount++
        }

        manager.stopSession()
        manager.stopSession()

        assertEquals(1, completionCount)
    }

    @Test
    fun `write cancellation invokes completion only once`() {
        var completionCount = 0

        manager.writeNdef(mockk<NdefMessage>()) {
            completionCount++
        }

        manager.stopSession()
        manager.stopSession()

        assertEquals(1, completionCount)
    }

    @Test
    fun `starting session invokes started callback`() {
        val callback = mockk<() -> Unit>(relaxed = true)

        manager.onSessionStarted = callback

        manager.startSession()

        verify(exactly = 1) {
            callback.invoke()
        }
    }

    @Test
    fun `stopping session invokes ended callback`() {
        val callback = mockk<() -> Unit>(relaxed = true)

        manager.onSessionEnded = callback

        manager.startSession()
        manager.stopSession()

        verify(exactly = 1) {
            callback.invoke()
        }
    }

    @Test
    fun `starting and stopping session emits state changes`() {
        val callback = mockk<() -> Unit>(relaxed = true)

        manager.setOnSessionStateChanged(callback)

        manager.startSession()
        manager.stopSession()

        verify(exactly = 2) {
            callback.invoke()
        }
    }

    @Test
    fun `state change callback observes updated session state`() {
        val states = mutableListOf<Boolean>()

        manager.setOnSessionStateChanged {
            states.add(manager.isSessionActive)
        }

        manager.startSession()
        manager.stopSession()

        assertEquals(listOf(true, false), states)
    }

    @Test
    fun `failed session start does not emit events`() {
        val started = mockk<() -> Unit>(relaxed = true)
        val changed = mockk<() -> Unit>(relaxed = true)

        manager.onSessionStarted = started
        manager.setOnSessionStateChanged(changed)

        every { adapter.isEnabled } returns false

        assertThrows(NfcError.NotEnabled::class.java) {
            manager.startSession()
        }

        verify(exactly = 0) {
            started.invoke()
        }

        verify(exactly = 0) {
            changed.invoke()
        }
    }

    @Test
    fun `duplicate scan request does not emit additional events`() {
        val started = mockk<() -> Unit>(relaxed = true)
        val changed = mockk<() -> Unit>(relaxed = true)

        manager.onSessionStarted = started
        manager.setOnSessionStateChanged(changed)

        manager.startSession()
        manager.startSession()

        verify(exactly = 1) {
            started.invoke()
        }

        verify(exactly = 1) {
            changed.invoke()
        }
    }

    @Test
    fun `stopping inactive session does not emit events`() {
        val ended = mockk<() -> Unit>(relaxed = true)
        val changed = mockk<() -> Unit>(relaxed = true)

        manager.onSessionEnded = ended
        manager.setOnSessionStateChanged(changed)

        manager.stopSession()

        verify(exactly = 0) {
            ended.invoke()
        }

        verify(exactly = 0) {
            changed.invoke()
        }
    }

    @Test
    fun `session events occur in expected order`() {
        val events = mutableListOf<String>()

        manager.onSessionStarted = {
            events.add("started")
        }

        manager.onSessionEnded = {
            events.add("ended")
        }

        manager.setOnSessionStateChanged {
            events.add("changed")
        }

        manager.startSession()
        manager.stopSession()

        assertEquals(
            listOf("started", "changed", "ended", "changed"),
            events
        )
    }

    @Test
    fun `scan session enables expected NFC technologies`() {
        manager.startSession()

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                baseReaderFlags,
                null
            )
        }
    }

    @Test
    fun `scan session can skip NDEF check`() {
        manager.startSession(skipNdefCheck = true)

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                baseReaderFlags or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null
            )
        }
    }

    @Test
    fun `read session does not skip NDEF check`() {
        manager.readNdef {}

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                baseReaderFlags,
                null
            )
        }
    }

    @Test
    fun `write session does not skip NDEF check`() {
        manager.writeNdef(mockk<NdefMessage>()) {}

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                baseReaderFlags,
                null
            )
        }
    }

    @Test
    fun `skip NDEF flag does not persist into subsequent read session`() {
        manager.startSession(skipNdefCheck = true)
        manager.stopSession()

        manager.readNdef {}

        verify(exactly = 1) {
            adapter.enableReaderMode(
                activity,
                any(),
                baseReaderFlags,
                null
            )
        }
    }

    @Test
    fun `scan session invokes tag discovered callback`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        discoverTag()

        verify(exactly = 1) {
            listener.invoke(any())
        }
    }

    @Test
    fun `discovered tag contains correct id and technologies`() {
        var discovered: Map<String, Any>? = null

        manager.setOnTagDiscovered {
            discovered = it
        }

        manager.startSession()

        discoverTag()

        assertEquals(
            mapOf(
                "id" to "01020304",
                "technologies" to listOf(
                    "android.nfc.tech.NfcA",
                    "android.nfc.tech.Ndef"
                )
            ),
            discovered
        )
    }

    @Test
    fun `discovering tag without listener does not end session`() {
        manager.startSession()

        discoverTag()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
    }

    @Test
    fun `discovering tag keeps scan session active`() {
        manager.setOnTagDiscovered {}

        manager.startSession()

        discoverTag()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.disableReaderMode(any())
        }
    }

    @Test
    fun `tag id uses uppercase hexadecimal`() {
        every { tag.id } returns byteArrayOf(
            0x0A,
            0x0B,
            0x0C,
            0x0D
        )

        var discovered: Map<String, Any>? = null

        manager.setOnTagDiscovered {
            discovered = it
        }

        manager.startSession()
        discoverTag()

        assertEquals("0A0B0C0D", discovered?.get("id"))
    }

    @Test
    fun `tag id correctly formats unsigned bytes`() {
        every { tag.id } returns byteArrayOf(
            0x80.toByte(),
            0xAB.toByte(),
            0xFE.toByte(),
            0xFF.toByte()
        )

        var discovered: Map<String, Any>? = null

        manager.setOnTagDiscovered {
            discovered = it
        }

        manager.startSession()
        discoverTag()

        assertEquals("80ABFEFF", discovered?.get("id"))
    }

    @Test
    fun `tag id preserves leading zeros`() {
        every { tag.id } returns byteArrayOf(
            0x00,
            0x01,
            0x02
        )

        var discovered: Map<String, Any>? = null

        manager.setOnTagDiscovered {
            discovered = it
        }

        manager.startSession()
        discoverTag()

        assertEquals("000102", discovered?.get("id"))
    }

    @Test
    fun `tag with empty technology list is handled`() {
        every { tag.techList } returns emptyArray()

        var discovered: Map<String, Any>? = null

        manager.setOnTagDiscovered {
            discovered = it
        }

        manager.startSession()
        discoverTag()

        assertEquals(
            emptyList<String>(),
            discovered?.get("technologies")
        )
    }

    @Test
    fun `scan session supports multiple discoveries`() {
        val discoveries = mutableListOf<Map<String, Any>>()

        manager.setOnTagDiscovered {
            discoveries.add(it)
        }

        manager.startSession()

        discoverTag()
        discoverTag()
        discoverTag()

        assertEquals(3, discoveries.size)
        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `scan session supports different tags`() {
        val secondTag = mockk<Tag>()

        every {
            secondTag.id
        } returns byteArrayOf(0x05, 0x06)

        every {
            secondTag.techList
        } returns arrayOf("android.nfc.tech.NfcB")

        val ids = mutableListOf<String>()

        manager.setOnTagDiscovered {
            ids.add(it["id"] as String)
        }

        manager.startSession()

        discoverTag()
        discoverTag(secondTag)

        assertEquals(
            listOf("01020304", "0506"),
            ids
        )
    }

    @Test
    fun `scan discovery does not invoke adapter ignore`() {
        manager.startSession()

        discoverTag()

        verify(exactly = 0) {
            adapter.ignore(any(), any(), any(), any())
        }
    }

    @Test
    fun `tag discovered listener can be replaced`() {
        val first =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        val second =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(first)
        manager.startSession()

        discoverTag()

        manager.setOnTagDiscovered(second)

        discoverTag()

        verify(exactly = 1) {
            first.invoke(any())
        }

        verify(exactly = 1) {
            second.invoke(any())
        }
    }

    @Test
    fun `tag discovered listener can be removed`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        discoverTag()

        manager.setOnTagDiscovered(null)

        discoverTag()

        verify(exactly = 1) {
            listener.invoke(any())
        }
    }

    @Test
    fun `tag discovered after session stops is ignored`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        manager.stopSession()

        discoverTag()

        verify(exactly = 0) {
            listener.invoke(any())
        }
    }

    @Test
    fun `callback from previous session is ignored`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)

        manager.startSession()

        val oldCallback = readerCallback.captured

        manager.stopSession()
        manager.startSession()

        oldCallback.onTagDiscovered(tag)

        verify(exactly = 0) {
            listener.invoke(any())
        }

        discoverTag()

        verify(exactly = 1) {
            listener.invoke(any())
        }
    }

    @Test
    fun `tag discovered after destruction is ignored`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        manager.destroy()

        discoverTag()

        verify(exactly = 0) {
            listener.invoke(any())
        }

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `read session returns NDEF message`() {
        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertNotNull(result)
        assertTrue(result!!.isSuccess)
        assertSame(message, result!!.getOrThrow())
    }

    @Test
    fun `read operation connects to NDEF tag`() {
        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            ndef.connect()
        }
    }

    @Test
    fun `read operation closes NDEF connection`() {
        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `read operation executes on executor`() {
        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            executor.execute(any<Runnable>())
        }
    }

    @Test
    fun `read operation performs NFC operations in order`() {
        manager.readNdef {}

        discoverTag()

        verifyOrder {
            Ndef.get(tag)
            ndef.connect()
            ndef.ndefMessage
            ndef.close()
        }
    }

    @Test
    fun `successful read invokes completion once`() {
        var completionCount = 0

        manager.readNdef {
            completionCount++
        }

        discoverTag()

        assertEquals(1, completionCount)
    }

    @Test
    fun `reading unsupported tag returns NdefNotSupported`() {
        every { Ndef.get(tag) } returns null

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertNotNull(result)
        assertTrue(
            result!!.exceptionOrNull() is NfcError.NdefNotSupported
        )

        verify(exactly = 0) {
            ndef.connect()
        }
    }

    @Test
    fun `reading tag without message returns NoNdefMessage`() {
        every { ndef.ndefMessage } returns null

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertNotNull(result)
        assertTrue(
            result!!.exceptionOrNull() is NfcError.NoNdefMessage
        )
    }

    @Test
    fun `read operation propagates connection failure`() {
        val error = IOException("Connection failed")

        every { ndef.connect() } throws error

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
    }

    @Test
    fun `read operation propagates message retrieval failure`() {
        val error = IOException("Read failed")

        every { ndef.ndefMessage } throws error

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
    }

    @Test
    fun `read operation closes connection after read failure`() {
        every {
            ndef.ndefMessage
        } throws IOException("Read failed")

        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `read operation closes connection after connect failure`() {
        every {
            ndef.connect()
        } throws IOException("Connection failed")

        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `successful read ends session when ignore is rejected`() {
        manager.readNdef {}

        discoverTag()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `failed read ends session when ignore is rejected`() {
        every { Ndef.get(tag) } returns null

        manager.readNdef {}

        discoverTag()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `new read session can start after successful read`() {
        manager.readNdef {}
        discoverTag()

        manager.readNdef {}

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
    }

    @Test
    fun `new read session can start after failed read`() {
        every { Ndef.get(tag) } returns null

        manager.readNdef {}
        discoverTag()

        every { Ndef.get(tag) } returns ndef

        manager.readNdef {}

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `read session does not emit scan discovery event`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)

        manager.readNdef {}

        discoverTag()

        verify(exactly = 0) {
            listener.invoke(any())
        }
    }

    @Test
    fun `read operation requests tag ignore with expected debounce`() {
        manager.readNdef {}

        discoverTag()

        verify(exactly = 1) {
            adapter.ignore(
                tag,
                1000,
                any(),
                any()
            )
        }
    }

    @Test
    fun `accepted ignore keeps session active after read completes`() {
        every {
            adapter.ignore(any(), any(), any(), any())
        } returns true

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertNotNull(result)
        assertSame(message, result!!.getOrThrow())

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.disableReaderMode(any())
        }
    }

    @Test
    fun `tag removal ends read session`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        manager.readNdef {}

        discoverTag()

        assertTrue(manager.isSessionActive)

        removalCallback.captured.onTagRemoved()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `tag removal does not invoke read completion twice`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        var completionCount = 0

        manager.readNdef {
            completionCount++
        }

        discoverTag()

        assertEquals(1, completionCount)

        removalCallback.captured.onTagRemoved()

        assertEquals(1, completionCount)
    }

    @Test
    fun `additional tag discoveries during pending removal are ignored`() {
        every {
            adapter.ignore(any(), any(), any(), any())
        } returns true

        manager.readNdef {}

        discoverTag()
        discoverTag()
        discoverTag()

        verify(exactly = 1) {
            executor.execute(any<Runnable>())
        }

        verify(exactly = 1) {
            ndef.connect()
        }
    }

    @Test
    fun `write session completes successfully`() {
        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertNotNull(result)
        assertTrue(result!!.isSuccess)
    }

    @Test
    fun `write operation connects to NDEF tag`() {
        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.connect()
        }
    }

    @Test
    fun `write operation writes supplied message`() {
        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `write operation closes NDEF connection`() {
        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write operation executes on executor`() {
        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            executor.execute(any<Runnable>())
        }
    }

    @Test
    fun `write operation performs NFC operations in order`() {
        manager.writeNdef(message) {}

        discoverTag()

        verifyOrder {
            Ndef.get(tag)
            ndef.connect()
            ndef.isWritable
            message.toByteArray()
            ndef.maxSize
            ndef.writeNdefMessage(message)
            ndef.close()
        }
    }

    @Test
    fun `successful write invokes completion once`() {
        var completionCount = 0

        manager.writeNdef(message) {
            completionCount++
        }

        discoverTag()

        assertEquals(1, completionCount)
    }

    @Test
    fun `writing unsupported tag returns NdefNotSupported`() {
        every { Ndef.get(tag) } returns null

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertTrue(
            result?.exceptionOrNull() is NfcError.NdefNotSupported
        )

        verify(exactly = 0) {
            ndef.connect()
        }

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `writing read only tag returns TagReadOnly`() {
        every { ndef.isWritable } returns false

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertTrue(
            result?.exceptionOrNull() is NfcError.TagReadOnly
        )

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `read only tag is rejected before capacity check`() {
        every { ndef.isWritable } returns false

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            ndef.maxSize
        }

        verify(exactly = 0) {
            message.toByteArray()
        }
    }

    @Test
    fun `read only tag connection is closed`() {
        every { ndef.isWritable } returns false

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `message smaller than tag capacity is accepted`() {
        every {
            message.toByteArray()
        } returns ByteArray(255)

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertEquals(true, result?.isSuccess)

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `message equal to tag capacity is accepted`() {
        every {
            message.toByteArray()
        } returns ByteArray(256)

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertEquals(true, result?.isSuccess)

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `message exceeding tag capacity is rejected`() {
        every {
            message.toByteArray()
        } returns ByteArray(257)

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertTrue(
            result?.exceptionOrNull() is
                NfcError.InsufficientCapacity
        )

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `insufficient capacity error contains correct sizes`() {
        every {
            message.toByteArray()
        } returns ByteArray(512)

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertEquals(
            "Message requires 512 bytes, but tag supports 256 bytes",
            result?.exceptionOrNull()?.message
        )
    }

    @Test
    fun `tag with zero capacity rejects nonempty message`() {
        every { ndef.maxSize } returns 0

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertTrue(
            result?.exceptionOrNull() is
                NfcError.InsufficientCapacity
        )

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `insufficient capacity closes NDEF connection`() {
        every { ndef.maxSize } returns 1

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write operation propagates connection failure`() {
        val error = IOException("Connection failed")

        every { ndef.connect() } throws error

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `write operation propagates write failure`() {
        val error = IOException("Write failed")

        every {
            ndef.writeNdefMessage(message)
        } throws error

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
    }

    @Test
    fun `write operation closes connection after write failure`() {
        every {
            ndef.writeNdefMessage(message)
        } throws IOException("Write failed")

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write operation closes connection after connect failure`() {
        every {
            ndef.connect()
        } throws IOException("Connection failed")

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write operation propagates close failure`() {
        val error = IOException("Close failed")

        every { ndef.close() } throws error

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
    }

    @Test
    fun `close failure does not replace original write failure`() {
        val writeError = IOException("Write failed")
        val closeError = IOException("Close failed")

        every {
            ndef.writeNdefMessage(message)
        } throws writeError

        every { ndef.close() } throws closeError

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertSame(writeError, result?.exceptionOrNull())

        assertTrue(
            writeError.suppressed.contains(closeError)
        )
    }

    @Test
    fun `successful write ends session when ignore is rejected`() {
        manager.writeNdef(message) {}

        discoverTag()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `failed write ends session when ignore is rejected`() {
        every { ndef.isWritable } returns false

        manager.writeNdef(message) {}

        discoverTag()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `new write session can start after successful write`() {
        manager.writeNdef(message) {}
        discoverTag()

        manager.writeNdef(message) {}

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
    }

    @Test
    fun `new write session can start after failed write`() {
        every { ndef.isWritable } returns false

        manager.writeNdef(message) {}
        discoverTag()

        every { ndef.isWritable } returns true

        manager.writeNdef(message) {}

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `write session does not emit scan discovery event`() {
        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            listener.invoke(any())
        }
    }

    @Test
    fun `write operation requests tag ignore with expected debounce`() {
        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 1) {
            adapter.ignore(
                tag,
                1000,
                any(),
                any()
            )
        }
    }

    @Test
    fun `accepted ignore keeps session active after write completes`() {
        every {
            adapter.ignore(any(), any(), any(), any())
        } returns true

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertEquals(true, result?.isSuccess)

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 0) {
            adapter.disableReaderMode(any())
        }
    }

    @Test
    fun `tag removal ends write session`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        manager.writeNdef(message) {}

        discoverTag()

        assertTrue(manager.isSessionActive)

        removalCallback.captured.onTagRemoved()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `tag removal does not invoke write completion twice`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        var completionCount = 0

        manager.writeNdef(message) {
            completionCount++
        }

        discoverTag()

        assertEquals(1, completionCount)

        removalCallback.captured.onTagRemoved()

        assertEquals(1, completionCount)
    }

    @Test
    fun `additional discoveries do not cause duplicate writes`() {
        every {
            adapter.ignore(any(), any(), any(), any())
        } returns true

        manager.writeNdef(message) {}

        discoverTag()
        discoverTag()
        discoverTag()

        verify(exactly = 1) {
            executor.execute(any<Runnable>())
        }

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `read completion waits for IO operation`() {
        pauseIoExecutor()

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertNull(result)
        assertEquals(1, pendingIoTasks.size)
        assertTrue(manager.isSessionActive)

        runNextIoTask()

        assertSame(message, result?.getOrThrow())
        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `write completion waits for IO operation`() {
        pauseIoExecutor()

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertNull(result)
        assertEquals(1, pendingIoTasks.size)

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        runNextIoTask()

        assertEquals(true, result?.isSuccess)

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `read completion follows expected dispatch sequence`() {
        pauseIoExecutor()
        pauseMainHandler()

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertEquals(1, pendingMainTasks.size)
        assertTrue(pendingIoTasks.isEmpty())
        assertNull(result)

        runNextMainTask()

        assertEquals(1, pendingIoTasks.size)
        assertNull(result)

        runNextIoTask()

        assertEquals(1, pendingMainTasks.size)
        assertNull(result)

        runNextMainTask()

        assertSame(message, result?.getOrThrow())
        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `duplicate discoveries during pending read are ignored`() {
        pauseIoExecutor()

        manager.readNdef {}

        discoverTag()
        discoverTag()
        discoverTag()

        assertEquals(1, pendingIoTasks.size)

        verify(exactly = 1) {
            executor.execute(any<Runnable>())
        }

        runAllIoTasks()

        verify(exactly = 1) {
            ndef.connect()
        }
    }

    @Test
    fun `duplicate discoveries during pending write are ignored`() {
        pauseIoExecutor()

        manager.writeNdef(message) {}

        discoverTag()
        discoverTag()
        discoverTag()

        assertEquals(1, pendingIoTasks.size)

        runAllIoTasks()

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }
    }

    @Test
    fun `different tag is ignored while read is pending`() {
        pauseIoExecutor()

        val secondTag = mockk<Tag>()

        manager.readNdef {}

        discoverTag()
        discoverTag(secondTag)

        assertEquals(1, pendingIoTasks.size)

        runAllIoTasks()

        verify(exactly = 0) {
            Ndef.get(secondTag)
        }
    }

    @Test
    fun `cancelling pending read completes with cancellation`() {
        pauseIoExecutor()

        val results = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            results.add(it)
        }

        discoverTag()

        assertEquals(1, pendingIoTasks.size)
        assertTrue(results.isEmpty())

        manager.stopSession()

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )

        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `late read result does not complete cancelled session again`() {
        pauseIoExecutor()

        val results = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            results.add(it)
        }

        discoverTag()
        manager.stopSession()

        runAllIoTasks()

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )

        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `late write result does not complete cancelled session again`() {
        pauseIoExecutor()

        val results = mutableListOf<Result<Unit>>()

        manager.writeNdef(message) {
            results.add(it)
        }

        discoverTag()
        manager.stopSession()

        runAllIoTasks()

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )
    }

    @Test
    fun `cancelled queued write does not modify tag`() {
        pauseIoExecutor()

        manager.writeNdef(message) {}

        discoverTag()
        manager.stopSession()

        runAllIoTasks()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `cancelled queued read does not access tag`() {
        pauseIoExecutor()

        manager.readNdef {}

        discoverTag()
        manager.stopSession()

        runAllIoTasks()

        verify(exactly = 0) {
            Ndef.get(any())
        }

        verify(exactly = 0) {
            ndef.connect()
        }
    }

    @Test
    fun `cancelled queued write does not access tag`() {
        pauseIoExecutor()

        manager.writeNdef(message) {}

        discoverTag()
        manager.stopSession()

        runAllIoTasks()

        verify(exactly = 0) {
            Ndef.get(any())
        }

        verify(exactly = 0) {
            ndef.connect()
        }

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `queued write does not execute after destruction`() {
        pauseIoExecutor()

        manager.writeNdef(message) {}

        discoverTag()
        manager.destroy()

        runAllIoTasks()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `new session does not reactivate cancelled write`() {
        pauseIoExecutor()

        manager.writeNdef(message) {}

        discoverTag()
        manager.stopSession()

        manager.writeNdef(message) {}

        discoverTag()

        assertEquals(2, pendingIoTasks.size)

        runNextIoTask()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        assertTrue(manager.isSessionActive)

        runNextIoTask()

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }

        assertFalse(manager.isSessionActive)
    }

    @Test
    fun `old read result does not interfere with new scan session`() {
        pauseIoExecutor()

        var completionCount = 0

        manager.readNdef {
            completionCount++
        }

        discoverTag()
        manager.stopSession()

        manager.startSession()

        runAllIoTasks()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
        assertEquals(1, completionCount)

        verify(exactly = 0) {
            adapter.ignore(any(), any(), any(), any())
        }
    }

    @Test
    fun `old read result does not complete new read session`() {
        pauseIoExecutor()

        val firstResults = mutableListOf<Result<NdefMessage>>()
        val secondResults = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            firstResults.add(it)
        }

        discoverTag()
        manager.stopSession()

        manager.readNdef {
            secondResults.add(it)
        }

        discoverTag()

        assertEquals(2, pendingIoTasks.size)

        runNextIoTask()

        assertEquals(1, firstResults.size)
        assertTrue(firstResults.single().isFailure)
        assertTrue(secondResults.isEmpty())
        assertTrue(manager.isSessionActive)

        runNextIoTask()

        assertEquals(1, secondResults.size)
        assertSame(message, secondResults.single().getOrThrow())
    }

    @Test
    fun `old write result does not complete new write session`() {
        pauseIoExecutor()

        val firstResults = mutableListOf<Result<Unit>>()
        val secondResults = mutableListOf<Result<Unit>>()

        manager.writeNdef(message) {
            firstResults.add(it)
        }

        discoverTag()
        manager.stopSession()

        manager.writeNdef(message) {
            secondResults.add(it)
        }

        discoverTag()

        runNextIoTask()

        assertEquals(1, firstResults.size)
        assertTrue(firstResults.single().isFailure)
        assertTrue(secondResults.isEmpty())
        assertTrue(manager.isSessionActive)

        runNextIoTask()

        assertEquals(1, secondResults.size)
        assertTrue(secondResults.single().isSuccess)
    }

    @Test
    fun `read result queued on main handler is ignored after cancellation`() {
        pauseIoExecutor()
        pauseMainHandler()

        val results = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            results.add(it)
        }

        discoverTag()

        runNextMainTask()
        runNextIoTask()

        assertEquals(1, pendingMainTasks.size)
        assertTrue(results.isEmpty())

        manager.stopSession()

        runAllMainTasks()

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )
    }

    @Test
    fun `queued discovery is ignored after session stops`() {
        pauseMainHandler()

        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        discoverTag()

        assertEquals(1, pendingMainTasks.size)

        manager.stopSession()

        runAllMainTasks()

        verify(exactly = 0) {
            listener.invoke(any())
        }
    }

    @Test
    fun `queued discovery from old session is ignored after restart`() {
        pauseMainHandler()

        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        manager.setOnTagDiscovered(listener)
        manager.startSession()

        discoverTag()

        manager.stopSession()
        manager.startSession()

        runAllMainTasks()

        verify(exactly = 0) {
            listener.invoke(any())
        }

        discoverTag()
        runAllMainTasks()

        verify(exactly = 1) {
            listener.invoke(any())
        }
    }

    @Test
    fun `old tag removal callback does not stop new session`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        manager.readNdef {}

        discoverTag()

        val oldCallback = removalCallback.captured

        manager.stopSession()
        manager.startSession()

        oldCallback.onTagRemoved()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `duplicate tag removal callbacks are ignored`() {
        val removalCallback =
            slot<NfcAdapter.OnTagRemovedListener>()

        every {
            adapter.ignore(
                tag,
                1000,
                capture(removalCallback),
                any()
            )
        } returns true

        var endedCount = 0

        manager.onSessionEnded = {
            endedCount++
        }

        manager.readNdef {}
        discoverTag()

        removalCallback.captured.onTagRemoved()
        removalCallback.captured.onTagRemoved()

        assertEquals(1, endedCount)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `starting session outside main thread throws`() {
        simulateBackgroundThread()

        try {
            assertThrows(IllegalStateException::class.java) {
                manager.startSession()
            }

            assertFalse(manager.isSessionRequested)
        } finally {
            simulateMainThread()
        }
    }

    @Test
    fun `stopping session outside main thread throws`() {
        manager.startSession()

        simulateBackgroundThread()

        try {
            assertThrows(IllegalStateException::class.java) {
                manager.stopSession()
            }

            assertTrue(manager.isSessionActive)
        } finally {
            simulateMainThread()
        }
    }

    @Test
    fun `reading outside main thread throws`() {
        simulateBackgroundThread()

        try {
            assertThrows(IllegalStateException::class.java) {
                manager.readNdef {}
            }
        } finally {
            simulateMainThread()
        }
    }

    @Test
    fun `writing outside main thread throws`() {
        simulateBackgroundThread()

        try {
            assertThrows(IllegalStateException::class.java) {
                manager.writeNdef(message) {}
            }
        } finally {
            simulateMainThread()
        }
    }

    @Test
    fun `setting tag listener outside main thread posts to handler`() {
        pauseMainHandler()

        val listener =
            mockk<(Map<String, Any>) -> Unit>(relaxed = true)

        simulateBackgroundThread()

        try {
            manager.setOnTagDiscovered(listener)

            assertEquals(1, pendingMainTasks.size)
        } finally {
            simulateMainThread()
        }

        runAllMainTasks()

        manager.startSession()
        discoverTag()
        runAllMainTasks()

        verify(exactly = 1) {
            listener.invoke(any())
        }
    }

    @Test
    fun `setting state listener outside main thread posts to handler`() {
        pauseMainHandler()

        val listener = mockk<() -> Unit>(relaxed = true)

        simulateBackgroundThread()

        try {
            manager.setOnSessionStateChanged(listener)

            assertEquals(1, pendingMainTasks.size)
        } finally {
            simulateMainThread()
        }

        runAllMainTasks()

        manager.startSession()

        verify(exactly = 1) {
            listener.invoke()
        }
    }

    @Test
    fun `destroy outside main thread posts to handler`() {
        pauseMainHandler()

        manager.startSession()

        simulateBackgroundThread()

        try {
            manager.destroy()

            assertEquals(1, pendingMainTasks.size)
            assertTrue(manager.isSessionActive)
        } finally {
            simulateMainThread()
        }

        runAllMainTasks()

        assertFalse(manager.isSessionActive)

        verify(exactly = 1) {
            executor.shutdownNow()
        }
    }

    @Test
    fun `destroy shuts down IO executor`() {
        manager.destroy()

        verify(exactly = 1) {
            executor.shutdownNow()
        }
    }

    @Test
    fun `destroy is idempotent`() {
        manager.destroy()
        manager.destroy()
        manager.destroy()

        verify(exactly = 1) {
            executor.shutdownNow()
        }
    }

    @Test
    fun `destroy stops active scan session`() {
        manager.startSession()

        manager.destroy()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)

        verify(exactly = 1) {
            adapter.disableReaderMode(activity)
        }
    }

    @Test
    fun `destroy cancels pending read`() {
        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        manager.destroy()

        assertTrue(
            result?.exceptionOrNull() is NfcError.SessionCancelled
        )
    }

    @Test
    fun `destroy cancels pending write`() {
        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        manager.destroy()

        assertTrue(
            result?.exceptionOrNull() is NfcError.SessionCancelled
        )
    }

    @Test
    fun `destroy does not emit session ended or state change events`() {
        val ended = mockk<() -> Unit>(relaxed = true)
        val changed = mockk<() -> Unit>(relaxed = true)

        manager.startSession()

        manager.onSessionEnded = ended
        manager.setOnSessionStateChanged(changed)

        manager.destroy()

        verify(exactly = 0) {
            ended.invoke()
        }

        verify(exactly = 0) {
            changed.invoke()
        }
    }

    @Test
    fun `cannot start scan after destruction`() {
        manager.destroy()

        assertThrows(IllegalStateException::class.java) {
            manager.startSession()
        }

        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `cannot start read after destruction`() {
        manager.destroy()

        assertThrows(IllegalStateException::class.java) {
            manager.readNdef {}
        }

        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `cannot start write after destruction`() {
        manager.destroy()

        assertThrows(IllegalStateException::class.java) {
            manager.writeNdef(message) {}
        }

        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `late IO result is ignored after destruction`() {
        pauseIoExecutor()

        val results = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            results.add(it)
        }

        discoverTag()

        manager.destroy()

        // Simulates outstanding work that survived shutdown.
        runAllIoTasks()

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )

        verify(exactly = 0) {
            adapter.ignore(any(), any(), any(), any())
        }
    }

    @Test
    fun `read cancelled during connection does not retrieve message`() {
        every {
            ndef.connect()
        } answers {
            manager.stopSession()
        }

        val results = mutableListOf<Result<NdefMessage>>()

        manager.readNdef {
            results.add(it)
        }

        discoverTag()

        verify(exactly = 0) {
            ndef.ndefMessage
        }

        verify(exactly = 1) {
            ndef.close()
        }

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )
    }

    @Test
    fun `write cancelled during connection does not modify tag`() {
        every {
            ndef.connect()
        } answers {
            manager.stopSession()
        }

        val results = mutableListOf<Result<Unit>>()

        manager.writeNdef(message) {
            results.add(it)
        }

        discoverTag()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        verify(exactly = 1) {
            ndef.close()
        }

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )
    }

    @Test
    fun `write cancelled during writable check does not modify tag`() {
        every {
            ndef.isWritable
        } answers {
            manager.stopSession()
            true
        }

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write cancelled during capacity check does not modify tag`() {
        every {
            ndef.maxSize
        } answers {
            manager.stopSession()
            256
        }

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `write cancelled during NDEF lookup does not connect`() {
        every {
            Ndef.get(tag)
        } answers {
            manager.stopSession()
            ndef
        }

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            ndef.connect()
        }

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }

        verify(exactly = 1) {
            ndef.close()
        }
    }

    @Test
    fun `cancellation during physical write does not deliver success`() {
        every {
            ndef.writeNdefMessage(message)
        } answers {
            manager.stopSession()
        }

        val results = mutableListOf<Result<Unit>>()

        manager.writeNdef(message) {
            results.add(it)
        }

        discoverTag()

        verify(exactly = 1) {
            ndef.writeNdefMessage(message)
        }

        verify(exactly = 1) {
            ndef.close()
        }

        assertEquals(1, results.size)

        assertTrue(
            results.single().exceptionOrNull()
                is NfcError.SessionCancelled
        )
    }

    @Test
    fun `reader mode enable failure rolls back session state`() {
        val error = IllegalStateException("Enable failed")

        every {
            adapter.enableReaderMode(any(), any(), any(), any())
        } throws error

        val thrown = assertThrows(
            IllegalStateException::class.java
        ) {
            manager.startSession()
        }

        assertSame(error, thrown)

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `reader mode enable failure does not emit events`() {
        val started = mockk<() -> Unit>(relaxed = true)
        val changed = mockk<() -> Unit>(relaxed = true)

        manager.onSessionStarted = started
        manager.setOnSessionStateChanged(changed)

        every {
            adapter.enableReaderMode(any(), any(), any(), any())
        } throws IllegalStateException("Enable failed")

        assertThrows(IllegalStateException::class.java) {
            manager.startSession()
        }

        verify(exactly = 0) {
            started.invoke()
        }

        verify(exactly = 0) {
            changed.invoke()
        }
    }

    @Test
    fun `session can recover from reader mode enable failure`() {
        every {
            adapter.enableReaderMode(any(), any(), any(), any())
        } throws IllegalStateException("Enable failed")

        assertThrows(IllegalStateException::class.java) {
            manager.startSession()
        }

        every {
            adapter.enableReaderMode(
                any(),
                capture(readerCallback),
                any(),
                any()
            )
        } just Runs

        manager.startSession()

        assertTrue(manager.isSessionActive)
        assertTrue(manager.isSessionRequested)
    }

    @Test
    fun `failed read start does not retain completion`() {
        var completionCount = 0

        every {
            adapter.enableReaderMode(any(), any(), any(), any())
        } throws IllegalStateException("Enable failed")

        assertThrows(IllegalStateException::class.java) {
            manager.readNdef {
                completionCount++
            }
        }

        every {
            adapter.enableReaderMode(
                any(),
                capture(readerCallback),
                any(),
                any()
            )
        } just Runs

        manager.startSession()
        manager.stopSession()

        assertEquals(0, completionCount)
    }

    @Test
    fun `failed write start does not retain completion`() {
        var completionCount = 0

        every {
            adapter.enableReaderMode(any(), any(), any(), any())
        } throws IllegalStateException("Enable failed")

        assertThrows(IllegalStateException::class.java) {
            manager.writeNdef(message) {
                completionCount++
            }
        }

        every {
            adapter.enableReaderMode(
                any(),
                capture(readerCallback),
                any(),
                any()
            )
        } just Runs

        manager.startSession()
        manager.stopSession()

        assertEquals(0, completionCount)
    }

    @Test
    fun `reader mode disable failure clears session state`() {
        manager.startSession()

        every {
            adapter.disableReaderMode(activity)
        } throws IllegalStateException("Disable failed")

        manager.stopSession()

        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `reader mode disable failure allows another session`() {
        manager.startSession()

        every {
            adapter.disableReaderMode(activity)
        } throws IllegalStateException("Disable failed")

        manager.stopSession()

        every {
            adapter.disableReaderMode(activity)
        } just Runs

        manager.startSession()

        assertTrue(manager.isSessionActive)
    }

    @Test
    fun `executor rejection completes read with failure`() {
        val error = RejectedExecutionException("Executor unavailable")

        every {
            executor.execute(any<Runnable>())
        } throws error

        var result: Result<NdefMessage>? = null

        manager.readNdef {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `executor rejection completes write with failure`() {
        val error = RejectedExecutionException("Executor unavailable")

        every {
            executor.execute(any<Runnable>())
        } throws error

        var result: Result<Unit>? = null

        manager.writeNdef(message) {
            result = it
        }

        discoverTag()

        assertSame(error, result?.exceptionOrNull())
        assertFalse(manager.isSessionActive)
        assertFalse(manager.isSessionRequested)
    }

    @Test
    fun `executor rejection does not access NFC tag`() {
        every {
            executor.execute(any<Runnable>())
        } throws RejectedExecutionException()

        manager.writeNdef(message) {}

        discoverTag()

        verify(exactly = 0) {
            Ndef.get(any())
        }

        verify(exactly = 0) {
            ndef.writeNdefMessage(any())
        }
    }

    @Test
    fun `executor rejection does not request tag ignore`() {
        every {
            executor.execute(any<Runnable>())
        } throws RejectedExecutionException()

        manager.readNdef {}

        discoverTag()

        verify(exactly = 0) {
            adapter.ignore(any(), any(), any(), any())
        }
    }

    @Test
    fun `executor rejection invokes completion only once`() {
        every {
            executor.execute(any<Runnable>())
        } throws RejectedExecutionException()

        var completionCount = 0

        manager.readNdef {
            completionCount++
        }

        discoverTag()
        manager.stopSession()

        assertEquals(1, completionCount)
    }
}