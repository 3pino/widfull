package dev.widfull.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConfigStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val filesDir: File get() = folder.root
    private val newSettings get() = File(filesDir, "3pino-works/widfull/settings.jsonc")

    private fun put(path: String, text: String) {
        File(filesDir, path).apply { parentFile!!.mkdirs() }.writeText(text)
    }

    private fun record(text: String = """{"schemaVersion":1,"migratedIds":["settings"]}""") =
        put("3pino-works/widfull/local/migration-state.json", text)

    private fun dim(value: Int) = """{"backgroundDim":$value}"""

    @Test
    fun freshInstallStartsWithDefaultsAndSavesToTheNewFile() {
        record()
        assertEquals(WidfullConfig(), ConfigStore.read(filesDir))
        ConfigStore.write(filesDir, WidfullConfig(backgroundDim = 10))
        assertEquals(10, ConfigStore.read(filesDir).backgroundDim)
        assertTrue(newSettings.exists())
        assertFalse(File(filesDir, "widfull-config.json").exists())
    }

    @Test
    fun usesTheOldFilesUntilMigratedThenOnlyTheNewOne() {
        put("widfull-config.json", dim(30))
        assertEquals(30, ConfigStore.read(filesDir).backgroundDim)

        // A save before the migration stays on the old side, so the migration picks it up.
        ConfigStore.write(filesDir, WidfullConfig(backgroundDim = 40))
        assertFalse(newSettings.exists())

        // The app migrates while the service is already running: the next read follows.
        put("3pino-works/widfull/settings.jsonc", File(filesDir, "widfull-config.json").readText())
        record()
        ConfigStore.write(filesDir, WidfullConfig(backgroundDim = 50))
        assertEquals(50, ConfigStore.read(filesDir).backgroundDim)
        assertTrue(File(filesDir, "widfull-config.json").readText().contains("\"backgroundDim\":40"))

        // A removed new file does not bring the old settings back.
        newSettings.delete()
        assertEquals(WidfullConfig(), ConfigStore.read(filesDir))
    }

    @Test
    fun aFailedMigrationKeepsTheOldSide() {
        put("widfull-config.json", dim(20))
        put("3pino-works/widfull/settings.jsonc", dim(30))
        assertEquals(20, ConfigStore.read(filesDir).backgroundDim)
        record("""{"schemaVersion":1,"migratedIds":[]}""")
        assertEquals(20, ConfigStore.read(filesDir).backgroundDim)
        record("""{"schemaVersion":2}""")
        assertEquals(30, ConfigStore.read(filesDir).backgroundDim)
    }

    @Test
    fun aBrokenRecordIsAnErrorAndNothingIsWritten() {
        put("widfull-config.json", dim(20))
        record("{")
        assertThrows(Exception::class.java) { ConfigStore.read(filesDir) }
        assertThrows(Exception::class.java) { ConfigStore.write(filesDir, WidfullConfig()) }
        assertEquals(dim(20), File(filesDir, "widfull-config.json").readText())
        assertFalse(newSettings.exists())
    }

    @Test
    fun aBrokenSettingsFileIsReportedAndKept() {
        record()
        put("3pino-works/widfull/settings.jsonc", dim(20))
        assertEquals(20, ConfigStore.loadOrLast(filesDir).backgroundDim)
        newSettings.writeText("{")
        assertThrows(BrokenSettingsException::class.java) { ConfigStore.read(filesDir) }
        assertEquals(20, ConfigStore.loadOrLast(filesDir).backgroundDim)

        ConfigStore.write(filesDir, WidfullConfig(backgroundDim = 60))
        assertEquals(60, ConfigStore.read(filesDir).backgroundDim)
        val kept = newSettings.parentFile!!.listFiles()!!.single { it.name.startsWith("settings.jsonc.broken-") }
        assertEquals("{", kept.readText())
    }

    @Test
    fun replacingABrokenFileForgetsWhatTheSharedCopyAgreedOn() {
        record()
        put("3pino-works/widfull/settings.jsonc", dim(20))
        put("3pino-works/widfull/local/shared-state.json", "{\"items\":{}}")
        val agreed = File(filesDir, "3pino-works/widfull/local/shared-state.json")
        ConfigStore.write(filesDir, WidfullConfig(backgroundDim = 30))
        assertTrue(agreed.exists())
        newSettings.writeText("{")
        ConfigStore.write(filesDir, WidfullConfig())
        assertFalse(agreed.exists())
    }

    @Test
    fun takesBackFromTheSharedCopyOnlyWhatReadsAsWritten() {
        val valid = ConfigStore.sharedSpec.items.associate { it.path to it.valid }
        val layout = valid.getValue("lockscreen")
        assertTrue(layout(mapOf("items" to listOf(mapOf("id" to "a")))))
        assertTrue(layout(mapOf("items" to emptyList<Any>())))
        assertFalse(layout(mapOf("columns" to 4)))
        assertFalse(layout(mapOf("items" to listOf("clock"))))
        assertTrue(valid.getValue("overlayMode")("activity"))
        assertFalse(valid.getValue("overlayMode")("window"))
        assertFalse(valid.getValue("backgroundDim")(java.math.BigDecimal(200)))
    }

    private fun widget(id: String, provider: String, appWidgetId: Int) = LockItem(
        id, "app_widget", provider, 0, 0, 2, 2,
        appWidgetId = appWidgetId, widgetProvider = provider,
    )

    private fun config(vararg items: LockItem) = WidfullConfig(lockscreen = SurfaceLayout(4, 8, items.toList()))

    private fun bound() = ConfigStore.read(filesDir).lockscreen.items.associate { it.id to it.appWidgetId }

    @Test
    fun widgetNumbersAreKeptOutOfTheSettingsFile() {
        record()
        ConfigStore.write(filesDir, config(widget("w1", "天気", 7)))
        assertFalse(newSettings.readText().contains("appWidgetId"))
        assertEquals(mapOf("w1" to 7), bound())

        // a save which moves the item keeps its widget
        ConfigStore.write(filesDir, config(widget("w1", "天気", 7).copy(col = 2)))
        assertEquals(mapOf("w1" to 7), bound())
    }

    @Test
    fun theNumbersAnEarlierVersionWroteAreTakenOnce() {
        record()
        put("3pino-works/widfull/settings.jsonc", ConfigStore.toJson(config(widget("w1", "天気", 7))).toString())
        assertEquals(mapOf("w1" to 7), bound())

        // another device's settings arrive, with its numbers and an item of its own
        put(
            "3pino-works/widfull/settings.jsonc",
            ConfigStore.toJson(config(widget("w1", "天気", 12), widget("w2", "時計", 7))).toString(),
        )
        assertEquals(mapOf("w1" to 7, "w2" to -1), bound())
    }

    @Test
    fun settingsWhichArriveBeforeTheFirstReadBringNoNumbers() {
        record()
        // nothing here yet: that is noted before anything is taken in
        assertEquals(WidfullConfig(), ConfigStore.read(filesDir))
        put("3pino-works/widfull/settings.jsonc", ConfigStore.toJson(config(widget("w1", "天気", 12))).toString())
        assertEquals(mapOf("w1" to -1), bound())
    }

    @Test
    fun anItemWhichNamesAnotherAppHereIsNotBound() {
        record()
        ConfigStore.write(filesDir, config(widget("w1", "天気", 7)))
        put("3pino-works/widfull/settings.jsonc", ConfigStore.toJson(config(widget("w1", "時計", -1))).toString())
        assertEquals(mapOf("w1" to -1), bound())
        // saving it unbound keeps the widget for when the item names it again
        ConfigStore.write(filesDir, ConfigStore.read(filesDir))
        put("3pino-works/widfull/settings.jsonc", ConfigStore.toJson(config(widget("w1", "天気", -1))).toString())
        assertEquals(mapOf("w1" to 7), bound())
    }

    @Test
    fun aRemovedWidgetIsForgotten() {
        record()
        ConfigStore.write(filesDir, config(widget("w1", "天気", 7), widget("w2", "時計", 8)))
        ConfigStore.forgetWidget(filesDir, 7)
        assertEquals(mapOf("w1" to -1, "w2" to 8), bound())
    }

    @Test
    fun thisDevicesValuesAreNotInTheSharedCopy() {
        assertTrue("udfpsCutout" in ConfigStore.sharedSpec.exclude)
        assertFalse(ConfigStore.sharedSpec.items.any { it.path == "udfpsCutout" })
    }

    @Test
    fun aFileThatCannotBeReadIsNotTreatedAsMissing() {
        record()
        newSettings.mkdirs()
        val error = assertThrows(Exception::class.java) { ConfigStore.read(filesDir) }
        assertFalse(error is BrokenSettingsException)
        assertThrows(Exception::class.java) { ConfigStore.write(filesDir, WidfullConfig()) }
        assertTrue(newSettings.isDirectory)
    }

    @Test
    fun parsesAndClampsGridAndCutoutValues() {
        val raw = """
            {
              "enabled": true,
              "overlayMode": "accessibility",
              "backgroundDim": 150,
              "dismissOnAction": true,
              "dismissOnVolumeKey": true,
              "dismissOnPowerCycle": false,
              "udfpsCutout": { "enabled": true, "xPct": 50, "yPct": 110, "radiusDp": 5 },
              "lockscreen": {
                "columns": 4,
                "rows": 8,
                "items": [
                  {
                    "id": "app-1",
                    "kind": "app",
                    "label": "Keep",
                    "col": 9,
                    "row": 9,
                    "colSpan": 2,
                    "rowSpan": 2,
                    "unlockRequired": true,
                    "packageName": "com.google.android.keep"
                  },
                  {
                    "id": "cam-1",
                    "kind": "camera",
                    "label": "Camera",
                    "col": 0,
                    "row": 7,
                    "colSpan": 1,
                    "rowSpan": 1,
                    "unlockRequired": false
                  }
                ]
              }
            }
        """.trimIndent()

        val cfg = ConfigStore.parse(raw)
        assertTrue(cfg.enabled)
        assertEquals(100, cfg.backgroundDim)
        assertTrue(cfg.dismissOnAction)
        assertTrue(cfg.dismissOnVolumeKey)
        assertFalse(cfg.dismissOnPowerCycle)
        assertEquals(95, cfg.udfpsCutout.yPct)
        assertEquals(20, cfg.udfpsCutout.radiusDp)
        assertEquals(2, cfg.lockscreen.items.size)

        val appItem = cfg.lockscreen.items[0]
        assertEquals(2, appItem.col)
        assertEquals(6, appItem.row)
    }

    @Test
    fun dropsTheUnlockSettingAndNotesWhichOlderVersionsSaved() {
        val items = listOf("action" to "ライト", "camera" to "カメラ（解除なし）", "app" to "アプリ（要解除）")
            .joinToString(",") { (kind, label) -> """{"kind":"$kind","label":"$label","unlockRequired":true}""" }

        val parsed = ConfigStore.parse("""{"lockscreen":{"items":[$items]}}""")

        assertEquals(listOf("ライト", "カメラ", "アプリ"), parsed.lockscreen.items.map { it.label })
        assertFalse(ConfigStore.toJson(parsed).toString().contains("unlockRequired"))
    }

    @Test
    fun takesTheClockFormatOfOlderVersionsOnlyWhenItWasChosen() {
        val items = listOf(
            """{"kind":"clock","clockFormat":"24h"}""",
            """{"kind":"clock","clockFormat":"12h"}""",
            """{"kind":"clock","hourCycle":"24h"}""",
        ).joinToString(",")

        val parsed = ConfigStore.parse("""{"lockscreen":{"items":[$items]}}""")

        assertEquals(listOf("", "12h", "24h"), parsed.lockscreen.items.map { it.hourCycle })
        assertFalse(ConfigStore.toJson(parsed).toString().contains("clockFormat"))
    }

    @Test
    fun keepsWhatShortcutAndMusicItemsChoose() {
        val items = listOf(
            LockItem("s", "shortcut", "新しいタブ", 0, 0, 1, 1, packageName = "com.android.chrome", shortcutId = "new-tab"),
            LockItem("m", "music", "音楽", 0, 1, 4, 2, artwork = "background"),
        )
        val written = ConfigStore.toJson(WidfullConfig(lockscreen = SurfaceLayout(items = items))).toString()

        assertEquals(items, ConfigStore.parse(written).lockscreen.items)
        val unknown = """{"lockscreen":{"items":[{"kind":"music","artwork":"huge"}]}}"""
        assertEquals("small", ConfigStore.parse(unknown).lockscreen.items.single().artwork)
    }

    @Test
    fun keepsTheLengthsOfTheGridAndHasNoUpperLimits() {
        val old = ConfigStore.parse("""{"lockscreen":{"columns":4,"rows":8,"items":[]}}""").lockscreen
        assertEquals(SurfaceLayout(), old)

        val layout = SurfaceLayout(12, 30, emptyList(), 0, 0, 0, 300, 0)
        val written = ConfigStore.toJson(WidfullConfig(lockscreen = layout)).toString()
        assertEquals(layout, ConfigStore.parse(written).lockscreen)
    }

    @Test
    fun defaultsToOpaqueBackdropAndDismissEnabled() {
        val cfg = WidfullConfig()
        assertEquals(100, cfg.backgroundDim)
        assertTrue(cfg.dismissOnAction)
        assertTrue(cfg.dismissOnVolumeKey)
        assertTrue(cfg.dismissOnPowerCycle)
        assertTrue(cfg.lockscreen.items.any { it.kind == "dismiss" })
    }
}
