package dev.widfull.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigStoreTest {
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
        assertTrue(appItem.unlockRequired)

        val camItem = cfg.lockscreen.items[1]
        assertFalse(camItem.unlockRequired)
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

    @Test
    fun mergesEnabledAccessibilityServicesWithoutDuplicates() {
        val target = "dev.widfull.app/dev.widfull.plugin.WidfullAccessibilityService"
        assertEquals(target, ShizukuShell.mergeEnabledServices(null, target))
        assertEquals(target, ShizukuShell.mergeEnabledServices("null", target))
        assertEquals(
            "com.other/Svc:$target",
            ShizukuShell.mergeEnabledServices("com.other/Svc", target),
        )
        assertEquals(
            "com.other/Svc:$target",
            ShizukuShell.mergeEnabledServices("com.other/Svc:$target", target),
        )
    }
}
