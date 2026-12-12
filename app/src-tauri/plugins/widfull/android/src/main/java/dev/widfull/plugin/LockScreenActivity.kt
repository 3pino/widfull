package dev.widfull.plugin

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager

class LockScreenActivity : Activity() {
    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_ACT = "act"
        private const val EXTRA_ACTION_ID = "action_id"
        private const val EXTRA_SHELL_CMD = "shell_cmd"

        private const val MODE_PREVIEW = "preview"
        private const val MODE_LOCKSCREEN = "lockscreen"
        private const val MODE_UNLOCK_AND_APP = "unlock_and_app"
        private const val MODE_UNLOCK_AND_ACTION = "unlock_and_action"
        private const val MODE_UNLOCK_ONLY = "unlock_only"

        fun launchPreview(ctx: Context) {
            ctx.startActivity(
                Intent(ctx, LockScreenActivity::class.java).apply {
                    putExtra(EXTRA_MODE, MODE_PREVIEW)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }

        fun launchLockScreen(ctx: Context) {
            ctx.startActivity(
                Intent(ctx, LockScreenActivity::class.java).apply {
                    putExtra(EXTRA_MODE, MODE_LOCKSCREEN)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }

        fun launchUnlockAndApp(ctx: Context, packageName: String, activityName: String = "") {
            ctx.startActivity(
                Intent(ctx, LockScreenActivity::class.java).apply {
                    putExtra(EXTRA_MODE, MODE_UNLOCK_AND_APP)
                    putExtra(EXTRA_PKG, packageName)
                    putExtra(EXTRA_ACT, activityName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }

        fun launchUnlockAndAction(ctx: Context, actionId: String, shellCmd: String = "") {
            ctx.startActivity(
                Intent(ctx, LockScreenActivity::class.java).apply {
                    putExtra(EXTRA_MODE, MODE_UNLOCK_AND_ACTION)
                    putExtra(EXTRA_ACTION_ID, actionId)
                    putExtra(EXTRA_SHELL_CMD, shellCmd)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }

        fun launchUnlockOnly(ctx: Context) {
            ctx.startActivity(
                Intent(ctx, LockScreenActivity::class.java).apply {
                    putExtra(EXTRA_MODE, MODE_UNLOCK_ONLY)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }
    }

    private var currentMode: String = MODE_LOCKSCREEN

    fun isLockScreenMode(): Boolean = currentMode == MODE_LOCKSCREEN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentMode == MODE_LOCKSCREEN &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (ConfigStore.load(this).dismissOnVolumeKey) {
                finish()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleIntent(intent: Intent) {
        currentMode = intent.getStringExtra(EXTRA_MODE) ?: MODE_LOCKSCREEN
        when (currentMode) {
            MODE_UNLOCK_AND_APP -> {
                val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
                val act = intent.getStringExtra(EXTRA_ACT).orEmpty()
                ActionExecutor.dismissKeyguardAndRun(
                    this,
                    onUnlocked = {
                        ActionExecutor.launchApp(this, pkg, act)
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
            MODE_UNLOCK_AND_ACTION -> {
                val actionId = intent.getStringExtra(EXTRA_ACTION_ID).orEmpty()
                val shellCmd = intent.getStringExtra(EXTRA_SHELL_CMD).orEmpty()
                ActionExecutor.dismissKeyguardAndRun(
                    this,
                    onUnlocked = {
                        ActionExecutor.runActionAsync(this, actionId, shellCmd) {}
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
            MODE_UNLOCK_ONLY -> {
                ActionExecutor.dismissKeyguardAndRun(
                    this,
                    onUnlocked = { finish() },
                    onCancel = { finish() },
                )
            }
            MODE_PREVIEW -> {
                val cfg = ConfigStore.load(this)
                setContentView(LockScreenViewBuilder.buildFullContainer(this, cfg, isPreview = true) { finish() })
            }
            else -> {
                val cfg = ConfigStore.load(this)
                setContentView(LockScreenViewBuilder.buildFullContainer(this, cfg, isPreview = false, onClosePreview = null))
            }
        }
    }
}
