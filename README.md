# CozyDesk — Android 平板沉浸式学习工作台

专为 Android 平板横屏场景打造的本地优先「温馨小屋书桌」学习工作台：零开屏广告、零登录注册、零社交干扰，打开即进入全屏沉浸式书房。

---

## 当前进度（Phase 1 已完成）

- [x] **Phase 1**：Gradle Kotlin DSL 工程初始化（`libs.versions.toml`、`minSdk = 29`、`targetSdk = 35`）、横屏 Edge-to-Edge 沉浸全屏、`CozyDeskTheme` 昼夜过渡色板（午后暖阳 / 雨夜台灯）、程序化 `CozyRoomBackground` 书房场景与 18% 径向暗角、三栏非对称工作台骨架、4 张可折叠/显隐的模块化卡片、极简专注模式与屏幕常亮控制。
- [ ] **Phase 2**：Hilt + Room + DataStore 持久化、完整番茄钟状态机与前台服务保活、任务增删改查及与番茄钟联动计数。
- [ ] **Phase 3**：Media3 (ExoPlayer) 本地 SAF 文件夹音乐播放 + 多音轨白噪音无缝循环混音引擎。
- [ ] **Phase 4**：Retrofit + OkHttp 对接自建 `NeteaseCloudMusicApi`（歌单同步、曲目流播放、无版权自动跳过与断网降级）。
- [ ] **Phase 5**：平板多尺寸适配微调、音频微动效与全场景稳定性测试。

---

## 技术栈与架构分层

- **语言与并发**：Kotlin 2.1 + Coroutines / StateFlow
- **UI 框架**：Jetpack Compose (Material 3 + Material Icons Extended)
- **分层架构**：精简版 MVVM + Clean Architecture（`UI -> ViewModel(StateFlow) -> Repository -> DataSource`）
- **版本目录预留**：`gradle/libs.versions.toml` 已统一声明后续阶段依赖版本（Hilt/KSP、Room、DataStore、Media3、Retrofit、OkHttp、Kotlinx Serialization），Phase 1 按需引入避免冗余编译开销。

```text
app/src/main/java/com/cozydesk/app/
├── CozyDeskApp.kt                   # Application 入口（Phase 2 接入 @HiltAndroidApp）
├── MainActivity.kt                  # sensorLandscape + Edge-to-Edge 沉浸全屏 + FLAG_KEEP_SCREEN_ON
├── core/
│   └── audio/                       # (预留 Phase 3: Media3 与多音轨白噪音混音引擎)
├── data/
│   ├── local/                       # WorkspaceSeedDataSource (Phase 2 升级为 Room + DataStore)
│   ├── remote/                      # (预留 Phase 4: NeteaseCloudMusicApi Retrofit)
│   └── repository/                  # WorkspaceRepository 接口与内存实现
├── domain/
│   └── model/                       # ThemeMode, DeskCardType, CardUiState 及领域模型
└── ui/
    ├── theme/                       # Color.kt, StudyDeskColors.kt, Type.kt(tnum), Theme.kt
    ├── components/                  # CozyRoomBackground.kt, DeskCardContainer.kt, FloatingToolbar.kt
    └── workspace/                   # WorkspaceUiState, WorkspaceViewModel, WorkspaceScreen & cards/
```

---

## 素材替换路径与规格规范

Phase 1 默认使用 Compose `Canvas` 绘制昼夜程序化温馨小屋场景，并内置资源自动探测逻辑。后续放入真实美术插画与白噪音音频时，请严格遵循以下路径与命名规范：

### 1. 昼夜小屋背景插画（零代码改动自动生效）

放置目录：`app/src/main/res/drawable-nodpi/`

| 文件名 | 对应主题 | 推荐分辨率 | 格式与建议 |
| :--- | :--- | :--- | :--- |
| `bg_room_day.webp` | 午后暖阳（Day Mode） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，主体窗景居中以贴合中栏 32% 呼吸区 |
| `bg_room_night.webp` | 雨夜台灯（Night Mode） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，台灯暖光偏向中栏桌面区域 |

> **自动切换机制**：`CozyRoomBackground.kt` 启动时会动态检测 `R.drawable.bg_room_day` / `R.drawable.bg_room_night`。只要按上述文件名放入 `res/drawable-nodpi/` 并重新编译，应用会自动加载位图并保留 18% 边缘柔光暗角；移除文件后自动回退为程序化 Canvas 场景。

### 2. 白噪音无缝循环音轨（Phase 3 接入混音引擎）

放置目录：`app/src/main/res/raw/`

| 文件名 | 界面显示名称 | 推荐音频规格 |
| :--- | :--- | :--- |
| `noise_rain.ogg` | 窗外细雨 | Ogg Vorbis / Opus，44.1kHz 或 48kHz 立体声 |
| `noise_fireplace.ogg` | 壁炉木柴 | 无缝首尾交叉淡化循环（Seamless Loop） |
| `noise_cafe.ogg` | 咖啡馆 | 建议单轨时长 20s–60s，响度归一化至 `-16 LUFS` |
| `noise_library.ogg` | 翻书微响 | 码率 96–128 kbps（兼顾听感与 APK 体积） |
| `noise_wind.ogg` | 松林晚风 | 同上 |
| `noise_clock.ogg` | 老座钟 | 同上 |

---

## 本地构建与验证

环境要求：JDK 17、Android SDK (`compileSdk = 35`)。

```bash
# macOS / Linux
./gradlew assembleDebug

# Windows PowerShell
.\gradlew.bat assembleDebug
```

编译产物位于 `app/build/outputs/apk/debug/app-debug.apk`。
