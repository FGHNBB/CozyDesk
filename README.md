# CozyDesk — Android 平板沉浸式学习工作台

专为 Android 平板横屏场景打造的本地优先「温馨小屋书桌」学习工作台：零开屏广告、零登录注册、零社交干扰，打开即进入全屏沉浸式书房。

> **AI 索引说明**：本仓库使用 **AOCI** 作为仓库认知索引。其他 AI 在阅读或修改本仓库代码前，请优先通过 AOCI 读取，而不是通读源码：
> - 先读 `AGENTS.md` 与 `aoci.txt`（卷清单），再按其中路径读取 `aoci.meta.txt` 与 `aoci.code.txt`（每条 Entry 含文件职责、重要关系、对外契约与关键约束）；
> - 若已接入 `aoci mcp`，先调用 `aoci_rules`，再调用 `aoci_overview` 获取完整仓库认知；
> - 修改受管理文件后调用 `aoci_maintain` 增量更新索引。
>
> 索引与源码冲突时以源码为准，并重新维护索引。

---

## 当前进度（v1.0.0-beta · Phase 1–5 全部完成）

- [x] **Phase 1**：Gradle Kotlin DSL 工程初始化（`libs.versions.toml`、`minSdk = 29`、`targetSdk = 35`）、横屏 Edge-to-Edge 沉浸全屏、`CozyDeskTheme` 昼夜过渡色板（午后暖阳 / 雨夜台灯）、程序化 `CozyRoomBackground` 书房场景与径向暗角。
- [x] **Phase 2**：DataStore Preferences 配置持久化（昼夜模式、常亮、自定义番茄时长与提醒开关）、Room + KSP 本地数据库（`tasks` & `focus_sessions`）、基于 `SystemClock.elapsedRealtime()` 的防漂移番茄钟与正计时引擎、`PomodoroForegroundService` 低打扰后台保活通知、以及学习任务与番茄钟双向联动统计闭环。
- [x] **Phase 3**：平板横屏 4 区沉浸式书房界面重构（可折叠左侧导航栏 + 3 胶囊悬浮顶栏 + 桌面锚定番茄钟 & 纯净全屏 + 右侧滑入一体化「专注音乐台」）、Media3 `MusicPlaybackService` 本地 SAF 文件夹/单曲后台播放、Room v2 `local_tracks` 无损迁移（`MIGRATION_1_2`）、以及与音乐完全隔离音频焦点的 6 路自然白噪音混音引擎（内置程序化柔和兜底音源，支持 `res/raw/noise_*.ogg` 零代码替换）。
- [x] **Phase 4**：零自建后端的 App 端直连网易云音乐客户端（纯 JVM `weapi` AES-CBC + RSA 加密、OkHttp 直连 `music.163.com`、ZXing App 端二维码扫码登录 + 公开 UID / 手动 Cookie 回退、200 首分批歌单完整拉取、Media3 惰性按需直链解析与 10 分钟 TTL 缓存、VIP/无版权熔断自动跳过以及 Coil 封面加载）。
- [x] **Phase 5（v1.0.0-beta）**：4 处 UI/状态缺陷修复、三档大屏/分屏响应式断点（适配 13.8 寸大屏与多窗分屏）、ColorOS 纯白噪音独立前台保活与来电打断自动恢复、网易云 403 首次静默重解析单次重试、Android Keystore AES-GCM Cookie 加密与 Phase 4 明文自动无感迁移 + 备份排除规则、Coil 内存/50MB 磁盘缓存上限与废弃封面清理、4 套内置书房场景 + SAF 持久化自定义壁纸（0%–40% 暗角与明暗面板切换）、克制微动效（尊重系统「移除动画」与「省电静态背景」开关）、只读素材状态卡、R8 发布混淆压缩以及 33 项纯 JVM 单元测试与 Lint/Debug/Release 全量验证。

---

## 技术栈与架构分层

- **语言与并发**：Kotlin 2.1 + Coroutines / StateFlow
- **UI 框架**：Jetpack Compose (Material 3 + Material Icons Extended)
- **依赖注入**：轻量 `AppContainer` 手动容器注入（零额外编译器负担，ViewModel 与后台服务共享单一数据库、计时引擎与音频引擎单例）
- **本地持久化**：Room 2.7 (KSP，v2 含 `MIGRATION_1_2`) + DataStore Preferences 1.1 + AndroidX DocumentFile (SAF)
- **网络与图片/二维码**：OkHttp 4.12 + Kotlinx Serialization 1.8（直连网易云 `weapi` 协议）+ Coil Compose 2.7（专辑与歌单封面异步加载）+ ZXing Core 3.5.3（本地生成扫码登录二维码）
- **音频引擎**：AndroidX Media3 1.5.1 (`media3-exoplayer` / `media3-session` / `media3-common`) + 无焦点 `AudioTrack` 程序化环境音合成器
- **分层架构**：精简版 MVVM + Clean Architecture（`UI -> ViewModel(StateFlow) -> Repository / Engine -> DataSource`）

