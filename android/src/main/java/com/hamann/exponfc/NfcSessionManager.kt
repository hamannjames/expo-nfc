package com.hamann.exponfc

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.NdefMessage
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Looper
import java.util.concurrent.CancellationException
import android.os.Handler
import java.util.concurrent.Executors
import android.util.Log
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.RejectedExecutionException

class NfcSessionManager (
    private val contextProvider: () -> Context?,
    private val activityProvider: () -> Activity?,
    private val ioExecutor: ExecutorService =
        Executors.newSingleThreadExecutor()
) {

    private val nfcAdapter: NfcAdapter?
        get() = contextProvider()?.let {
            NfcAdapter.getDefaultAdapter(it)
        }
    
    private val activity: Activity?
        get() = activityProvider()

    private sealed interface SessionMode {
        data class Scan(
            val skipNdefCheck: Boolean = false
        ) : SessionMode

        object Read : SessionMode

        data class Write(
            val message: NdefMessage
        ) : SessionMode
    }

    private sealed interface SessionResult {
        data class Read(
            val message: NdefMessage
        ) : SessionResult

        object Write : SessionResult
    }

    private var sessionRequested = false

    val isSessionRequested: Boolean
        get() = sessionRequested

    private var mode: SessionMode = SessionMode.Scan()

    private var sessionCompletion:
        ((Result<SessionResult>) -> Unit)? = null

    private var readerActivity: Activity? = null

    private var isProcessingTag = false

    private var isDestroyed = false

    private val readerModeActive: Boolean
        get() = readerActivity != null

    private val mainHandler = Handler(Looper.getMainLooper())

    private var sessionId = 0L

    private var sessionCancellation: AtomicBoolean? = null

    val isSupported: Boolean 
        get() = nfcAdapter != null

    val isEnabled: Boolean
        get() = nfcAdapter?.isEnabled == true

    val isSessionActive: Boolean
        get() = readerModeActive

    private var onTagDiscovered: ((Map<String, Any>) -> Unit)? = null
    private var onSessionStateChanged: (() -> Unit)? = null

    var onSessionStarted: (() -> Unit)? = null

    var onSessionEnded: (() -> Unit)? = null

    fun startSession(skipNdefCheck: Boolean = false) {
        assertMainThread()

        if (sessionRequested && mode is SessionMode.Scan) return

        beginSession(SessionMode.Scan(skipNdefCheck))
    }

    fun stopSession() {
        assertMainThread()

        if (!sessionRequested && !readerModeActive) return

        finishSession(
            Result.failure(
                CancellationException("NFC session cancelled")
            )
        )
    }

    fun readNdef(
        completion: (Result<NdefMessage>) -> Unit
    ) {
        assertMainThread()

        if (sessionRequested || readerModeActive) {
            throw NfcError.SessionAlreadyActive()
        }

        sessionCompletion = { result ->
            completion(
                result.mapCatching { sessionResult -> 
                    when (sessionResult) {
                        is SessionResult.Read -> {
                            sessionResult.message
                        }

                        SessionResult.Write -> {
                            throw NfcError.UnexpectedSessionResult()
                        }
                    }
                }
            )
        }

        try {
            beginSession(SessionMode.Read)
        } catch (error: Exception) {
            sessionCompletion = null
            throw error
        }
    }

    fun writeNdef(
        message: NdefMessage,
        completion: (Result<Unit>) -> Unit
    ) {
        assertMainThread()

        if (sessionRequested || readerModeActive) {
            throw NfcError.SessionAlreadyActive()
        }

        sessionCompletion = { result ->
            completion(
                result.mapCatching { sessionResult ->
                    when (sessionResult) {
                        SessionResult.Write -> Unit

                        is SessionResult.Read -> {
                            throw NfcError.UnexpectedSessionResult()
                        }
                    }
                }
            )
        }

        try {
            beginSession(SessionMode.Write(message))
        } catch (error: Exception) {
            sessionCompletion = null
            throw error
        }
    }

    fun setOnTagDiscovered(listener: ((Map<String, Any>) -> Unit)?) {
        runOnMainThread {
            if (!isDestroyed) {
                onTagDiscovered = listener
            }
        }
    }

    fun setOnSessionStateChanged(listener: (() -> Unit)?) {
        runOnMainThread {
            if (!isDestroyed) {
                onSessionStateChanged = listener
            }
        }
    }

    fun destroy() {
        runOnMainThread {
            if (isDestroyed) return@runOnMainThread

            isDestroyed = true

            onTagDiscovered = null
            onSessionStarted = null
            onSessionEnded = null
            onSessionStateChanged = null

            try {
                stopSession()
            } finally {
                ioExecutor.shutdownNow()
            }
        }
    }

    private fun beginSession(mode: SessionMode) {
        assertMainThread()

        check(!isDestroyed) {
            "NFC session manager has been destroyed"
        }

        if (sessionRequested || readerModeActive) {
            throw NfcError.SessionAlreadyActive()
        }

        sessionId++
        sessionCancellation = AtomicBoolean(false)

        this.mode = mode
        sessionRequested = true
        isProcessingTag = false

        try {
            startReaderMode()
        } catch (e: Exception) {
            sessionCancellation?.set(true)
            sessionCancellation = null

            sessionRequested = false
            this.mode = SessionMode.Scan()
            throw e
        }

        onSessionStarted?.invoke()
        onSessionStateChanged?.invoke()
    }

    private fun finishSession(result: Result<SessionResult>) {
        assertMainThread()

        if (!sessionRequested && !readerModeActive) return

        sessionCancellation?.set(true)
        sessionCancellation = null

        val completion = sessionCompletion

        sessionRequested = false
        sessionCompletion = null
        isProcessingTag = false
        mode = SessionMode.Scan()

        val finalResult = try {
            stopReaderMode()
            result
        } catch (e: Exception) {
            result.exceptionOrNull()?.let {
                e.addSuppressed(it)
            }

            Result.failure(e)
        }

        try {
            onSessionEnded?.invoke()
            onSessionStateChanged?.invoke()
        } finally {
            completion?.invoke(finalResult)
        }
    }

    private fun finishTagOperation(
        tag: Tag,
        id: Long,
        result: Result<SessionResult>
    ) {
        assertMainThread()

        if (!isCurrentSession(id)) return

        val completion = sessionCompletion
        sessionCompletion = null
    
        // TODO: This is a but hacky. 1000 is an arbitraty number to simulate most human hand movements and leave some room for error. We want more robust continuous tag scanning and handling of the same tag while making some of it configurable in the future.
        val ignored = nfcAdapter?.ignore(
            tag,
            1000,
            {
                if (isCurrentSession(id)) {
                    finishSession(result)
                }
            },
            mainHandler
        ) ?: false

        if (!ignored) {
            finishSession(result)
        }

        completion?.invoke(result)
    }

    private fun startReaderMode() {
        assertMainThread()

        if (readerModeActive) return

        val activity = activityProvider() ?: throw NfcError.NoActiveActivity()

        if (!isSupported) throw NfcError.NotSupported()

        if (!isEnabled) throw NfcError.NotEnabled()

        var flags =
            NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NFC_BARCODE

        val currentMode = mode

        if (currentMode is SessionMode.Scan && currentMode.skipNdefCheck) {
            flags = flags or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        }

        val currentSessionId = sessionId

        nfcAdapter?.enableReaderMode(
            activity,
            { tag ->
                mainHandler.post {
                    handleDiscoveredTag(tag, currentSessionId)
                }
            },
            flags,
            null
        )

        readerActivity = activity
    }

    private fun stopReaderMode() {
        Log.d("ExpoNfc", "Disabling reader mode")
        assertMainThread()
        
        val activity = readerActivity ?: return

        try {
            val adapter = nfcAdapter
                ?: throw NfcError.NotSupported()

            adapter.disableReaderMode(activity)
        } finally {
            readerActivity = null
        }
    }

    private fun handleScan(tag: Tag) {
        val tagId = tag.id.joinToString("") {
            "%02X".format(it.toInt() and 0xFF)
        }

        onTagDiscovered?.invoke(
            mapOf(
                "id" to tagId,
                "technologies" to tag.techList.toList()
            )
        )
    }

    private fun handleRead(tag: Tag, id: Long) {
        executeTagOperation(tag, id) { cancellation ->
            val ndef = Ndef.get(tag)
                ?: throw NfcError.NdefNotSupported()
            
            ndef.use {
                assertNotCancelled(cancellation)

                it.connect()

                assertNotCancelled(cancellation)

                val message = it.ndefMessage
                    ?: throw NfcError.NoNdefMessage()

                SessionResult.Read(message)
            }
        }
    }

    private fun handleWrite(
        tag: Tag,
        message: NdefMessage,
        id: Long
    ) {
        executeTagOperation(tag, id) { cancellation ->
            val ndef = Ndef.get(tag)
                ?: throw NfcError.NdefNotSupported()

            ndef.use {
                assertNotCancelled(cancellation)

                it.connect()

                assertNotCancelled(cancellation)

                if (!it.isWritable) {
                    throw NfcError.TagReadOnly()
                }

                val required = message.toByteArray().size
                val capacity = it.maxSize

                if (required > capacity) {
                    throw NfcError.InsufficientCapacity(
                        required,
                        capacity
                    )
                }

                assertNotCancelled(cancellation)

                it.writeNdefMessage(message)

                SessionResult.Write
            }
        }
    } 

    private fun handleDiscoveredTag(tag: Tag, id: Long) {
        assertMainThread()

        if (!isCurrentSession(id)) return

        when (val currentMode = mode) {
            is SessionMode.Scan -> handleScan(tag)

            SessionMode.Read -> {
                if (isProcessingTag) return

                isProcessingTag = true
                handleRead(tag, id)
            }

            is SessionMode.Write -> {
                if (isProcessingTag) return

                isProcessingTag = true

                handleWrite(tag, currentMode.message, id)
            }
        }
    }

    private fun assertMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "NFC session state must be accessed on the main thread"
        }
    }

    private fun isCurrentSession(id: Long): Boolean {
        assertMainThread()

        return !isDestroyed && 
            sessionRequested &&
            readerModeActive &&
            sessionId == id
    }

    private fun executeTagOperation(
        tag: Tag,
        id: Long,
        operation: (AtomicBoolean) -> SessionResult
    ) {
        assertMainThread()

        if (!isCurrentSession(id)) return

        val cancellation = sessionCancellation ?: return

        try {
            ioExecutor.execute {
                if (cancellation.get()) {
                    return@execute
                }

                val result: Result<SessionResult> = try {
                    Result.success(operation(cancellation))
                } catch (error: Exception) {
                    Result.failure(error)
                }

                if (cancellation.get()) {
                    return@execute
                }

                mainHandler.post {
                    if (isCurrentSession(id)) {
                        finishTagOperation(tag, id, result)
                    }
                }
            }
        } catch (error: RejectedExecutionException) {
            if (isCurrentSession(id)) {
                finishSession(Result.failure(error))
            }
        }
    }

    private fun runOnMainThread(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post {
                action()
            }
        }
    }

    private fun assertNotCancelled(cancellation: AtomicBoolean) {
        if (cancellation.get()) {
            throw CancellationException("NFC session cancelled")
        }
    }
}