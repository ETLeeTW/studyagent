# 學程規劃 Material 3 Expressive 全面視覺與互動精進計畫

參考 Material 3 Expressive 設計指南，為「學程規劃」五大分頁導入更具情感張力、空間層次與彈性物理動效的界面系統——涵蓋展開式懸浮動作選單、拆分按鈕、多邊形變形幾何計時外框與載入器、強調排版與表面色階對比、隨捲動收合的懸浮工具列，以及全新膠囊軌跡長條圖。

### User Review & Critical Decisions

> [!IMPORTANT]
> 以下設計範圍與核心方向已依據您的回覆確認；未選擇之視覺張力項目已套用推薦預設值，確認計畫後即可開始實作：

- **Confirmed Decision 1 — 覆蓋五大分頁一致精進**：統一升級「時程」、「番茄鐘」、「課表」、「統計」與「設定」的視覺語言、表面色階（Tonal Surface Hierarchy）、強調字體排印與彈簧物理動效，確保跨分頁操作體感連貫。
- **Confirmed Decision 2 — 全數導入 M3 Expressive 核心元件與圖表做法**：全面引入展開式 FAB 選單（FAB Menu）、拆分按鈕（Split Buttons）、多邊形變形載入指示器、捲動感應懸浮工具列、高對比標題與數據字階，並依照 M3 Expressive 視覺比例與色彩對比原則重塑統計長條圖。
- **Default Choice 3 — 視覺風格採「鮮明均衡」**：在保持課業文字高可讀性的前提下，放大關鍵數字與區塊標題的視覺對比，運用柔和而清晰的色階表面區分主次卡片，並搭配輕快不搶戲的彈簧（Spring）反饋。
- **Confirmed Decision 4 — 時程與番茄鐘重點改版方向**：時程頁底部改採可隨捲動收合的懸浮工具列搭配可展開多選項 FAB 選單；番茄鐘主計時與全螢幕模式導入隨專注／休息／倒數狀態平滑變形的多邊形幾何計時外框。

---

### 1. Overview & Core Concept

- **What It Does**：將原本偏平面保守的 Material 3 工具界面，升級為兼具功能效率與視覺活力的 Material 3 Expressive 學習工作台——透過幾何形狀變化、物理彈簧回彈與明確的色彩對比，讓高頻操作（新增排程、切換專注狀態、判讀學習長條圖、管理課表）更直覺且更具正向回饋。
- **Target Audience / Persona**：每天長時間使用排程、番茄鐘與課表管理學業的學生與自學者，需要一眼看清重點資訊並享受流暢不單調的日常操作體驗。
- **Key Value**：在不增加任何冗餘步驟的前提下，用視覺層次與微互動快速引導視線焦點（關鍵倒數、當日焦點長條、主要動作按鈕），同時維持無障礙 `48.dp` 最小觸控區域與清楚的資料辨識度。

---

### 2. User Experience & Visual Design