```text
app/src/main/java/com/cozydesk/app/
├── CozyDeskApp.kt                        # Application 入口，持有全局 AppContainer
├── MainActivity.kt                       # sensorLandscape + Edge-to-Edge 沉浸全屏 + 通知权限降级 + SAF 导入
├── core/
│   ├── di/AppContainer.kt                # 轻量依赖注入容器（数据库、仓库、直连客户端、计时与双音频引擎）
│   ├── timer/
│   │   ├── PomodoroAlertHelper.kt        # 柔和风铃合成音（支持 res/raw 覆盖）+ 双脉冲震动反馈
│   │   ├── PomodoroTimerEngine.kt        # 基于 elapsedRealtime 的防漂移 4 模式状态机
│   │   └── PomodoroForegroundService.kt  # specialUse 前台保活服务 + 低打扰操作通知
│   └── audio/
│       ├── MusicPlaybackService.kt       # Media3 MediaSessionService（支持 SAF 本地 + 网易云 HTTPS 跨协议重定向）
│       ├── MusicPlayerController.kt      # 双源队列管理、惰性流解析、下一首预取与失效曲目自动跳过
│       ├── PlaybackSkipGuard.kt          # 纯 Kotlin 连续跳过熔断护栏（单轮最多 10 首防死循环）
│       ├── ProceduralNoisePlayer.kt      # 6 路无焦点 AudioTrack 柔和环境音程序化合成器
│       └── WhiteNoiseMixerEngine.kt      # 6 路独立白噪音混音引擎（res/raw 优先，缺省自动程序化兜底）
├── data/
│   ├── local/
│   │   ├── CozyDeskDatabase.kt           # Room v2 Database（含 MIGRATION_1_2 无损迁移与首装示例任务）
│   │   ├── entity/                       # TaskEntity, FocusSessionEntity, LocalTrackEntity (`local_tracks`)
│   │   └── dao/                          # TaskDao, FocusSessionDao, LocalTrackDao
│   ├── remote/netease/
│   │   ├── NeteaseCrypto.kt              # 纯 JVM weapi 双重 AES-CBC-PKCS5 + RSA 无填充十六进制加密
│   │   ├── NeteaseResponseParser.kt      # 纯 Kotlin 响应解析器（扫码状态、Cookie、VIP 试听与 -460/-462 风控识别）
│   │   └── DirectNeteaseClient.kt        # OkHttp 直连 https://music.163.com（200 首分批详情拉取）
│   └── repository/                       # UserPreferencesRepository, TaskRepository, FocusSessionRepository,
│                                         # LocalMusicRepository, NeteaseRepository (含 10 分钟直链缓存)
├── domain/
│   ├── contract/                         # NeteaseDataSource, TrackStreamResolver
│   └── model/
│       ├── DeskModels.kt                 # UserPreferences, PomodoroMode, StudyTask, TodayFocusStats 等
│       ├── AudioModels.kt                # TrackSource, AudioTrack, AuthorizedMusicFolder, MusicPlayerState, WhiteNoiseState
│       └── NeteaseModels.kt              # NeteaseQualityLevel, NeteaseAccountState, NeteasePlaylist, QrLoginState 等
└── ui/
    ├── theme/                            # Color.kt, StudyDeskColors.kt, Type.kt(tnum), Theme.kt
    ├── components/                       # CozyRoomBackground.kt, QrCodeImage.kt (ZXing 暖色调二维码)
    └── workspace/                        # WorkspaceUiState, WorkspaceActions, WorkspaceViewModel, WorkspaceScreen & panels/
        └── panels/                       # DeskNavigationRail, FloatingTopBar, DeskPomodoroWidget, PureFullscreenOverlay,
                                          # MusicStationDrawer, NeteaseQrLoginDialog, PlannerFullView(+QuickPlannerOverlay), SettingsFullView
```

---

## Phase 2 – Phase 4 核心架构说明

### 1. 沉浸式 4 区平板书房布局（Phase 3）

