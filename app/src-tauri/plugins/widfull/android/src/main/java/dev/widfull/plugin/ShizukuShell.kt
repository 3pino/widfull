package dev.widfull.plugin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.util.concurrent.TimeUnit

object ShizukuShell {
    private const val TAG = "widfull-shizuku"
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

    fun isAnyInstalled(ctx: Context): Boolean =
        isPackageInstalled(ctx, SHIZUKU_PKG) || isPackageInstalled(ctx, SHIZUKU_PLUS_PKG)

    fun openManager(ctx: Context): Boolean {
        val pm = ctx.packageManager
        val intent = listOf(SHIZUKU_PKG, SHIZUKU_PLUS_PKG)
            .firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun state(ctx: Context): State {
        val running = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!running) {
            return if (isAnyInstalled(ctx)) State.NOT_RUNNING else State.NOT_INSTALLED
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

    /** Appends [target] to an existing colon-separated component list without dropping other entries. */
    fun mergeEnabledServices(existing: String?, target: String): String {
        val parts = existing.orEmpty()
            .split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        val targetComp = runCatching { ComponentName.unflattenFromString(target) }.getOrNull()
        val already = parts.any { entry ->
            entry.equals(target, ignoreCase = true) ||
                (targetComp != null && runCatching { ComponentName.unflattenFromString(entry) }.getOrNull() == targetComp)
        }
        return if (already) parts.joinToString(":") else (parts + target).joinToString(":")
    }

    fun grantWidfullPermissions(ctx: Context): Result {
        if (state(ctx) != State.READY) return Result(-1, "Shizuku is not ready")
        val pkg = ctx.packageName
        val accTarget = ComponentName(ctx, WidfullAccessibilityService::class.java).flattenToString()
        val existingAcc = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull()
        val mergedAcc = mergeEnabledServices(existingAcc, accTarget)

        val commands = listOf(
            "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS",
            "pm grant $pkg android.permission.DUMP",
            "pm grant $pkg android.permission.CAMERA",
            "appops set $pkg SYSTEM_ALERT_WINDOW allow",
            "dumpsys deviceidle whitelist +$pkg",
            "cmd notification allow_listener $pkg/${WidfullNotificationListener::class.java.name}",
            "settings put secure enabled_accessibility_services '$mergedAcc'",
            "settings put secure accessibility_enabled 1",
        )
        return execShell(commands.joinToString("; ") { "$it 2>&1" })
    }
}