- **Key User Flows（五大分頁全面升級）**:
  1. **時程分頁 — 隨捲動收合的懸浮工具列與展開式 FAB 選單**：
     - 頁面底部配置懸浮膠囊工具列（Floating Toolbar），向下瀏覽排程清單時自動平滑收縮次要捷徑以讓出閱讀視野，向上捲動或停留時輕快彈回。
     - 工具列內主動作為可切換狀態的 FAB 選單按鈕（Toggle FAB）：點擊展開帶彈簧階梯動畫的動作膠囊列，整合「新增排程」（保留單擊直覺開表）、「批次貼上／匯入排程」與「管理任務類型」；點選任一項或外部遮罩即收合並開啟對應操作。
     - 頂部總覽 Hero 卡放大待辦關鍵數字字階與色彩對比，搭配更立體的表面層級與波浪式完成度進度條。
  2. **番茄鐘分頁 — 變形幾何計時外框與形狀變換控制列**：
     - 計時圓環外層新增「多邊形變形幾何外框（Morphing Timer Frame）」：在「專注中」呈現穩定柔和的圓角花瓣／多邊形緩慢呼吸微轉，進入「短／長休息」時過渡為更舒展的圓潤餅乾形（Scallop），於「倒數最後衝刺」與「超時」狀態收緊稜角與加速脈動提示，主畫面與全螢幕專注模式同步生效。
     - 計時進行、切換模式或儲存紀錄中的載入狀態，一律改用「多形狀循環變形載入器（Contained / Uncontained Morphing Loader）」，並以形狀變化按鈕組呈現模式與控制操作。
  3. **統計分頁 — M3 Expressive 膠囊軌跡長條圖與視覺層級重塑**：
     - **每日專注趨勢長條圖**與**每週課時長條圖**全面對齊 M3 Expressive 圖表風格：改採圓潤膠囊式背景軌道（Pill Track）、高飽和圓頂長條搭配頂部峰值圓點標記、橫跨圖表的虛線目標／日均參考基準線。
     - 點選任一日或當日長條時，以彈簧動效寬度微幅膨脹並切換為高對比亮色，同時於上方或選中欄位浮現等寬數字（Tabular Mono）膠囊數據標籤，清楚顯示實際分鐘數、次數與偏差；同時完整保留既有「專注分析／任務與課表」分區與近期 3 筆摺疊清單結構。
  4. **課表分頁 — 拆分按鈕（Split Button）整合課表高頻操作**：
     - 課表頂部動作區導入 M3 Expressive 拆分按鈕：左側主按鈕一鍵觸發「新增課程」，右側相連且會在開啟時旋轉並由方形轉圓角的展開按鈕，開啟快速選單（「匯入 CSV 課表」、「學期管理與整學期刪除」），將分散的多顆按鈕收斂為一眼可辨的主從操作組。
     - 週課表時段塊與當日課表卡片同步導入更清楚的表面色階對比與今日時段強調光環。
  5. **設定分頁 — 表面色階卡片與多形狀載入／同步拆分按鈕**：
     - 同步與本機備份區採用「拆分按鈕」與更明確的表面階層卡片（以淺至深的 tonal surface 區隔「本機日曆同步」、「提醒與專注設定」、「完整備份與還原」）；同步進行中展示容器化多形狀變形載入器，滑桿與開關調整即時伴隨彈簧與數值徽章反饋。

- **Visual Identity & Theme**:
  - *Aesthetic Direction*：Vibrant Scholarly Expressive（鮮明均衡的學院派 Expressive）——用飽和但不刺眼的普魯士藍、赤陶橘、鼠尾草綠結合柔和幾何切角與圓潤膠囊，擺脫千篇一律的灰階清單外觀。
  - *Color Palette & Mood*：擴充現有主題色階系統，為淺色與深色模式建立明確的 5 階表面層次（背景畫布、低階容器卡片、標準卡片、高階互動膠囊與強調焦點容器），確保懸浮工具列、圖表軌道與拆分按鈕之間擁有清晰而不依賴厚重邊線的層次對比。
  - *Typography & Hierarchy*：強化強調字階（Emphasized Display / Headline）與一般內文的字重與字距對比；計時器倒數、統計 Hero 核心數值與長條圖座標徽章全面採用等寬數字（Tabular Numerals），避免跳秒或選取切換時文字抖動。
  - *Component Styling & Layout*：建立統一的 Expressive 幾何形狀庫（柔和四角／八角星芒、四葉草、圓潤餅乾形、膠囊與圓角矩形）供載入器、按鈕外框與計時邊框插值變形使用；維持平板寬螢幕雙欄自適應與 `48.dp` 最小點擊熱區規範。

- **Interactive Feedback & Motion**:
  - **空間物理 vs. 視覺特效雙軌彈簧（Spatial vs. Effects Motion）**：位移、展開收合、長條膨脹與按鈕形狀變換使用帶適度回彈的 Spatial Spring；透明度、顏色過渡與外框光暈使用無過衝的 Effects Spring，兼具活潑感與清晰度。
  - **觸控與選取形變（Shape Morph on Press / Select）**：拆分按鈕展開箭頭旋轉且外角由圓角微調為全圓、分段切換與圖表選中柱體於點按瞬間給予微幅縮放與水波紋反饋。

