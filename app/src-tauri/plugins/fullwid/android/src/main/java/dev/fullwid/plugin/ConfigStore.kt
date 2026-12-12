package dev.fullwid.plugin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArraySet

data class UdfpsCutout(
    val enabled: Boolean = true,
    val xPct: Int = 50,
    val yPct: Int = 80,
    val radiusDp: Int = 42,
)

data class LockItem(
    val id: String,
    val kind: String,
    val label: String,
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int,
    val unlockRequired: Boolean,
    val packageName: String = "",
    val activityName: String = "",
    val actionId: String = "",
    val shellCommand: String = "",
    val appWidgetId: Int = -1,
    val widgetProvider: String = "",
    val clockFormat: String = "24h",
    val maxNotifications: Int = 4,
    val transparent: Boolean = false,
)

data class SurfaceLayout(
    val columns: Int = 4,
    val rows: Int = 8,
    val items: List<LockItem> = emptyList(),
)

data class FullwidConfig(
    val version: Int = 1,
    val enabled: Boolean = false,
    val overlayMode: String = "accessibility",
    val backgroundDim: Int = 55,
    val showStatusBar: Boolean = true,
    val udfpsCutout: UdfpsCutout = UdfpsCutout(),
    val lockscreen: SurfaceLayout = defaultLockscreenLayout(),
)

fun defaultLockscreenLayout(): SurfaceLayout = SurfaceLayout(
    columns = 4,
    rows = 8,
    items = listOf(
        LockItem("clock-1", "clock", "時計", 0, 0, 4, 2, unlockRequired = false, clockFormat = "24h", transparent = true),
        LockItem("notifs-1", "notifications", "通知", 0, 2, 4, 3, unlockRequired = false, maxNotifications = 4),
        LockItem("action-flashlight", "action", "ライト", 0, 7, 1, 1, unlockRequired = false, actionId = "flashlight"),
        LockItem("fingerprint-1", "fingerprint", "指紋", 1, 6, 2, 1, unlockRequired = false, transparent = true),
        LockItem("camera-1", "camera", "カメラ", 3, 7, 1, 1, unlockRequired = false),
    ),
)

object ConfigStore {
    private const val FILE_NAME = "fullwid-config.json"
    private val listeners = CopyOnWriteArraySet<(FullwidConfig) -> Unit>()
    @Volatile
    private var cached: FullwidConfig? = null

    fun addListener(listener: (FullwidConfig) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (FullwidConfig) -> Unit) {
        listeners.remove(listener)
    }

    fun load(ctx: Context): FullwidConfig {
        cached?.let { return it }
        val file = File(ctx.filesDir, FILE_NAME)
        val parsed = if (file.exists()) {
            runCatching { parse(file.readText()) }.getOrElse { FullwidConfig() }
        } else {
            FullwidConfig()
        }
        cached = parsed
        return parsed
    }

    fun saveRawJson(ctx: Context, json: String): FullwidConfig {
        val parsed = parse(json)
        val file = File(ctx.filesDir, FILE_NAME)
        file.writeText(toJson(parsed).toString())
        cached = parsed
        listeners.forEach { runCatching { it(parsed) } }
        return parsed
    }

    fun loadRawJson(ctx: Context): String {
        val file = File(ctx.filesDir, FILE_NAME)
        if (file.exists()) return file.readText()
        return toJson(load(ctx)).toString()
    }

    fun parse(json: String): FullwidConfig {
        val obj = JSONObject(json)
        val cutoutObj = obj.optJSONObject("udfpsCutout")
        val cutout = if (cutoutObj != null) {
            UdfpsCutout(
                enabled = cutoutObj.optBoolean("enabled", true),
                xPct = cutoutObj.optInt("xPct", 50).coerceIn(5, 95),
                yPct = cutoutObj.optInt("yPct", 80).coerceIn(10, 95),
                radiusDp = cutoutObj.optInt("radiusDp", 42).coerceIn(20, 80),
            )
        } else {
            UdfpsCutout()
        }

        val lockObj = obj.optJSONObject("lockscreen")
        val lockLayout = if (lockObj != null) parseSurface(lockObj) else defaultLockscreenLayout()
        val mode = obj.optString("overlayMode", "accessibility")

        return FullwidConfig(
            version = 1,
            enabled = obj.optBoolean("enabled", false),
            overlayMode = if (mode == "activity") "activity" else "accessibility",
            backgroundDim = obj.optInt("backgroundDim", 55).coerceIn(0, 95),
            showStatusBar = obj.optBoolean("showStatusBar", true),
            udfpsCutout = cutout,
            lockscreen = lockLayout,
        )
    }

