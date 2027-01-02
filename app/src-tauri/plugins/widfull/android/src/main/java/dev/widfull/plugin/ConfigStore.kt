package dev.widfull.plugin

import android.content.Context
import android.util.Log
import dev.threepino.sharedsettings.Item
import dev.threepino.sharedsettings.Report
import dev.threepino.sharedsettings.SharedSettings
import dev.threepino.sharedsettings.Spec
import dev.threepino.sharedsettings.Status
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.util.concurrent.CopyOnWriteArraySet

/**
 * The area of the fingerprint sensor under the screen that Widfull keeps clear. [sensor] is where it was registered
 * (or read from the device); [xPct], [yPct] and [radiusDp] are what versions up to 0.0.5 saved, used until then.
 */
data class UdfpsCutout(
    val enabled: Boolean = true,
    val xPct: Int = 50,
    val yPct: Int = 80,
    val radiusDp: Int = 42,
    val sensor: SensorSpot? = null,
) {
    /** Whether an older version's screen moved the circle from its default. */
    val moved get() = xPct != 50 || yPct != 80 || radiusDp != 42
}

data class LockItem(
    val id: String,
    val kind: String,
    val label: String,
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int,
    val packageName: String = "",
    val activityName: String = "",
    val actionId: String = "",
    val shellCommand: String = "",
    val appWidgetId: Int = -1,
    val widgetProvider: String = "",
    /** `app` items name the app with [packageName], and `shortcut` items also the shortcut of it. */
    val shortcutId: String = "",
    /** Of `clock` items: "12h" or "24h". Empty follows Android's setting. */
    val hourCycle: String = "",
    /** Of `music` items: where the picture of what is playing goes, "small", "background" or "none". */
    val artwork: String = "small",
) {
    /** The list is only as high as its cards, and the music card is there only while something plays. */
    val wrapsContent get() = kind == "notifications" || kind == "music"
}

data class SurfaceLayout(
    val columns: Int = 4,
    val rows: Int = 8,
    val items: List<LockItem> = emptyList(),
    /** In dp, as are the lengths below: between items */
    val gap: Int = 8,
    val cornerRadius: Int = 14,
    val paddingSide: Int = 20,
    val paddingTop: Int = 52,
    val paddingBottom: Int = 40,
)

data class WidfullConfig(
    val version: Int = 1,
    val enabled: Boolean = false,
    val overlayMode: String = "accessibility",
    val backgroundDim: Int = 100,
    val dismissOnAction: Boolean = true,
    val dismissOnVolumeKey: Boolean = true,
    val dismissOnPowerCycle: Boolean = true,
    val udfpsCutout: UdfpsCutout = UdfpsCutout(),
    val lockscreen: SurfaceLayout = defaultLockscreenLayout(),
) {
    /**
     * Whether the lock screen is drawn by [LockScreenActivity]. An activity over the lock screen hides the system's
     * lock screen behind it, and the system then does not take the fingerprint under the display: with a registered
     * sensor the overlay is used instead.
     */
    val usesActivity: Boolean
        get() = overlayMode == "activity" && !(udfpsCutout.enabled && udfpsCutout.sensor != null)
}

fun defaultLockscreenLayout(): SurfaceLayout = SurfaceLayout(
    columns = 4,
    rows = 8,
    items = listOf(
        LockItem("clock-1", "clock", "時計", 0, 0, 4, 2),
        LockItem("notifs-1", "notifications", "通知", 0, 2, 4, 3),
        LockItem("dismiss-1", "dismiss", "閉じる", 1, 5, 2, 1),
        LockItem("fingerprint-1", "fingerprint", "指紋", 1, 6, 2, 1),
        LockItem("action-flashlight", "action", "ライト", 0, 7, 1, 1, actionId = "flashlight"),
        LockItem("camera-1", "camera", "カメラ", 3, 7, 1, 1),
    ),
)

/** The settings file was read but cannot be parsed. */
class BrokenSettingsException(cause: Throwable) : Exception(cause)

