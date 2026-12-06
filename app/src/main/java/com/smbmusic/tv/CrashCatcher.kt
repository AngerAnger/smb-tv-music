package com.smbmusic.tv

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 启动/运行期异常兜底：
 * 崩溃时先把堆栈写入应用私有目录，再拉起独立进程的错误页展示，最后结束当前进程。
 * 独立进程保证主线程已死时错误页仍能渲染。
 */
object CrashCatcher {

    const val EXTRA_TRACE = "extra_trace"
    private const val FILE_NAME = "smbtv_crash.txt"

    fun install(app: Application) {
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            runCatching { report(app, throwable) }
            runCatching { Thread.sleep(800) }
            Process.killProcess(Process.myPid())
            kotlin.system.exitProcess(10)
        }
    }

    /** 保存并展示异常 */
    fun report(context: Context, throwable: Throwable) {
        val text = format(throwable)
        runCatching { writeFile(context, text) }
        runCatching { showCrashScreen(context, text) }
    }

    fun readLast(context: Context): String? {
        val f = File(context.filesDir, FILE_NAME)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    private fun format(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("时间: $time")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine()
            append(sw.toString())
        }
    }

    private fun writeFile(context: Context, text: String) {
        File(context.filesDir, FILE_NAME).writeText(text)
        // 外部私有目录，方便用文件管理器/U 盘取出
        val ext = context.getExternalFilesDir(null)
        if (ext != null) runCatching { File(ext, FILE_NAME).writeText(text) }
    }

    private fun showCrashScreen(context: Context, text: String) {
        val intent = Intent(context, CrashActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(EXTRA_TRACE, text)
        }
        context.startActivity(intent)
    }
}