    private fun parseSurface(obj: JSONObject): SurfaceLayout {
        val cols = obj.optInt("columns", 4).coerceIn(2, 8)
        val rows = obj.optInt("rows", 8).coerceIn(4, 14)
        val arr = obj.optJSONArray("items") ?: return defaultLockscreenLayout()
        val items = ArrayList<LockItem>(arr.length())
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            val kind = it.optString("kind", "action")
            val cSpan = it.optInt("colSpan", 1).coerceIn(1, cols)
            val rSpan = it.optInt("rowSpan", 1).coerceIn(1, rows)
            val col = it.optInt("col", 0).coerceIn(0, cols - cSpan)
            val row = it.optInt("row", 0).coerceIn(0, rows - rSpan)
            items.add(
                LockItem(
                    id = it.optString("id", "item-$i"),
                    kind = kind,
                    label = it.optString("label", kind),
                    col = col,
                    row = row,
                    colSpan = cSpan,
                    rowSpan = rSpan,
                    unlockRequired = it.optBoolean("unlockRequired", kind == "app"),
                    packageName = it.optString("packageName", ""),
                    activityName = it.optString("activityName", ""),
                    actionId = it.optString("actionId", ""),
                    shellCommand = it.optString("shellCommand", ""),
                    appWidgetId = if (it.has("appWidgetId") && !it.isNull("appWidgetId")) it.optInt("appWidgetId", -1) else -1,
                    widgetProvider = it.optString("widgetProvider", ""),
                    clockFormat = it.optString("clockFormat", "24h"),
                    maxNotifications = it.optInt("maxNotifications", 4).coerceIn(1, 10),
                    transparent = it.optBoolean("transparent", false),
                ),
            )
        }
        return SurfaceLayout(cols, rows, items)
    }

    fun toJson(cfg: FullwidConfig): JSONObject {
        val root = JSONObject()
        root.put("version", cfg.version)
        root.put("enabled", cfg.enabled)
        root.put("overlayMode", cfg.overlayMode)
        root.put("backgroundDim", cfg.backgroundDim)
        root.put("showStatusBar", cfg.showStatusBar)
        root.put(
            "udfpsCutout",
            JSONObject()
                .put("enabled", cfg.udfpsCutout.enabled)
                .put("xPct", cfg.udfpsCutout.xPct)
                .put("yPct", cfg.udfpsCutout.yPct)
                .put("radiusDp", cfg.udfpsCutout.radiusDp),
        )
        root.put("lockscreen", surfaceToJson(cfg.lockscreen))
        root.put("shade", surfaceToJson(SurfaceLayout(4, 6, emptyList())))
        root.put("launcher", surfaceToJson(SurfaceLayout(4, 6, emptyList())))
        return root
    }

    private fun surfaceToJson(layout: SurfaceLayout): JSONObject {
        val arr = JSONArray()
        for (it in layout.items) {
            val itemObj = JSONObject()
                .put("id", it.id)
                .put("kind", it.kind)
                .put("label", it.label)
                .put("col", it.col)
                .put("row", it.row)
                .put("colSpan", it.colSpan)
                .put("rowSpan", it.rowSpan)
                .put("unlockRequired", it.unlockRequired)
                .put("clockFormat", it.clockFormat)
                .put("maxNotifications", it.maxNotifications)
                .put("transparent", it.transparent)
            if (it.packageName.isNotEmpty()) itemObj.put("packageName", it.packageName)
            if (it.activityName.isNotEmpty()) itemObj.put("activityName", it.activityName)
            if (it.actionId.isNotEmpty()) itemObj.put("actionId", it.actionId)
            if (it.shellCommand.isNotEmpty()) itemObj.put("shellCommand", it.shellCommand)
            if (it.appWidgetId > 0) itemObj.put("appWidgetId", it.appWidgetId)
            if (it.widgetProvider.isNotEmpty()) itemObj.put("widgetProvider", it.widgetProvider)
            arr.put(itemObj)
        }
        return JSONObject()
            .put("columns", layout.columns)
            .put("rows", layout.rows)
            .put("items", arr)
    }
}