---

### 3. Key Product Decisions & Trade-Offs

- **Decision 1 — 在現有穩定 Compose BOM（`2024.09.00`）架構內實作可擴充的 Expressive 元件庫**
  - *Chosen Approach*：延續目前經過驗證的 Compose 與 Material 3 依賴版本，在共用介面元件層以 `Canvas` 幾何路徑插值、自訂 `Shape` 與物理彈簧動畫建構 FAB Menu、Split Button、Scroll-Collapsing Floating Toolbar、Multi-Polygon Morphing Loader 與 Expressive Bar Chart。
  - *Why*：不貿然升級至尚在 Alpha 測試階段的 Material 3 實驗版本，可避免與現行 AGP、Kotlin、Room 及測試框架產生依賴衝突或編譯不穩，同時能精準調校符合「學程規劃」色彩與測試識別標記（`testTag`）的元件細節。
  - *Alternatives Considered*：強行升級至 Material 3 `1.4/1.5` Alpha 依賴以呼叫實驗性 API——風險高且部分元件（如特定圖表樣式與番茄鐘幾何計時框）仍須自訂實作，得不償失。

- **Decision 2 — 圖表與計時外框的形變繪製採純向路徑插值與圖層分離**
  - *Chosen Approach*：為多邊形幾何外框設計可重複使用的極座標／貝茲曲線路徑產生與線性插值器，並將外層幾何變形外框、進度弧線與中央文字拆為獨立重組區塊（避免計時每秒跳動重算整個多邊形路徑）。
  - *Why*：維持計時畫面 60fps 流暢度且不消耗額外電量；統計長條圖則採點擊選取即刻反映於 `Canvas` 與上方膠囊提示列，兼顧動畫表現與高可讀性。
  - *Alternatives Considered*：引入大型第三方圖表套件——無法呈現與本 App 主題色彩、偏差雙色標記及 M3 Expressive 膠囊軌道完全一致的細部視覺效果。

- **Decision 3 — 確保既有無障礙與自動化 UI 測試識別契約（`testTag`）零破壞**
  - *Chosen Approach*：將既有的高頻操作識別標記（如 `add_task_fab`、`open_csv_import_button`、`add_course_button` 等）無縫保留在展開選單觸發項或拆分按鈕的對應互動節點上，確保所有操作對螢幕閱讀器與既有 UI 測試完全可達。
  - *Why*：避免視覺改版導致既有 24+ 項端對端單元與 Compose UI 測試失敗或失去鍵盤／語音導覽相容性。
  - *Alternatives Considered*：將次要按鈕隱藏在必須點擊後才產生的動態 Popup 內且移除原識別標記——會造成測試相容性斷裂且降低快速操作效率。

---

### 4. Technical Architecture & Data Strategy *(Technical Reference)*

- **Architecture & Component Diagram**:

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                  M3 Expressive Design System Foundation                    │
│  Tonal Surface Steps (5 階色階) │ Emphasized Typography (強調+等寬數字)   │
│  Expressive Motion (Spatial/Effects Springs) │ Polygon Shape Morpher      │
└──────────────────┬─────────────────────────────────────────────────────────┘
                   │ 提供統一形狀插值、色階、字級與彈簧規範
                   ▼
┌────────────────────────────────────────────────────────────────────────────┐
│                 Reusable Expressive Component Primitives                   │
│  • ExpressiveFloatingToolbar + ToggleFabMenu (隨捲動收合 + 階梯展開選單)   │
│  • ExpressiveSplitButton (主動作 + 旋轉變形展開子選單)                     │
│  • ExpressiveMorphingIndicator (多幾何循環變形與容器化載入器)              │
│  • ExpressiveCapsuleBarChart (膠囊軌跡 + 峰值標記 + 彈簧選取膨脹)          │
└──────┬───────────────┬───────────────┬────────────────┬────────────────────┘
       │               │               │                │
       ▼               ▼               ▼                ▼
