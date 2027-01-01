package dev.widfull.plugin

import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout

/** What a tap on a notification or on one of its buttons does. */
object NotificationActions {
    /** Whether the button shows something or takes input, which needs the device unlocked first. */
    fun needsUnlock(action: Notification.Action): Boolean {
        // Before Android 12 there is no telling whether it opens a screen
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return action.isAuthenticationRequired || action.actionIntent.isActivity || !action.remoteInputs.isNullOrEmpty()
    }

    /**
     * Runs the button [index] of the notification [key], or opens it when [index] is negative. Called once the device
     * is unlocked; [done] is called when nothing more is to be shown.
     */
    fun run(activity: Activity, key: String, packageName: String, index: Int, done: () -> Unit) {
        val sbn = WidfullNotificationListener.find(key)
        val action = sbn?.notification?.actions?.getOrNull(index)
        val input = action?.remoteInputs?.firstOrNull { it.allowFreeFormInput }
        when {
            action == null -> {
                open(activity, sbn?.notification, key, packageName)
                done()
            }
            input != null -> {
                val title = sbn?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)
                reply(activity, title, action, input, done)
            }
            else -> {
                send(activity, action.actionIntent)
                done()
            }
        }
    }

    private fun open(ctx: Context, notification: Notification?, key: String, packageName: String) {
        val intent = notification?.contentIntent
        if (intent == null || !send(ctx, intent)) {
            ActionExecutor.launchApp(ctx, packageName)
        } else if (notification.flags and Notification.FLAG_AUTO_CANCEL != 0) {
            // The system cancels it on a tap in its own list only
            WidfullNotificationListener.dismiss(listOf(key))
        }
    }

    private fun reply(activity: Activity, title: CharSequence?, action: Notification.Action, input: RemoteInput, done: () -> Unit) {
        // The activity itself is see-through and has no look of its own
        val builder = AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val field = EditText(builder.context).apply { hint = input.label }
        val side = LockScreenViewBuilder.dp(activity, 20)
        val box = FrameLayout(builder.context).apply {
            setPadding(side, 0, side, 0)
            addView(field)
        }
        val dialog = builder
            .setTitle(title)
            .setView(box)
            .setPositiveButton("送信") { _, _ ->
                if (field.text.isBlank()) return@setPositiveButton
                val filled = Intent()
                val results = Bundle().apply { putCharSequence(input.resultKey, field.text) }
                RemoteInput.addResultsToIntent(action.remoteInputs, filled, results)
                send(activity, action.actionIntent, filled)
            }
            .setNegativeButton("キャンセル", null)
            .setOnDismissListener { done() }
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        field.requestFocus()
    }

    fun send(ctx: Context, intent: PendingIntent, filled: Intent? = null): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // From Android 14 the sender has to let the intent open a screen
            @Suppress("DEPRECATION")
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            intent.send(ctx, 0, filled, null, null, null, options.toBundle())
        } else {
            intent.send(ctx, 0, filled)
        }
    }.onFailure { logDiagWarning("action", "cannot send the notification's intent", it) }.isSuccess
}
