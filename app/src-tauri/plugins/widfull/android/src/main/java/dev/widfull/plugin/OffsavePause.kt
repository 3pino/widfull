package dev.widfull.plugin

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Process
import dev.threepino.shizuku.PermissionWatch
import dev.threepino.shizuku.PermissionWatch.Watched
import java.security.MessageDigest

/**
 * Offsave's pause. While an app of Offsave's list is in front, Offsave takes Widfull's accessibility service out of the
 * settings together with its own, and puts both back when the app is left (Offsave does all of it; Widfull does not see
 * the list). Widfull is only told, so that the missing service is not reported to the user meanwhile (development/pause.md).
 */
object OffsavePause {
    private const val PREFS = "offsave-pause"
    private const val KEY = "hidden"

    const val OFFSAVE_PACKAGE = "dev.offsave.app"
    /** The signing certificate of the genuine Offsave (SHA-256): 3pino/works apps.json. */
    const val OFFSAVE_CERT = "c8320a2ab0a5f898665a9ee64f3b285338293af4bc60c641b5392c31bb1ade0a"

    /** The watched settings without the accessibility service, and those taken out. */
    fun split(items: List<Watched>): Pair<List<Watched>, List<Watched>> =
        items.partition { !it.id.startsWith("accessibility:") }

    /** [items] with those of [hidden] which are not among them again. */
    fun merge(items: List<Watched>, hidden: List<Watched>): List<Watched> =
        hidden.filter { h -> items.none { it.id == h.id } } + items

    @Synchronized
    fun pause(ctx: Context) {
        val (kept, hidden) = split(PermissionWatch.load(ctx))
        if (hidden.isEmpty()) return
        prefs(ctx).edit().putString(KEY, PermissionWatch.encode(hidden)).apply()
        PermissionWatch.save(ctx, kept)
        PermissionWatch.tellPinohub(ctx)
    }

    @Synchronized
    fun resume(ctx: Context) {
        val hidden = PermissionWatch.decode(prefs(ctx).getString(KEY, null))
        if (hidden.isEmpty()) return
        PermissionWatch.save(ctx, merge(PermissionWatch.load(ctx), hidden))
        prefs(ctx).edit().remove(KEY).apply()
        PermissionWatch.tellPinohub(ctx)
    }

    /** Whether the installed [pkg] is signed with the certificate of SHA-256 [cert]. */
    fun signedWith(ctx: Context, pkg: String, cert: String): Boolean = runCatching {
        val pm = ctx.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.let {
                if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        }
        signatures.orEmpty().any { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) } == cert
        }
    }.getOrDefault(false)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** `content://dev.widfull.app.pause`, methods `pause` and `resume`: for Offsave (and the shell) only. */
class PauseProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "pause" && method != "resume") return null
        val ctx = context ?: return null
        val uid = Binder.getCallingUid()
        val offsave = callingPackage == OffsavePause.OFFSAVE_PACKAGE &&
            OffsavePause.signedWith(ctx, OffsavePause.OFFSAVE_PACKAGE, OffsavePause.OFFSAVE_CERT)
        if (uid != Process.myUid() && uid != Process.SHELL_UID && !offsave) throw SecurityException("Offsave only")
        if (method == "pause") OffsavePause.pause(ctx) else OffsavePause.resume(ctx)
        return Bundle()
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
