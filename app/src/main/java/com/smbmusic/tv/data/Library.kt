package com.smbmusic.tv.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.smbmusic.tv.smb.SmbConfig
import com.smbmusic.tv.smb.SmbRepository
import com.smbmusic.tv.smb.SmbSong
import jcifs.CIFSContext

/** 歌曲来源类型 */
enum class SourceKind(val label: String) {
    Smb("SMB 网络共享"),
    Usb("移动存储设备"),
    Local("本机存储"),
}

/**
 * 统一曲库：SMB / USB / 本机都只读取「主目录」下的 songs/ 与 covers/。
 * SMB 走 jcifs，USB/本机走 SAF（content://），因此无需申请存储权限。
 */
object Library {

    /** 扫描 SMB 主目录 */
    fun scanSmb(config: SmbConfig, context: CIFSContext): List<SmbSong> =
        SmbRepository.scan(SmbRepository.rootUrl(config), context)

    /** 扫描 SAF 选中的主目录 */
    fun scanTree(context: Context, treeUri: String): List<SmbSong> {
        if (treeUri.isBlank()) return emptyList()
        val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return emptyList()
        val songsDir = root.findFile("songs")?.takeIf { it.isDirectory } ?: return emptyList()

        val covers: Map<String, String> = runCatching {
            root.findFile("covers")
                ?.takeIf { it.isDirectory }
                ?.listFiles()
                ?.filter { it.isFile }
                ?.associate { (it.name ?: "").substringBeforeLast('.').lowercase() to it.uri.toString() }
                ?: emptyMap()
        }.getOrElse { emptyMap() }

        return songsDir.listFiles()
            .filter { f -> f.isFile && (f.name ?: "").lowercase().endsWith(".mp4") }
            .sortedBy { (it.name ?: "").lowercase() }
            .map { f ->
                val name = f.name.orEmpty()
                val stem = name.substringBeforeLast('.').lowercase()
                SmbSong(
                    title = name.substringBeforeLast('.'),
                    songUrl = f.uri.toString(),
                    coverUrl = covers[stem],
                )
            }
    }

    /** 该 SAF 主目录是否包含 songs/ */
    fun treeHasSongs(context: Context, treeUri: String): Boolean {
        if (treeUri.isBlank()) return false
        val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return false
        return root.findFile("songs")?.isDirectory == true
    }

    /** SAF 目录的可读名称，用于界面显示 */
    fun treeName(context: Context, treeUri: String): String {
        if (treeUri.isBlank()) return "未选择"
        val doc = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return treeUri
        return doc.name ?: treeUri.substringAfterLast('/')
    }
}