┌─────────────┐ ┌─────────────┐ ┌─────────────┐ ┌────────────────────────────┐
│ Schedule    │ │ Pomodoro    │ │ Analytics   │ │ Timetable & Settings       │
│ • 捲動偵測  │ │ • 幾何外框  │ │ • 專注長條  │ │ • SplitButton 課程/學期/   │
│   收合工具列│ │   依狀態變形│ │ • 課時長條  │ │   CSV 匯入/備份同步        │
│ • 展開 FAB  │ │ • 全螢幕同步│ │ • Hero 強對比│ │ • 表面色階分層卡片與滑桿   │
└─────────────┘ └─────────────┘ └─────────────┘ └────────────────────────────┘
```

- **Data Model & State**:
  - 本次精進聚焦於視覺系統、互動元件與手勢物理層，**無須更動任何 Room 資料庫結構（維持 v5）或 DataStore 儲存欄位**，既有學習排程、課表、自訂類型與番茄鐘背景計時續航邏輯完全不受影響。
  - **介面臨時狀態（UI-only State）**：
    - 時程頁新增 `LazyListState` 捲動方向追蹤與 `isFabMenuExpanded` 布林狀態，控制懸浮工具列收合與 FAB 展開選單；開啟任何表單或切換分頁時自動收合。
    - 統計長條圖新增平滑選取寬度比例動畫狀態與峰值索引標記，預設高亮最近一筆有資料的日期或今日。
    - 番茄鐘新增「計時階段目標形狀參數組」（專注瓣數／圓角權重、休息舒展權重、倒數最後 60 秒／超時緊湊權重與緩慢旋轉角度狀態），驅動外層幾何框平滑變形。

- **Interactive Component & State Mapping**:
  - **Expressive Shape Morpher（共用幾何度量與繪製層）**：定義標準化極座標多邊形輪廓（例如圓角四邊、4 葉四葉草、8 瓣餅乾、10 芒柔和星形與膠囊形），提供 `0f..1f` 連續點位插值產生 `Path`，同步支援純圖示載入器（取代單調轉圈）與可容納中心內容的計時外框。
  - **Floating Toolbar + FAB Menu（時程頁）**：透過 `rememberLazyListState` 結合 `derivedStateOf` 偵測捲動方向；向下捲動時平順收窄工具列次要項目、向上回捲時彈回；FAB 主切換鈕採用點擊變形為關閉「×」並由下往上依序展開最多 3 個膠囊動作項（「新增排程」、「批次匯入」、「管理類型」），按下「新增排程」或未展開時的快速動作皆維持完整可用性與 `48.dp` 最小點擊面積。
  - **Split Button（課表與設定頁）**：由共用容器內的前置主要按鈕與後置附屬選單觸發鈕組成，中間保留細微 tonal gap；點擊右側按鈕時箭頭旋轉 `180°`、按鈕圓角隨彈簧收斂成圓形並開啟精簡下拉選項清單（含無障礙語意與對應操作回呼）。
  - **Expressive Bar Charts（統計頁）**：`DailyFocusBarChartCard` 與 `WeeklyCourseLoadChartCard` 升級為統一膠囊軌跡長條圖元件，具備圓頂膠囊前景柱、峰值圓點提示、點擊柱體彈簧增寬與對比升色、明確的虛線基準線，以及跟隨選取欄位更新的等寬數字焦點摘要膠囊。
  - **文件同步與驗證**：實作完成後，同步更新開發者索引與人類說明文件（記錄新增之 Expressive 共用元件、設計 Token 與頁面互動變動），並執行編譯與完整 Robolectric UI／單元測試驗證五大分頁切換、捲動收合、FAB 展開選單、拆分按鈕、長條圖與番茄鐘計時功能皆全數通過。
