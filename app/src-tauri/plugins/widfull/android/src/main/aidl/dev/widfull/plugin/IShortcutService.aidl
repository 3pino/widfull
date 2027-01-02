package dev.widfull.plugin;

import android.app.PendingIntent;

/** ShortcutService, which runs in a process Shizuku starts. */
interface IShortcutService {
    // The code with which Shizuku ends the process
    void destroy() = 16777114;

    /** A JSON array of { packageName, id, label }, in the order of a launcher's menu within each app. */
    String list(int userId) = 1;

    /** A base64 PNG of one of the listed, or null. Apart from the list, which has to fit in one transaction. */
    String icon(String packageName, String id) = 2;

    /** What opens the shortcut, or null when the service has opened it by itself (older Android). */
    PendingIntent open(int userId, String packageName, String id) = 3;
}
