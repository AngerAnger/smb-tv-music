# 舞曲派对 · SMB TV Music

面向 Android TV / 电视盒子的 MV 曲库播放器。从 NAS（SMB 共享）、U 盘或本机存储读取 `songs/` 下的 mp4，配合 `covers/` 封面，用遥控器就能在大屏上浏览、搜索和播放。

- 平台：Android 6.0+（API 23），横屏电视 / 盒子
- 当前版本：**0.6.2**（versionCode 26）

## 功能

- 三种曲库来源：SMB 网络共享 / 移动存储（U 盘）/ 本机存储，设置页一键切换
- SMB 目录浏览：填好服务器与账号后逐级进入目录，选定主目录后自动扫描
- 曲库缓存：扫描结果保存到本地，下次启动直接秒开；换目录或手动重扫才重新遍历
- 播放：ExoPlayer 播放 mp4，16:9 小窗预览，点画面即全屏，播放结束自动退出全屏
- 字幕：mp4 内嵌字幕自动显示，无字幕时不显示
- 搜索：歌名中英文匹配，支持拼音全拼与首字母
- 收藏、播放历史、随机十首（临时批次，重新输入搜索即恢复）
- 遥控器友好：整屏焦点导航、屏内虚拟键盘、目录选择器默认聚焦「确认」
- 崩溃兜底：异常时进入独立崩溃页展示信息，不直接闪退到桌面

## 曲库目录约定

只读取「主目录」下的 `songs/` 与 `covers/`：

```
主目录/
├── songs/
│   ├── 起风了.mp4
│   └── ...
└── covers/
    ├── 起风了.jpg
    └── ...
```

- 歌曲仅识别 `.mp4`，实际能否播放取决于设备硬解能力
- 封面按**同名**匹配（忽略扩展名大小写），缺封面时显示占位图
- `songs/`、`covers/` 之外的目录，以及 `@eaDir` 等隐藏目录会被忽略

## 构建

环境：JDK 17、Android SDK（compileSdk 35）、Gradle 8.9（wrapper 已内置）

```bash
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/SMBTvMusic-v0.6.2-debug.apk`

版本号只需改 [app/build.gradle.kts](app/build.gradle.kts) 顶部的 `appVersionName` / `appVersionCode`，APK 文件名与安装包版本会自动同步。

安装：电视无法开启开发者模式时，把 APK 拷到 U 盘，用系统文件管理器安装；「个人设置」页会显示当前版本号。

## 使用

1. 首次启动直接进入「歌曲浏览」，无需登录。
2. 进入「个人设置」选择来源：
   - **SMB**：填写服务器地址、共享名称（选填）、用户名、密码 → 浏览并选定主目录 → 确认使用
   - **移动存储 / 本机**：调用系统目录选择器，选中包含 `songs/` 的主目录
3. 扫描完成后回到「歌曲浏览」：点歌开始小窗预览，再点同一首进入全屏。
4. NAS 内容有变化时用「重新扫描曲库」；「清除来源」会清空凭据与曲库缓存。

## 技术栈

| 用途 | 选型 |
| --- | --- |
| UI | Jetpack Compose for TV（`androidx.tv:tv-material`） |
| 播放 | Media3 ExoPlayer 1.4.1 + PlayerView（TextureView） |
| SMB | jcifs-ng 2.1.10，自定义 `SmbDataSource` 接入 ExoPlayer |
| 本机 / U 盘 | Storage Access Framework + documentfile |
| 搜索 | pinyin4j（全拼 / 首字母） |
| 持久化 | SharedPreferences + `filesDir/library_cache.json` |

## 项目结构

```
app/src/main/java/com/smbmusic/tv/
├── MainActivity.kt        # 入口，直接进入主界面
├── CrashActivity.kt       # 崩溃兜底页
├── ui/Shell.kt            # 主界面：导航、浏览、播放器、设置、目录选择器
├── ui/UiKit.kt            # 通用组件：按钮、封面缩略图、虚拟键盘
├── data/Library.kt        # 统一曲库：SMB / SAF 扫描
├── data/Store.kt          # 设置、收藏、历史、曲库缓存
├── data/CoverCache.kt     # 封面加载（smb:// 与 content://）
└── smb/                   # jcifs 封装与 ExoPlayer DataSource
```

## 测试

```bash
./gradlew test
```

单元测试默认跳过真实 NAS 用例。要做真实 NAS 集成测试，先设置环境变量，否则自动跳过：

```bash
NAS_HOST=192.168.x.x NAS_SHARE=share NAS_USER=user NAS_PASSWORD=pass ./gradlew test
```

## 说明与限制

- 所有配置（含 NAS 账号密码）仅保存在本机 SharedPreferences，**未加密**，卸载即清除；请勿在公共设备上使用。
- 曲库为一次性扫描列表，NAS 端增删文件后需手动「重新扫描曲库」。
- 仅针对横屏电视设计，未做手机触屏交互适配。
