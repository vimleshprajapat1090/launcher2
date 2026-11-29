package com.iphone.launcher

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

// App crash ho to error file me save hota hai aur CrashActivity khul jati hai.
// Wahan se log copy / share kar sakte ho (GitHub se log nikalne ki zarurat nahi).
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "crash.txt")

    fun read(ctx: Context): String? {
        return try {
            val f = file(ctx)
            if (f.exists()) f.readText() else null
        } catch (e: Exception) {
            null
        }
    }

    fun clear(ctx: Context) {
        try {
            file(ctx).delete()
        } catch (e: Exception) {
        }
    }

    fun write(ctx: Context, t: Thread, e: Throwable) {
        try {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val ver = try {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
            } catch (x: Exception) {
                "?"
            }
            val text = "Time: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + "\n" +
                "App: " + ver + "\n" +
                "Device: " + Build.MANUFACTURER + " " + Build.MODEL +
                " (Android " + Build.VERSION.RELEASE + ", API " + Build.VERSION.SDK_INT + ")\n" +
                "Thread: " + t.name + "\n\n" + sw.toString()
            file(ctx).writeText(text)
        } catch (x: Exception) {
        }
    }
}

class LauncherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            CrashLog.write(this, t, e)
            try {
                val i = Intent(this, CrashActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(i)
                Thread.sleep(400)
            } catch (x: Exception) {
            }
            if (previous != null) previous.uncaughtException(t, e) else exitProcess(10)
        }
    }

    private fun isCrashProcess(): Boolean {
        return if (Build.VERSION.SDK_INT >= 28) {
            Application.getProcessName()?.endsWith(":crash") == true
        } else {
            false
        }
    }
}

// Alag process (:crash) me chalti hai, isliye main app crash hone par bhi dikhti hai
class CrashActivity : Activity() {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = CrashLog.read(this) ?: "Koi crash log nahi hai."

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(0xFF111114.toInt())
        root.setPadding(dp(16), dp(40), dp(16), dp(16))

        val title = TextView(this)
        title.text = "Crash log"
        title.setTextColor(0xFFFFFFFF.toInt())
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        root.addView(title)

        val hint = TextView(this)
        hint.text = "Neeche ka poora text Copy karke bhej do, bug turant fix ho jayega."
        hint.setTextColor(0xFFB0B0B5.toInt())
        hint.textSize = 13f
        hint.setPadding(0, dp(4), 0, dp(10))
        root.addView(hint)

        val sv = ScrollView(this)
        val body = TextView(this)
        body.text = text
        body.typeface = Typeface.MONOSPACE
        body.textSize = 11f
        body.setTextColor(0xFFE0E0E0.toInt())
        body.setTextIsSelectable(true)
        sv.addView(body)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.setPadding(0, dp(10), 0, 0)

        val copy = Button(this)
        copy.text = "Copy"
        copy.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("crash", text))
            Toast.makeText(this, "Copy ho gaya", Toast.LENGTH_SHORT).show()
        }
        row.addView(copy)

        val share = Button(this)
        share.text = "Share"
        share.setOnClickListener {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, text)
            try {
                startActivity(Intent.createChooser(i, "Crash log bhejo"))
            } catch (e: Exception) {
            }
        }
        row.addView(share)

        val del = Button(this)
        del.text = "Delete"
        del.setOnClickListener {
            CrashLog.clear(this)
            finish()
        }
        row.addView(del)

        val close = Button(this)
        close.text = "Close"
        close.setOnClickListener { finish() }
        row.addView(close)

        root.addView(row)
        setContentView(root)
    }
}
