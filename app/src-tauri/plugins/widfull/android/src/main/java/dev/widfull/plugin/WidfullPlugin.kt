package dev.widfull.plugin

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.result.ActivityResult
import androidx.core.content.ContextCompat
import app.tauri.annotation.ActivityCallback
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import java.util.concurrent.Executors

@InvokeArg
class SetConfigArgs {
    lateinit var json: String
}

@InvokeArg
class RemoveWidgetArgs {
    var appWidgetId: Int = -1
}

@InvokeArg
class PermissionPageArgs {
    lateinit var page: String
}

@InvokeArg
class RunActionArgs {
    lateinit var actionId: String
    var shellCommand: String = ""
}

@TauriPlugin
class WidfullPlugin(private val activity: Activity) : Plugin(activity) {
    private val worker = Executors.newSingleThreadExecutor()
    private var pendingWidgetInvoke: Invoke? = null
    private var pendingWidgetId: Int = -1

    @Command
    fun status(invoke: Invoke) {
        val ctx = activity.applicationContext
        val pm = ctx.getSystemService(PowerManager::class.java)
        val res = JSObject()
        res.put("accessibilityEnabled", WidfullAccessibilityService.isEnabledInSettings(ctx))
        res.put("overlayPermission", Settings.canDrawOverlays(ctx))
        res.put("notificationAccess", WidfullNotificationListener.isEnabled(ctx))
        res.put(
            "cameraPermission",
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
        res.put("batteryUnrestricted", pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false)
        res.put("shizukuState", ShizukuShell.state(ctx).code)
        res.put("shizukuInstalled", ShizukuShell.isAnyInstalled(ctx))
        res.put("pinohubInstalled", ShizukuShell.isPackageInstalled(ctx, "dev.pinohub.app"))
        res.put("lockscreenActive", WidfullAccessibilityService.isRunning())
        res.put("sdkInt", Build.VERSION.SDK_INT)
        res.put("deviceModel", Build.MODEL ?: "Android")
        res.put("androidRelease", Build.VERSION.RELEASE ?: "")
        invoke.resolve(res)
    }

    @Command
    fun getConfig(invoke: Invoke) {
        val res = JSObject()
        res.put("json", ConfigStore.loadRawJson(activity.applicationContext))
        invoke.resolve(res)
    }

    @Command
    fun setConfig(invoke: Invoke) {
        val args = invoke.parseArgs(SetConfigArgs::class.java)
        runCatching {
            ConfigStore.saveRawJson(activity.applicationContext, args.json)
        }.onSuccess {
            invoke.resolve()
        }.onFailure {
            invoke.reject(it.message ?: "failed to save config")
        }
    }

    @Command
    fun installedApps(invoke: Invoke) {
        worker.execute {
            val pm = activity.packageManager
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(query, 0)
            val arr = JSArray()
            val seen = HashSet<String>()
            resolved
                .sortedBy { it.loadLabel(pm).toString().lowercase() }
                .forEach { info ->
                    val pkg = info.activityInfo?.packageName ?: return@forEach
                    val cls = info.activityInfo?.name.orEmpty()
                    val key = "$pkg/$cls"
                    if (!seen.add(key)) return@forEach
                    val obj = JSObject()
                    obj.put("label", info.loadLabel(pm).toString())
                    obj.put("packageName", pkg)
                    obj.put("activityName", cls)
                    arr.put(obj)
                }
            val res = JSObject()
            res.put("apps", arr)
            invoke.resolve(res)
        }
    }

    @Command
    fun bindAppWidget(invoke: Invoke) {
        if (pendingWidgetInvoke != null) {
            invoke.reject("widget picker already active")
            return
        }
        val ctx = activity.applicationContext
        val id = WidgetHostBridge.allocateId(ctx)
        pendingWidgetInvoke = invoke
        pendingWidgetId = id
        val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        }
        startActivityForResult(invoke, pickIntent, "onWidgetPicked")
    }