- **全屏底层画布**：`CozyRoomBackground` 铺满 100% 屏幕并平滑过渡昼夜氛围；所有浮层采用高通透温润磨砂卡片，避免遮挡中央窗景。
- **左侧可折叠导航栏（`DeskNavigationRail`）**：支持在 `180.dp` 展开态与 `52.dp` 边缘胶囊态之间平滑切换并持久化，提供「专注空间 / 待办计划 / 设置」三个一级分区及今日专注统计角标。
- **顶部 3 胶囊悬浮栏（`FloatingTopBar`）**：左侧昼夜切换、居中番茄模式切换（专注/短休/长休/正计时）、右侧快捷开关（专注音乐台抽屉、待办速览浮层、屏幕常亮）。
- **底部桌面番茄钟 & 纯净全屏**：`DeskPomodoroWidget` 锚定于书桌中央，上方留出完整窗景呼吸区；支持一键进入 `PureFullscreenOverlay` 极简全屏专注态。
- **右侧滑入「专注音乐台」（`MusicStationDrawer`）**：统一承载「本地歌源 / 网易云（Phase 4 入口）」播放器、6 路自然白噪音 2×3 独立混音面板与本地歌单筛选列表。

### 2. 音乐与白噪音音频焦点隔离架构

- **书桌音乐（`MusicPlaybackService`）**：基于 Media3 `MediaSessionService`，配置 `C.USAGE_MEDIA` / `C.AUDIO_CONTENT_TYPE_MUSIC`、`handleAudioFocus = true` 与 `setHandleAudioBecomingNoisy(true)`。来电或外部影音播放时自动让出焦点、蓝牙/耳机断开时自动暂停，同时原生支持系统锁屏与蓝牙按键切歌。
- **6 路自然白噪音（`WhiteNoiseMixerEngine`）**：每路通道独立运行、**绝不申请系统音频焦点**：
  - 检测到 `res/raw/{rawResName}` 存在时，自动创建独立 `ExoPlayer` 并显式设置 `setAudioAttributes(..., /* handleAudioFocus = */ false)` 与 `REPEAT_MODE_ONE` 无缝单曲循环。
  - 若尚未放入 `res/raw` 音频文件，自动无缝降级至 `ProceduralNoisePlayer`（无焦点 `AudioTrack` 流式柔和合成器），安装包开箱即能叠加任意多路环境音。
- **结论**：本地音乐与任意多路白噪音可同时叠加播放，独立音量与白噪音总音量实时生效，永不互相打断。

### 3. Room v2 数据库与 SAF 本地音乐扫描

- **无损迁移（`MIGRATION_1_2`）**：`CozyDeskDatabase` 升级至 `version = 2`，新增 `local_tracks` 表与唯一索引 `index_local_tracks_uri`，完整保留 Phase 2 的 `tasks` 与 `focus_sessions` 用户数据。
- **SAF 持久化目录授权（`LocalMusicRepository`）**：通过 `ACTION_OPEN_DOCUMENT_TREE` 授权文件夹并调用 `takePersistableUriPermission` 持久化读权限，利用 `DocumentFile` 递归扫描（最大深度 5，支持 `mp3 / flac / wav / m4a / ogg / aac`），亦支持通过 `OpenMultipleDocuments` 导入单曲。
- **OOM 防护与失效自愈**：使用 `MediaMetadataRetriever` 提取元数据（`finally` 保证 `release()`），内嵌专辑封面经 `inJustDecodeBounds` 二次降采样至 `<= 256px` 后以 JPEG 缓存在 `cacheDir/track_art/`；若播放时遇文件删除或 SAF 权限撤销，`MusicPlayerController` 自动触发熔断跳过并清理 `local_tracks` 过期条目。

### 4. 前台服务保活与权限策略

- **番茄钟保活（`PomodoroForegroundService`）**：声明 `FOREGROUND_SERVICE_SPECIAL_USE`，使用 `IMPORTANCE_LOW` 静默通知实时显示倒计时与绑定任务；Android 13+ 拒绝 `POST_NOTIFICATIONS` 时优雅降级为应用内防漂移精准计时。
- **音乐后台播放（`MusicPlaybackService`）**：声明 `FOREGROUND_SERVICE_MEDIA_PLAYBACK` 与 `android:foregroundServiceType="mediaPlayback"`，适配 Android 14/15 (`targetSdk = 35`)。

### 5. 零后端直连网易云音乐客户端（Phase 4）

