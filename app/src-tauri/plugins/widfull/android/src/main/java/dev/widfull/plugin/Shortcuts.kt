package dev.widfull.plugin

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Process
import androidx.core.content.pm.PackageInfoCompat
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** [ShortcutService], started for one use and ended after it, so that no process of the shell user stays. */
object Shortcuts {
    private const val BIND_SECONDS = 15L

    /** The Android user Widfull runs as, whose apps the shortcuts are of. */
    val userId: Int get() = Process.myUid() / 100_000

    /** Blocks, and not for the main thread: Shizuku answers on it. Needs Shizuku's permission. */
    @Synchronized
    fun <T> use(ctx: Context, block: (IShortcutService) -> T): T {
        val version = PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))
        val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShortcutService::class.java.name))
            .daemon(false)
            .processNameSuffix("shortcuts")
            .version(version.toInt())
        val connected = CountDownLatch(1)
        var service: IShortcutService? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder?.pingBinder() == true) service = IShortcutService.Stub.asInterface(binder)
                connected.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        Shizuku.bindUserService(args, connection)
        try {
            check(connected.await(BIND_SECONDS, TimeUnit.SECONDS)) { "the shortcut service did not start" }
            return block(checkNotNull(service) { "the shortcut service is dead" })
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }
}