    @ActivityCallback
    fun onWidgetPicked(invoke: Invoke, result: ActivityResult) {
        val id = pendingWidgetId
        if (result.resultCode != Activity.RESULT_OK) {
            WidgetHostBridge.deleteId(activity.applicationContext, id)
            pendingWidgetInvoke = null
            pendingWidgetId = -1
            val res = JSObject()
            res.put("cancelled", true)
            invoke.resolve(res)
            return
        }
        val data = result.data
        val chosenId = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id) ?: id
        val info = AppWidgetManager.getInstance(activity.applicationContext).getAppWidgetInfo(chosenId)
        if (info?.configure != null) {
            val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, chosenId)
            }
            pendingWidgetId = chosenId
            startActivityForResult(invoke, cfgIntent, "onWidgetConfigured")
            return
        }
        finishWidgetPick(invoke, chosenId)
    }

    @ActivityCallback
    fun onWidgetConfigured(invoke: Invoke, result: ActivityResult) {
        val id = pendingWidgetId
        pendingWidgetInvoke = null
        pendingWidgetId = -1
        if (result.resultCode != Activity.RESULT_OK) {
            WidgetHostBridge.deleteId(activity.applicationContext, id)
            val res = JSObject()
            res.put("cancelled", true)
            invoke.resolve(res)
            return
        }
        finishWidgetPick(invoke, id)
    }

    private fun finishWidgetPick(invoke: Invoke, widgetId: Int) {
        pendingWidgetInvoke = null
        pendingWidgetId = -1
        val ctx = activity.applicationContext
        val info = AppWidgetManager.getInstance(ctx).getAppWidgetInfo(widgetId)
        val label = info?.loadLabel(ctx.packageManager) ?: "Widget #$widgetId"
        val res = JSObject()
        res.put("cancelled", false)
        res.put("appWidgetId", widgetId)
        res.put("provider", label)
        invoke.resolve(res)
    }

    @Command
    fun removeAppWidget(invoke: Invoke) {
        val args = invoke.parseArgs(RemoveWidgetArgs::class.java)
        WidgetHostBridge.deleteId(activity.applicationContext, args.appWidgetId)
        invoke.resolve()
    }

    @Command
    fun openPermissionSettings(invoke: Invoke) {
        val args = invoke.parseArgs(PermissionPageArgs::class.java)
        val pkg = activity.packageName
        val intent = when (args.page) {
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
            "notifications" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg"))
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { activity.startActivity(intent) }
            .onSuccess { invoke.resolve() }
            .onFailure { invoke.reject(it.message ?: "failed to open settings") }
    }

    @Command
    fun shizukuStatus(invoke: Invoke) {
        val res = JSObject()
        res.put("state", ShizukuShell.state(activity.applicationContext).code)
        invoke.resolve(res)
    }

    @Command
    fun shizukuRequest(invoke: Invoke) {
        ShizukuShell.requestPermission(activity.applicationContext) { state ->
            val res = JSObject()
            res.put("state", state.code)
            invoke.resolve(res)
        }
    }

    @Command
    fun shizukuGrantPermissions(invoke: Invoke) {
        worker.execute {
            val result = ShizukuShell.grantWidfullPermissions(activity.applicationContext)
            val res = JSObject()
            res.put("ok", result.ok)
            res.put("exitCode", result.exitCode)
            res.put("output", result.output)
            invoke.resolve(res)
        }
    }

    @Command
    fun openShizuku(invoke: Invoke) {
        val opened = ShizukuShell.openManager(activity.applicationContext)
        invoke.resolve(JSObject().put("opened", opened))
    }

    @Command
    fun testLockscreenPreview(invoke: Invoke) {
        LockScreenActivity.launchPreview(activity)
        invoke.resolve()
    }

    @Command
    fun runAction(invoke: Invoke) {
        val args = invoke.parseArgs(RunActionArgs::class.java)
        worker.execute {
            val result = ActionExecutor.runActionSync(activity.applicationContext, args.actionId, args.shellCommand)
            val res = JSObject()
            res.put("ok", result.ok)
            res.put("exitCode", result.exitCode)
            res.put("output", result.output)
            invoke.resolve(res)
        }
    }
}
