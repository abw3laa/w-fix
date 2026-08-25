package com.abw3laa.wfix.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The system delivers the USB permission result through this receiver.
 * The UI intentionally asks the user to press Scan again so the result is
 * deterministic even when the activity was backgrounded during the dialog.
 */
class UsbPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Permission is queried from UsbManager on the next scan. Keeping this
        // receiver side-effect free prevents duplicate operations after rotation.
    }
}
