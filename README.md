# CozyDesk — Android 平板沉浸式学习工作台

专为 Android 平板横屏场景打造的本地优先「温馨小屋书桌」学习工作台：零开屏广告、零登录注册、零社交干扰，打开即进入全屏沉浸式书房。

---

## 当前进度（Phase 2 已完成）

- [x] **Phase 1**：Gradle Kotlin DSL 工程初始化（`libs.versions.toml`、`minSdk = 29`、`targetSdk = 35`）、横屏 Edge-to-Edge 沉浸全屏、`CozyDeskTheme` 昼夜过渡色板（午后暖阳 / 雨夜台灯）、程序化 `CozyRoomBackground` 书房场景与 18% 径向暗角、左右齐平三栏非对称工作台骨架、居中悬浮控制栏与 4 张模块化卡片。
- [x] **Phase 2**：DataStore Preferences 配置持久化（昼夜模式、常亮、卡片显隐/折叠、自定义番茄时长与提醒开关）、Room + KSP 本地数据库（`tasks` & `focus_sessions`）、基于 `SystemClock.elapsedRealtime()` 的防漂移番茄钟与正计时引擎、`PomodoroForegroundService` 低打扰后台保活通知、以及学习任务与番茄钟双向联动统计闭环。
- [ ] **Phase 3**：Media3 (ExoPlayer) 本地 SAF 文件夹音乐播放 + 多音轨白噪音无缝循环混音引擎。
- [ ] **Phase 4**：Retrofit + OkHttp 对接自建 `NeteaseCloudMusicApi`（歌单同步、曲目流播放、无版权自动跳过与断网降级）。
- [ ] **Phase 5**：平板多尺寸适配微调、音频微动效与全场景稳定性测试。

---

## 技术栈与架构分层

- **语言与并发**：Kotlin 2.1 + Coroutines / StateFlow
- **UI 框架**：Jetpack Compose (Material 3 + Material Icons Extended)
- **依赖注入**：轻量 `AppContainer` 手动容器注入（零额外编译器负担，ViewModel 与 ForegroundService 共享单一计时引擎与数据库单例）
- **本地持久化**：Room 2.7 (KSP) + DataStore Preferences 1.1
- **分层架构**：精简版 MVVM + Clean Architecture（`UI -> ViewModel(StateFlow) -> Repository -> DataSource`）

```text
app/src/main/java/com/cozydesk/app/
├── CozyDeskApp.kt                   # Application 入口，持有全局 AppContainer
├── MainActivity.kt                  # sensorLandscape + Edge-to-Edge 沉浸全屏 + 通知权限优雅降级
├── core/
│   ├── di/AppContainer.kt           # 轻量依赖注入容器
│   ├── timer/
│   │   ├── PomodoroAlertHelper.kt   # 柔和风铃合成音（支持 res/raw 覆盖）+ 双脉冲震动反馈
│   │   ├── PomodoroTimerEngine.kt   # 基于 elapsedRealtime 的防漂移 4 模式状态机
│   │   └── PomodoroForegroundService.kt # specialUse 前台保活服务 + 低打扰操作通知
│   └── audio/                       # (预留 Phase 3: Media3 与多音轨白噪音混音引擎)
├── data/
│   ├── local/
│   │   ├── CozyDeskDatabase.kt      # Room Database（首次安装写入 2 条示例任务）
│   │   ├── entity/                  # TaskEntity (`tasks`), FocusSessionEntity (`focus_sessions`)
│   │   ├── dao/                     # TaskDao, FocusSessionDao（本地 00:00 响应式日统计）
│   │   └── WorkspaceSeedDataSource.kt # 音乐与白噪音占位数据源（Phase 3/4 替换）
│   ├── remote/                      # (预留 Phase 4: NeteaseCloudMusicApi Retrofit)
│   └── repository/                  # UserPreferencesRepository, TaskRepository, FocusSessionRepository
├── domain/
│   └── model/DeskModels.kt          # UserPreferences, PomodoroMode, StudyTask, TodayFocusStats 等
└── ui/
    ├── theme/                       # Color.kt, StudyDeskColors.kt, Type.kt(tnum), Theme.kt
    ├── components/                  # CozyRoomBackground.kt, DeskCardContainer.kt, FloatingToolbar.kt
    └── workspace/                   # WorkspaceUiState, WorkspaceViewModel, WorkspaceScreen & cards/
```

