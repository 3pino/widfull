package dev.widfull.plugin

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.Surface
import androidx.activity.result.ActivityResult
import app.tauri.annotation.ActivityCallback
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import dev.threepino.shizuku.ShizukuShell
import org.json.JSONArray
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
class RunActionArgs {
    lateinit var actionId: String
    var shellCommand: String = ""
}

/** The registered spot (all -1 when there is none). */
@InvokeArg
class SensorSpotArgs {
    var x: Double = -1.0
    var y: Double = -1.0
    var radius: Double = -1.0
}

@TauriPlugin
class WidfullPlugin(private val activity: Activity) : Plugin(activity) {
    private val worker = Executors.newSingleThreadExecutor()
    /** Reads and writes of the settings, in the order asked (the shared copy is on slower storage) */
    private val settingsWorker = Executors.newSingleThreadExecutor()
    private var pendingWidgetInvoke: Invoke? = null
    private var pendingWidgetId: Int = -1

    init {
        Diag.init(activity)
    }

    @Command
    fun status(invoke: Invoke) {
        val ctx = activity.applicationContext
        val res = JSObject()
        res.put("accessibilityEnabled", WidfullAccessibilityService.isEnabledInSettings(ctx))
        res.put("shizukuState", ShizukuShell.state(ctx).code)
        res.put("shizukuInstalled", ShizukuShell.installedManager(ctx) != null)
        res.put("pinohubInstalled", ShizukuShell.isInstalled(ctx, "dev.pinohub.app"))
        res.put("lockscreenActive", WidfullAccessibilityService.isRunning())
        res.put("sdkInt", Build.VERSION.SDK_INT)
        res.put("deviceModel", Build.MODEL ?: "Android")
        res.put("androidRelease", Build.VERSION.RELEASE ?: "")
        invoke.resolve(res)
    }

    /** `{ json, sharedUnreadable }`: the settings, after taking in what changed in the shared copy */
    @Command
    fun getConfig(invoke: Invoke) {
        settingsWorker.execute {
            val ctx = activity.applicationContext
            val shared = ConfigStore.sync(ctx)
            runCatching {
                ConfigStore.loadRawJson(ctx)
            }.onSuccess {
                val res = JSObject()
                res.put("json", it)
                res.put("sharedUnreadable", shared.unreadable)
                invoke.resolve(res)
            }.onFailure {
                Log.w("WidfullPlugin", "cannot read settings", it)
                logDiagWarning("plugin", "cannot read settings", it)
                // The screen offers to start over only for a broken file.
                invoke.reject("設定を読み込めません", if (it is BrokenSettingsException) "broken_settings" else null)
            }
        }
    }

    /** `{ json }`: the settings as they are after the save */
    @Command
    fun setConfig(invoke: Invoke) {
        val args = invoke.parseArgs(SetConfigArgs::class.java)
        settingsWorker.execute {
            runCatching {
                ConfigStore.toJson(ConfigStore.saveRawJson(activity.applicationContext, args.json)).toString()
            }.onSuccess {
                val res = JSObject()
                res.put("json", it)
                invoke.resolve(res)
            }.onFailure {
                Log.w("WidfullPlugin", "cannot save settings", it)
                logDiagWarning("plugin", "cannot save settings", it)
                invoke.reject("設定を保存できません")
            }
        }
    }

    private fun spotResult(spot: SensorSpot?) = JSObject().also { res ->
        if (spot == null) return@also
        val obj = JSObject()
        obj.put("x", spot.x)
        obj.put("y", spot.y)
        obj.put("radius", spot.radius)
        res.put("spot", obj)
    }

    /**
     * `{ spot? }`, for settings without a registered spot: where an older version's screen put the circle, or else
     * where the device says its sensor is.
     */
    @Command
    fun sensorSpot(invoke: Invoke) {
        worker.execute {
            runCatching {
                val ctx = activity.applicationContext
                val cutout = ConfigStore.load(ctx).udfpsCutout
                if (cutout.moved) {
                    // It was set on the screen held upright
                    val screen = Screen.of(ctx)
                    val metrics = ctx.resources.displayMetrics
                    if (screen.rotation != Surface.ROTATION_0) {
                        null
                    } else {
                        val circle = SensorSpot.legacyCircle(cutout, metrics.widthPixels, metrics.heightPixels, metrics.density)
                        SensorSpot.of(circle, screen)
                    }
                } else {
                    SensorLocator.locate(ctx)
                }
            }.onSuccess {
                invoke.resolve(spotResult(it))
            }.onFailure {
                logDiagWarning("plugin", "cannot locate the fingerprint sensor", it)
                invoke.resolve(JSObject())
            }
        }
    }

    /** Opens the screen that registers the spot by a tap. `{ spot? }`: absent when cancelled */
    @Command
    fun pickSensorSpot(invoke: Invoke) {
        val args = invoke.parseArgs(SensorSpotArgs::class.java)
        val spot = if (args.radius > 0) SensorSpot(args.x, args.y, args.radius) else null
        startActivityForResult(invoke, SensorSpotActivity.intent(activity, spot), "onSensorSpotPicked")
    }

    @ActivityCallback
    fun onSensorSpotPicked(invoke: Invoke, result: ActivityResult) {
        val spot = if (result.resultCode == Activity.RESULT_OK) SensorSpotActivity.spotOf(result.data) else null
        invoke.resolve(spotResult(spot))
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
                    runCatching { info.loadIcon(pm) }.getOrNull()?.let(::iconPng)?.let { obj.put("icon", it) }
                    arr.put(obj)
                }
            val res = JSObject()
            res.put("apps", arr)
            invoke.resolve(res)
        }
    }

    /**
     * `{ shortcuts: [{ packageName, id, label, appLabel, icon? }] }`, in the order of the apps' names. Rejects with
     * Shizuku's state as the code when it cannot be used.
     */
    @Command
    fun shortcuts(invoke: Invoke) {
        worker.execute {
            val ctx = activity.applicationContext
            val state = ShizukuShell.awaitPermission(ctx)
            if (state != ShizukuShell.State.READY) {
                invoke.reject("Shizuku is not ready", state.code)
                return@execute
            }
            runCatching { listShortcuts(ctx) }
                .onSuccess {
                    val res = JSObject()
                    res.put("shortcuts", it)
                    invoke.resolve(res)
                }
                .onFailure {
                    logDiagWarning("plugin", "cannot list the shortcuts", it)
                    invoke.reject("ショートカットを読み込めません")
                }
        }
    }

    private fun listShortcuts(ctx: Context): JSArray = Shortcuts.use(ctx) { service ->
        val pm = ctx.packageManager
        val found = JSONArray(service.list(Shortcuts.userId))
        val labels = HashMap<String, String>()
        val items = (0 until found.length()).map { i ->
            val item = JSObject(found.getJSONObject(i).toString())
            val pkg = item.getString("packageName")
            item.put(
                "appLabel",
                labels.getOrPut(pkg) {
                    runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                },
            )
            service.icon(pkg, item.getString("id"))?.let { item.put("icon", it) }
            item
        }
        val arr = JSArray()
        // A stable sort keeps each app's own order
        items.sortedBy { it.getString("appLabel").lowercase() }.forEach { arr.put(it) }
        arr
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
        val ctx = activity.applicationContext
        WidgetHostBridge.deleteId(ctx, args.appWidgetId)
        settingsWorker.execute {
            runCatching { ConfigStore.forgetWidget(ctx.filesDir, args.appWidgetId) }
                .onFailure { logDiagWarning("plugin", "cannot forget a widget", it) }
            invoke.resolve()
        }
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
