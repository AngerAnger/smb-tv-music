package com.smbmusic.tv.ui

import android.content.Intent
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.smbmusic.tv.BuildConfig
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.smbmusic.tv.R
import com.smbmusic.tv.data.Library
import com.smbmusic.tv.data.PinyinIndex
import com.smbmusic.tv.data.PlayRecord
import com.smbmusic.tv.data.SourceKind
import com.smbmusic.tv.data.Store
import com.smbmusic.tv.smb.DirEntry
import com.smbmusic.tv.smb.SmbConfig
import com.smbmusic.tv.smb.SmbDataSourceFactory
import com.smbmusic.tv.smb.SmbRepository
import com.smbmusic.tv.smb.SmbSong
import jcifs.CIFSContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 左侧导航项，顺序即显示顺序 */
enum class Section(val label: String, val icon: Int) {
    Browse("歌曲浏览", R.drawable.ic_browse),
    Favorites("收藏曲目", R.drawable.ic_fav),
    History("历史足迹", R.drawable.ic_history),
    Settings("个人设置", R.drawable.ic_settings),
}

private val FIELD_NAMES = listOf("服务器地址", "共享名称(选填)", "用户名", "密码")

/**
 * 主界面：左侧窄导航 + 上方「16:9 无UI播放预览 + 键盘区」 + 下方「歌曲预览」。
 * 启动即进入本页；歌曲来源在「个人设置」里选择（SMB / 移动存储 / 本机）。
 */
