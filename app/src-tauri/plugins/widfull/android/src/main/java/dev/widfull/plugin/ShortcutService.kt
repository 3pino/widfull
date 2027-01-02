package dev.widfull.plugin

import android.app.PendingIntent
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.UserHandle
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * App shortcuts, which a long press of an app shows. Android gives them to the default launcher and to the shell user
 * only, so this is a Shizuku user service: it runs as the shell user. Shizuku creates it by its name, hence [Keep].
 */
@Keep
class ShortcutService(context: Context) : IShortcutService.Stub() {
    // The shell's package, which is who the process runs as. Android checks that the two agree
    private val apps = context.createPackageContext("com.android.shell", 0).getSystemService(LauncherApps::class.java)
    /** What [list] answered with, whose icons are asked for next */
    private var listed = emptyList<ShortcutInfo>()

    override fun destroy() {
        exitProcess(0)
    }

    override fun list(userId: Int): String {
        // In the order of a launcher's menu: those of the manifest first, then by rank
        val order = compareBy<ShortcutInfo>({ it.`package` }, { !it.isDeclaredInManifest }, { it.rank })
        listed = query(userId).filter { it.isEnabled }.sortedWith(order)
        val found = JSONArray()
        listed.forEach { info ->
            found.put(
                JSONObject()
                    .put("packageName", info.`package`)
                    .put("id", info.id)
                    .put("label", (info.shortLabel ?: info.longLabel ?: info.id).toString()),
            )
        }
        return found.toString()
    }

    override fun icon(packageName: String, id: String): String? {
        val info = listed.firstOrNull { it.`package` == packageName && it.id == id } ?: return null
        return runCatching { apps.getShortcutIconDrawable(info, 0) }.getOrNull()?.let { iconPng(it) }
    }

    override fun open(userId: Int, packageName: String, id: String): PendingIntent? {
        // Opening it from here is refused as a start from the background, so what opens it is handed to Widfull
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkNotNull(apps.getShortcutIntent(packageName, id, null, user(userId))) { "no such shortcut" }
        }
        apps.startShortcut(packageName, id, null, null, user(userId))
        return null
    }

    private fun user(userId: Int): UserHandle = UserHandle.getUserHandleForUid(userId * UIDS_PER_USER)

    private fun query(userId: Int): List<ShortcutInfo> {
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
        )
        return apps.getShortcuts(query, user(userId)).orEmpty()
    }

    private companion object {
        const val UIDS_PER_USER = 100_000
    }
}