/**
 * The settings file. It lives in `filesDir/3pino-works/widfull/settings.jsonc` once the app has
 * migrated it (Rust, `plugins/widfull/src/lib.rs`), and in `filesDir/widfull-config.json` before that.
 * The services can run before the app does, so the side is read from `migration-state.json` on every
 * access and never remembered.
 *
 * A copy is kept in the shared storage (`.3pino-works/widfull/settings.jsonc`, tauri-kit's
 * shared-settings) when the app has all-files access. Pinohub can keep that copy the same on the
 * user's devices, so this device's own values are not in it.
 */
object ConfigStore {
    private const val APP_DIR = "3pino-works/widfull"
    private const val FILE_NAME = "widfull-config.json"
    private const val MIGRATION_ID = "settings"
    private const val MIGRATION_SCHEMA_VERSION = 1
    /** tauri-kit's record of what the file and its copy last agreed on, beside the file */
    private const val SHARED_RECORD = "local/shared-state.json"
    private const val WIDGETS = "local/widgets.json"

    private data class Widget(val id: Int, val provider: String)
    private val listeners = CopyOnWriteArraySet<(WidfullConfig) -> Unit>()
    private var lastLoaded: WidfullConfig? = null

    fun addListener(listener: (WidfullConfig) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (WidfullConfig) -> Unit) {
        listeners.remove(listener)
    }

    /** Never throws: an unreadable file keeps the last settings read. */
    fun load(ctx: Context): WidfullConfig = loadOrLast(ctx.filesDir)

    fun saveRawJson(ctx: Context, json: String): WidfullConfig {
        val parsed = parse(json)
        write(ctx.filesDir, parsed)
        val saved = if (syncCopy(ctx.filesDir).imported.isEmpty()) parsed else loadOrLast(ctx.filesDir)
        listeners.forEach { runCatching { it(saved) } }
        return saved
    }

    /**
     * Brings the settings file and its copy in the shared storage together (without all-files access,
     * nothing happens). The listeners get what was taken from the copy.
     */
    fun sync(ctx: Context): Report {
        val report = syncCopy(ctx.filesDir)
        if (report.imported.isNotEmpty()) {
            val cfg = loadOrLast(ctx.filesDir)
            listeners.forEach { runCatching { it(cfg) } }
        }
        return report
    }

    @Synchronized
    private fun syncCopy(filesDir: File): Report =
        runCatching {
            // Before the migration, the old files are still to be copied into the new one
            if (!usesNewFolder(filesDir)) {
                Report(Status.UNAVAILABLE)
            } else {
                // This device's widgets are noted before the copy, which may be another device's, is taken in
                widgets(filesDir)
                SharedSettings.sync("widfull", newFile(filesDir), sharedSpec)
            }
        }.getOrElse { Report(Status.FAILED, error = it.message) }.also {
            if (it.status == Status.FAILED) Log.w("widfull", "cannot keep the settings copy: ${it.error}")
        }

    internal val sharedSpec: Spec by lazy {
        Spec(
            items = listOf(
                Item("enabled"),
                Item("overlayMode", valid = { it == "accessibility" || it == "activity" }),
                Item("backgroundDim", valid = { it is Number && it.toInt() in 0..100 }),
                Item("dismissOnAction"),
                Item("dismissOnVolumeKey"),
                Item("dismissOnPowerCycle"),
                // A layout without its items would be read as the default one, and saved as that
                Item("lockscreen", valid = { layout -> ((layout as? Map<*, *>)?.get("items") as? List<*>)?.all { it is Map<*, *> } == true }),
            ),
            defaults = toJson(WidfullConfig()).toString(),
            // shade and launcher are always empty; the cutout is where this device's sensor is
            exclude = setOf("shade", "launcher", "udfpsCutout"),
        )
    }

    /** Unlike [load], throws when the file cannot be read. */
    fun loadRawJson(ctx: Context): String = toJson(read(ctx.filesDir)).toString()

