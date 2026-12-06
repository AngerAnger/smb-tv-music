package com.smbmusic.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.smbmusic.tv.R
import com.smbmusic.tv.data.CoverCache
import jcifs.CIFSContext
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- 主题色 ----------------

val BgDeep = Color(0xFF0A0612)
val BgPanel = Color(0xFF171024)
val BgPanelHi = Color(0xFF261A3D)
val BgKey = Color(0xFF221A36)
val NeonPink = Color(0xFFFF2E86)
val NeonCyan = Color(0xFF25D9FF)
val NeonYellow = Color(0xFFFFD93D)
val NeonGreen = Color(0xFF54E9A6)
val TextMain = Color(0xFFF7F3FF)
val TextDim = Color(0xFF9B90B8)
val Stroke = Color(0xFF342A4E)
val ErrorRed = Color(0xFFFF6B6B)
val OnAccent = Color(0xFF14081F)

// ---------------- 文字 ----------------

@Composable
fun Txt(
    text: String,
    color: Color = TextMain,
    size: Int = 16,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size.sp, fontWeight = weight),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column {
        Txt(title, size = 15, weight = FontWeight.Bold)
        if (subtitle != null) {
            Txt(subtitle, color = TextDim, size = 10)
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.empty_state),
                contentDescription = null,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)),
            )
            Txt(text, color = TextDim, size = 14)
        }
    }
}

// ---------------- 焦点卡片（遥控器 D-pad 可操作） ----------------

@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    baseColor: Color = BgPanel,
    focusColor: Color = BgPanelHi,
    focusBorder: Color = NeonPink,
    padding: PaddingValues = PaddingValues(12.dp),
    scaleOnFocus: Float = 1.03f,
    focusRequester: FocusRequester? = null,
    contentAlignment: Alignment = Alignment.CenterStart,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var downTime by remember { mutableStateOf(0L) }
    val requesterModifier =
        if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = if (focused) scaleOnFocus else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused) focusColor else baseColor)
            .border(if (focused) 2.dp else 1.dp, if (focused) focusBorder else Stroke, shape)
            .then(requesterModifier)
            .onKeyEvent { event ->
                val confirm = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter ||
                    event.key == Key.NumPadEnter
                if (!confirm) return@onKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        // 长按时会重复发 KeyDown，只在第一次记录时间
                        if (downTime == 0L) downTime = System.currentTimeMillis()
                        true
                    }
                    KeyEventType.KeyUp -> {
                        val held = System.currentTimeMillis() - downTime
                        downTime = 0L
                        if (onLongClick != null && held >= 600L) onLongClick() else onClick()
                        true
                    }
                    else -> false
                }
            }
            .onFocusChanged { focused = it.hasFocus }
            .focusable()
            .padding(padding),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** 顶部小按钮（播放全部 / 上一级 等） */
@Composable
fun SmallButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(28.dp),
        shape = RoundedCornerShape(14.dp),
        baseColor = if (active) NeonPink else BgPanel,
        focusColor = if (active) NeonPink else BgPanelHi,
        focusBorder = NeonCyan,
        padding = PaddingValues(horizontal = 11.dp),
        scaleOnFocus = 1.06f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, color = if (active) OnAccent else TextMain, size = 11, weight = FontWeight.Bold)
    }
}

/** 播放器底部控制按钮 */
@Composable
fun ControlButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(30.dp),
        shape = RoundedCornerShape(15.dp),
        baseColor = if (active) NeonPink else Color(0xCC1B122B),
        focusColor = if (active) NeonPink else Color(0xFF32224F),
        focusBorder = NeonCyan,
        padding = PaddingValues(horizontal = 11.dp),
        scaleOnFocus = 1.08f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, color = if (active) OnAccent else TextMain, size = 11, weight = FontWeight.Bold)
    }
}

// ---------------- 进度条 ----------------

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0x55FFFFFF)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(f)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(listOf(NeonPink, NeonCyan)),
                ),
        )
    }
}

// ---------------- 封面缩略图 ----------------

@Composable
fun CoverThumb(
    url: String?,
    smbContext: CIFSContext?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val appContext = LocalContext.current
    var bitmap by remember(url) { mutableStateOf(CoverCache.peek(url)) }
    LaunchedEffect(url) {
        if (url != null && bitmap == null) {
            bitmap = CoverCache.load(url, appContext, smbContext)
        }
    }
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF332356), Color(0xFF151026)))),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.note_1),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.55f).alpha(0.85f),
            )
        }
    }
}

// ---------------- 屏幕键盘（英文） ----------------

private val KEY_ROWS = listOf(
    listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J"),
    listOf("K", "L", "M", "N", "O", "P", "Q", "R", "S", "T"),
    listOf("U", "V", "W", "X", "Y", "Z", "0", "1", "2", "3"),
    listOf("4", "5", "6", "7", "8", "9", ".", "-", "_", "@"),
)

@Composable
fun TvKeyboard(
    onChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KEY_ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { label ->
                    KeyCap(label, Modifier.size(32.dp), onClick = { onChar(label) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCap("/", Modifier.size(32.dp), onClick = { onChar("/") })
            KeyCap("空格", Modifier.size(32.dp), onClick = { onChar(" ") })
            KeyCap("退格", Modifier.size(32.dp), onClick = onBackspace)
            KeyCap("清空", Modifier.size(32.dp), onClick = onClear)
        }
    }
}

/** 单个按键：统一 32×32 方块，由调用方传入尺寸 */
@Composable
private fun RowScope.KeyCap(label: String, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        baseColor = BgKey,
        focusColor = NeonPink,
        focusBorder = NeonCyan,
        padding = PaddingValues(0.dp),
        scaleOnFocus = 1.08f,
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, color = TextMain, size = 11, weight = FontWeight.Bold)
    }
}

// ---------------- 舞曲派对氛围背景 ----------------

/** 全局背景：深紫对角渐变 + 霓虹光斑 + 舞者剪影水印，内容覆盖在最上层 */
@Composable
fun PartyBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.background(BgDeep)) {
        Image(
            painter = painterResource(R.drawable.bg_main),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.55f),
        )
        // 压暗一层，保证前景内容可读
        Box(Modifier.fillMaxSize().background(BgDeep.copy(alpha = 0.35f)))
        content()
    }
}

// ---------------- 工具函数 ----------------

/** 把 jcifs 的英文异常翻成电视上能看懂的提示 */
fun describeError(t: Throwable): String = when {
    t is SmbAuthException -> "账号或密码错误"
    t is SmbException && t.message?.contains("Failed to connect", ignoreCase = true) == true ->
        "无法连接服务器，请检查 IP、网络与共享是否开启"
    t is java.net.UnknownHostException -> "找不到服务器地址"
    else -> t.message ?: t.toString()
}

/** 00:00 形式的时间 */
fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val seconds = ms / 1000
    return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
}

/** 播放时间戳 → 今天 21:30 / 昨天 21:30 / 12-01 20:15 */
fun formatPlayedAt(timestamp: Long): String {
    if (timestamp <= 0) return ""
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
    return when {
        sameDay(today, target) -> "今天 $clock"
        else -> {
            val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            if (sameDay(yesterday, target)) {
                "昨天 $clock"
            } else {
                SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
            }
        }
    }
}
