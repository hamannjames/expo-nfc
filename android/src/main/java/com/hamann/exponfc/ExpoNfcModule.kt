package com.hamann.exponfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.Promise

class ExpoNfcModule : Module() {
  private val nfcSessionManager = NfcSessionManager(
    contextProvider = { appContext.reactContext },
    activityProvider = { appContext.currentActivity }
  ).apply {
    setOnSessionStateChanged {
      sendEvent("onSessionStateChanged")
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

    AsyncFunction("startSession") {
      nfcSessionManager.startSession()

      sendEvent("onSessionStarted")
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("stopSession") {
      nfcSessionManager.stopSession()

      sendEvent("onSessionStopped")
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("writeNdef") {
        input: NdefMessageInput, promise: Promise ->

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
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("readNdef") { promise: Promise ->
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
    }

    OnDestroy {
        nfcSessionManager.destroy()
    }

    OnActivityEntersForeground {
      if (nfcSessionManager.isSessionRequested) {
          nfcSessionManager.startSession()
      }
    }

    OnActivityEntersBackground {
      nfcSessionManager.stopSession()
    }

    OnActivityDestroys {
      nfcSessionManager.stopSession()
    }
  }
}
