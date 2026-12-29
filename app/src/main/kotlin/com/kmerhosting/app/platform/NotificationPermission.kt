package com.kmerhosting.app.platform

import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.FragmentActivity

/**
 * Android's question about notifications. Create it in `onCreate`, before the activity is shown.
 * After two refusals Android answers no by itself, without a window.
 */
class NotificationPermission(private val activity: FragmentActivity) {
    private var waiting: ((Boolean) -> Unit)? = null
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val answer = waiting
        waiting = null
        answer?.invoke(allowed)
    }

    fun allowed(): Boolean = NotificationManagerCompat.from(activity).areNotificationsEnabled()

    fun ask(onResult: (Boolean) -> Unit) {
        // Before Android 13 there is no question: notifications are on unless the customer turned them off.
        if (Build.VERSION.SDK_INT < 33 || allowed()) return onResult(allowed())
        waiting = onResult
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