    @Synchronized
    internal fun loadOrLast(filesDir: File): WidfullConfig =
        runCatching { read(filesDir) }.getOrElse {
            Log.w("widfull", "cannot read settings", it)
            logDiagWarning("config", "cannot read settings", it)
            lastLoaded ?: WidfullConfig()
        }

    /** Returns the current config (falling back to the last valid one) and whether the file on disk was readable. */
    @Synchronized
    internal fun loadWithStatus(filesDir: File): Pair<WidfullConfig, Boolean> =
        runCatching { read(filesDir) to true }.getOrElse {
            (lastLoaded ?: WidfullConfig()) to false
        }

    @Synchronized
    internal fun read(filesDir: File): WidfullConfig {
        val new = usesNewFolder(filesDir)
        val text = readIfPresent(if (new) newFile(filesDir) else File(filesDir, FILE_NAME))
        var parsed = if (text == null) {
            WidfullConfig()
        } else {
            runCatching { parse(text) }.getOrElse { throw BrokenSettingsException(it) }
        }
        if (new) parsed = parsed.withWidgets(widgets(filesDir).orEmpty())
        lastLoaded = parsed
        return parsed
    }

    @Synchronized
    fun forgetWidget(filesDir: File, appWidgetId: Int) {
        if (!usesNewFolder(filesDir)) return
        val widgets = widgets(filesDir) ?: return
        saveWidgets(filesDir, widgets.filterValues { it.id != appWidgetId })
    }

    /**
     * This device's widgets by item id. Their numbers mean nothing on another device. The first time,
     * those which the settings file has are taken; null while that file cannot be read.
     */
    private fun widgets(filesDir: File): Map<String, Widget>? {
        readIfPresent(File(filesDir, "$APP_DIR/$WIDGETS"))?.let { return parseWidgets(it) }
        val text = readIfPresent(newFile(filesDir))
        val items = if (text == null) emptyList() else runCatching { parse(text).lockscreen.items }.getOrNull()
        return items?.let { widgetsOf(it) }?.also { saveWidgets(filesDir, it) }
    }

    private fun widgetsOf(items: List<LockItem>): Map<String, Widget> =
        items.filter { it.kind == "app_widget" && it.appWidgetId > 0 }
            .associate { it.id to Widget(it.appWidgetId, it.widgetProvider) }

    private fun parseWidgets(text: String): Map<String, Widget> = runCatching {
        val items = JSONObject(text).getJSONObject("items")
        items.keys().asSequence().associateWith { id ->
            val widget = items.getJSONObject(id)
            Widget(widget.getInt("appWidgetId"), widget.optString("provider"))
        }
    }.getOrDefault(emptyMap())

    private fun saveWidgets(filesDir: File, widgets: Map<String, Widget>) {
        val items = JSONObject()
        widgets.forEach { (id, w) -> items.put(id, JSONObject().put("appWidgetId", w.id).put("provider", w.provider)) }
        replaceFile(File(filesDir, "$APP_DIR/$WIDGETS"), JSONObject().put("items", items).toString())
    }

    /** An item is bound only to a widget of the name it has: another device may have changed which that is. */
    private fun WidfullConfig.withWidgets(widgets: Map<String, Widget>) = copy(
        lockscreen = lockscreen.copy(
            items = lockscreen.items.map { item ->
                if (item.kind != "app_widget") {
                    item
                } else {
                    item.copy(appWidgetId = widgets[item.id]?.takeIf { it.provider == item.widgetProvider }?.id ?: -1)
                }
            },
        ),
    )

