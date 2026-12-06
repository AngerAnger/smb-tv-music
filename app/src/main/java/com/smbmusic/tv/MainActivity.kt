package com.smbmusic.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.smbmusic.tv.data.Store
import com.smbmusic.tv.ui.LibraryScreen
import com.smbmusic.tv.ui.PartyBackground

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContent { TvRoot() }
        } catch (t: Throwable) {
            CrashCatcher.report(this, t)
            finish()
        }
    }
}

/**
 * 启动直接进入主界面，不再强制登录。
 * 歌曲来源（SMB / 移动存储 / 本机）在「个人设置」里选择。
 */
@Composable
private fun TvRoot() {
    val context = LocalContext.current
    val store = remember { Store(context) }

    PartyBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            LibraryScreen(store)
        }
    }
}
