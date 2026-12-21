# 學程規劃（StudyPlanner）專案說明文件

> **文件同步規則**：本專案同時維護給開發者閱讀的 [`README.md`](./README.md) 與給 AI Agent 查詢的 [`AGENTS.md`](./AGENTS.md)。每次調整功能、頁面結構、資料表或測試流程後，請務必同步更新這兩個檔案。

---

## 專案簡介

**學程規劃（StudyPlanner）** 是一款以 **Kotlin + Jetpack Compose + Material 3 Expressive（官方 API）** 打造的 Android 學習時間與課業管理 App，支援單手與平板雙欄自適應排版，並完整以 **Room + DataStore + WorkManager** 在本機運作。

### 核心功能一覽

1. **時程管理（清單 / 月曆 / 甘特圖）**
   - **排程清單**：支援搜尋、多條件篩選（自訂與預設類型、優先度、狀態、到期日、課程、日曆同步狀態）與多種排序；採用 Material 3 Expressive 分段圓角清單，預設分頁顯示並於底部提供「載入更多／收合清單」按鈕，以及左滑移除手勢（附「復原」Snackbar）。
   - **任務編輯與批次匯入**：支援子任務待辦清單、到期前提醒通知、CSV / JSON 批次匯入，以及自由新增／編輯／刪除任務類型（刪除已有任務使用的類型時會自動歸類至「其他」）。
   - **月曆視圖**：整合本機日曆事件與排程任務，每日行程分頁收折且任務同樣支援左滑移除。
   - **甘特圖**：支援不同時間跨度縮放與快速跳轉至今日或指定任務。
2. **番茄鐘計時器**
   - 支援專注、短休息、長休息模式、自訂時長、任務綁定與全螢幕模式。
   - **背景與跨更新持續倒數**：以目標時間戳搭配記憶體控制器、DataStore 持久化、`ForegroundService`（`START_STICKY`）、`AlarmManager` 喚醒與開機／更新復原廣播，確保切換背景、手機重開機或 App 覆蓋更新後倒數仍正確延續。
   - **Android 16 Live Updates**：依「正常進行中、即將結束、已結束、超時」動態更新通知樣式、進度段與狀態膠囊文字（Chip）。
3. **課表與學期管理**
   - 提供週課表網格與每日清單切換，支援多學期建立／切換、單科增刪、整學期課表一鍵刪除，以及含 UTF-8 BOM 的課表 CSV 匯入（覆蓋或合併）。
4. **學習統計**
   - 頂部總覽卡呈現任務達成率、累計專注時長、日／週專注目標進度與連續達標天數，支援近 7 / 14 / 30 天切換與專注趨勢長條圖、類型分佈圓環圖、類型完成率及每週課時圖表。
   - 計時偏差卡片分開統計專注與休息的超時／準時／提前次數，近期紀錄清單預設各保留最新 3 筆並收折其餘紀錄。
5. **設定、日曆雙向同步與備份還原**
   - 支援深淺主題模式、調色盤、動態色彩（Dynamic Color）、螢幕方向鎖定。
   - 支援 `CalendarContract` 本機日曆雙向同步與多日曆顯示篩選。
   - 支援完整 JSON 備份匯出與匯入（合併或覆蓋還原）。

---