    @Synchronized
    internal fun write(filesDir: File, cfg: WidfullConfig) {
        val new = usesNewFolder(filesDir)
        val target = if (new) newFile(filesDir) else File(filesDir, FILE_NAME)
        val text = readIfPresent(target)
        // A broken file is kept beside the new one instead of being overwritten.
        if (text != null && runCatching { parse(text) }.isFailure) {
            val kept = File(target.parentFile, "${target.name}.broken-${System.currentTimeMillis()}")
            Files.move(target.toPath(), kept.toPath())
            // The defaults that replace it are not a change to write over the shared copy: without the record,
            // what was not changed takes the copy's value
            File(target.parentFile, SHARED_RECORD).delete()
        }
        var stored = cfg
        if (new) {
            // Noted before the file which has no numbers replaces one which may have them
            saveWidgets(filesDir, widgets(filesDir).orEmpty() + widgetsOf(cfg.lockscreen.items))
            stored = cfg.copy(lockscreen = cfg.lockscreen.copy(items = cfg.lockscreen.items.map { it.copy(appWidgetId = -1) }))
        }
        replaceFile(target, toJson(stored).toString())
        lastLoaded = cfg
    }

    private fun newFile(filesDir: File) = File(filesDir, "$APP_DIR/settings.jsonc")

    /** null only when there is no such file; any other failure to read it is thrown. */
    private fun readIfPresent(file: File): String? = try {
        String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
    } catch (_: NoSuchFileException) {
        null
    }

    /**
     * The rule shared with Rust's `app_paths::migrate::active_side`: no record means the old side,
     * and a record that cannot be read or parsed is an error rather than the old side.
     */
    private fun usesNewFolder(filesDir: File): Boolean {
        val bytes = try {
            Files.readAllBytes(File(filesDir, "$APP_DIR/local/migration-state.json").toPath())
        } catch (_: NoSuchFileException) {
            return false
        }
        val state = JSONObject(String(bytes, Charsets.UTF_8))
        if (state.getInt("schemaVersion") > MIGRATION_SCHEMA_VERSION) return true
        val ids = state.getJSONArray("migratedIds")
        return (0 until ids.length()).any { ids.getString(it) == MIGRATION_ID }
    }