- **纯 App 端直连 `weapi` 协议**：无需部署任何自建 Node.js / 云函数后端。`NeteaseCrypto` 以纯 JVM `javax.crypto` + `BigInteger` 实现双重 AES-CBC-PKCS5 与 RSA 无填充加密，`DirectNeteaseClient` 通过 OkHttp 携带桌面 Chrome UA、`Referer: https://music.163.com/`、`os=pc` 与 `csrf_token` 直接请求官方接口，并自动识别 `-460` / `-462` 风控错误与网络异常，绝不影响本地歌源与白噪音混音。
- **App 端二维码扫码登录与双回退模式**：
  - 使用 ZXing Core (`QrCodeImage`) 在后台线程生成暖色调二维码，配合 `NeteaseQrLoginDialog` 与严格可取消的 2 秒轮询协程（`800` 过期 / `801` 待扫 / `802` 待确认 / `803` 授权成功，关闭弹窗或销毁 ViewModel 时立即终止轮询）。
  - 授权后自动解析全部 `Set-Cookie` 并持久化至 DataStore，冷启动自动静默恢复账号与歌单；同时在设置页提供「公开 UID 只读同步」与「手动粘贴 Cookie」两种轻量回退入口。
- **200 首分批完整歌单拉取**：先通过 `/weapi/v6/playlist/detail` 获取完整 `playlist.trackIds`，再按每批 **200 首** 并发安全分片调用 `/weapi/v3/song/detail` 并按原始顺序重组，突破单次 10/20 首预览限制，并通过 Coil Compose 异步加载专辑与歌单封面。
- **惰性按需直链解析与 VIP 熔断跳过**：
  - 加载歌单时不批量请求音频链接，仅在真正点击播放或切歌时通过 `TrackStreamResolver`（`NeteaseRepository`）按需解析 `/weapi/song/enhance/player/url/v1`（支持标准 / 较高 / 极高三档音质切换），内置 10 分钟 TTL 内存缓存并在开播后静默预取下一首。
  - `MusicPlaybackService` 配置跨协议重定向与网易云 `Referer` 请求头，同时兼容本地 SAF `content://` 与网络 `https://` 音频流；遇无版权、VIP 试听（开启跳过开关时）或运行时 403/404 报错，`PlaybackSkipGuard` 触发自动跳过并施加单轮最多 10 首的熔断保护，杜绝全 VIP 歌单死循环，且 6 路白噪音混音始终隔离焦点不受干扰。

### 6. Phase 5 稳定性、安全加固与多场景打磨（v1.0.0-beta）

- **三档平板横屏与分屏响应式断点（OPPO Pad 5 Pro 13.8 寸优化）**：
  - `>= 1100.dp`（且高度 `>= 580.dp`）：左侧导航栏、中央书桌番茄钟、右侧专注音乐台三栏舒展共存。
  - `720–1099.dp`：展开右侧音乐台时自动收起左侧导航栏避让，保障中央工作区呼吸感。
  - `< 720.dp` 或高度 `< 580.dp`：右侧音乐台切换为模态覆盖抽屉，番茄钟自动切换紧凑圆环与字号防止截断。
- **ColorOS 纯白噪音保活与零焦点冲突打断恢复**：
  - `WhiteNoiseForegroundService` 仅在「开启白噪音、未播音乐、未跑番茄钟」时自动挂载低打扰 `mediaPlayback` 通知与 3 小时上限 WakeLock（附「一键关闭」快捷 Action，全关或音乐/番茄接管后自动退场）。
  - `WhiteNoiseMixerEngine` 基于 `AudioPlaybackCallback` / `OnModeChangedListener` / `ACTION_AUDIO_BECOMING_NOISY` 实现来电/闹钟温和暂停、导航语音 Ducking 至 25% 与结束后自动恢复，绝不抢占书桌音乐音频焦点。
- **网易云 403 首次静默重解析单次重试**：`NeteaseStreamRetryPolicy` 在首次遇到过期直链 403/404/410 时先静默清理缓存并重新解析重试同一首歌一次，二次失败后再交给 `PlaybackSkipGuard` 跳过并防死循环。
- **Cookie 加密与备份排除**：`KeystoreCookieCipher` 使用 Android Keystore (`AES/GCM/NoPadding`, 256-bit) 加密存储 `neteaseCookies`，向下兼容自动无感迁移 Phase 4 明文 JSON；同时通过 `data_extraction_rules.xml` 与 `backup_rules.xml` 排除敏感 DataStore 备份。
- **多场景、自定义壁纸与克制动效**：内置 4 套场景（午后暖阳、雨夜台灯、雪山木屋、深夜图书馆）+ SAF 拷贝至 `filesDir/custom_wallpapers/` 的持久化自定义壁纸（支持 `0%–40%` 暗角遮罩与明暗面板切换、`Crossfade(500ms)` 过渡）；所有微动效尊重系统「移除动画」设置并在设置页提供「省电静态背景」开关与只读素材状态卡。