## 技術架構與目錄導覽

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # 單一 Activity、Edge-to-Edge、方向設定與通知 Intent 導頁
├── StudyPlannerApplication.kt       # 全域單例初始化（Room、DataStore、Repository、計時控制器）
├── data/
│   ├── local/                       # Room v5 資料庫、Entities（Task / Course / Session / Category）、DAOs 與 Migration 1→5
│   ├── model/                       # 列舉與狀態模型（分類、優先度、番茄鐘模式、主題、偏好設定）
│   ├── preferences/                 # DataStore 使用者偏好儲存庫
│   ├── repository/                  # StudyRepository 單一資料來源（CRUD、復原、日曆同步、備份還原）
│   ├── calendar/                    # CalendarContract 讀寫與 WorkManager 背景日曆同步
│   └── reminder/                    # WorkManager 任務到期提醒與通知快速完成接收器
├── domain/                          # 純 Kotlin 商業邏輯（CSV/JSON 解析、待辦編解碼、目標與偏差計算、備份編解碼）
├── ui/
│   ├── StudyPlannerApp.kt           # 導覽列（手機 Bottom Bar / 寬螢幕 Navigation Rail）與 5 大分頁路由
│   ├── components/                  # Expressive 分段清單元件、左滑刪除容器、載入更多列、通用按鈕與進度條
│   ├── schedule/                    # 時程畫面、篩選器、編輯彈窗、類型管理、月曆與甘特圖區塊
│   ├── pomodoro/                    # 番茄鐘畫面、前景服務、Live Updates 通知、鬧鐘排程與更新復原接收器
│   ├── timetable/                   # 課表網格、學期管理與 CSV 匯入介面
│   ├── analytics/                   # 統計主畫面、Canvas 圖表與可收折近期紀錄清單
│   ├── sync/                        # 設定、主題、日曆同步與 JSON 備份還原介面
│   └── theme/                       # Material 3 色彩、字體排版與 Expressive 彈簧動畫參數
└── util/                            # 日期、時間與偏差格式工具
```

---

## 開發環境與測試指令

- **建置規格**：`compileSdk 37.1`、`targetSdk 37`、`minSdk 24`、Compose BOM `2026.12.00`（`MaterialExpressiveTheme` + `MotionScheme.expressive()`）、Room `2.7.0`（KSP）。
- **離線執行全部 Robolectric 單元與介面測試**：
  ```bash
  JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7" ./gradlew :app:testDebugUnitTest --console=plain
  ```
- **執行單一測試**：於上述指令後方加上 `--tests "com.example.StudyPlannerTest.<測試名稱>"`。
- **專案注意事項**：
  - 請勿修改 `app/build.gradle.kts` 中的 `signingConfigs` / `signingConfig` 或簽章金鑰檔案。
  - 若變更 App 名稱，需同步更新 `app/src/main/res/values/strings.xml` 與根目錄 `metadata.json`。
---

## 已完成強化紀錄
- **課表畫面 M3E 色彩、節奏與安全感精修（2026-12）**：移除學期列與單堂課程卡片外露的刪除圖示，改由左滑（`ExpressiveSegmentedSwipeItem`）、長按確認對話框及「管理」Bottom Sheet 操作；統一學期與星期膠囊使用 `primaryContainer` 主色焦點與圓潤形狀家族；TopAppBar 動作縮減為 3 項；課程卡片移除重複學期標籤，改為左側「加粗開始／弱化結束」時間欄＋依時長調整卡片高度＋時長膠囊，並於空堂 ≥40 分鐘處加入空堂／午休區隔線。
- **時程畫面 M3E 視覺與互動精修（2026-12）**：將右下角浮動工具列改為官方 `HorizontalFloatingToolbar` 並隨捲動收合（含 `add_task_fab` 收縮為純圖示）、`LazyColumn` 底部留白加至 `128.dp` 消除遮擋；`ScheduleOverviewCard` 右側補上 `CircularWavyProgressIndicator` 圓形進度環並移除重複「統計」捷徑；拉開深色模式 `surfaceContainer` / `surfaceContainerLow` 色階，並升級優先度徽章為高對比 `errorContainer`/`tertiaryContainer`；排程卡片勾選鈕與右側專注鈕改為 Squircle 動態形變元件，課程名稱移至標題下方副標。
- **CI 修復與五大功能升級（2026-12）**：
  - 修復 `ExpressiveComponents.kt` 在 Compose M3 1.5 的 `Unresolved reference 'ExposedDropdownMenu'`（補上顯式 `import androidx.compose.material3.ExposedDropdownMenu`）。
  - **任務卡片與通知雙向升級**：`StudyTaskRowContent` 補上高／中／低優先度「形狀＋圖示＋色彩」雙重指示與 `contentDescription`；`PomodoroNotificationHelper.kt` 精簡標題與動作按鈕（「暫停／繼續」、「紀錄」）。
  - **桌面小工具（Jetpack Glance 1.2.0）**：新增 `widget/StudyPlannerWidget.kt`、`res/xml/study_planner_widget_info.xml` 與 Manifest receiver，顯示今日專注進度、前 3 筆待辦並支援一鍵啟動番茄鐘（套用 Material 動態色彩）。
  - **番茄鐘進階專注體驗**：新增純本機 `AudioTrack` 合成 `PomodoroWhiteNoisePlayer.kt`（關閉／白噪音／粉紅／褐噪音與完成提示音），以及 `PomodoroEnhancementsCard.kt`（長休息自動循環進度點與免打擾設定快速跳轉）。
  - **學習統計深度洞察**：於 `SessionDeviationStats.kt` 新增 `FocusInsightsCalculator`，並於 `AnalyticsInsightCharts.kt` 新增「各科目預估誤差率」與「最常專注時段熱力圖」。
  - **定期本機自動備份**：新增 `data/backup/AutoBackupWorker.kt`（`AutoBackupScheduler`），搭配 `SyncScreen` SAF 資料夾選擇器（`OpenDocumentTree`）與 WorkManager 定期寫入 JSON 備份（每 12 小時／每日／每週）。
- **截圖與 M3 Foundations 修正（2026-12）**：修復 `PomodoroScreen` 今日統計卡 `EditorialNumericStyle` 折行爆版與「已暫停」重複膠囊；`MainActivity` 動態切換 `SystemBarStyle` 修復淺色模式狀態列圖示過淺；`AnalyticsCharts` 14 天 X 軸標籤改為不換行且保留首尾間距；`ExpressiveDropdownField` 升級為官方 `ExposedDropdownMenuBox`（等寬對齊＋無障礙焦點）；`TaskReminderWorker` 通知文案依 M3 Content Design 調整為短靜態標題＋動態內文＋精簡動作按鈕。
- **預測式返回與快捷整合**：`PomodoroScreen` 全螢幕退出與 `ScheduleScreen` FAB 選單已升級為 `PredictiveBackHandler`；新增 `PomodoroTileService` 系統快捷圖塊、`res/xml/locales_config.xml` 與 `strings.xml` 核心字串；`SyncScreen` 新增調色盤即時預覽卡，並移除舊版未使用圖示資源。
- **App 圖示已替換**：採用 IconKitchen 輸出之 Adaptive Icon（含 Android 13+ Monochrome 主題圖示與 `mdpi`–`xxxhdpi` 各解析度）及 Play Store 512×512 圖示。
- **番茄鐘計時環與浮動控制列**：已替換為官方 `CircularWavyProgressIndicator` 與 `HorizontalFloatingToolbar`（`ExpressiveFloatingToolbar`）＋ `ButtonDefaults.shapes()`。
- **寬螢幕導覽 FAB**：已於 `WideNavigationRail` header 加上可展開按鈕與快捷 FAB（`nav_rail_fab`）。

## 待辦與後續改善紀錄（Backlog）

- **番茄鐘 M3E 精修（`PomodoroScreen.kt`、`ExpressiveComponents.kt`）**：
  - **P0 版面壓迫與換行修正**：縮減計時環直徑（緊湊版 `252.dp → 216.dp`、寬螢幕 `216.dp → 196.dp`）、緊湊版 `LazyColumn` 垂直間距 `16.dp → 12.dp` 與 `bottom = 24.dp`，隱藏空白橫幅佔位，並將專注／休息的超時與提前偏差改為雙欄並列徽章，避免文字被導覽列裁切或孤立換行。
  - **P1 統一模式色彩角色**：於 `ExpressiveConnectedSegmentedRow` 新增可選 `checkedContainerColor`/`checkedContentColor` 參數，並新增 `pomodoroMode*Color` 輔助函式，讓 **專注（`primary` 暖珊瑚橘）**、**短休息（藍綠）**、**長休息（紫）** 整頁 Token（切換列、時長晶片、計時環、主按鈕、統計卡）隨模式同步切換。
  - **P2 形狀階層與控制解耦**：移除擠在一起的膠囊工具列，將「開始／暫停／繼續」獨立放大為 `RoundedCornerShape(24.dp)` 主按鈕（最小 `152×60.dp`），左右搭配 `52.dp` 圓形 `OutlinedIconButton`（重設）與 `FilledTonalIconButton`（完成／停止並紀錄）；時長預設晶片改用 `RoundedCornerShape(14.dp)` 與上方膠囊切換列做出形狀對比。
  - **字級與互動可辨識度**：計時數字改用 `displayLarge` ExtraBold 幾何無襯線搭配等寬數字（`tnum`），拉開環內模式標籤間距；關聯任務卡「結案」改為 `FilledTonalButton`。

- **統計與設定頁面 M3E 精修（`AnalyticsScreen.kt`、`AnalyticsCharts.kt`、`AnalyticsInsightCharts.kt`、`SyncScreen.kt`、`ExpressiveComponents.kt`）**：
  - **正向情緒色盤**：將統計頁「超時」與正向投入偏差由警示紅色（`error` / `errorContainer`）改為柔和強調色（`tertiary` / `tertiaryContainer`），「提前／中斷」改用低飽和 `secondaryContainer`，降低焦慮感。
  - **波浪進度條收斂與統一元件語言**：調降 `ExpressiveWavyProgressBar` 振幅與波長並於 `>= 100%` 時自動拉平；目標卡片新增「已達標 +N分」膠囊徽章，並將「類型完成率」改為同一套 `ExpressiveWavyProgressBar`。
  - **長條圖與熱力圖層次強化**：`DailyFocusBarChartCard` 選中長條加上淡色外光暈與 `2.dp` `primary` 描邊，軌道與數值條圓角一致；`FocusHeatmapCard` 補上格線邊框並提高低／中活躍度對比；核心 KPI 補上等寬數字 `tnum`。
  - **設定頁形狀階梯與 Switch／下拉選單質感**：頂部授權狀態卡改用 `CircleShape`／`28.dp` 區隔一般設定群組；四顆 `Switch` 全面導入高對比 `SwitchDefaults.colors`；「立即同步」按鈕提升至 `54.dp` 高；`ExpressiveDropdownField` 鎖定 `TextAlign.Start` 與 `maxLines = 1` + `Ellipsis` 防止窄螢幕裁切。

- **CI 編譯修復與 Node 24 工作流程升級（`AnalyticsScreen.kt`、`.github/workflows/`）**：
  - 修復 `AnalyticsScreen.kt` 漏匯入 `androidx.compose.foundation.shape.RoundedCornerShape` 導致的 `:app:compileDebugKotlin` 編譯錯誤（其餘所有檔案均已編譯通過）。
  - 將 `android-ci.yml` 與 `android-release.yml` 升級為 Node 24 原生支援版本：`actions/checkout@v5`、`actions/setup-java@v5`、`gradle/actions/setup-gradle@v5`、`actions/upload-artifact@v6`。

1. **字體資源補齊（高優先）**
   - `res/font/` 目前僅有單一 `FontWeight.Normal` 的 `plus_jakarta_sans.ttf` 與 `jetbrains_mono.ttf`；需於本機補入 **Variable Font**（或 `Medium`/`SemiBold`/`Bold` 靜態字重）與繁體中文 **`Noto Sans TC`** 配對，並同步更新 `ui/theme/Type.kt`。
2. **套件名稱重構與未使用依賴清理（中優先）**
   - 正式發布前將預設 `namespace = "com.example"` 重構為正式套件名（同步更新 Manifest 與測試）。
   - 清理 `app/build.gradle.kts` 內註解掉且未使用的依賴（Firebase、CameraX、Retrofit、Moshi），但務必保留 `signingConfigs` / `signingConfig`。
3. **番茄鐘計時環與浮動控制列（中優先）**
   - 將 `PomodoroScreen.kt` 內手刻的 `Canvas` 倒數環評估替換為官方 `CircularWavyProgressIndicator`，並導入已備好的 `ExpressiveFloatingToolbar`（`HorizontalFloatingToolbar`）作為底部快捷控制列。
4. **互動與版型進階優化（中低優先）**
   - `SharedTransitionLayout` 串接「時程任務卡片 → 番茄鐘專注畫面」的連續形變轉場。
   - 評估將成對主次動作（例如匯出／匯入、新增／批次匯入）升級為官方 `SplitButtonLayout`。
   - 為 `WideNavigationRail` 頂部加上新增任務 FAB，提升平板單手操作效率。
5. **驗證與測試補強（高優先）**
   - 於本機 Android SDK 或 GitHub Actions 執行 `./gradlew :app:testDebugUnitTest`，確認升級後的官方 M3E API（`MaterialExpressiveTheme`、`ShortNavigationBar`、`WideNavigationRail`、`MediumFlexibleTopAppBar`）編譯與 Robolectric 測試全數通過。
   - 補上深／淺色模式與 `MediumFlexibleTopAppBar` 捲動收折行為的 UI 測試。