    /** Writes beside the target and renames over it, so a reader never sees half a file. */
    private fun replaceFile(target: File, text: String) {
        val dir = requireNotNull(target.parentFile)
        Files.createDirectories(dir.toPath())
        val temp = File.createTempFile(".settings", ".tmp", dir)
        try {
            FileOutputStream(temp).use {
                it.write(text.toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            temp.delete()
        }
    }

    fun parse(json: String): WidfullConfig {
        val obj = JSONObject(json)
        val cutoutObj = obj.optJSONObject("udfpsCutout")
        val cutout = if (cutoutObj != null) {
            UdfpsCutout(
                enabled = cutoutObj.optBoolean("enabled", true),
                xPct = cutoutObj.optInt("xPct", 50).coerceIn(5, 95),
                yPct = cutoutObj.optInt("yPct", 80).coerceIn(10, 95),
                radiusDp = cutoutObj.optInt("radiusDp", 42).coerceIn(20, 80),
                sensor = cutoutObj.optJSONObject("sensor")?.let(::parseSensor),
            )
        } else {
            UdfpsCutout()
        }

        val lockObj = obj.optJSONObject("lockscreen")
        val lockLayout = if (lockObj != null) parseSurface(lockObj) else defaultLockscreenLayout()
        val mode = obj.optString("overlayMode", "accessibility")

        return WidfullConfig(
            version = 1,
            enabled = obj.optBoolean("enabled", false),
            overlayMode = if (mode == "activity") "activity" else "accessibility",
            backgroundDim = obj.optInt("backgroundDim", 100).coerceIn(0, 100),
            dismissOnAction = obj.optBoolean("dismissOnAction", true),
            dismissOnVolumeKey = obj.optBoolean("dismissOnVolumeKey", true),
            dismissOnPowerCycle = obj.optBoolean("dismissOnPowerCycle", true),
            udfpsCutout = cutout,
            lockscreen = lockLayout,
        )
    }

    /** null when a number is missing or not on the screen: the older values are used then. */
    private fun parseSensor(obj: JSONObject): SensorSpot? {
        val x = obj.optDouble("x", -1.0)
        val y = obj.optDouble("y", -1.0)
        val radius = obj.optDouble("radius", -1.0)
        return if (x in 0.0..1.0 && y in 0.0..1.0 && radius > 0.0 && radius <= 0.5) SensorSpot(x, y, radius) else null
    }

    private fun parseSurface(obj: JSONObject): SurfaceLayout {
        val cols = obj.optInt("columns", 4).coerceAtLeast(1)
        val rows = obj.optInt("rows", 8).coerceAtLeast(1)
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
                    label = withoutUnlockNote(it.optString("label", kind)),
                    col = col,
                    row = row,
                    colSpan = cSpan,
                    rowSpan = rSpan,
                    packageName = it.optString("packageName", ""),
                    activityName = it.optString("activityName", ""),
                    actionId = it.optString("actionId", ""),
                    shellCommand = it.optString("shellCommand", ""),
                    appWidgetId = if (it.has("appWidgetId") && !it.isNull("appWidgetId")) it.optInt("appWidgetId", -1) else -1,
                    widgetProvider = it.optString("widgetProvider", ""),
                    shortcutId = it.optString("shortcutId", ""),
                    hourCycle = hourCycle(it),
                    artwork = it.optString("artwork", "").takeIf { a -> a in ARTWORKS } ?: "small",
                ),
            )
        }
        val default = SurfaceLayout()
        fun length(key: String, missing: Int) = obj.optInt(key, missing).coerceAtLeast(0)
        return SurfaceLayout(
            columns = cols,
            rows = rows,
            items = items,
            gap = length("gap", default.gap),
            cornerRadius = length("cornerRadius", default.cornerRadius),
            paddingSide = length("paddingSide", default.paddingSide),
            paddingTop = length("paddingTop", default.paddingTop),
            paddingBottom = length("paddingBottom", default.paddingBottom),
        )
    }

    private val ARTWORKS = setOf("small", "background", "none")

    /**
     * Versions up to 0.0.9 saved `clockFormat` "24h" in every item without a way to choose it, so only "12h",
     * which the user wrote into the file, is a choice.
     */
    private fun hourCycle(item: JSONObject): String {
        val saved = item.optString("hourCycle", "")
        if (saved == "12h" || saved == "24h") return saved
        return if (item.optString("clockFormat", "") == "12h") "12h" else ""
    }

    /** Older versions saved the kind's default name, which had a note about the lock, as the item's name. */
    private fun withoutUnlockNote(label: String) = when (label) {
        "アプリ（要解除）" -> "アプリ"
        "カメラ（解除なし）" -> "カメラ"
        else -> label
    }

    fun toJson(cfg: WidfullConfig): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("version", cfg.version)
        root.put("enabled", cfg.enabled)
        root.put("overlayMode", cfg.overlayMode)
        root.put("backgroundDim", cfg.backgroundDim)
        root.put("dismissOnAction", cfg.dismissOnAction)
        root.put("dismissOnVolumeKey", cfg.dismissOnVolumeKey)
        root.put("dismissOnPowerCycle", cfg.dismissOnPowerCycle)
        val cutout = JSONObject()
            .put("enabled", cfg.udfpsCutout.enabled)
            .put("xPct", cfg.udfpsCutout.xPct)
            .put("yPct", cfg.udfpsCutout.yPct)
            .put("radiusDp", cfg.udfpsCutout.radiusDp)
        cfg.udfpsCutout.sensor?.let {
            cutout.put("sensor", JSONObject().put("x", it.x).put("y", it.y).put("radius", it.radius))
        }
        root.put("udfpsCutout", cutout)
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
            if (it.hourCycle.isNotEmpty()) itemObj.put("hourCycle", it.hourCycle)
            if (it.kind == "music") itemObj.put("artwork", it.artwork)
            if (it.shortcutId.isNotEmpty()) itemObj.put("shortcutId", it.shortcutId)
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
            .put("gap", layout.gap)
            .put("cornerRadius", layout.cornerRadius)
            .put("paddingSide", layout.paddingSide)
            .put("paddingTop", layout.paddingTop)
            .put("paddingBottom", layout.paddingBottom)
            .put("items", arr)
    }
}
