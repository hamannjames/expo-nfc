package com.hamann.exponfc

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.Promise

class ExpoNfcModule : Module {
    private val nfcSessionManager: NfcSessionManager
  
    constructor() : super() {
        nfcSessionManager = NfcSessionManager(
            contextProvider = { appContext.reactContext },
            activityProvider = { appContext.currentActivity }
        )
    }

    internal constructor(
        nfcSessionManager: NfcSessionManager
    ) : super() {
        this.nfcSessionManager = nfcSessionManager
    }

    internal fun startSession(promise: Promise) {
        try {
            nfcSessionManager.startSession()
            promise.resolve(null)
        } catch (error: Exception) {
            rejectPromise(
                promise,
                error,
                "NFC_START_FAILED"
            )
        }
    }

    internal fun stopSession(promise: Promise) {
        try {
            nfcSessionManager.stopSession()
            promise.resolve(null)
        } catch (error: Exception) {
            rejectPromise(
                promise,
                error,
                "NFC_STOP_FAILED"
            )
        }
    }

    internal fun readNdef(promise: Promise) {
        try {
            nfcSessionManager.readNdef { result ->
                result.fold(
                    onSuccess = { message ->
                        promise.resolve(message.toMap())
                    },
                    onFailure = { error ->
                        rejectPromise(
                            promise,
                            error,
                            "NFC_READ_FAILED"
                        )
                    }
                )
            }
        } catch (error: Exception) {
            rejectPromise(
                promise,
                error,
                "NFC_READ_FAILED"
            )
        }
    }

    internal fun writeNdef(
        input: NdefMessageInput,
        promise: Promise
    ) {
        try {
            val message = input.toNativeMessage()

            nfcSessionManager.writeNdef(message) { result ->
                result.fold(
                    onSuccess = {
                        promise.resolve(null)
                    },
                    onFailure = { error ->
                        rejectPromise(
                            promise,
                            error,
                            "NFC_WRITE_FAILED"
                        )
                    }
                )
            }
        } catch (error: Exception) {
            rejectPromise(
                promise,
                error,
                "NFC_WRITE_FAILED"
            )
        }
    }

    private fun rejectPromise(
        promise: Promise,
        error: Throwable,
        fallbackCode: String
    ) {
        val code = when (error) {
            is NfcError -> error.code
            else -> fallbackCode
        }

        promise.reject(
            code,
            error.message,
            error
        )
    }

    override fun definition() = ModuleDefinition {
        Name("ExpoNfc")

        Events(
            "onTagDiscovered",
            "onSessionStarted",
            "onSessionStopped",
            "onSessionStateChanged"
        )

        AsyncFunction("startSession") { promise: Promise ->
            startSession(promise)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("stopSession") { promise: Promise ->
            stopSession(promise)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("readNdef") { promise: Promise ->
            readNdef(promise)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("writeNdef") {
            input: NdefMessageInput, promise: Promise ->

            writeNdef(input, promise)
        }.runOnQueue(Queues.MAIN)

        Function ("isSupported") {
        nfcSessionManager.isSupported
        }

        Function ("isEnabled") {
        nfcSessionManager.isEnabled
        }

        Function ("isSessionActive") {
            nfcSessionManager.isSessionActive
        }

        OnCreate {
            nfcSessionManager.setOnTagDiscovered { tag ->
                sendEvent("onTagDiscovered", tag)
            }

            nfcSessionManager.setOnSessionStateChanged {
                sendEvent("onSessionStateChanged")
            }

            nfcSessionManager.onSessionStarted = {
                sendEvent("onSessionStarted")
            }

            nfcSessionManager.onSessionEnded = {
                sendEvent("onSessionStopped")
            }
        }

        OnDestroy {
            nfcSessionManager.destroy()
        }

        OnActivityEntersBackground {
        nfcSessionManager.stopSession()
        }

        OnActivityDestroys {
        nfcSessionManager.stopSession()
        }
    }
}
