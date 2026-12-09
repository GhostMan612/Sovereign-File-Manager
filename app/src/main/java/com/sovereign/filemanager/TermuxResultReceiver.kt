package com.sovereign.filemanager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * WO-009: receives RUN_COMMAND results via the PendingIntent attached to a
 * dispatched request. Declared in the manifest (`exported=false` — the
 * PendingIntent targets it explicitly, so it needs no export). Parses the
 * result bundle ([TermuxAndroid.parseResult]) and forwards it on
 * [TermuxResultBus] with the request code the sender put in the
 * PendingIntent's base intent (`EXTRA_REQUEST_CODE`): preset results go to
 * the ViewModel's last-result state, probe results drive the availability
 * state machine. A killed job (phantom-process, spec §4) arrives as a
 * non-success result, never as a silent success.
 *
 * No UI lives here: the receiver only parses + forwards. MainActivity owns
 * the bus handler and the ViewModel owns the state.
 */
class TermuxResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val result = TermuxAndroid.parseResult(intent) ?: return
        val requestCode = intent.getIntExtra(
            EXTRA_REQUEST_CODE, TermuxIntegration.PRESET_REQUEST_CODE,
        )
        TermuxResultBus.onResult?.invoke(requestCode, result)
    }

    companion object {
        /** Base-intent extra carrying the PendingIntent request code. */
        const val EXTRA_REQUEST_CODE: String = "com.sovereign.filemanager.termux_request_code"
    }
}
