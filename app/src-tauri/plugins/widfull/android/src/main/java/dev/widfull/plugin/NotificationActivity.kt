package dev.widfull.plugin

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager

/**
 * Unlocks, then does what was tapped on a notification. Apart from [LockScreenActivity] because it is see-through and
 * in a task of its own: the reply box then stands over what the unlock shows, not over Widfull's settings.
 */
class NotificationActivity : Activity() {
    companion object {
        private const val EXTRA_KEY = "key"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_BUTTON = "button"

        /** Opens the notification [key], or runs its [button] when that is not negative. */
        fun launch(ctx: Context, key: String, packageName: String, button: Int) {
            ctx.startActivity(
                Intent(ctx, NotificationActivity::class.java).apply {
                    putExtra(EXTRA_KEY, key)
                    putExtra(EXTRA_PKG, packageName)
                    putExtra(EXTRA_BUTTON, button)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                },
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val button = intent.getIntExtra(EXTRA_BUTTON, -1)
        ActionExecutor.dismissKeyguardAndRun(
            this,
            onUnlocked = { NotificationActions.run(this, key, pkg, button) { finish() } },
            onCancel = { finish() },
        )
    }
}
