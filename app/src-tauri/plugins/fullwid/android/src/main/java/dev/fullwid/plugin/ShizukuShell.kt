package dev.fullwid.plugin

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.util.concurrent.TimeUnit

object ShizukuShell {
    private const val TAG = "fullwid-shizuku"
    private const val REQUEST_CODE = 7401

    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    const val SHIZUKU_PLUS_PKG = "af.shizuku.plus.api"

    enum class State(val code: String) {
        NOT_INSTALLED("not_installed"),
        NOT_RUNNING("not_running"),
        TOO_OLD("too_old"),
        NO_PERMISSION("no_permission"),
        DENIED("denied"),
        READY("ready"),
    }

    data class Result(val exitCode: Int, val output: String) {
        val ok get() = exitCode == 0
    }

    fun isPackageInstalled(ctx: Context, pkg: String): Boolean {
        return try {
            ctx.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun state(ctx: Context): State {
        val running = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!running) {
            val installed = isPackageInstalled(ctx, SHIZUKU_PKG) || isPackageInstalled(ctx, SHIZUKU_PLUS_PKG)
            return if (installed) State.NOT_RUNNING else State.NOT_INSTALLED
        }
        return try {
            when {
                Shizuku.isPreV11() -> State.TOO_OLD
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> State.READY
                Shizuku.shouldShowRequestPermissionRationale() -> State.DENIED
                else -> State.NO_PERMISSION
            }
        } catch (_: Throwable) {
            State.NOT_RUNNING
        }
    }

    fun requestPermission(ctx: Context, done: (State) -> Unit) {
        val now = state(ctx)
        if (now != State.NO_PERMISSION) return done(now)
        try {
            lateinit var listener: Shizuku.OnRequestPermissionResultListener
            listener = Shizuku.OnRequestPermissionResultListener { code, _ ->
                if (code != REQUEST_CODE) return@OnRequestPermissionResultListener
                Shizuku.removeRequestPermissionResultListener(listener)
                done(state(ctx))
            }
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (t: Throwable) {
            Log.w(TAG, "permission request failed", t)
            done(state(ctx))
        }
    }

    fun exec(args: List<String>, timeoutSeconds: Long = 30): Result {
        return try {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            m.isAccessible = true
            val process = m.invoke(null, args.toTypedArray(), null, null) as ShizukuRemoteProcess
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().forEachLine {
                        synchronized(output) { output.appendLine(it) }
                    }
                }
            }.apply { start() }
            val errReader = Thread {
                runCatching {
                    process.errorStream.bufferedReader().forEachLine {
                        synchronized(output) { output.appendLine(it) }
                    }
                }
            }.apply { start() }
            runCatching { process.outputStream.close() }
            if (!process.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroy()
                return Result(-1, "timed out")
            }
            reader.join(2000)
            errReader.join(2000)
            Result(process.exitValue(), synchronized(output) { output.toString().trim() })
        } catch (t: Throwable) {
            Log.w(TAG, "shizuku exec failed", t)
            Result(-1, t.message ?: "shizuku exec failed")
        }
    }

    fun execShell(command: String): Result {
        if (command.isBlank()) return Result(-1, "empty command")
        return exec(listOf("sh", "-c", command))
    }

    fun grantFullwidPermissions(ctx: Context): Result {
        if (state(ctx) != State.READY) return Result(-1, "Shizuku is not ready")
        val pkg = ctx.packageName
        val script = buildString {
            append("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>&1; ")
            append("pm grant $pkg android.permission.DUMP 2>&1; ")
            append("appops set $pkg SYSTEM_ALERT_WINDOW allow 2>&1; ")
            append("cmd notification allow_listener $pkg/${FullwidNotificationListener::class.java.name} 2>&1")
        }
        return execShell(script)
    }
}
