package com.hamann.exponfc

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.nfc.NdefMessage
import android.nfc.Tag

import io.mockk.*

import java.util.concurrent.CancellationException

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

    private var currentContext: Context? = null
    private var currentActivity: Activity? = null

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

        manager = NfcSessionManager(
            contextProvider = { currentContext },
            activityProvider = { currentActivity }
        )
    }

    private val baseReaderFlags =
        NfcAdapter.FLAG_READER_NFC_A or
        NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_NFC_F or
        NfcAdapter.FLAG_READER_NFC_V or
        NfcAdapter.FLAG_READER_NFC_BARCODE

    private fun discoverTag(discoveredTag: Tag = tag) {
        readerCallback.captured.onTagDiscovered(discoveredTag)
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
        assertTrue(result!!.exceptionOrNull() is CancellationException)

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
        assertTrue(result!!.exceptionOrNull() is CancellationException)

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
}