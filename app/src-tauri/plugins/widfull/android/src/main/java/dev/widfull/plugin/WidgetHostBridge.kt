package dev.widfull.plugin

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle

object WidgetHostBridge {
    private const val HOST_ID = 4401

    @Volatile
    private var host: AppWidgetHost? = null

    @Volatile
    private var listening = false

    fun getHost(ctx: Context): AppWidgetHost {
        return host ?: synchronized(this) {
            host ?: AppWidgetHost(ctx.applicationContext, HOST_ID).also { host = it }
        }
    }

    fun startListening(ctx: Context) {
        if (listening) return
        runCatching {
            getHost(ctx).startListening()
            listening = true
        }
    }

    fun stopListening(ctx: Context) {
        if (!listening) return
        runCatching {
            getHost(ctx).stopListening()
            listening = false
        }
    }

    fun allocateId(ctx: Context): Int = getHost(ctx).allocateAppWidgetId()

    fun deleteId(ctx: Context, appWidgetId: Int) {
        if (appWidgetId <= 0) return
        runCatching { getHost(ctx).deleteAppWidgetId(appWidgetId) }
    }

    fun createView(ctx: Context, appWidgetId: Int, widthDp: Int, heightDp: Int): AppWidgetHostView? {
        if (appWidgetId <= 0) return null
        val manager = AppWidgetManager.getInstance(ctx)
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return null
        startListening(ctx)
        val view = getHost(ctx).createView(ctx, appWidgetId, info) ?: return null
        view.setAppWidget(appWidgetId, info)
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
        }
        view.updateAppWidgetOptions(opts)
        return view
    }
}
