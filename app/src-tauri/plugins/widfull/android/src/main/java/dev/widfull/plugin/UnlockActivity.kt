package dev.widfull.plugin

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import dev.threepino.shizuku.ShizukuShell
import java.util.concurrent.CompletableFuture

/**
 * Unlocks, then does what was tapped on a notification, on what is playing, or on a shortcut. Apart from
 * [LockScreenActivity] because it is see-through and in a task of its own: the reply box then stands over what the
 * unlock shows, not over Widfull's settings.
 */
class UnlockActivity : Activity() {
    companion object {
        private const val EXTRA_KEY = "key"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_BUTTON = "button"
        private const val EXTRA_SHORTCUT = "shortcut"
        private const val EXTRA_PLAYER = "player"

        /** Opens the notification [key], or runs its [button] when that is not negative. */
        fun launch(ctx: Context, key: String, packageName: String, button: Int) =
            start(ctx, packageName) {
                putExtra(EXTRA_KEY, key)
                putExtra(EXTRA_BUTTON, button)
            }

        fun launchShortcut(ctx: Context, packageName: String, id: String) =
            start(ctx, packageName) { putExtra(EXTRA_SHORTCUT, id) }

        /** Opens the player [packageName], with what its media session opens if it says. */
        fun launchPlayer(ctx: Context, packageName: String, open: PendingIntent?) =
            start(ctx, packageName) { putExtra(EXTRA_PLAYER, open) }

        private fun start(ctx: Context, packageName: String, extras: Intent.() -> Unit) {
            ctx.startActivity(
                Intent(ctx, UnlockActivity::class.java).apply {
                    putExtra(EXTRA_PKG, packageName)
                    extras()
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
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val shortcut = intent.getStringExtra(EXTRA_SHORTCUT)
        val then: () -> Unit = when {
            shortcut != null -> openingShortcut(pkg, shortcut)
            intent.hasExtra(EXTRA_PLAYER) -> ({ openPlayer(pkg) })
            else -> {
                val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
                val button = intent.getIntExtra(EXTRA_BUTTON, -1)
                ({ NotificationActions.run(this, key, pkg, button) { finish() } })
            }
        }
        ActionExecutor.dismissKeyguardAndRun(this, onUnlocked = then, onCancel = { finish() })
    }

    private fun openPlayer(packageName: String) {
        @Suppress("DEPRECATION")
        val open = intent.getParcelableExtra<PendingIntent>(EXTRA_PLAYER)
        if (open == null || !NotificationActions.send(this, open)) ActionExecutor.launchApp(this, packageName)
        finish()
    }

    /** Asks for what opens the shortcut while the device is being unlocked, as the service takes a moment. */
    private fun openingShortcut(packageName: String, id: String): () -> Unit {
        val ctx = applicationContext
        // Why it cannot be opened, or what opens it
        val found = CompletableFuture.supplyAsync<Pair<String?, PendingIntent?>> {
            when (ShizukuShell.state(ctx)) {
                ShizukuShell.State.READY -> Unit
                ShizukuShell.State.NOT_INSTALLED, ShizukuShell.State.NOT_RUNNING -> return@supplyAsync "Shizuku が停止しています" to null
                else -> return@supplyAsync "Shizuku の権限が許可されていません" to null
            }
            try {
                null to Shortcuts.use(ctx) { it.open(Shortcuts.userId, packageName, id) }
            } catch (e: Exception) {
                logDiagWarning("action", "cannot open a shortcut", e)
                FAILED to null
            }
        }
        return {
            found.thenAccept { (error, open) ->
                // The activity stays until then: a start from Widfull is allowed while it shows something
                runOnUiThread {
                    // Left while it was being read
                    if (isDestroyed) return@runOnUiThread
                    // Without an intent and without an error, the service has opened it
                    val message = error ?: FAILED.takeIf { open != null && !NotificationActions.send(this, open) }
                    if (message != null) Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
}

private const val FAILED = "ショートカットを開けません"