@Composable
fun LibraryScreen(store: Store) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var section by remember { mutableStateOf(Section.Browse) }
    var sourceKind by remember { mutableStateOf(store.sourceKind) }
    var treeUri by remember { mutableStateOf(store.treeUri) }
    var config by remember { mutableStateOf(store.config) }
    var smbContext by remember { mutableStateOf<CIFSContext?>(null) }
    var connecting by remember { mutableStateOf(false) }

    var songs by remember { mutableStateOf<List<SmbSong>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var browseError by remember { mutableStateOf<String?>(null) }
    var rescanTick by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var pinyinMap by remember { mutableStateOf<Map<String, PinyinIndex.Entry>>(emptyMap()) }

    var favorites by remember { mutableStateOf(store.favorites()) }
    var history by remember { mutableStateOf(store.history()) }

    // 「随机十首」批次：按当前页面从对应曲库抽取，非空时覆盖列表显示
    var randomBatch by remember { mutableStateOf<List<SmbSong>>(emptyList()) }
    var randomFrom by remember { mutableStateOf<Section?>(null) }

    var queue by remember { mutableStateOf<List<SmbSong>>(emptyList()) }
    var index by remember { mutableStateOf(-1) }
    var fullscreen by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }

    // 个人设置编辑状态
    var editHost by remember { mutableStateOf(config.host) }
    var editShare by remember { mutableStateOf(config.share) }
    var editUser by remember { mutableStateOf(config.user) }
    var editPassword by remember { mutableStateOf(config.password) }
    var editSelected by remember { mutableStateOf(0) }
    var editHint by remember { mutableStateOf<String?>(null) }

    // SMB 主目录选择弹层
    var pickerOpen by remember { mutableStateOf(false) }
    var pickerUrl by remember { mutableStateOf("") }
    var pickerDirs by remember { mutableStateOf<List<DirEntry>>(emptyList()) }
    var pickerHasSongs by remember { mutableStateOf(false) }
    var pickerLoading by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }

    // SAF 选择目录（USB / 本机）
    var pendingTreeKind by remember { mutableStateOf("usb") }
    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            treeUri = uri.toString()
            store.treeUri = treeUri
            sourceKind = pendingTreeKind
            store.sourceKind = sourceKind
            browseError = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Library.treeHasSongs(context, treeUri) }
                if (!ok) browseError = "所选目录下没有 songs/ 文件夹，请重新选择主目录"
            }
        }
    }

    val current = queue.getOrNull(index)
    val navFocus = remember { FocusRequester() }
    val fullscreenState = rememberUpdatedState(fullscreen)

    // 播放器：SMB 走 jcifs，USB/本机走系统 content://
    val player = remember(smbContext) {
        val baseFactory = if (smbContext != null) {
            SmbDataSourceFactory(smbContext!!)
        } else {
            DefaultHttpDataSource.Factory()
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(context, baseFactory)),
            )
            .build()
    }

    // 自动选中内嵌字幕轨道：mp4 带字幕时显示，没有字幕则不显示
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val group = tracks.groups.firstOrNull {
                    it.type == C.TRACK_TYPE_TEXT && it.isSupported
                }
                val builder = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                if (group != null) {
                    builder.setOverrideForType(
                        TrackSelectionOverride(group.mediaTrackGroup, 0),
                    )
                } else {
                    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                }
                player.trackSelectionParameters = builder.build()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playError = error.message
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && fullscreenState.value) {
                    fullscreen = false
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    // 启动时若上次用的是 SMB，自动建连
    LaunchedEffect(Unit) {
        if (store.sourceKind == "smb" && store.config.host.isNotBlank() && smbContext == null) {
            connecting = true
            runCatching {
                withContext(Dispatchers.IO) { SmbRepository.newContext(store.config) }
            }.onSuccess { smbContext = it }
                .onFailure { browseError = describeError(it) }
            connecting = false
        }
    }

    // 按当前来源扫描主目录的 songs/covers
    LaunchedEffect(sourceKind, smbContext, treeUri, config.rootUrl, rescanTick) {
        if (sourceKind.isEmpty()) {
            songs = emptyList()
            return@LaunchedEffect
        }
        // SMB 已选来源但尚未连接 / 尚未选主目录时，不发起扫描，只给提示
        if (sourceKind == "smb" && smbContext == null) {
            loading = false
            return@LaunchedEffect
        }
        if (sourceKind == "smb" && config.rootUrl.isBlank() && config.share.isBlank()) {
            songs = emptyList()
            browseError = "请到「个人设置」点「连接并选择主目录」"
            return@LaunchedEffect
        }

        // 缓存 key：来源或目录变了就失效
        val cacheKey = if (sourceKind == "smb") {
            "smb:${config.rootUrl.ifBlank { "smb://${config.host}/${config.share}" }}"
        } else {
            "$sourceKind:$treeUri"
        }

        // 命中缓存直接加载，不再遍历目录（省时省流量）；rescanTick 变化才强制重扫
        if (rescanTick == 0) {
            store.loadCachedLibrary(cacheKey)?.let {
                songs = it
                browseError = null
                loading = false
                return@LaunchedEffect
            }
        }

        loading = true
        runCatching {
            withContext(Dispatchers.IO) {
                when (sourceKind) {
                    "smb" -> smbContext?.let { Library.scanSmb(config, it) } ?: emptyList()
                    else -> Library.scanTree(context, treeUri)
                }
            }
        }.onSuccess {
            songs = it
            if (it.isEmpty()) {
                browseError = "没有读到歌曲：请选择包含 songs/ 与 covers/ 的主目录"
            } else {
                browseError = null
                // 扫描结果写入缓存，下次启动直接读取
                store.saveLibrary(cacheKey, it)
            }
        }.onFailure {
            browseError = describeError(it)
        }
        loading = false
    }

    // SMB 目录选择器：列当前地址下的子目录
    LaunchedEffect(pickerOpen, pickerUrl, smbContext) {
        val ctx = smbContext
        if (!pickerOpen || ctx == null || pickerUrl.isEmpty()) return@LaunchedEffect
        pickerLoading = true
        pickerError = null
        runCatching {
            withContext(Dispatchers.IO) {
                SmbRepository.listDirs(pickerUrl, ctx) to SmbRepository.hasSongs(pickerUrl, ctx)
            }
        }.onSuccess { (dirs, has) ->
            pickerDirs = dirs
            pickerHasSongs = has
        }.onFailure {
            pickerDirs = emptyList()
            pickerError = describeError(it)
        }
        pickerLoading = false
    }

    // 拼音索引（累积补算，只算新增的歌）
    LaunchedEffect(songs, favorites, history) {
        val all = (songs + favorites + history.map { it.song }).distinctBy { it.songUrl }
        val missing = all.filter { it.songUrl !in pinyinMap }
        if (missing.isNotEmpty()) {
            val computed = withContext(Dispatchers.Default) {
                missing.associate { it.songUrl to PinyinIndex.build(it.title) }
            }
            pinyinMap = pinyinMap + computed
        }
    }

    fun startPlay(list: List<SmbSong>, target: Int) {
        if (target !in list.indices) return
        queue = list
        index = target
        playError = null
        val song = list[target]
        player.setMediaItem(MediaItem.fromUri(song.songUrl))
        player.prepare()
        player.playWhenReady = true
        store.recordPlay(song)
        history = store.history()
    }

    /**
     * 单击歌曲：第一次点击开始播放（小窗）；
     * 再点同一首（图标）直接进入全屏播放。
     */
    fun playFrom(list: List<SmbSong>, song: SmbSong) {
        val cur = current
        if (cur != null && cur.songUrl == song.songUrl) {
            fullscreen = true
            return
        }
        val target = list.indexOfFirst { it.songUrl == song.songUrl }
        startPlay(list, if (target >= 0) target else 0)
    }

    /** 用当前填写的信息建连并打开 SMB 目录选择器 */
    fun openSmbPicker() {
        val host = editHost.trim()
        if (host.isBlank()) {
            editHint = "请先填写服务器地址"
            return
        }
        val cfg = SmbConfig(
            host = host,
            share = editShare.trim().trim('/'),
            user = editUser.trim(),
            password = editPassword,
        )
        connecting = true
        editHint = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { SmbRepository.newContext(cfg) }
            }.onSuccess { ctx ->
                smbContext = ctx
                config = cfg
                store.config = cfg
                pickerDirs = emptyList()
                pickerError = null
                pickerUrl = "smb://$host/"
                pickerOpen = true
            }.onFailure {
                editHint = describeError(it)
            }
            connecting = false
        }
    }

    /** 确认把选择器里的当前目录设为主目录 */
    fun chooseSmbDir() {
        val url = pickerUrl
        val share = url.removePrefix("smb://").trimEnd('/').substringAfter('/', "")
        val cfg = config.copy(rootUrl = url, share = share)
        config = cfg
        store.config = cfg
        sourceKind = "smb"
        store.sourceKind = sourceKind
        pickerOpen = false
        browseError = null
    }

    fun step(delta: Int) {
        if (queue.isEmpty() || index < 0) return
        startPlay(queue, (index + delta + queue.size) % queue.size)
    }

    /** 当前页面可随机的曲库：浏览=全部，收藏=收藏，历史=历史 */
    fun poolFor(s: Section): List<SmbSong> = when (s) {
        Section.Favorites -> favorites
        Section.History -> history.map { it.song }
        else -> songs
    }

    /** 随机十首：每次点击重新抽取，再次点击即换一批 */
    fun rollTen() {
        val pool = poolFor(section)
        if (pool.isEmpty()) return
        randomBatch = pool.shuffled().take(10)
        randomFrom = section
    }

    /** 快进/快退（毫秒），限制在 0..时长 之间 */
    fun seekBy(deltaMs: Long) {
        val dur = player.duration.coerceAtLeast(0L)
        val upper = if (dur > 0) dur else Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, upper)
        player.seekTo(target)
    }

    fun toggleFavorite(song: SmbSong) {
        store.toggleFavorite(song)
        favorites = store.favorites()
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun matches(song: SmbSong): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val entry = pinyinMap[song.songUrl]
        return if (entry != null) {
            PinyinIndex.matches(song.title, q, entry)
        } else {
            song.title.lowercase().contains(q.lowercase())
        }
    }

    fun getField(i: Int): String = when (i) {
        0 -> editHost
        1 -> editShare
        2 -> editUser
        else -> editPassword
    }

    fun setField(i: Int, value: String) {
        when (i) {
            0 -> editHost = value
            1 -> editShare = value
            2 -> editUser = value
            else -> editPassword = value
        }
    }

    val isSettings = section == Section.Settings

    BackHandler(enabled = fullscreen || section != Section.Browse) {
        if (fullscreen) fullscreen = false else section = Section.Browse
    }
    // 目录选择弹层优先响应返回键
    BackHandler(enabled = pickerOpen) { pickerOpen = false }

    Box(Modifier.fillMaxSize()) {
        if (fullscreen && current != null) {
            ImmersivePlayer(
                player = player,
                song = current,
                position = position,
                duration = duration,
                isPlaying = isPlaying,
                favorite = favorites.any { it.songUrl == current.songUrl },
                onTogglePlay = { togglePlay() },
                onSeekBack = { seekBy(-10_000) },
                onSeekForward = { seekBy(10_000) },
                onPrev = { step(-1) },
                onNext = { step(1) },
                onToggleFavorite = { toggleFavorite(current) },
                onExit = { fullscreen = false },
            )
        } else {
            Row(Modifier.fillMaxSize().padding(10.dp)) {
                NavRail(
                    section = section,
                    onSelect = {
                        section = it
                        // 切页时清掉上一次的随机批次
                        randomBatch = emptyList()
                        randomFrom = null
                    },
                    firstFocus = navFocus,
                )

                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp)) {
                    // 上方一行：16:9 播放预览 + 键盘区，高度占 50%
                    Row(Modifier.weight(0.5f).fillMaxWidth()) {
                        PlayPreview(
                            player = player,
                            song = current,
                            onEnterFullscreen = { if (current != null) fullscreen = true },
                            modifier = Modifier.fillMaxHeight().aspectRatio(16f / 9f),
                        )
                        Spacer(Modifier.width(24.dp))
                        KeyboardPanel(
                            title = if (isSettings) "编辑：${FIELD_NAMES[editSelected]}" else "",
                            text = if (isSettings) getField(editSelected) else query,
                            placeholder = if (isSettings) "用下方键盘输入" else "搜索：拼音 / 首字母 / 英文",
                            onChar = { c ->
                                if (isSettings) {
                                    val cur = getField(editSelected)
                                    if (cur.length < 64) setField(editSelected, cur + c)
                                } else {
                                    // 开始输入搜索词即结束随机批次（随机是临时状态）
                                    if (query.isEmpty()) {
                                        randomBatch = emptyList()
                                        randomFrom = null
                                    }
                                    if (query.length < 32) query += c
                                }
                            },
                            onBackspace = {
                                if (isSettings) setField(editSelected, getField(editSelected).dropLast(1))
                                else query = query.dropLast(1)
                            },
                            onClear = {
                                if (isSettings) setField(editSelected, "") else query = ""
                            },
                            rollLabel = if (isSettings) null else "随机十首",
                            onRoll = { rollTen() },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // 下方内容区（与上方各占 50%）
                    Column(Modifier.weight(0.5f).fillMaxWidth()) {
                        if (playError != null) {
                            Txt("播放失败：$playError", color = ErrorRed, size = 10, maxLines = 2)
                            Spacer(Modifier.height(4.dp))
                        }
                        // 随机批次只在「没有搜索词」时占据页面；输入字母即恢复搜索
                        val rolled = if (
                            query.isBlank() &&
                            randomFrom == section &&
                            randomBatch.isNotEmpty()
                        ) {
                            randomBatch
                        } else {
                            null
                        }
                        when (section) {
                            Section.Browse -> {
                                val shown = rolled ?: songs.filter { matches(it) }
                                SongPreviewGrid(
                                    songs = shown,
                                    smbContext = smbContext,
                                    favorites = favorites,
                                    loading = loading,
                                    error = browseError,
                                    onPlay = { song -> playFrom(shown, song) },
                                    onToggleFavorite = { toggleFavorite(it) },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Section.Favorites -> {
                                val shown = rolled ?: favorites.filter { matches(it) }
                                FavoritesList(
                                    favorites = shown,
                                    smbContext = smbContext,
                                    onPlay = { song -> playFrom(shown, song) },
                                    onToggleFavorite = { toggleFavorite(it) },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Section.History -> {
                                val shown = if (rolled != null) {
                                    history.filter { r -> rolled.any { it.songUrl == r.song.songUrl } }
                                } else {
                                    history.filter { matches(it.song) }
                                }
                                HistoryList(
                                    history = shown,
                                    smbContext = smbContext,
                                    onPlay = { song -> playFrom(shown.map { it.song }, song) },
                                    onClear = {
                                        store.clearHistory()
                                        history = store.history()
                                        scope.launch {
                                            delay(80)
                                            runCatching { navFocus.requestFocus() }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Section.Settings -> SettingsPanel(
                                sourceKind = sourceKind,
                                values = List(4) { getField(it) },
                                selected = editSelected,
                                treeUri = treeUri,
                                connecting = connecting,
                                hint = editHint ?: browseError,
                                onSelectField = { editSelected = it },
                                onPickSource = { kind ->
                                    when (kind) {
                                        SourceKind.Smb -> {
                                            sourceKind = "smb"
                                            store.sourceKind = sourceKind
                                            editHint = "填好信息后点「连接并选择主目录」"
                                        }

                                        SourceKind.Usb, SourceKind.Local -> {
                                            pendingTreeKind =
                                                if (kind == SourceKind.Usb) "usb" else "local"
                                            // 少数电视精简系统没有系统文件选择器
                                            runCatching { treeLauncher.launch(null) }
                                                .onFailure {
                                                    editHint = "此设备没有系统文件选择器，无法读取本地/USB"
                                                }
                                        }
                                    }
                                },
                                onOpenSmbPicker = { openSmbPicker() },
                                onRescan = {
                                    store.clearLibraryCache()
                                    rescanTick++
                                },
                                onClearSource = {
                                    sourceKind = ""
                                    store.sourceKind = ""
                                    songs = emptyList()
                                    browseError = null
                                    editHint = "已清除来源，请重新选择"
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // SMB 主目录选择弹层（覆盖在最上层）
        if (pickerOpen) {
            DirPickerDialog(
                url = pickerUrl,
                dirs = pickerDirs,
                hasSongs = pickerHasSongs,
                loading = pickerLoading,
                error = pickerError,
                onEnter = { d -> pickerUrl = d.url },
                onUp = { pickerUrl = smbParent(pickerUrl) },
                onChoose = { chooseSmbDir() },
                onClose = { pickerOpen = false },
            )
        }
    }
}

/** SMB 地址的上一级；已在服务器根时返回自身 */
private fun smbParent(url: String): String {
    val u = url.trimEnd('/')
    val hostEnd = u.indexOf('/', startIndex = 6)
    if (hostEnd < 0) return "$u/"
    val lastSlash = u.lastIndexOf('/')
    return if (lastSlash <= hostEnd) u.substring(0, hostEnd + 1) else u.substring(0, lastSlash)
}

/** 主目录选择弹层：进入子目录 / 返回上级 / 确认当前目录 */
@Composable
private fun DirPickerDialog(
    url: String,
    dirs: List<DirEntry>,
    hasSongs: Boolean,
    loading: Boolean,
    error: String?,
    onEnter: (DirEntry) -> Unit,
    onUp: () -> Unit,
    onChoose: () -> Unit,
    onClose: () -> Unit,
) {
    val confirmFocus = remember { FocusRequester() }
    // 打开时焦点直接落在「确认」上，遥控器定位更准
    LaunchedEffect(Unit) {
        runCatching { confirmFocus.requestFocus() }
    }

    // 用独立窗口的 Dialog：遥控器焦点不会跑到弹层外的主界面
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.62f)
                .fillMaxHeight(0.82f)
                .clip(RoundedCornerShape(14.dp))
                .background(BgPanel)
                .border(1.dp, NeonCyan, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("选择播放主目录", size = 14, weight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Txt(if (hasSongs) "此目录可用" else "需包含 songs/ 文件夹", color = if (hasSongs) NeonGreen else TextDim, size = 9)
            }
            Spacer(Modifier.height(4.dp))
            Txt(url, color = TextDim, size = 9, maxLines = 1)
            Spacer(Modifier.height(8.dp))

            Box(Modifier.weight(1f)) {
                when {
                    loading -> Txt("读取中…", color = TextDim, size = 12)
                    error != null -> Txt(error, color = ErrorRed, size = 12, maxLines = 3)
                    dirs.isEmpty() -> Txt("没有子目录，可点下方「确认使用此目录」", color = TextDim, size = 11)
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(dirs, key = { it.url }) { d ->
                            FocusCard(
                                onClick = { onEnter(d) },
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                shape = RoundedCornerShape(8.dp),
                                padding = PaddingValues(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Txt("📁 ${d.name}", size = 12)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            // 底部固定操作条：上一级 / 取消 / 确认
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallButton("上一级", onClick = onUp)
                Spacer(Modifier.weight(1f))
                SmallButton("取消", onClick = onClose)
                SmallButton(
                    "确认使用此目录",
                    onClick = onChoose,
                    active = hasSongs,
                    focusRequester = confirmFocus,
                )
            }
            if (!hasSongs) {
                Spacer(Modifier.height(4.dp))
                Txt("当前目录没有 songs/，请进入正确的目录后再确认", color = TextDim, size = 9)
            }
        }
    }
}


@Composable
private fun NavRail(section: Section, onSelect: (Section) -> Unit, firstFocus: FocusRequester) {
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Column(
        modifier = Modifier.width(60.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Txt(
            "舞曲派对",
            size = 12,
            weight = FontWeight.Bold,
            color = NeonPink,
            modifier = Modifier.padding(start = 5.dp, top = 2.dp, bottom = 4.dp),
        )

        Section.entries.forEachIndexed { i, item ->
            val selected = item == section
            FocusCard(
                onClick = { onSelect(item) },
                // 正方形卡片：宽由栏宽决定，高度与宽度一致
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(10.dp),
                baseColor = if (selected) NeonPink else BgPanel,
                focusColor = if (selected) NeonPink else BgPanelHi,
                focusBorder = NeonCyan,
                padding = PaddingValues(0.dp),
                focusRequester = if (i == 0) firstFocus else null,
                contentAlignment = Alignment.Center,
            ) {
                // 竖向排布：图标在上，文字在下
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Image(
                        painter = painterResource(item.icon),
                        contentDescription = null,
                        // 未选中保留图标原彩色，选中时染白以在粉色底上清晰
                        colorFilter = if (selected) ColorFilter.tint(Color.White) else null,
                        modifier = Modifier.size(24.dp),
                    )
                    Txt(
                        item.label,
                        size = 11,
                        weight = FontWeight.Bold,
                        color = if (selected) OnAccent else TextMain,
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Txt(
            "v${BuildConfig.VERSION_NAME}",
            color = TextDim,
            size = 9,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

// ---------------- 上方：16:9 无UI播放预览 ----------------

@Composable
private fun PlayPreview(
    player: ExoPlayer,
    song: SmbSong?,
    onEnterFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusCard(
        onClick = { if (song != null) onEnterFullscreen() },
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        baseColor = Color.Black,
        focusColor = Color.Black,
        focusBorder = NeonCyan,
        padding = PaddingValues(0.dp),
        scaleOnFocus = 1.0f,
        contentAlignment = Alignment.Center,
    ) {
        if (song != null) {
            VideoView(player = player, modifier = Modifier.fillMaxSize())
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF2A0F3E), Color(0xFF0E1B3A), Color(0xFF3A0F2E)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.preview_placeholder),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Txt(
                    "选一首歌开始",
                    color = Color.White,
                    size = 12,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                )
            }
        }
    }
}

/** 统一的视频渲染组件（TextureView，避免黑屏） */
@Composable
private fun VideoView(player: ExoPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.view_player, null) as PlayerView).apply {
                // 电视上字幕字号放大一些，内嵌字幕有则显示、无则不显示
                subtitleView?.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f)
            }
        },
        update = { view -> view.player = player },
        modifier = modifier,
    )
}

// ---------------- 上方：键盘区 ----------------

@Composable
private fun KeyboardPanel(
    title: String,
    text: String,
    placeholder: String,
    onChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    /** 非空时在键盘下方显示随机按钮 */
    rollLabel: String? = null,
    onRoll: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 键盘块在区域内水平、垂直都居中；区域过宽时限制最大宽度，避免按键被拉长
    Column(
        modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        // 键盘块固定 356dp（10 个 32dp 方块 + 9 个 4dp 间距），整体靠左
        Column(Modifier.widthIn(max = 356.dp).fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(BgPanel)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (title.isNotEmpty()) {
                        Txt(title, color = TextDim, size = 9)
                        Spacer(Modifier.width(6.dp))
                    }
                    Txt(
                        if (text.isEmpty()) placeholder else text,
                        color = if (text.isEmpty()) TextDim else NeonCyan,
                        size = 11,
                        weight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(2.dp))
                    Box(Modifier.width(2.dp).height(12.dp).background(NeonPink))
                }
            }
            Spacer(Modifier.height(4.dp))
            TvKeyboard(
                onChar = onChar,
                onBackspace = onBackspace,
                onClear = onClear,
            )

            if (rollLabel != null) {
                Spacer(Modifier.height(5.dp))
                FocusCard(
                    onClick = onRoll,
                    modifier = Modifier.fillMaxWidth().height(32.dp),
                    shape = RoundedCornerShape(10.dp),
                    baseColor = NeonPink,
                    focusColor = NeonPink,
                    focusBorder = NeonCyan,
                    padding = PaddingValues(0.dp),
                    scaleOnFocus = 1.02f,
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_shuffle),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(OnAccent),
                            modifier = Modifier.size(18.dp),
                        )
                        Txt(rollLabel, color = OnAccent, size = 13, weight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ---------------- 下方：歌曲预览网格 ----------------

@Composable
private fun SongPreviewGrid(
    songs: List<SmbSong>,
    smbContext: CIFSContext?,
    favorites: List<SmbSong>,
    loading: Boolean,
    error: String?,
    onPlay: (SmbSong) -> Unit,
    onToggleFavorite: (SmbSong) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("歌曲（${songs.size}）", size = 12, weight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Txt("OK 播放 · 长按 OK 收藏", color = TextDim, size = 9)
        }
        Spacer(Modifier.height(6.dp))
        if (songs.isEmpty()) {
            EmptyHint(
                when {
                    loading -> "读取中…"
                    error != null -> error
                    else -> "没有匹配的歌曲"
                },
                Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(songs, key = { it.songUrl }) { song ->
                    SongCard(
                        song = song,
                        smbContext = smbContext,
                        isFavorite = favorites.any { it.songUrl == song.songUrl },
                        onPlay = { onPlay(song) },
                        onToggleFavorite = { onToggleFavorite(song) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SongCard(
    song: SmbSong,
    smbContext: CIFSContext?,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    FocusCard(
        onClick = onPlay,
        onLongClick = onToggleFavorite,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        padding = PaddingValues(4.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                CoverThumb(
                    url = song.coverUrl,
                    smbContext = smbContext,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    shape = RoundedCornerShape(6.dp),
                )
                Spacer(Modifier.height(3.dp))
                Txt(song.title, size = 11)
            }
            if (isFavorite) {
                Txt(
                    "★",
                    color = NeonYellow,
                    size = 13,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                )
            }
        }
    }
}

// ---------------- 下方：收藏列表 ----------------

@Composable
private fun FavoritesList(
    favorites: List<SmbSong>,
    smbContext: CIFSContext?,
    onPlay: (SmbSong) -> Unit,
    onToggleFavorite: (SmbSong) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("收藏（${favorites.size}）", size = 12, weight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Txt("OK 播放 · 长按 OK 取消收藏", color = TextDim, size = 9)
        }
        Spacer(Modifier.height(6.dp))
        if (favorites.isEmpty()) {
            EmptyHint("还没有收藏，在歌曲卡片上长按 OK 即可收藏")
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(favorites, key = { it.songUrl }) { song ->
                    SongRow(
                        song = song,
                        smbContext = smbContext,
                        onClick = { onPlay(song) },
                        onLongClick = { onToggleFavorite(song) },
                    )
                }
            }
        }
    }
}

// ---------------- 下方：历史列表 ----------------

@Composable
private fun HistoryList(
    history: List<PlayRecord>,
    smbContext: CIFSContext?,
    onPlay: (SmbSong) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("历史（${history.size}）", size = 12, weight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (history.isNotEmpty()) {
                SmallButton("清空历史", onClick = onClear)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (history.isEmpty()) {
            EmptyHint("还没有播放记录")
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(history, key = { it.song.songUrl }) { record ->
                    SongRow(
                        song = record.song,
                        smbContext = smbContext,
                        subtitle = formatPlayedAt(record.playedAt),
                        onClick = { onPlay(record.song) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SongRow(
    song: SmbSong,
    smbContext: CIFSContext?,
    subtitle: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().height(46.dp),
        shape = RoundedCornerShape(10.dp),
        padding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverThumb(
                url = song.coverUrl,
                smbContext = smbContext,
                modifier = Modifier.width(66.dp).height(37.dp),
                shape = RoundedCornerShape(5.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Txt(song.title, size = 11, weight = FontWeight.Bold)
                if (subtitle != null) {
                    Txt(subtitle, color = TextDim, size = 9)
                }
            }
        }
    }
}

// ---------------- 下方：个人设置（来源选择 + 配置） ----------------

@Composable
private fun SettingsPanel(
    sourceKind: String,
    values: List<String>,
    selected: Int,
    treeUri: String,
    connecting: Boolean,
    hint: String?,
    onSelectField: (Int) -> Unit,
    onPickSource: (SourceKind) -> Unit,
    onOpenSmbPicker: () -> Unit,
    onRescan: () -> Unit,
    onClearSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val treeName = remember(treeUri) { Library.treeName(context, treeUri) }

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("个人设置", size = 12, weight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Txt("选择歌曲来源后即可使用完整功能", color = TextDim, size = 9)
        }
        Spacer(Modifier.height(6.dp))

        // 三种来源
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SourceKind.entries.forEach { kind ->
                val active = sourceKind == kind.name.lowercase()
                SmallButton(kind.label, onClick = { onPickSource(kind) }, active = active)
            }
        }
        Spacer(Modifier.height(8.dp))

        when (sourceKind) {
            "smb" -> {
                FIELD_NAMES.forEachIndexed { i, name ->
                    val isSelected = selected == i
                    FocusCard(
                        onClick = { onSelectField(i) },
                        modifier = Modifier.fillMaxWidth().height(31.dp),
                        shape = RoundedCornerShape(8.dp),
                        baseColor = if (isSelected) BgPanelHi else BgPanel,
                        focusColor = BgPanelHi,
                        focusBorder = if (isSelected) NeonCyan else NeonPink,
                        padding = PaddingValues(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Txt(name, color = TextDim, size = 10, modifier = Modifier.width(78.dp))
                            Txt(
                                values[i].ifEmpty { "未填写" },
                                color = if (values[i].isEmpty()) TextDim else TextMain,
                                size = 12,
                                weight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.weight(1f))
                            if (isSelected) Txt("编辑中", color = NeonCyan, size = 9)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton(
                        if (connecting) "连接中…" else "连接并选择主目录",
                        onClick = onOpenSmbPicker,
                        active = true,
                    )
                    SmallButton("重新扫描曲库", onClick = onRescan)
                    SmallButton("清除来源", onClick = onClearSource)
                }
            }

            "usb", "local" -> {
                FocusCard(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    shape = RoundedCornerShape(8.dp),
                    padding = PaddingValues(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt("主目录", color = TextDim, size = 10, modifier = Modifier.width(60.dp))
                        Txt(treeName, size = 12, weight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton(
                        "重新选择目录",
                        onClick = {
                            onPickSource(
                                if (sourceKind == "usb") SourceKind.Usb else SourceKind.Local,
                            )
                        },
                        active = true,
                    )
                    SmallButton("重新扫描曲库", onClick = onRescan)
                    SmallButton("清除来源", onClick = onClearSource)
                }
            }

            else -> {
                Txt(
                    "还没有选择歌曲来源：点上方按钮选择 SMB / 移动存储 / 本机",
                    color = TextDim,
                    size = 11,
                    maxLines = 2,
                )
            }
        }

        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Txt(hint, color = ErrorRed, size = 9, maxLines = 2)
        }
    }
}

// ---------------- 全屏主播放界面（默认无UI，按下键出控制条） ----------------

@Composable
private fun ImmersivePlayer(
    player: ExoPlayer,
    song: SmbSong,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    favorite: Boolean,
    onTogglePlay: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExit: () -> Unit,
) {
    var showControls by remember { mutableStateOf(false) }
    val hiddenFocus = remember { FocusRequester() }
    val controlsFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { hiddenFocus.requestFocus() } }
    LaunchedEffect(showControls) {
        if (showControls) runCatching { controlsFocus.requestFocus() }
        else runCatching { hiddenFocus.requestFocus() }
    }

    // 控制条显示时，返回键先收起控制条（而不是退出全屏）
    BackHandler(enabled = showControls) { showControls = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VideoView(player = player, modifier = Modifier.fillMaxSize())

        if (!showControls) {
            // 无UI态：透明捕获层接管按键（OK暂停、左右切歌、下键出控制条）
            Box(
                Modifier
                    .fillMaxSize()
                    .focusRequester(hiddenFocus)
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                        when (event.key) {
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                onTogglePlay(); true
                            }
                            Key.DirectionLeft -> {
                                onSeekBack(); true
                            }
                            Key.DirectionRight -> {
                                onSeekForward(); true
                            }
                            Key.DirectionDown -> {
                                showControls = true; true
                            }
                            else -> false
                        }
                    }
                    .focusable(),
            )
        } else {
            // 控制条：底部浮层
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                    .onKeyEvent { event ->
                        // 在控制条上按上键：收起控制条
                        if (event.type == KeyEventType.KeyUp && event.key == Key.DirectionUp) {
                            showControls = false
                            true
                        } else {
                            false
                        }
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(song.title, size = 18, weight = FontWeight.Bold)
                        Txt(
                            "${formatTime(position)} / ${formatTime(duration)}",
                            color = TextDim,
                            size = 11,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlButton(
                            if (isPlaying) "暂停" else "播放",
                            onTogglePlay,
                            focusRequester = controlsFocus,
                        )
                        ControlButton("上一首", onPrev)
                        ControlButton("下一首", onNext)
                        ControlButton(
                            if (favorite) "已收藏" else "收藏",
                            onToggleFavorite,
                            active = favorite,
                        )
                        ControlButton("退出全屏", onExit)
                    }
                }
                Spacer(Modifier.height(8.dp))
                ProgressBar(if (duration > 0) position.toFloat() / duration else 0f)
                Spacer(Modifier.height(4.dp))
                Txt("按上键或返回收起控制条", color = TextDim, size = 9)
            }
        }
    }
}