---

## Phase 2 数据模型与前台保活说明

### 1. Room 数据库表结构（`cozydesk.db`）

- **`tasks` (`TaskEntity`)**：`id`、`title`、`subjectTag`、`estimatedPomodoros`、`completedPomodoros`、`isCompleted`、`createdAt`、`completedAt`。
- **`focus_sessions` (`FocusSessionEntity`)**：`id`、`taskId`、`mode`（`FOCUS` / `STOPWATCH`）、`durationSeconds`、`completedAt`。
- **响应式今日统计**：`FocusSessionRepository.observeTodayStats()` 按本地时区当天 `00:00:00` 起始实时聚合「今日完成番茄数」与「今日专注总分钟数」，跨零点自动切换统计窗口。

### 2. 前台服务保活与权限策略（`PomodoroForegroundService`）

- **合规前台服务类型**：在 `AndroidManifest.xml` 中声明 `FOREGROUND_SERVICE_SPECIAL_USE` 与 `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE`，适配 Android 14/15 (`targetSdk = 35`)。
- **低打扰通知**：使用 `NotificationManager.IMPORTANCE_LOW` 静默通知渠道（无反复提示音与震动），实时展示当前模式、剩余/已用时间与绑定任务名，提供「暂停/继续」「重置」通知栏快捷操作。
- **Android 13+ 通知权限优雅降级**：首次点击“开始专注”时请求 `POST_NOTIFICATIONS`；即使用户拒绝，应用也不会崩溃，继续在应用内防漂移精准计时并弹出温和提示胶囊。

---

## 素材替换路径与规格规范

### 1. 昼夜小屋背景插画（零代码改动自动生效）

放置目录：`app/src/main/res/drawable-nodpi/`

| 文件名 | 对应主题 | 推荐分辨率 | 格式与建议 |
| :--- | :--- | :--- | :--- |
| `bg_room_day.webp` | 午后暖阳（Day Mode） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，主体窗景居中贴合中栏呼吸区 |
| `bg_room_night.webp` | 雨夜台灯（Night Mode） | `2560 × 1600` (16:10 横屏) | 有损/无损 WebP，建议单图 `< 1.5 MB`，台灯暖光偏向中栏桌面区域 |

### 2. 番茄钟柔和提示音（可选，零代码改动自动生效）

放置目录：`app/src/main/res/raw/`

| 文件名 | 用途 | 默认兜底方案 |
| :--- | :--- | :--- |
| `sfx_timer_focus_end.ogg` | 专注结束提示音 | 未放入时自动合成轻柔双音风铃声（C5 -> E5） |
| `sfx_timer_break_end.ogg` | 休息结束提示音 | 未放入时自动合成轻柔双音风铃声（E5 -> C5） |

### 3. 白噪音无缝循环音轨（Phase 3 接入混音引擎）

放置目录：`app/src/main/res/raw/`

| 文件名 | 界面显示名称 | 推荐音频规格 |
| :--- | :--- | :--- |
| `noise_rain.ogg` | 窗外细雨 | Ogg Vorbis / Opus，44.1kHz 或 48kHz 立体声 |
| `noise_fireplace.ogg` | 壁炉木柴 | 无缝首尾交叉淡化循环（Seamless Loop） |
| `noise_cafe.ogg` | 咖啡馆 | 建议单轨时长 20s–60s，响度归一化至 `-16 LUFS` |
| `noise_library.ogg` | 翻书微响 | 码率 96–128 kbps |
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
