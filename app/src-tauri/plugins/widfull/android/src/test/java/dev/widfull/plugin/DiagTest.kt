package dev.widfull.plugin

import dev.threepino.diag.CrashHandler
import dev.threepino.diag.NativeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiagTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val filesDir: File get() = folder.root
    private val logsDir: File get() = File(filesDir, "3pino-works/widfull/logs")

    @Test
    fun brokenSettingsDoNotLeakCommandOrExceptionMessageToNativeLog() {
        NativeLog.initDir(logsDir)
        NativeLog.clear()
        val secretCmd = "curl -H 'Authorization: Bearer secret-cmd-token' https://example.invalid/cmd"
        val brokenJson = """{"lockscreen":{"items":[{"kind":"action","shellCommand":"$secretCmd""""
        File(filesDir, "3pino-works/widfull/local/migration-state.json")
            .apply { parentFile!!.mkdirs() }
            .writeText("""{"schemaVersion":1,"migratedIds":["settings"]}""")
        File(filesDir, "3pino-works/widfull/settings.jsonc")
            .apply { parentFile!!.mkdirs() }
            .writeText(brokenJson)

        ConfigStore.loadOrLast(filesDir)

        val log = NativeLog.read()
        assertTrue("expected failure line with exception type, got: $log", log.contains("cannot read settings: JSONException"))
        assertFalse("secret command leaked into native.log: $log", log.contains(secretCmd))
        assertFalse("secret token leaked into native.log: $log", log.contains("secret-cmd-token"))
    }

    @Test
    fun logDiagWarningOmitsExceptionMessageBody() {
        NativeLog.initDir(logsDir)
        NativeLog.clear()
        val secretBody = "SENSITIVE_SETTINGS_JSON_BODY_999"
        logDiagWarning("plugin", "cannot save settings", IllegalStateException(secretBody))

        val log = NativeLog.read()
        assertTrue(log.contains("cannot save settings: IllegalStateException"))
        assertFalse(log.contains(secretBody))
    }

    @Test
    fun loadWithStatusReportsBrokenAndReadableFiles() {
        File(filesDir, "3pino-works/widfull/local/migration-state.json")
            .apply { parentFile!!.mkdirs() }
            .writeText("""{"schemaVersion":1,"migratedIds":["settings"]}""")

        val (missingCfg, missingReadable) = ConfigStore.loadWithStatus(filesDir)
        assertTrue(missingReadable)
        assertEquals(WidfullConfig(), missingCfg)

        val settingsFile = File(filesDir, "3pino-works/widfull/settings.jsonc").apply { parentFile!!.mkdirs() }
        settingsFile.writeText("""{"backgroundDim":25}""")
        val (validCfg, validReadable) = ConfigStore.loadWithStatus(filesDir)
        assertTrue(validReadable)
        assertEquals(25, validCfg.backgroundDim)

        settingsFile.writeText("{not-json")
        val (fallbackCfg, brokenReadable) = ConfigStore.loadWithStatus(filesDir)
        assertFalse(brokenReadable)
        assertEquals(25, fallbackCfg.backgroundDim)
    }

    @Test
    fun formatStateIncludesSettingsReadableFlag() {
        val cfg = WidfullConfig()
        val readable = Diag.formatState(
            cfg = cfg,
            settingsReadable = true,
            accessibilityEnabled = true,
            accessibilityRunning = true,
            notificationListenerEnabled = false,
            overlayPermission = true,
            batteryUnrestricted = true,
            cameraGranted = false,
            shizukuState = "ready",
        )
        assertTrue(readable.contains("settings_readable=true"))

        val broken = Diag.formatState(
            cfg = cfg,
            settingsReadable = false,
            accessibilityEnabled = false,
            accessibilityRunning = false,
            notificationListenerEnabled = false,
            overlayPermission = false,
            batteryUnrestricted = false,
            cameraGranted = false,
            shizukuState = "not_installed",
        )
        assertTrue(broken.contains("settings_readable=false"))
    }

    @Test
    fun initWithRunsOnceForServiceOnlyStartup() {
        Diag.resetForTest()
        var initCalls = 0
        val first = Diag.initWith(
            initNativeLog = {
                initCalls++
                NativeLog.initDir(logsDir)
            },
            filesDir = filesDir,
            appVersion = "0.0.1-test",
        )
        val second = Diag.initWith(
            initNativeLog = { initCalls++ },
            filesDir = filesDir,
            appVersion = "0.0.1-test",
        )
        assertTrue(first)
        assertFalse(second)
        assertEquals(1, initCalls)
        assertEquals(CrashHandler.logsDirFor(filesDir, "widfull"), NativeLog.dir())
    }
}
