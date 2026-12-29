[![Android CI](https://github.com/ETLeeTW/studyagent/actions/workflows/android-ci.yml/badge.svg)](https://github.com/ETLeeTW/studyagent/actions/workflows/android-ci.yml)
# 學程規劃（StudyPlanner）專案說明文件

> **文件同步規則**：本專案同時維護給開發者閱讀的 [`README.md`](./README.md) 與給 AI Agent 查詢的 [`AGENTS.md`](./AGENTS.md)。每次調整功能、頁面結構、資料表或測試流程後，請務必同步更新這兩個檔案。

---

## 專案簡介

**學程規劃（StudyPlanner）** 是一款以 **Kotlin Multiplatform + Compose Multiplatform + Material 3 Expressive（官方 API）** 打造的跨平台學習時間與課業管理應用（支援 **Android** 與 **Windows 桌面版**），支援單手、平板與寬螢幕桌面多欄自適應排版，結合 **Room KMP（`sqlite-bundled`）+ DataStore** 離線運作與 **Firebase Firestore 即時跨裝置同步**。

### 核心功能一覽

1. **時程管理（今日時間軸 / 清單 / 月曆 / 甘特圖）**
   - **今日整合時間軸與空檔檢視**：在「今日時間軸」按時間軸合併顯示今日課程、已排程任務與大於 20 分鐘的空堂／空檔卡片，方便手動點擊新增安排（已移除自動排課排程功能）。
   - **排程清單**：支援搜尋、多條件篩選（自訂與預設類型、優先度、狀態、到期日、課程、日曆同步狀態）與多種排序；採用 Material 3 Expressive 分段圓角清單，預設分頁顯示並於底部提供「載入更多／收合清單」按鈕、左滑移除手勢（附「復原」Snackbar），以及**長按多選批量編輯**（可批量修改類型、優先度、課程名稱、完成狀態與日曆同步，或批量刪除並支援多筆復原）。
   - **任務編輯、重複排程、範本庫與間隔複習**：支援子任務待辦清單、到期前提醒通知、週期重複規則（含雙週）、內建與自訂任務範本庫、預估番茄鐘數、**艾賓浩斯間隔複習預設**（一鍵生成複習任務）、CSV / JSON 批次匯入，以及自由新增／編輯／刪除任務類型（刪除已有任務使用的類型時會自動歸類至「其他」）。
   - **月曆視圖 & 甘特圖**：月曆整合本機日曆事件與排程任務，支援衝突圓點提示、單日衝突橫幅、一鍵順延 1 天、左滑移除與多選；甘特圖支援不同時間跨度縮放與雙指縮放、拖曳調整截止日及衝突高亮橫幅。
   - **首次使用引導精靈**：於空白狀態提供非侵入式三步驟引導卡片（設定學期／範例課表、設定日週目標、了解專注工具），並可於設定頁隨時重新開啟。
2. **番茄鐘計時器與專注體驗**
   - 支援專注、短休息、長休息模式、自訂時長、任務綁定（含快速完成綁定任務與待辦勾選）、Shared Element 轉場、背景呼吸光暈、背景白／粉／褐噪音，以及全螢幕模式。
   - **專注干擾紀錄**：計時中提供「被打斷」紀錄鈕（手機／臨時事件／疲勞等原因與備註），並回寫至統計頁分析最容易分心的時段與原因。
   - **自動化專注工具**：支援專注中自動開啟系統勿擾並在結束或暫停時還原、螢幕常亮鎖定、**嚴格專注模式**（離開 App 自動暫停提示），以及每日目標達標即時徽章與恭喜橫幅。
   - **背景與跨更新持續倒數**：以目標時間戳搭配記憶體控制器、DataStore 持久化、`ForegroundService`（`START_STICKY`）、`AlarmManager` 喚醒與開機／更新復原廣播，確保切換背景、手機重開機或 App 覆蓋更新後倒數仍正確延續。
   - **Android 16/17 Live Updates、Wearable 與桌面小工具**：依「正常進行中、即將結束、已結束、超時」動態更新通知與 25%／50%／75% 進度里程碑（含 `WearableExtender`）；桌面小工具可直接勾選完成任務、切換番茄鐘計時或檢視課表。
3. **課表與學期管理**
   - 提供週課表網格（簡潔格狀／垂直時間軸）與每日清單切換，支援多學期建立／切換、學分統計、缺席追蹤（`+/-` 次數與預警徽章）、目標分數、空堂快速手動排入學習任務、課程詳情雙向聯動（未完成任務、累計專注時數與一鍵啟動番茄鐘）、ICS 行事曆匯出與 **週課表 PNG 長圖匯出／分享**，以及含 UTF-8 BOM 的課表 CSV 匯入（覆蓋或合併）。
4. **學習統計**
   - 支援手機直式 6 頁滑動分頁與寬螢幕／平板雙欄排版，包含達成率、累計專注時長、日／週專注目標進度與連續達標天數、專注趨勢長條圖、類型分佈圓環圖、類型完成率、各科目預估誤差率、最常專注時段熱力圖、**考前複習預測與排程健康度**、**每週學習回顧卡片（Weekly Recap PNG 匯出／分享與週日通知）**、**分心原因與時段分析**、**多學期課時趨勢比較**、**課程學分與專注時數對照**、手動補登專注紀錄、每週學習週報摘要分享／CSV 匯出與每週課時圖表。
   - 計時偏差卡片分開統計專注與休息的超時／準時／提前次數，點擊可開啟獨立清單編輯或重新指派紀錄。
5. **設定、日曆雙向同步與備份還原**
   - 支援深淺主題模式、調色盤、動態色彩（Dynamic Color）、螢幕方向鎖定與螢幕常亮／嚴格專注／自動勿擾切換。
   - 支援 `CalendarContract` 本機日曆雙向同步、多日曆顯示篩選與完整／跨日曆重複清理。
   - 支援完整 JSON 手動備份與還原（Android 與 Windows 檔案互通），以及 Android 端定期本機自動備份（同日覆寫並保留最新 7 份）。
6. **Windows 桌面版專屬體驗（Kotlin Multiplatform + Compose Multiplatform）**
   - 完整保留五大分頁（時程、番茄鐘、課表、統計、設定），預設 `1200×800` 寬螢幕多欄介面搭配可展開側邊導覽列（`WideNavigationRail`），視窗縮小時自動切換底部導覽列。
   - 支援 **系統匣駐留（System Tray）**：可於工作列即時顯示番茄鐘倒數、快速開始／暫停／重設、快速新增任務與顯示視窗。
   - 支援 **Windows Toast 桌面通知**（專注／休息時間到與背景駐留提醒）、**視窗保持最上層**、**關閉視窗時縮至系統匣**，以及純本機 `javax.sound.sampled` 合成白／粉／褐噪音與提示音。
   - 本機資料獨立儲存於 `%LOCALAPPDATA%\StudyPlanner`，可透過原生存取檔對話框進行 CSV、JSON 備份、ICS 與 PNG 匯出／匯入，並透過 GitHub Actions `windows-latest` 自動編譯 `.exe` 安裝檔與 Android APK 一併發布至 GitHub Releases。
7. **即時跨裝置同步（Android ＆ Windows 桌面版）**
   - 透過 **Google 帳號登入**（Android 使用 Credential Manager；Windows 使用瀏覽器 OAuth2 + PKCE 本機回呼），將**全部資料**（任務、分類、範本、課表與學分／缺席、番茄鐘紀錄、分心紀錄、偏好設定及**進行中番茄鐘倒數狀態**）即時雙向同步至 Firebase Firestore（裝置專屬欄位如本機日曆 ID、自動備份路徑、螢幕方向與桌面視窗設定維持本機）。
   - **首次登入自動合併**：保留既有本機 Room 資料並與雲端資料自動合併，不覆蓋或清空既有紀錄。
   - **離線衝突手動選擇**：兩台裝置於離線狀態同時修改同一筆資料時，自動跳出衝突比較視窗，由使用者手動選擇「保留本機」、「採用雲端」或「兩者都保留」。
   - **Windows 桌面版 OAuth 設定**：請於系統環境變數、`%LOCALAPPDATA%\StudyPlanner\cloud_sync.properties` 或桌面版登入頁的「設定 OAuth」視窗中填入 `DESKTOP_GOOGLE_OAUTH_CLIENT_ID`、`DESKTOP_GOOGLE_OAUTH_CLIENT_SECRET`（如有）與 `FIREBASE_WEB_API_KEY`（詳細欄位名稱請參考根目錄 `.env.example`）。

---

## 技術架構與目錄導覽

```text
StudyPlanner/
├── shared/src/
│   ├── commonMain/kotlin/com/example/
│   │   ├── data/                    # Room v10 資料庫（含 sync_conflicts 與跨裝置同步欄位）、Entities、DAOs、DataStore Core 與資料模型
│   │   └── platform/                # PlatformCapabilities、PlatformStudyHooks（跨平台能力與橋接介面）
│   ├── jvmCommonMain/kotlin/com/example/
│   │   ├── data/cloud/              # CloudSyncModels、CloudSyncClient、CloudEntityMapper、CloudSyncEngine
│   │   ├── data/repository/         # StudyRepository 單一資料來源（CRUD、復原、日曆同步、備份還原、同步異動回呼）
│   │   ├── domain/                  # 純 Kotlin 商業邏輯（空檔計算、考前預測、分心分析、比較、PNG/ICS 匯出、週報摘要、重複與衝突檢測）
│   │   ├── ui/                      # 完整五大分頁 Compose Multiplatform UI、cloud/（登入、狀態列、衝突選擇視窗）、ViewModels、Theme
│   │   └── platform/                # 跨平台 UI 橋接 expect（檔案對話框、分享、權限狀態、PNG 渲染）
│   ├── androidMain/                 # Android expect/actual 實作
│   ├── desktopMain/                 # Desktop BundledSQLite Room、DataStore Core、AWT/Swing 原生檔案對話框
│   └── desktopTest/                 # Desktop JVM Room / DataStore / 備份 / Domain / CloudSync 單元測試
├── app/src/main/java/com/example/
│   ├── MainActivity.kt              # Android 單一 Activity、Edge-to-Edge、方向設定與通知 Intent 導頁
│   ├── StudyPlannerApplication.kt   # Android 全域單例與依賴註冊
│   ├── data/calendar/               # CalendarContract 讀寫與背景日曆同步
│   ├── data/cloud/                  # AndroidGoogleAuthHelper、FirebaseCloudSyncClient、FirestoreErrorHandler
│   ├── data/backup/                 # WorkManager 定期本機 JSON 自動備份
│   ├── data/reminder/               # WorkManager 任務到期提醒與每週回顧排程
│   ├── widget/                      # Jetpack Glance 桌面小工具（StudyPlannerWidget / TimetableWidget）
│   └── ui/pomodoro/                 # Android 前景服務、Live Updates、AlarmManager 與音訊實作
├── desktopApp/
│   ├── src/main/kotlin/com/example/desktop/
│   │   ├── cloud/                   # DesktopCloudConfig、DesktopOAuthAuthClient、DesktopRestCloudSyncClient
│   │   └── ...                      # DesktopAppContainer、DesktopPomodoroController、DesktopAudioPlayer、Main.kt
│   ├── src/main/resources/          # Windows icon.ico 與系統匣 icon.png
│   └── src/test/kotlin/com/example/desktop/  # 桌面端番茄鐘控制器單元測試
└── .github/workflows/
    ├── android-ci.yml               # Android 測試／Debug APK + windows-latest Windows .exe 安裝檔並自動發布至 GitHub Release
    ├── android-release.yml          # Android 簽章 Release APK
    └── windows-release.yml          # windows-latest 自動打包 MSI 與 EXE 安裝檔
```

---

## 開發環境與測試指令

- **建置規格**：Android `compileSdk 37.1`、`targetSdk 37`、`minSdk 24`、Compose BOM `2026.12.00`；Compose Multiplatform `1.13.0`、Room KMP `2.7.0`（KSP、`sqlite-bundled`）、Desktop JVM 17。
- **編譯並執行桌面端單元測試（Linux / macOS / Windows）**：
  ```bash
  ./gradlew :shared:desktopTest :desktopApp:test :desktopApp:compileKotlin --console=plain
  ```
- **打包 Windows MSI / EXE 安裝檔（需於 Windows 環境或 CI 執行）**：
  ```powershell
  .\gradlew.bat :desktopApp:packageMsi :desktopApp:packageExe
  ```
- **離線執行全部 Android Robolectric 單元與介面測試**：
  ```bash
  JAVA_TOOL_OPTIONS="-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7" ./gradlew :app:testDebugUnitTest --console=plain
  ```
- **執行單一 Android 測試**：於上述指令後方加上 `--tests "com.example.StudyPlannerTest.<測試名稱>"`。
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

- **工作流程去重複與分頁測試修復（`.github/workflows/android-release.yml`、`StudyPlannerTest.kt`）**：
  - 移除 `android-release.yml` 的 `push.branches: [ main, master ]` 觸發條件，改為僅在推送 `v*` 版本標籤或手動 `workflow_dispatch` 時執行，避免一般提交每次同時觸發兩個 GitHub Actions。
  - 修復 `StudyPlannerTest` 的 `schedule list paginates tasks with load more and collapse buttons`：在窄螢幕 Robolectric 測試環境中改以 `performScrollTo().performSemanticsAction(SemanticsActions.OnClick)` 點擊 `load_more_tasks_button` 並等待 `collapse_tasks_button` 出現，避免點擊被浮動工具列遮擋。

- **統計頁面全螢幕左右滑動子頁面重構（`AnalyticsScreen.kt`、`AnalyticsCharts.kt`、`AnalyticsViewModel.kt`）**：
  - **移除 TopAppBar**：不再顯示「統計／分析」標題列，將整個畫面（除底部時間篩選列與導航列外）全部留給統計資料。
  - **6 大左右滑動子頁面（`HorizontalPager`）**：頂部配置精簡膠囊頁籤指示列，依序為 ① 達成率卡片、② 專注分析、③ 計時偏差、④ 類型分佈＋完成率＋誤差率、⑤ 熱力圖、⑥ 每週課時。
  - **計時偏差紀錄改為獨立 Modal Bottom Sheet**：點擊「查看全部專注／休息紀錄」後彈出可關閉的臨時視窗分別顯示所有紀錄（`focus_records_sheet` / `break_records_sheet`），取代原先卡片內就地展開。
  - **底部時間篩選群組＋自訂時間跨距**：保留 `近 7 天 / 近 14 天 / 近 30 天` 相連按鈕群組，並於右側整合日期圖示按鈕開啟「自訂時間跨距」對話框（支援快速天數與 1–365 天輸入，套用後顯示可清除的自訂範圍膠囊）。
  - 同步更新 `StudyPlannerTest.kt` 的統計分頁與 Modal 視窗測試斷言。

- **統計頁「每週課時」動態學期篩選列（`AnalyticsScreen.kt`、`AnalyticsViewModel.kt`）**：滑動至第 6 頁「每週課時」時，底部相連 `ButtonGroup` 會透過 `AnimatedContent` 自動切換為 **學期篩選**（`全部學期` + 課表內既有學期清單，學期超過 4 個時支援水平滑動），其餘頁面維持時間篩選與自訂跨距按鈕。

- **番茄鐘介面精簡與跨頁整併（`PomodoroScreen.kt`、`AnalyticsScreen.kt`、`AnalyticsViewModel.kt`、`SyncScreen.kt`、`SyncViewModel.kt`）**：
  - **統計併入分析頁**：將今日番茄鐘次數、專注時長與超時／提前偏差摘要移至「統計」第 1 頁（達成）下方的 `TodayPomodoroStatsCard`。
  - **設定併入設定頁**：將「長休息自動循環」與「專注中免打擾提醒（含系統勿擾跳轉）」併入設定頁 `PomodoroAndGoalsSettingsCard`，並移除番茄鐘 TopAppBar 的自訂時長按鈕。
  - **番茄鐘極簡與放大操作**：保留 **循環次數（下拉選單）** 與 **背景音場**；放大模式切換列（`56.dp`）、計時圓環（緊湊 `284.dp` / 寬螢幕 `288.dp`、數字 `56.sp`）與主控按鈕群組（「開始／暫停／繼續」`176×68.dp`、兩側圓形鈕 `60.dp`）；將關聯任務簡化為僅顯示事件名稱（或「自由專注」）的下拉選單。

- **統計分頁 Robolectric 測試修復（`StudyPlannerTest.kt`）**：新增 `waitForTagExists` 輔助函式，於統計子頁面捲動區域內的元件先等待存在再執行 `performScrollTo().assertIsDisplayed()`，修復 2 項 CI 單元測試失敗。

- **番茄鐘下拉選單精簡並排（`PomodoroScreen.kt`）**：將「關聯任務」與「循環次數」兩個下拉選單縮小為 `48.dp` 緊湊造型並排在同一列，同時微調垂直間距，讓手機直式畫面無需上下捲動即可完整操作。

- **Release 工作流程恢復自動觸發與缺少 Secrets 明確報錯（`.github/workflows/android-release.yml`）**：恢復 `push.branches: [ main, master ]` 觸發條件，若缺少簽章 Secrets 會直接失敗並列出缺少項目，避免誤顯示成功卻未建立 Release。

- **排程時段衝突檢測與完全重複自動清理**：
  - **自動去重**：新增／編輯／批次匯入／備份還原及進入時程頁時，系統會比對所有欄位完全相同的排程，自動將重複項目刪到剩一筆（優先保留已同步本機日曆或較早建立的項目），並防止重複匯入。
  - **時段衝突提醒**：未完成排程卡片會顯示「衝突 N」徽章；新增／編輯與 CSV/JSON 批次匯入預覽中也會即時提示時段重疊與重複略過項目。

- **全面體驗優化、專屬本機日曆去重、字體與架構模組化（2026-12）**：
  - **字體與語系**：英數改用內嵌 **Google Sans Flex**，繁體中文透過 `zh-Hant-TW` 語系指定交由系統 **Noto Sans CJK TC** 呈現（避免下載僅含拉丁子集的字型或暴增 APK 容量）；語系設定檔對齊為 `zh-Hant-TW` 並補上衝突／去重字串資源。
  - **小工具與自動備份升級**：桌面小工具改用僅查詢當日專注紀錄的高效 DAO 查詢，並於任務、番茄鐘、目標與備份變更後即時更新；定期自動備份改為同日覆寫並自動保留最新 7 份檔案。
  - **衝堂／撞課提示與專屬日曆重複清理**：新增課表衝堂、單日任務撞課（略過超過 24 小時的長週期專案）檢測，於課表、時程清單、月曆與甘特圖同步顯示標記，並於篩選器提供「掃描並清理重複排程」按鈕；同步與掃描時也會自動清理 **App 專屬本機日曆（`StudyPlanner`）** 內的完全重複事件（絕不修改個人或外部日曆）。
  - **模組化與測試補強**：拆出設定對話框、課表表單與番茄鐘覆蓋元件，並補齊課表衝堂、任務撞課、日曆重複清理、自動備份保留策略、今日專注查詢與手動掃描按鈕測試。

- **本機日曆同步完全重複全面整理與移除撞課顯示（2026-12）**：
  - 同步時會先整理完全相同的重複排程，上傳或重建時若本機日曆已有完全相同的未連結事件會直接連結而不重複建立，並清理專屬本機日曆與已選取之可寫入同步日曆內部與跨日曆的完全重複事件（唯讀日曆維持不動）；月曆顯示也會自動合併完全相同的事件與任務。
  - 已隱藏時程清單、月曆與甘特圖上的「撞課」提示（保留課表內的「衝堂」與任務之間的「衝突」提示）。

- **全同步日曆重複清理嘗試與長按多選批量編輯排程（2026-12）**：
  - 清理重複日曆事件時會嘗試處理所有專屬、已選取與可見的本機日曆（不再預先略過標記為唯讀的日曆）；若部分外部／訂閱日曆遭 Android 系統權限限制無法刪除，會安全保留並於同步／掃描提示中明確顯示「系統限制未刪 N 筆」。
  - 時程清單與月曆視圖皆新增**長按多選模式**（含震動回饋、頂部已選取數量與全選／取消全選列、支援返回鍵退出），底部操作列可一鍵開啟**批量編輯**（彈性修改類型、優先順序、課程名稱、完成狀態、本機日曆同步，未勾選欄位維持原狀並自動去重）、批量切換完成狀態，或確認刪除並支援多筆「復原」。

- **架構模組化、互動整合與上架整備（2026-12）**：
  - **無障礙 48dp 觸控補齊**：為統計頁自訂時間跨距清除鈕與課表學期／星期膠囊補齊最小 `48.dp` 觸控範圍。
  - **小工具與快捷圖塊互動升級**：桌面小工具的每筆待辦現在可直接點擊開啟並綁定該任務的番茄鐘；系統快捷圖塊（Quick Settings Tile）支援直接切換計時開始／暫停並顯示剩餘時間與狀態。
  - **M3 Expressive 分割按鈕與共享轉場**：時程右下角「新增排程」升級為 `SplitButtonLayout`（一鍵展開批次匯入與類型管理），並以 `SharedTransitionLayout` 串接任務專注按鈕與番茄鐘關聯任務的視覺轉場。
  - **大型檔案拆分與系統備份規則**：拆細設定頁區塊（`SyncAppearanceSection`、`SyncCalendarSection`、`SyncPomodoroAndBackupSection`）與 `ScheduleViewModel` 委託類別（`ScheduleBatchImportDelegate`、`ScheduleCalendarDelegate`）；完善 `data_extraction_rules.xml`、`backup_rules.xml`（採白名單僅備份資料庫與偏好設定，自動排除過期計時暫存）與 `proguard-rules.pro`。
  - **測試補強**：新增 `StudyPlannerEnhancementsTest.kt` 驗證小工具 Intent、快捷圖塊直接控制、自動備份排程、分割按鈕、共享轉場與 48dp 觸控目標。
- **全站 UI/UX 健檢與資料矛盾修正（2026-12）**：
  - 修正統計摘要「本週已超越目標」誤判，明確標示「近 N 天」與「本週（週一至週日）」區間差異。
  - 強化今日時間軸與月曆視圖的去重與合併策略，避免重複顯示或教室資訊衝突。
  - 改善時程浮動工具列隨捲動自動收合與底部留白、各視圖（今日／清單／月曆／甘特圖）獨立保存捲動位置避免切換偏移與殘影、移除重複篩選入口、將重複掃描移至新增排程展開選單、修復「順延」按鈕直排換行、精簡概覽重複進度條與任務標籤、改善甘特圖左側欄寬與短任務條樣式，並將類型「兜底」改為「預設」。
  - 修正番茄鐘背景音場音量滑桿色彩與滿度顯示問題；關聯任務改為支援搜尋與完整標題的可展開底部面板，並統一「每 N 次長休」措辭。
  - 課表統一使用中文時長格式、重排週視圖工具列防止「分享」截斷並補上橫向滑動提示；統計頁將篩選列移至頂部緊湊下拉列以釋放閱讀空間、為趨勢長條圖補上 Y 軸刻度、低進度改用一般線性條、優化補登專注紀錄彈窗排列，並讓學分卡片可直接點擊前往課表編輯。
  - 設定頁將通知與日曆權限合併為單張「系統權限狀態」列表卡片，並統一全站全形括號與調色盤辨識度。
  - **類型管理視窗排版與測試穩定性修復**：將「管理排程類型」表單整合進可捲動清單並支援編輯自動捲動至頂部，改善窄螢幕與開啟鍵盤時的可視空間，並修正時程甘特圖捲動與學期刪除測試的資料隔離。
- **全面 UI/UX 與核心功能擴充（2026-12，不含 AI 助理）**：
  - **今日時間軸、空檔檢視與間隔複習**：時程頁面新增「今日」統一時間軸，整合當日課表、待辦與空檔卡片（支援手動快速新增，已移除自動排程功能），並於任務編輯器新增「艾賓浩斯間隔複習」一鍵建立複習排程。
  - **番茄鐘專注與自動化升級**：支援自動切換系統勿擾模式（開始專注啟用、結束／暫停還原）、螢幕常亮、嚴格專注（切換至背景自動暫停提示）、綁定任務 48dp 快速完成按鈕與每日目標達標即時徽章／橫幅。
  - **課表與小工具互動強化**：支援學分統計、缺席加減追蹤與預警、目標分數、空堂「+ 排入學習」快速手動安排、週課表 PNG 長圖匯出／分享，以及桌面小工具直接勾選任務完成與切換番茄鐘狀態。
  - **統計雙欄與新手引導**：寬螢幕統計頁面升級為雙欄佈局，新增課程學分與專注時數對照卡、手動補登專注紀錄與週報分享／CSV 匯出；於時程與設定頁面加入非侵入式三步驟新手引導精靈（並補充對應 Robolectric 單元與 UI 測試）。
- **互動體驗升級、移除自動排程與 Room v9（2026-12）**：
  - 移除自動排課／智慧空檔排程功能，保留被動空檔檢視（`FreeGapFinder`）。
  - 新增課表與排程雙向聯動、甘特圖拖曳改期與雙指縮放、月曆衝突圓點與一鍵順延 1 天、雙週重複與任務範本庫（Room v9 `task_templates`）。
  - 新增番茄鐘共享轉場與呼吸光暈、「被打斷」干擾紀錄（Room v9 `distraction_logs`）、考前複習預測與排程健康度、每週學習回顧 PNG 匯出／分享與週日通知、分心原因／時段分析及多學期課時趨勢比較。
  - 修復 `StudyPlannerEnhancementsTest` 整合測試與 `StudyPlannerTest` 舊版資料庫遷移測試（補齊 `MIGRATION_8_9`）。

- **Kotlin Multiplatform Windows 桌面版（2026-12）**：
  - 專案重構為 `:shared`（共用資料庫、領域邏輯、ViewModels、完整五大分頁 UI 與跨平台資源）、`:app`（Android 專屬功能）與 `:desktopApp`（Windows 桌面版）。
  - Windows 版支援系統匣駐留、即時倒數提示、Toast 桌面通知、視窗保持最上層、關閉視窗縮至系統匣、本機合成專注白／粉／褐噪音與提示音、原生檔案對話框（CSV／JSON／ICS／PNG），以及 `windows-release.yml` 自動打包 `.msi` / `.exe` 安裝檔。
  - 新增桌面端資料庫／備份／偏好設定測試（`DesktopSharedTests`）與桌面番茄鐘控制器測試（`DesktopPomodoroControllerTest`）。

- **即時跨裝置同步與自動編譯 Windows `.exe` 至 Release（2026-12）**：
  - 導入 Firebase Firestore 即時跨裝置同步（Android 與 Windows 桌面版互通），涵蓋任務、分類、範本、課表、番茄鐘紀錄、分心紀錄、偏好設定與進行中番茄鐘倒數狀態；首次登入自動合併本機與雲端資料，離線衝突跳出視窗由使用者手動選擇保留本機、採用雲端或兩者都保留。
  - Room 資料庫升級至 v10（`MIGRATION_9_10`），新增 `sync_conflicts` 衝突表與跨裝置識別欄位；修正舊版遷移（`MIGRATION_4_5`/`MIGRATION_8_9`）確保既有裝置可安全升級至 v10。
  - 新增桌面端同步與衝突合併單元測試（`CloudSyncTests`），Android 71 項 Robolectric 測試與桌面端 JVM 測試皆全數通過，並完成 Firestore 安全規則部署。
  - 更新 `.github/workflows/android-ci.yml`，在 `windows-latest` 自動編譯 Windows `.exe` 安裝檔，並將 Android APK 與 Windows `.exe` 一併自動發布至 GitHub Release。

## 待處理後續事項
1. **Release 混淆實測**：於正式環境執行 `./gradlew :app:assembleRelease`（含 R8 與簽章金鑰）進行實機驗證。
2. **Windows 安裝檔實測**：推送 `v*` 標籤或手動觸發 `windows-release.yml` 產出 Windows `.msi` 與 `.exe` 安裝檔並於實機驗證。
3. **多語系與套件命名空間（依需求選做）**：若未來規劃多語系或對外發布，可再視需求抽離介面字串至 `strings.xml` 及重構 `com.example` 套件路徑。
