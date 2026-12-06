package com.smbmusic.tv

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 独立进程（:crash）的错误页，只用原生控件，避免崩溃时再依赖 Compose。
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val trace = intent.getStringExtra(CrashCatcher.EXTRA_TRACE)
            ?: CrashCatcher.readLast(this)
            ?: "未获取到异常信息"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101014"))
            setPadding(dp(40), dp(32), dp(40), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "启动失败"
            setTextColor(Color.parseColor("#FF6B6B"))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        })

        root.addView(TextView(this).apply {
            text = "可拍照或复制下方内容反馈；日志也已写到 /Android/data/com.smbmusic.tv/files/smbtv_crash.txt"
            setTextColor(Color.parseColor("#9A9AB0"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(12))
        })

        val scroll = ScrollView(this)
        scroll.addView(TextView(this).apply {
            text = trace
            setTextColor(Color.parseColor("#F2F2F7"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            movementMethod = ScrollingMovementMethod()
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(Color.parseColor("#1B1B24"))
        })
        root.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(16), 0, 0)
        }
        bar.addView(Button(this).apply {
            text = "复制错误信息"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("crash", trace))
                Toast.makeText(this@CrashActivity, "已复制", Toast.LENGTH_SHORT).show()
            }
        })
        bar.addView(Button(this).apply {
            text = "退出"
            setOnClickListener { finish() }
        })
        root.addView(bar)

        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
