package com.smbmusic.tv.smb

import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import java.util.Properties

data class SmbConfig(
    val host: String = "",
    val share: String = "",
    val user: String = "",
    val password: String = "",
    val domain: String = "",
    /** 用户选定的播放主目录完整 URL；为空时退回 host/share 拼接 */
    val rootUrl: String = "",
)

data class SmbSong(
    val title: String,
    val songUrl: String,
    val coverUrl: String?,
)

/** 目录选择器里的一个条目 */
data class DirEntry(val name: String, val url: String)

internal data class RemoteFile(
    val name: String,
    val isFile: Boolean,
    val url: String,
)

data class DirListing(
    val folders: List<String>,
    val hasSongs: Boolean,
)

object SmbRepository {

    fun newContext(config: SmbConfig): CIFSContext {
        val props = Properties().apply {
            setProperty("jcifs.smb.client.enableSMB2", "true")
            setProperty("jcifs.smb.client.dfs.disabled", "true")
            setProperty("jcifs.resolveOrder", "DNS")
        }
        val base = BaseContext(PropertyConfiguration(props))
        val auth = NtlmPasswordAuthenticator(config.domain, config.user, config.password)
        return base.withCredentials(auth)
    }

    /**
     * 扫描指定目录下的 songs/ 与 covers/，按文件名匹配封面。
     * 只读 songs/ 与 covers/ 顶层的文件，不进入任何子目录。
     */
    fun scan(config: SmbConfig): List<SmbSong> {
        return scan("smb://${config.host}/${config.share}", newContext(config))
    }

    fun scan(rootUrl: String, context: CIFSContext): List<SmbSong> {
        val root = normalize(rootUrl)
        val songsDir = SmbFile("${root}songs/", context)

        val covers: Map<String, RemoteFile> = runCatching {
            val coversDir = SmbFile("${root}covers/", context)
            if (!coversDir.exists()) return@runCatching emptyMap()
            coversDir.listFiles()
                .filter { it.isFile }
                .associate { it.name.substringBeforeLast('.').lowercase() to it.toRemote() }
        }.getOrElse { emptyMap() }

        return matchSongs(songsDir.listFiles().map { it.toRemote() }, covers)
    }

    /**
     * 目录浏览：列出可进入的子目录，并判断当前目录下是否已有 songs/。
     * songs 与 covers 只作为数据目录，不出现在列表中、也不允许进入。
     */
    fun browse(dirUrl: String, context: CIFSContext): DirListing {
        val url = normalize(dirUrl)
        val folders = SmbFile(url, context).listFiles()
            .filter { !it.isFile }
            .map { it.name.trimEnd('/') }
            .filter { name ->
                name.isNotEmpty() &&
                    !name.startsWith("@") &&
                    name.lowercase() !in DATA_DIRS
            }
            .sortedBy { it.lowercase() }

        val hasSongs = SmbFile("${url}songs/", context).exists()
        return DirListing(folders = folders, hasSongs = hasSongs)
    }

    /** 配置对应的播放主目录 URL（用户选定优先） */
    fun rootUrl(config: SmbConfig): String =
        config.rootUrl.ifBlank { "smb://${config.host}/${config.share}" }

    /** 列出某个 SMB 地址下的子目录，供用户选择播放主目录 */
    fun listDirs(dirUrl: String, context: CIFSContext): List<DirEntry> {
        val url = normalize(dirUrl)
        return SmbFile(url, context).listFiles()
            .filter { !it.isFile }
            .map { DirEntry(it.name.trimEnd('/'), it.url.toString().trimEnd('/')) }
            .filter { it.name.isNotEmpty() && !it.name.startsWith("@") }
            .sortedBy { it.name.lowercase() }
    }

    /** 该目录下是否存在 songs/ */
    fun hasSongs(dirUrl: String, context: CIFSContext): Boolean =
        runCatching { SmbFile("${normalize(dirUrl)}songs/", context).exists() }.getOrDefault(false)

    fun isShareRoot(dirUrl: String, config: SmbConfig): Boolean =
        normalize(dirUrl).trimEnd('/') ==
            "smb://${config.host}/${config.share}".trimEnd('/')

    private fun normalize(url: String) = url.trimEnd('/') + "/"

    private val DATA_DIRS = setOf("songs", "covers")

    private fun SmbFile.toRemote() = RemoteFile(name, isFile, url.toString())

    internal fun matchSongs(files: List<RemoteFile>, covers: Map<String, RemoteFile>): List<SmbSong> {
        return files
            .filter { it.isFile && it.name.lowercase().endsWith(".mp4") }
            .sortedBy { it.name.lowercase() }
            .map { song ->
                val stem = song.name.substringBeforeLast('.').lowercase()
                SmbSong(
                    title = song.name.substringBeforeLast('.'),
                    songUrl = song.url,
                    coverUrl = covers[stem]?.url,
                )
            }
    }
}
