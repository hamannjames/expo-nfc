package com.hamann.exponfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.functions.Queues

class ExpoNfcModule : Module() {
  private var sessionRequested = false

  private var readerActivity: Activity? = null

  private val nfcAdapter: NfcAdapter?
    get() = appContext.reactContext?.let {
      NfcAdapter.getDefaultAdapter(it)
    }

  private val readerModeActive: Boolean
    get() = readerActivity != null

  private fun handleDiscoveredTag(tag: Tag) {
    val tagId = tag.id.joinToString("") {
      "%02X".format(it.toInt() and 0xFF)
    }

    sendEvent(
      "onTagDiscovered",
      mapOf(
          "id" to tagId,
          "technologies" to tag.techList.toList()
      )
    )
  }

  private val isSupported: Boolean 
    get() = nfcAdapter != null

  private val isEnabled: Boolean
    get() = nfcAdapter?.isEnabled == true

  private fun startReaderMode() {
    if (readerModeActive) return

    val activity = appContext.currentActivity ?: throw IllegalStateException("No active activity")

    if (!isSupported) throw IllegalStateException("NFC is not supported")

    if (!isEnabled) throw IllegalStateException("NFC is disabled")

    val flags =
        NfcAdapter.FLAG_READER_NFC_A or
        NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_NFC_F or
        NfcAdapter.FLAG_READER_NFC_V or
        NfcAdapter.FLAG_READER_NFC_BARCODE

    nfcAdapter?.enableReaderMode(activity, { tag ->
      handleDiscoveredTag(tag)
    }, flags, null)

    readerActivity = activity
  }

  private fun stopReaderMode() {
    val activity = readerActivity ?: return

    try {
        nfcAdapter?.disableReaderMode(activity)
    } finally {
        readerActivity = null
    }
  }

  override fun definition() = ModuleDefinition {
    Name("ExpoNfc")

    Events(
      "onTagDiscovered",
      "onSessionStarted",
      "onSessionStopped"
    )

    AsyncFunction("startSession") {
      startReaderMode()
      sessionRequested = true

      sendEvent("onSessionStarted")
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("stopSession") {
      sessionRequested = false
      stopReaderMode()

      sendEvent("onSessionStopped")
    }.runOnQueue(Queues.MAIN)

    Function ("isSupported") {
      isSupported
    }

    Function ("isEnabled") {
      isEnabled
    }

    OnActivityEntersForeground {
      if (sessionRequested) {
          startReaderMode()
      }
    }

    OnActivityEntersBackground {
      stopReaderMode()
    }

    OnActivityDestroys {
      stopReaderMode()
    }
  }
}
