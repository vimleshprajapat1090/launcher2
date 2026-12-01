package com.iphone.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo

// ---------------------------------------------------------------
// QUICK ACTIONS
// App icon dabake rakho -> us app ke shortcuts (jaise "New chat") + Share.
// Shortcuts tabhi milte hain jab ye launcher DEFAULT launcher ho.
// ---------------------------------------------------------------
class QuickShortcut(val id: String, val label: String, val info: ShortcutInfo)

fun loadShortcuts(context: Context, pkg: String): List<QuickShortcut> {
    return try {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        if (!la.hasShortcutHostPermission()) {
            emptyList()
        } else {
            val q = LauncherApps.ShortcutQuery()
            q.setPackage(pkg)
            q.setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
            val list = la.getShortcuts(q, android.os.Process.myUserHandle()) ?: emptyList<ShortcutInfo>()
            list.filter { it.isEnabled }
                .sortedBy { it.rank }
                .map { QuickShortcut(it.id, (it.shortLabel ?: it.longLabel ?: "").toString(), it) }
                .filter { it.label.isNotBlank() }
                .take(4)
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun startQuickShortcut(context: Context, s: QuickShortcut): Boolean {
    return try {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        la.startShortcut(s.info, null, null)
        true
    } catch (e: Exception) {
        false
    }
}

fun shareApp(context: Context, app: AppItem) {
    try {
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, app.label + ": https://play.google.com/store/apps/details?id=" + app.pkg)
        val c = Intent.createChooser(i, "App share karo")
        c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(c)
    } catch (e: Exception) {
   
    }
}
