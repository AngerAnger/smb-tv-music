package com.smbmusic.tv.data

import android.content.Context
import android.content.SharedPreferences
import com.smbmusic.tv.smb.SmbConfig
import com.smbmusic.tv.smb.SmbSong
import org.json.JSONArray
import org.json.JSONObject

/** 一条播放记录 */
data class PlayRecord(val song: SmbSong, val playedAt: Long)

/**
 * 本地持久化：NAS 设置、收藏曲目、播放历史。
 * 全部存 SharedPreferences，卸载重装即清空。
 */
class Store(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("smb_tv_music", Context.MODE_PRIVATE)

    private val cacheFile = java.io.File(context.applicationContext.filesDir, "library_cache.json")

    // ---------------- 曲库缓存 ----------------

    /**
     * 读取上次扫描好的曲库。key 与当前来源不一致（换了目录）时返回 null。
     * 命中缓存即可跳过网络/磁盘遍历，直接秒开。
     */
    fun loadCachedLibrary(key: String): List<SmbSong>? {
        if (!cacheFile.exists()) return null
        return runCatching {
            val obj = JSONObject(cacheFile.readText())
            if (obj.optString("key") != key) return@runCatching null
            val array = obj.optJSONArray("songs") ?: return@runCatching null
            (0 until array.length()).mapNotNull { array.optJSONObject(it)?.toSong() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun saveLibrary(key: String, songs: List<SmbSong>) {
        runCatching {
            val array = JSONArray()
            songs.forEach { array.put(it.toJson()) }
            cacheFile.writeText(JSONObject().put("key", key).put("songs", array).toString())
        }
    }

    fun clearLibraryCache() {
        runCatching { cacheFile.delete() }
    }

    // ---------------- NAS 设置 ----------------

    var config: SmbConfig
        get() = SmbConfig(
            host = prefs.getString(K_HOST, "").orEmpty(),
            share = prefs.getString(K_SHARE, "").orEmpty(),
            user = prefs.getString(K_USER, "").orEmpty(),
            password = prefs.getString(K_PWD, "").orEmpty(),
            rootUrl = prefs.getString(K_ROOT_URL, "").orEmpty(),
        )
        set(value) {
            prefs.edit()
                .putString(K_HOST, value.host)
                .putString(K_SHARE, value.share)
                .putString(K_USER, value.user)
                .putString(K_PWD, value.password)
                .putString(K_ROOT_URL, value.rootUrl)
                .apply()
        }

    // ---------------- 存储来源 ----------------

    /** 当前歌曲来源：smb / usb / local，空表示未选择 */
    var sourceKind: String
        get() = prefs.getString(K_SOURCE, "").orEmpty()
        set(value) = prefs.edit().putString(K_SOURCE, value).apply()

    /** SAF 选中的目录树 URI（USB / 本机） */
    var treeUri: String
        get() = prefs.getString(K_TREE, "").orEmpty()
        set(value) = prefs.edit().putString(K_TREE, value).apply()

    // ---------------- 收藏 ----------------

    fun favorites(): List<SmbSong> = readSongs(K_FAVORITES)

    fun isFavorite(songUrl: String): Boolean = favorites().any { it.songUrl == songUrl }

    /** 切换收藏状态，返回切换后是否为收藏 */
    fun toggleFavorite(song: SmbSong): Boolean {
        val list = favorites().toMutableList()
        val index = list.indexOfFirst { it.songUrl == song.songUrl }
        val nowFavorite = if (index >= 0) {
            list.removeAt(index)
            false
        } else {
            list.add(0, song)
            true
        }
        writeSongs(K_FAVORITES, list)
        return nowFavorite
    }

    // ---------------- 播放历史 ----------------

    fun history(): List<PlayRecord> = runCatching {
        val array = JSONArray(prefs.getString(K_HISTORY, "[]").orEmpty())
        (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val song = obj.toSong() ?: return@mapNotNull null
            PlayRecord(song, obj.optLong("at", 0L))
        }
    }.getOrDefault(emptyList())

    /** 记住一次播放：同一首歌只保留最新一条，最多 [HISTORY_LIMIT] 条 */
    fun recordPlay(song: SmbSong) {
        val list = history()
            .filterNot { it.song.songUrl == song.songUrl }
            .toMutableList()
        list.add(0, PlayRecord(song, System.currentTimeMillis()))
        writeHistory(list.take(HISTORY_LIMIT))
    }

    fun clearHistory() {
        prefs.edit().remove(K_HISTORY).apply()
    }

    // ---------------- 内部实现 ----------------

    private fun readSongs(key: String): List<SmbSong> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]").orEmpty())
        (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.toSong() }
    }.getOrDefault(emptyList())

    private fun writeSongs(key: String, songs: List<SmbSong>) {
        val array = JSONArray()
        songs.forEach { array.put(it.toJson()) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun writeHistory(records: List<PlayRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(record.song.toJson().put("at", record.playedAt))
        }
        prefs.edit().putString(K_HISTORY, array.toString()).apply()
    }

    private fun SmbSong.toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("url", songUrl)
        put("cover", coverUrl ?: "")
    }

    private fun JSONObject.toSong(): SmbSong? {
        val url = optString("url")
        if (url.isBlank()) return null
        return SmbSong(
            title = optString("title").ifBlank { url.trimEnd('/').substringAfterLast('/') },
            songUrl = url,
            coverUrl = optString("cover").takeIf { it.isNotBlank() },
        )
    }

    private companion object {
        const val K_HOST = "nas_host"
        const val K_SHARE = "nas_share"
        const val K_USER = "nas_user"
        const val K_PWD = "nas_pwd"
        const val K_ROOT_URL = "nas_root_url"
        const val K_SOURCE = "source_kind"
        const val K_TREE = "source_tree"
        const val K_FAVORITES = "favorites"
        const val K_HISTORY = "history"
        const val HISTORY_LIMIT = 100
    }
}