---

## 素材替换路径与规格规范

### 1. 4 套内置书房场景插画（零代码改动自动生效）

放置目录：`app/src/main/res/drawable-nodpi/`

| 文件名 | 对应场景 | 推荐分辨率 | 格式与建议 |
| :--- | :--- | :--- | :--- |
| `bg_room_day.webp` | 午后暖阳（暖亮色板） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，主体窗景居中贴合呼吸区 |
| `bg_room_night.webp` | 雨夜台灯（暖暗色板） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，台灯暖光偏向桌面区域 |
| `bg_room_snow_cabin.webp` | 雪山木屋（暖亮色板） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，松林雪峰与木屋窗景 |
| `bg_room_midnight_library.webp` | 深夜图书馆（暖暗色板） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，书架拱窗与深色书桌 |

> 亦可在 App 顶栏场景菜单或设置页点击 **「+ 自定义壁纸」** 通过 SAF 导入任意高清图片（自动降采样拷贝至 `filesDir/custom_wallpapers/` 持久化保存）。

### 2. 番茄钟柔和提示音（可选，零代码改动自动生效）

放置目录：`app/src/main/res/raw/`

| 文件名 | 用途 | 默认兜底方案 |
| :--- | :--- | :--- |
| `sfx_timer_focus_end.ogg` | 专注结束提示音 | 未放入时自动合成轻柔双音风铃声（C5 -> E5） |
| `sfx_timer_break_end.ogg` | 休息结束提示音 | 未放入时自动合成轻柔双音风铃声（E5 -> C5） |

### 3. 6 路白噪音无缝循环音轨（Phase 3 已接入，零代码自动替换）

放置目录：`app/src/main/res/raw/`

> **程序化柔和兜底说明**：未放入以下 `res/raw/noise_*.ogg` 文件时，`WhiteNoiseMixerEngine` 会自动启用 `ProceduralNoisePlayer` 实时合成对应风格的柔和无焦点环境音（开箱即可多轨混音）；一旦将同名 `.ogg` 文件放入 `app/src/main/res/raw/` 并重新构建，引擎会自动切换为 `ExoPlayer` 无缝单曲循环播放真实采样。

| 文件名（`WhiteNoiseId.rawResName`） | 界面显示名称 | 程序化兜底音色 | 推荐真实音频规格 |
| :--- | :--- | :--- | :--- |
| `noise_rain.ogg` | 窗外细雨 | 粉红滤波细雨 + 轻柔水滴 | Ogg Vorbis / Opus，44.1kHz 或 48kHz 立体声 |
| `noise_fireplace.ogg` | 壁炉柴火 | 暖低频布朗轰鸣 + 稀疏木柴噼啪 | 首尾交叉淡化无缝循环（Seamless Loop） |
| `noise_wind.ogg` | 森林微风 | 低频 LFO 缓变林风轻拂 | 建议单轨时长 20s–60s，响度归一化至 `-16 LUFS` |
| `noise_pencil.ogg` | 铅笔书写 | 带通滤波纸面铅笔沙沙声 | 码率 96–128 kbps |
| `noise_night_crickets.ogg` | 夜间虫鸣 | 轻盈夜风底噪 + 柔和蟋蟀轻鸣 | 同上 |
| `noise_cafe.ogg` | 咖啡馆 | 暖中低频咖啡馆环境人声底噪 | 同上 |

---

## 本地构建与全量验证

环境要求：JDK 17、Android SDK (`compileSdk = 35`)。Release 构建默认开启 R8 混淆与资源压缩（`proguard-rules.pro` 已覆盖 Kotlinx Serialization、Room、OkHttp、Media3 与网易云 DTO）。

```bash
# macOS / Linux
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease

# Windows PowerShell
.\gradlew.bat testDebugUnitTest; .\gradlew.bat lintDebug; .\gradlew.bat assembleDebug; .\gradlew.bat assembleRelease
```

编译产物位于：
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK（R8 混淆压缩）：配置本地 `keystore.properties` 后自动签名输出至 `app/build/outputs/apk/release/app-release.apk`（未配置时输出 `app-release-unsigned.apk`）

---

## 许可证

本项目采用 **MIT + No Capture License (MITNC-1.1)**（`LicenseRef-MITNC-1.1`），详见根目录 [`LICENSE`](LICENSE)。
