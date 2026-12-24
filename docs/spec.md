# spec.md：無經驗學生實習搜尋引擎

> 依據：Google Doc〈Data Structure Project Proposal：無經驗學生實習搜尋引擎〉（2026-12-03 版），以及老師 project 投影片的 Stage 1～6 評分標準。2026-12-06 起 Stage 6 依老師的新版清單改為「Mobilize」，原本的 LLM 比較改為 Stage 7（本組延伸）。
> v2（2026-12-04）已定案的決策：
> 1. 支援中文與英文頁面，範圍仍是台灣。
> 2. 子頁面分數改用平均（§6.7）。
> 3. 加入地區與期別的優先排序（§6.8、§6.9）。
> 4. 搜尋 API 使用 Tavily Search API（§5.2），已確認 Stage 3 可以使用。
> 5. 介面改為網站（Stage 5），不做 Swing（§8）。

---

## 1. 範圍

| 項目 | 規格 |
| --- | --- |
| 使用者 | 沒有相關工作經驗、正在找暑期或學期實習的大學生 |
| 內容範圍 | 台灣的實習頁面，**繁體中文與英文**；暑期實習與學期實習；**不含**全職工作 |
| 語言 | Java 17（`pom.xml` 的 `java.version`） |
| 框架 / 套件 | Spring Boot 3.3（Web、Thymeleaf）、Jsoup（HTML 解析）、Jackson（Spring Boot 內建，解析 JSON）、JUnit 5 + Mockito |
| 外部服務 | Tavily Search API（§5.2） |
| 部署 | Docker 映像，部署到雲端平台（§8.4） |

不做：其他語言（日文、韓文等）、台灣以外的地區。

---

## 2. 對照老師的 Stage 1～6（另加 Stage 7）

| Stage | 老師要求 | 本專案對應 | 章節 |
| --- | --- | --- | --- |
| 1（30%+）Page Ranking | 給定關鍵字與 URL，依關鍵字出現次數定義分數並排序；每個 URL 輸出 rank、score、**每個關鍵字的出現次數** | `rank-pages` 模式：讀 `data/stage1_urls.txt`，對每頁算 nodeScore，輸出排名表與關鍵字次數表 | §4.1、§6.1～6.6 |
| 2（50%+）Site Ranking | 把網站的所有子 URL 一起計分；每個網站輸出 rank、score，以及**子 URL 的樹狀結構和每個節點的關鍵字次數** | `rank-sites` 模式：每個 URL 建成 Tree（depth 2、每頁最多 5 個子連結），post-order 計算 treeScore；輸出樹狀圖，每個節點附關鍵字次數 | §4.2、§6.7、§7 |
| 3（70%+）Refine the rank of Google | 只給關鍵字，用搜尋引擎找候選 URL，再套用 Stage 2 的排名 | 查詢擴展 → Tavily 搜尋 → 每筆結果建 Tree → 排序；同時顯示 Tavily 的原始名次，用來比較排名變化 | §4.3、§5 |
| 4（80%+）Semantics Analysis | 從找到的網站推導相關關鍵字，再把這些關鍵字丟回 Stage 3 反覆分析 | `RelatedTermExtractor` 從前 10 名網頁的內文擷取相關詞；使用者點擊或「自動延伸一輪」再跑 Stage 3 並合併排序 | §4.4 |
| 5（90%+）Publish online | 把搜尋引擎做成網站或服務 | Spring Boot REST API 加上單頁前端，用 Docker 部署上線 | §8 |
| 6（100%+）Mobilize your search engine | 讓搜尋引擎可以在手機上使用 | 手機版介面＋PWA（可以加到主畫面、像 App 一樣開啟），用部署後的公開網址在手機上展示 | §8.5 |
| 7（延伸）Compare with LLM and Tavily | 把搜尋技巧寫成 prompt，收集 LLM 的輸出並比較 | 同一組測試查詢比較本系統、Tavily 原始排序、Claude（無搜尋、有搜尋），指標見 §9 | §9 |

> Stage 3 的標題雖然是 "Refine the rank of Google"，但已確認可以用 Tavily 作為搜尋引擎。
>
> 老師的 Stage 清單有兩個版本：舊版的 Stage 6 是 "Compare with LLM"，新版（Stage 3～6 為 Re-rank google web sites、Derive relative keywords、Webrize、Mobilize）的 Stage 6 是 "Mobilize your search engine"。2026-12-06 決定：Stage 6 做 Mobilize，LLM 比較保留為 Stage 7。

---

## 3. 名詞

| 名詞 | 定義 |
| --- | --- |
| root | 一個起始 URL（Stage 1、2 由檔案給定；Stage 3 起由 Tavily 回傳），也就是 Tree 的 depth 0 |
| 子頁面 / child | 從某頁擷取的子連結（sub URL、reference link）所指的頁面，depth 1 或 2 |
| nodeScore | 單一頁面依關鍵字算出的分數 |
| treeScore | nodeScore 加上網域加分，再加上子頁面平均分數 |
| 偏好條件 | 使用者選填的「實習地區」與「實習期別」 |
| prefLevel | 一棵樹符合偏好條件的程度（−2～2，顯示用）；排序用的是偏好係數（§6.8、§6.10） |
| round | Stage 4 的延伸輪次；使用者原始查詢是 round 0 |

---

## 4. 功能需求

### 4.1 Stage 1：Page Ranking（`rank-pages`）

- 輸入：`data/stage1_urls.txt`（每行一個 URL，10～15 個，涵蓋官網實習頁、求職平台、心得文、課程廣告）與 ScoreConfig 的關鍵字表。
- **網址由組員人工挑選**，不需要另外寫篩選程式；挑選方式見下方「網址挑選規則」。
- 執行：`java -jar app.jar rank-pages data/stage1_urls.txt`，網站上也有 `/stage1` 頁面可以展示。
- 處理：只讀 root，不展開子連結；依 §6.1～6.6 計算 nodeScore。讀不到或不能用的頁面（HTTP 錯誤、逾時、§7.3）列為「讀取失敗」並寫出原因，排在最後；Stage 1、2 沒有 Tavily，所以不改用 raw_content。

**網址挑選規則**

1. 每一類至少 1 個：公司官網的實習或徵才頁、求職平台的實習頁或實習職缺、政府實習平台、心得文或論壇、課程廣告。干擾類（心得、課程）是用來檢查它們會不會被排到後面。
2. 挑選後先跑一次 `rank-pages`，有「讀取失敗」的網址，依原因處理：
   - 軟 404、內容過少（JavaScript 動態載入）：換成同類型、讀得到內容的網址。
   - 讀得到但內容明顯不對（例如職缺由 JavaScript 載入，只讀到導覽列，關鍵字 0 次）：一樣替換；程式判斷不出這種情況（§7.3）。
   - HTTP 403、防爬蟲驗證頁：網站擋程式讀取，**不嘗試繞過**。可以刻意保留 1 個，用來展示讀取失敗的處理（§11）。
3. 檔案裡用註解寫明每個網址屬於哪一類，以及刻意保留的失敗網址。
4. 2026-12-05 實測：104 回 403（保留 1 個展示失敗）；Yourator 搜尋頁、Shopee 徵才頁、Hahow、TibaMe 需要 JavaScript；Google Careers 學生頁只讀得到外框；國泰世華、富邦的舊徵才網址是軟 404。求職平台改用 Cake 的實習專區與實習職缺頁。這些網站在 Stage 3 起由 Tavily 的 raw_content 補足。
- 輸出（console 表格，並另存 `out/stage1.json`）：

```
Rank  Score  URL
1     36.0   https://careers.example.com/summer-intern
...
[1] https://careers.example.com/summer-intern
    keyword        title  head  body  score
    暑期實習          1     0     0    9.0
    不限科系          0     0     1    3.0
    ...
    年資要求句：0 句（-0）   網域加分：+20
```

### 4.2 Stage 2：Site Ranking（`rank-sites`）

- 輸入：同 Stage 1 的 URL 檔。
- 處理：每個 URL 建一棵 Tree（§7），依 §6.7 計算 treeScore 並排序。
- 輸出：每個網站的 rank、treeScore，以及樹狀結構；**每個節點**都列出各關鍵字的出現次數。

```
#1  treeScore 41.5  https://careers.example.com/summer-intern
└─ [d0] nodeScore 16.0 (+20)  暑期實習 t1 | 不限科系 b1 | 實習津貼 b1 | 實習期間 b1
   ├─ [d1] nodeScore 11.0  /jobs/marketing   實習 t1 | 工作內容 b1 | 應徵方式 b1
   │   └─ [d2] nodeScore 4.0  /apply          應徵方式 h1
   └─ [d1] nodeScore 0.0  /about
```

（`t` = title 次數、`h` = h1～h3 次數、`b` = 內文次數）

- 執行：`java -jar app.jar rank-sites data/stage1_urls.txt`，另存 `out/stage2.json`；網站上有 `/stage2` 頁面與 `/api/stage2`。
- 讀取失敗的子頁面**仍列在樹上**，寫出原因（例：`[d1] 讀取失敗（HTTP 404）  /about`），但不算進父節點的平均（§6.7）。root 讀取失敗的網站 treeScore 為 0，排在最後。
- 每個網站另外列出「讀到的頁數 / 樹上的頁數」，最後一行列出總頁數、失敗頁數與耗時；超過時限時註明部分頁面未讀取。
- 2026-12-05 實測 13 個網址：沒有快取時約 45 秒、讀到約 190 頁；有快取時幾乎即時。

### 4.3 Stage 3：搜尋與排序（主功能）

| 編號 | 功能 |
| --- | --- |
| F1 | 輸入領域或技能，中文或英文都可以（例如「行銷」、「Python」、"marketing"），按搜尋 |
| F2 | 選填偏好：實習地區、實習期別；符合的結果優先顯示（§6.8、§6.9） |
| F3 | 結果清單：排名、標題、網址、來源網域、treeScore、**Tavily 原始名次與名次變化**（例：`Tavily #7 → 本系統 #2 ▲5`）、偏好標籤、語言標籤 |
| F4 | 每筆結果可以展開成樹狀，顯示子連結與每個節點的關鍵字次數（同 Stage 2 格式） |

**F1 輸入規則**：不可空白；去掉前後空白；最多 30 字。

**F2 偏好條件**

| 欄位 | 選項 | 預設 |
| --- | --- | --- |
| 實習地區 | 不限；區域（整個北部、中部、南部、東部、離島）或單一縣市（20 個，見 §6.8）；遠端 | 不限 |
| 實習期別 | 不限、暑期、學期 | 不限 |

- 偏好條件只影響排序，不會把結果刪掉：不符合的結果照樣顯示，只是排在後面。很多頁面沒寫地區或期別，直接刪掉會漏掉好的結果。
- 有設定偏好時，查詢擴展會多送一個查詢（§5.1 的 Q4）。
- 每筆結果顯示偏好標籤：`台北 ✓`、`鄰近：新北`、`暑期 ✓`、`地區不符`、`期別未標示`（前端不顯示「未標示」）。
- 地區選單是一個下拉選單，依區域分組（`<optgroup>`），每組第一個選項是「整個北部」這類區域，下面是各縣市；不做到「區」（內湖區等），因為區名在不同縣市重複（中正區、東區、信義區），頁面也不一定會寫。
- treeScore 低於 `PREF_MIN_SCORE`（預設 10）的結果，不會因為符合偏好而往前排。

**讀懂輸入**（`InputParser`，2026-12-24 加入）：搜尋前先整理輸入，之後的查詢擴展與計分都用整理後的詞。

- 「實習」「實習生」「職缺」「徵才」「intern」這類詞去掉，連在後面的也去（「永豐金控實習」→ 永豐金控）。「校外實習」「海外實習」這種去掉後不是領域的不動。
- 地區、期別轉成偏好：「台北行銷實習」→ 行銷＋台北，「設計 暑期實習」→ 設計＋暑期。選單已經選的優先。「台中銀行」是名稱，不拆。
- 去掉後沒有剩下任何詞時（「實習」「台北 實習」）照原樣搜尋。

### 4.4 Stage 4：相關關鍵字與反覆搜尋

**擷取（RelatedTermExtractor）**

1. 取本輪排序前 10 名的樹，收集 root 與 depth 1 頁面的 title、h1～h3、內文。
2. 產生候選詞：
   - 中文：連續 2～4 個中文字的 n-gram；
   - 英文：轉小寫後取 1～2 個單字的片語，並去掉 stopword（the、and、for……）。
3. 過濾掉：查詢本身的詞（原始輸入、字典翻譯、已點選的相關詞）、ScoreConfig 關鍵字表裡的詞、地區與期別字典裡的詞、純數字、中文停用詞（我們、公司、可以、相關……，含有就丟掉，清單在 `RELATED_ZH_STOPWORDS`）。候選詞拿掉這些已知詞後剩不到 2 個字也丟掉（例如「行銷實習」= 查詢詞 + 關鍵字）。中文候選詞的第一個或最後一個字是虛字、量詞或國字數字（的、與、個、一、三…，清單在 `RELATED_ZH_EDGE_CHARS`）也丟掉：n-gram 切在詞的中間（「的工」「個月」、地址的「三段」）。
   - 2026-12-17 用 18 組查詢檢查：相關詞多半是「參與、協助、使用、團隊、大學、招募、的工、個月」「university、english、email、using、copyright」。停用詞補上這類通用詞、加上虛字規則後，留下的是「作品集、excel、sql、品牌、剪輯、訴訟、kpmg」這類詞。
4. 計分：`df_top(t)` 是候選詞 t 出現在前 10 名中幾個不同的**網站**（同一棵樹的 root 與子頁只算一次）；只保留 `df_top ≥ 3` 的詞。如果長詞和它包含的短詞 df 相同，只保留長詞（例如保留「數位行銷」，丟掉「數位行」）。
   - 2026-12-06 改為按網站計算。實測「行銷」：按網頁算時前 8 個是「政策、管理、研究、葡萄牙、功能、合作、國際、日本」，因為同一網站的 root 和子頁共用導覽列、頁尾，一個網站就能讓 df 到 6；按網站算是「ai、品牌、工具、教育、數位、數據、金融、人工智慧」。
5. 依 df_top 由高到低排序，同分時字數較多的在前，取前 8 個。

**反覆搜尋**

- **手動**（`RelatedCommand`，`/api/search?q=行銷&related=社群經營`）：結果上方以按鈕顯示相關詞，點擊後以「原始輸入 + 相關詞」重新跑 Stage 3，偏好條件不變。查詢相關度（§6.11）仍以原始輸入為準。
- **自動延伸一輪**（勾選框，預設關閉，`expand=true`）：取前 2 個相關詞，各送一個查詢（round 1），新結果用網址去重後建樹、計分，和 round 0 的結果合併重新排序。每筆結果標示來自哪一輪。
  - 延伸查詢是「原始輸入 相關詞 實習」；相關詞已經包含原始輸入時（「數位行銷」包含「行銷」）只用「相關詞 實習」。
  - 相關詞只從 round 0 擷取。round 1 建樹的時限另計（`EXPAND_DEADLINE_MS = 20000`）。
  - round 1 結果的 Tavily 名次是在該延伸查詢中的名次，畫面上不顯示名次變化箭頭。
  - 2026-12-06 實測「行銷」：延伸「ai」「品牌」新增 13 筆，多是單一職缺頁（「AI 行銷實習生」、「品牌行銷實習生徵才」），補足 round 0 偏向職缺列表頁的問題；整次約 25 秒。
- 最多延伸 1 輪（`MAX_ROUNDS = 1`），控制 Tavily 用量與等待時間。

---

## 5. 搜尋流程

```
瀏覽器 ─(GET /?q=… 或 /api/search)→ SearchController / ApiController → Facade.distribute(signal, SearchRequest)
   → SearchCommand
       1. QueryExpander.expand(request)        產生 3～6 個查詢
       2. TavilySearchService.search(q)        每個查詢取 10 筆（有快取）；同時 InternSiteService 讀實習站列表（§5.4）
       3. 依正規化網址用 LinkedHashSet 去重      最多 30 筆，記下 Tavily 原始名次；實習站職缺接在後面
       4. ExecutorService：每筆結果建一棵 Tree  讀 HTML、建子節點、計分
       5. PreferenceMatcher 計算 prefLevel 與偏好係數
       6. BoManager.rank()                     §6.10
       7. RelatedTermExtractor                 §4.4
   → JSON 回傳前端
```

### 5.1 查詢擴展（QueryExpander）

先判斷輸入的語言：含有中文字就視為中文，否則視為英文。再查 `FieldDictionary`，一份約 50 個常見領域、20 家常見公司的中英對照，例如 行銷↔marketing、資料分析↔data analysis、設計↔design、輝達↔NVIDIA、台積電↔TSMC、聯發科↔MediaTek。

| 查詢 | 條件 | 範例（輸入「行銷」，偏好台北、暑期） |
| --- | --- | --- |
| Q1 | 一律 | `行銷 實習` |
| Q2 | 一律 | `行銷 實習生 招募` |
| Q3 | 英文輸入，或中文輸入在字典裡查得到 | `marketing internship Taiwan` |
| Q4 | 有設定任一偏好 | `行銷 暑期實習 台北` |
| Q5 | 一律，只搜尋 Yourator、Cake（`include_domains`） | `行銷 實習生` |

- 英文輸入、字典裡查得到中文時：Q1、Q2、Q4 用查到的中文，Q3 用原本的英文輸入（例：`Marketing` → `行銷 實習`、`行銷 實習生 招募`、`Marketing internship Taiwan`）。
- 英文輸入、但字典裡查不到中文時：Q1 和 Q2 改用英文，例如 `xxx internship Taiwan`、`xxx intern hiring Taiwan`；這時 Q3 和 Q1 相同，只送一次；Q4 用原本的輸入。
- 多個詞的輸入（「nvidia 行銷」「台積電 軟體工程」）整串查不到時逐詞翻譯：轉成英文時中文的詞都要查得到、英文的詞照原樣（`nvidia 行銷` → `nvidia marketing internship Taiwan`）；轉成中文時至少要翻到一個詞（`google marketing` → `google 行銷 實習`）。
- 英文公司名查得到中文時，Q1、Q2 用中文（`NVIDIA` → `輝達 實習`），台灣的實習公告多半寫中文名稱。
- 只設定地區時 Q4 用「實習」，例如 `行銷 實習 台北`。
- 程式語言、工具類（Python、Excel、SQL…）中文頁面也直接寫英文，所以字典裡中文那一側也是英文，查詢會是 `Python 實習`。
- 期別選「學期」時，Q4 用「學期實習」；地區選「遠端」時，Q4 用「遠端」。
- **Q5（求職平台）**：一般搜尋的結果常被心得文、學校公告、課程頁占滿，求職平台上真正的職缺進不了候選。Q5 用 Tavily 的 `include_domains` 只搜尋 `ScoreConfig.PLATFORM_QUERY_HOSTS`（yourator.co、cake.me），字典查不到中文的英文輸入用 `xxx intern`。畫面上的查詢清單寫成「行銷 實習生（求職平台）」。
  - 2026-12-17 Stage 7 評估：「Python」只有 28 個候選頁，有搜尋的 Claude 找到的 5 筆裡 4 筆在 Yourator、1 筆在 Cake，本系統的候選裡一筆都沒有。
  - 實測：限定五個求職平台（含 104、1111、LinkedIn）時，回來的多半是 104 課程頁、Cake 文章、LinkedIn 個人頁與對岸文章，Yourator 一筆都沒有；只限 Yourator、Cake 並用「實習生」時，「Python 實習生」有 4 筆、「設計 實習生」有 5 筆真正的實習職缺。104、1111 的職缺本來就會出現在 Q1～Q4 裡。
- **名稱查詢**（輸入是公司、機構或實驗室，§6.13）：最前面多送 `{名稱} 徵才 官網`；英文名稱或寫明實驗室時再加 `{名稱} 實驗室`。每次多 1～2 credits，領域查詢不受影響。
- 地區選整個區域時，Q4 用該區域的主要城市（`ScoreConfig.REGION_QUERY_CITY`：北部→台北、中部→台中、南部→高雄、東部→花蓮、離島→澎湖），例如 `行銷 實習 台中`；職缺頁很少寫「中部」，用城市名比較找得到。比對時整個區域的縣市都算符合。

### 5.2 Tavily Search API（TavilySearchService）

- 沿用 repo 既有的 `TavilySearchService`（HW8），擴充參數與回傳欄位。
- Endpoint：`POST https://api.tavily.com/search`，Header 帶 `Authorization: Bearer <API key>`。
- Request body：

```json
{
  "query": "行銷 實習",
  "search_depth": "basic",
  "topic": "general",
  "country": "taiwan",
  "max_results": 10,
  "include_raw_content": "text",
  "include_answer": false
}
```

- Q5 另外加 `"include_domains": ["yourator.co", "cake.me"]`；其他查詢不放這個欄位，原本的快取檔名才不會變。

- 回傳 `results[]` 中取用：`title`、`url`、`content`（摘要）、`raw_content`（整頁純文字）、`score`。
- **Tavily 的 `score` 不參與我們的排序**，只用來記錄「原始名次」，讓 F3 和 Stage 7 可以比較。
- **raw_content 的用途**：Jsoup 讀不到頁面時（403、逾時、JavaScript 動態載入），root 改用 raw_content 當內文、`title` 當標題計分；raw_content 也沒有時，才用 `content` 摘要。
- **不使用** Tavily 的 `/crawl`、`/map`。子連結必須由我們自己的 HTMLHandler 擷取並建成 Tree，這是 Stage 2 的評分重點。
- **用量**：basic search 每次 1 credit。一次查詢 3～6 個查詢；開自動延伸再加 2 個。免費方案每月的 credit 上限以 Tavily 官網為準，開發時一定要開快取。
- **快取**：以「查詢 + 參數」的 SHA-1 雜湊為檔名，存到 `cache/tavily/<hash>.json`，有效期 7 天。
- **API key**：沿用 HW8 的設定，`application.properties` 的 `tavily.apiKey=${TAVILY_API_KEY:}`，也可以放在根目錄的 `secret.properties`。`secret.properties`、`.env`、`cache/` 都在 `.gitignore`，不可 commit。
- **相關搜尋**：Tavily 不回傳 related searches，所以 Stage 4 一律用 §4.4 的方法，從網頁內容自己擷取。這也比較符合老師寫的 "derive relative keywords from the discovered Web sites"。

### 5.3 網址正規化與去重

- 去掉 `#fragment`、結尾的 `/`、追蹤參數（`utm_*`、`fbclid`、`gclid`、`ref`）與語言參數（`locale`、`lang`、`hl`、`hsLang`，同一頁的不同語言視為同一頁）；參數名稱不分大小寫；scheme 和 host 轉小寫。清單在 `ScoreConfig.DROP_QUERY_PARAMS`。
- 2026-12-05 實測：Cake 的導覽列連結都帶 `?ref=…`、每頁都有 `?locale=ja` 等語言版本，Appier 官網帶 `?hsLang=en`；不去掉時同一頁會被讀好幾次。
- 用 `LinkedHashSet<String>` 去重，保留第一次出現的順序；Tavily 原始名次以第一次出現時為準。
- 合併順序：各查詢的結果**輪流取**（Q1 第 1 名、Q2 第 1 名、Q3 第 1 名、Q4 第 1 名、Q1 第 2 名…），取滿 30 筆為止。依序接在一起的話，Q1～Q3 就可能佔滿 30 筆，Q4（偏好）的結果會全部被擠掉。Tavily 原始名次就是合併後清單中的名次。
- 心得文與文章頁（只看 Tavily 的標題與網址就判斷得出來的，§6.11 前兩條）排在所有其他結果後面，名額不夠時先捨棄。2026-12-23：「PM」第 5～9 名是文章，Q5 的職缺被它們擠出 30 筆候選；改完後 13 組評估查詢的 P@5 0.431 → 0.446（「行銷＋台北＋暑期」的 Cake 社群行銷實習生回到第 2 名）；「PM」前 5 名仍只有 1 筆適合，候選裡的 PM 職缺本來就少。
- 曾試過 Q5 要 20 筆（2026-12-23，13 credits）：Tavily 回的不是原本 10 筆再多 10 筆，而是另一組結果，原本前 10 筆的好職缺（Cake 社群行銷實習生、SWAG 行政工讀生）不見了；輪流取時 Q5 也只有前 6～8 筆進得了候選。P@5 0.446 → 0.338，維持 10 筆。
- 部分查詢失敗（API 錯誤而且沒有快取）時，用其他查詢的結果繼續，`meta.failedQueries` 列出失敗的查詢；全部失敗才回 503（§11）。

### 5.4 直接讀取的實習站（InternSiteService）

2026-12-24 加入。「設計」的候選幾乎都是已下架或停止招募的職缺，試了 7 次 Tavily 查詢也找不到開放中的，所以另外讀一個公開的職缺列表：**大港青年實習站**（高雄市政府青年局，youth.kcg.gov.tw）。

- 用 Jsoup 讀 4 個主題的列表（設計、行銷管理、財會、軟體科技，每頁 50 筆），挑出職稱同時有查詢詞與實習詞的職缺，最多 `INTERN_SITE_MAX_POSTINGS`（5）筆。每次查詢都做，不扣 Tavily credit。
- 接在 Tavily 的 30 筆候選後面，不佔它的名額；網址重複的不加。`tavilyRank` 是 0，表示不是 Tavily 找到的，畫面不顯示 Tavily 名次。
- 計分、排序、偏好、過期判斷和其他結果完全相同，沒有加分。只有高雄的職缺，選其他地區時由地區偏好係數降低（§6.8）。
- 標題用列表上的「職稱（公司）」，因為每個職缺頁的 `<title>` 都是網站名稱。
- 職缺頁不展開子連結（`INTERN_SITE_MAX_DEPTH` = 0）：內容都在同一頁，而且同一網站每秒只能讀一頁，5 筆職缺的子頁會佔住執行緒。空快取搜尋「設計」，展開兩層時只讀到 107 頁，不展開時 241 頁，沒有實習站時 310 頁。
- 和 Tavily 查詢同時進行，最多等 `INTERN_SITE_DEADLINE_MS`（10 秒）。逾時或有列表讀不到時，用已經讀到的列表繼續；沒讀完的在背景讀完存進快取。

---

## 6. 計分

所有數值都放在 `ScoreConfig`。以下是初始值，第 14 週用測試查詢調整。

### 6.1 前處理

- 文字先做 Unicode NFKC 正規化（全形英數字轉半形），英文轉小寫。
- 中文關鍵字用子字串比對；英文關鍵字用字邊界比對，避免 `intern` 比對到 `internal`、`international`。實作上用 `(?<![a-z0-9])…(?![a-z0-9])`，效果等同 `\b`，但不受 Java 版本對 `\b` 與中文字邊界判定不一致的影響（JDK 19 前後行為不同）。

### 6.2 關鍵字表

| 組別 | 中文 | 英文 | 權重 w |
| --- | --- | --- | --- |
| 核心詞 | 實習、實習生、暑期實習、學期實習、在學生 | intern, internship, summer internship, student | 3 |
| 條件詞 | 無經驗可、不限科系、不拘經驗、歡迎新手 | no experience required, entry level, all majors, fresh graduates welcome | 3 |
| 資訊詞 | 實習津貼、時薪、實習期間、工作內容、應徵方式 | stipend, hourly, duration, responsibilities, how to apply | 2 |
| 干擾詞 | 心得、課程、補習、教學、懶人包 | review, course, tutorial, bootcamp | −2 |

**長詞優先**：同一種語言的關鍵字依長度由長到短比對。一段文字被長詞比對到之後，那些字元位置標成已使用（`boolean[] used`），短詞就不會再算一次。例如「暑期實習」算過後不再算「實習」；"summer internship" 算過後不再算 "internship"。

### 6.3 位置加權與次數上限

| 位置 | 係數 | 次數上限 |
| --- | --- | --- |
| `<title>` | 3 | 無 |
| `<h1>`～`<h3>` | 2 | 每個關鍵字最多 5 次（`HEAD_CAP`） |
| 內文 | 1 | 每個關鍵字最多 10 次（`BODY_CAP`） |

`HEAD_CAP` 是 2026-12-06 加的：搜尋「行銷」時，實習職缺總表 careeros.cc 的 h1～h3 有 47 個「實習」，沒有上限時光這個詞就拿 321 分，排第 1 名（見 `docs/tuning-log.md`）。

### 6.4 年資要求扣分

每找到一句要求經驗的句子扣 5 分（`EXP_PENALTY`）。句型、例外詞與加分條件都在 `ScoreConfig`（`EXP_RULES`、`EXP_EXCEPTIONS`、`EXP_PLUS_MARKER`）。

第 9 週已收集 195 句真實職缺句子（中文 100、英文 95，來源：台灣就業通開放資料、Greenhouse/Lever 公開職缺、Cake）並據此收緊與擴充句型；樣本在 `src/test/resources/exp-samples.tsv`，過程與標註規則見 `docs/exp-regex-tuning.md`。原本的句型在樣本上漏抓 23 句、誤抓 8 句，調整後兩者都是 0。

| 名稱 | 句型（`N` = 數字或一～十；英文另含 one～ten 與範圍 2-4、3+、2~4） | 例 |
| --- | --- | --- |
| zh-年以上 | `N\s*年以上`，**而且同一子句含**經驗、工作、年資、實務、資歷、從事、擔任、經歷、背景、實績、具 之一 | 具3年以上業務銷售相關經驗；相關業務工作二年以上 |
| zh-相關經驗N年 | `相關(工作)?經驗\s*N\s*年` | 相關經驗 1 年 |
| zh-需具N年經驗 | `(需\|須\|具\|要求)` 後 15 字內出現 `N 年`，再 15 字內出現「經驗」（不跨子句） | 具備5年零售或餐飲數位行銷經驗；需具飯店房務一年相關經驗 |
| en-N-years-experience | `N years` 後 0～6 個字內出現 experience | 2~4 years of hands-on experience；3+ years Cloud Infra (AWS) experience |
| en-bullet-N-years | 句首（條列項目）`N years of/in/with/as` | 7+ years in risk management |
| en-at-least-N-years | `(at least\|minimum( of)?\|more than) N years` | at least 2 years；more than two years |

**子句**：以 `, ， 。 ; ； ( ) （ ） 【 】 [ ]` 分隔（「、」不分隔，因為「系統、網路相關工作經驗」是同一個條件）。

**不扣分**：
- 整句含例外詞：「不拘」、「不限」、「無經驗」、「無相關經驗」、「免經驗」、"no experience"；下限是 0（"0 years"、"0–5 years"）；上限而不是門檻（"up to 1 year"、"no more than two years"、"less than"、"under"）。
- **加分條件**：命中處之後、同一子句內出現「佳」、「尤佳」、「為佳」、「優先」、「加分」、"preferred"、"a plus"、"an advantage"、"nice to have" 等。例：「具 1 年以上相關經驗者佳」、"3+ years management experience is strongly preferred" 不扣分；但「三年以上設計工務實務經驗，有商場精裝修經驗優先錄用」的「優先」在下一個子句，仍扣分。
- 不到 1 年（「6個月以上」）、和工作經驗無關的年份（「公司成立 10 年以上」、「年終1個月」、"serving clients for over 10 years"）。

### 6.5 nodeScore

```
nodeScore(n) = Σ_k  w_k · ( 3·c_title(k) + 2·min(c_head(k), 5) + min(c_body(k), 10) )  −  5·e(n)
```

讀取 root 失敗時，依序改用 Tavily 的 raw_content、content 計分（§5.2）。讀取子頁面失敗時，直接略過那個子節點。

### 6.6 網域加分 B（只算 root）

| 條件 | 加分 |
| --- | --- |
| 網址含 `intern`、`internship`、`careers`、`recruit`，而且不是下列求職平台 | +20 |
| 求職平台：104、1111、Yourator、CakeResume、LinkedIn | +10 |
| 其他 | 0 |

### 6.7 treeScore：子頁面取平均

```
treeScore(n) = nodeScore(n) + B(n) + 0.5 · avg_{m ∈ validChildren(n)} treeScore(m)
```

- `validChildren` 指成功讀到內容的子節點；沒有子節點時，最後一項是 0。
- 節點本身讀取失敗時 treeScore 為 0（root 讀取失敗也不給網域加分）。Stage 3 起 root 會先改用 Tavily 的 raw_content，所以只有連 content 都沒有時才會是 0。
- 用平均而不是加總：子頁面的貢獻只看品質，不會因為子頁面多就變大。
- 仍然用 post-order traversal，由葉節點往上算。

```java
public double calculateTreeScore() {
    double sum = calculateNodeScore() + getDomainBonus();
    double childSum = 0;
    int valid = 0;
    for (Node child : children) {
        if (!child.isFetched()) continue;
        childSum += child.calculateTreeScore();
        valid++;
    }
    if (valid > 0) sum += ScoreConfig.CHILD_DECAY * (childSum / valid);
    treeScore = sum;
    return sum;
}
```

### 6.8 偏好比對（PreferenceMatcher）

**比對範圍**：root 的 title、h1～h3、內文，加上 Tavily 摘要；root 裡比對不到時，再看 depth 1 的子頁面。

**地區字典**（`ScoreConfig.REGION_SYNONYMS`，同樣長詞優先；`ScoreConfig.REGION_GROUPS` 是區域與縣市的對應，依國發會的北、中、南、東部分區，澎湖、金門、連江另列離島）：

| 區域 | 縣市：同義詞（節錄） |
| --- | --- |
| 北部 | 基隆：基隆、Keelung；台北：台北、臺北、Taipei、內湖、南港、信義區；新北：新北、New Taipei、板橋、新店、三重、中和、林口；桃園：桃園、中壢、青埔、Taoyuan；新竹（市＋縣）：新竹、竹北、竹科、Hsinchu；宜蘭：宜蘭、羅東、Yilan |
| 中部 | 苗栗：苗栗、竹南、頭份、Miaoli；台中：台中、臺中、Taichung；彰化：彰化、員林、Changhua；南投：南投、埔里、Nantou；雲林：雲林、斗六、Yunlin |
| 南部 | 嘉義（市＋縣）：嘉義、Chiayi；台南：台南、臺南、南科、Tainan；高雄：高雄、Kaohsiung；屏東：屏東、Pingtung |
| 東部 | 花蓮：花蓮、Hualien；台東：台東、臺東、Taitung |
| 離島 | 澎湖：澎湖、馬公、Penghu；金門：金門、Kinmen；連江：連江、馬祖、南竿、北竿、Matsu |
| （不分區） | 遠端：遠端、遠距、居家辦公、remote、WFH、work from home |

2026-12-17 由 7 個城市擴充成 20 個縣市與 5 個區域：快取的 2,214 個網頁中，原本沒有的 13 個縣市每個都有 54～113 頁提到（嘉義 113、彰化 106、基隆 101、花蓮 100……）。

注意：「新北市」裡面有「北市」，"New Taipei" 裡面有 "Taipei"，所以一定要讓長詞先比對。

**期別字典**：

| 期別 | 同義詞 |
| --- | --- |
| 暑期 | 暑期、暑假、夏季、7月、8月、summer |
| 學期 | 學期實習、學期間、學年實習、每週.{0,3}[一二三四1-4]天、上學期、下學期、semester、part-time during the semester |

**判定**：每個偏好維度得到下表三種狀態之一。

| 狀態 | 條件 |
| --- | --- |
| MATCH | 比對到使用者選的值；選整個區域時，比對到區域內任何縣市都算（標籤寫比對到的縣市，例如選中部、頁面寫彰化 →「彰化 ✓」） |
| NEARBY（只有地區） | 選單一縣市，頁面只寫同區域的其他縣市（例：選台北，頁面只寫新北）；標籤「鄰近：新北」，係數 ×1：台北、新北通勤很常見，當成衝突太嚴 |
| CONFLICT | 沒比對到使用者選的值，也不是鄰近，但比對到別的值（例：選台北，頁面只寫高雄） |
| UNKNOWN | 都沒比對到，或使用者選了「不限」 |

```
偏好係數 = f(地區) × f(期別)      f(MATCH) = PREF_MATCH_FACTOR（1.2）
                                  f(CONFLICT) = PREF_CONFLICT_FACTOR（0.6）
                                  f(UNKNOWN) = f(NEARBY) = 1
prefLevel = (#MATCH) − (#CONFLICT)            範圍 −2～2，只用來顯示
如果 treeScore < PREF_MIN_SCORE（10），偏好係數 = min(係數, 1)、prefLevel = min(prefLevel, 0)
```

### 6.9 偏好排序的目的

使用者有輸入地區或期別時，符合的結果往前、衝突的往後；但分數太低的頁面（例如心得文）不能因為剛好寫了「台北」就往前排。偏好是乘在分數上的係數，不是硬性分層：分數差很多時，不符合偏好的高分頁面仍可能排在前面（2026-12-06 起，§14 #12）。

### 6.10 排序（BoManager.rank）

```
rankScore = treeScore × 查詢相關度係數（§6.11） × 偏好係數（§6.8） × 過期係數（§6.12）
            treeScore 是負的時候改成 treeScore ÷ 係數

Comparator<Tree> RANKING = Comparator.comparingDouble(Tree::getRankScore).reversed();
```

全部結果一起依 rankScore 排序，像一般搜尋引擎一樣只看一個分數，再用係數修正。Stage 1、2 沒有查詢與偏好，係數都是 1，結果就是單純依 treeScore 排序。

- 負分用除的：心得文、課程廣告是負分，乘上小於 1 的係數會變得比較不負、反而往前排。
- 係數放在 `ScoreConfig`（`queryFactor`、`UNVERIFIED_FACTOR`、`PREF_MATCH_FACTOR`、`PREF_CONFLICT_FACTOR`、`EXPIRED_FACTOR`），之後用 10 組測試查詢調整（§10.2）。
- 排序後把重複轉貼收到排名最前面的那筆底下（§6.12），名次重新編號。
- API 回傳 `rankScore` 與 `rankFactor`，計分細節顯示「rankScore 分（treeScore × 係數）」。

實作上在最前面多一個條件：root 完全讀不到的樹排在最後（Stage 1、2 沒有 Tavily 可補；否則 treeScore 為 0 的失敗網站會排在負分的心得文、課程廣告前面）。排序是穩定排序，同分時保留原本順序。

### 6.11 查詢相關度（QueryRelevance，Stage 3 起）

§6.2 的關鍵字表只判斷「是不是適合無經驗學生的實習頁」，不看使用者輸入的詞，所以要另外判斷「點進去的頁面上，有沒有和查詢有關的實習」。

- **查詢詞**：輸入本身，加上 FieldDictionary 的翻譯（「行銷」→ 行銷、marketing；"Marketing" → Marketing、行銷）。比對規則同 §6.1（NFKC、不分大小寫、英文字邊界）。
- **職缺行**：同一行同時有查詢詞和實習詞（`ScoreConfig.POSTING_WORDS`：實習、intern、interns、internship、internships），例如「【明基亞太】電商與數位行銷實習生」「Marketing Intern」。「行」是：
  - `<title>` 依「 | 」「｜」「 - 」「 – 」切開的每一段（「企業實習 | 逢甲大學-行銷學系」切開後，「行銷」只在網站名稱那段，不算）；
  - 每個 h1～h3；
  - 內文的每一行（區塊元素之間換行，§7）。
  - 超過 `POSTING_LINE_MAX_CHARS`（40 字，NFKC 後；半形字元算 `POSTING_LINE_HALF_WIDTH` 0.5 字）的行不算：職缺標題通常很短，心得文的句子很長（「拿到第一份 PM intern offer 之前…」）。Tavily 摘要沒有分行，不套用這個限制。英文字比中文字窄、資訊量少，2026-12-23 前 10 名有英文職缺標題超過 40 個字元（「NVIDIA System Software Engineering Intern - 2026」），半形算 0.5 字後才算職缺行。
- **技能詞**（`ScoreConfig.SKILL_TERMS`：Python、Java、SQL、Excel）：技能寫在職缺的條件欄，很少和「實習」在同一行（「【學生實習】資訊處AI助理工程師-實習生」的條件寫「熟悉 Python」）。查詢是技能詞時，頁面有任何實習職缺行（實習詞所在、40 字以內的行）、而且內文有這個詞，就算有職缺行。2026-12-17：Yourator 上中租、倍倫科技的 Python 實習職缺原本只算「提到」，排第 12、16 名。
- **比對詞的例外**（`FieldDictionary.relevanceTerms`，只影響相關度判斷，不改送給 Tavily 的查詢）：
  - 「行政」→ 行政、administrative、admin（不用 administration：會比對到 Tourism Administration 等機關名稱）
  - 「PM」→ PM、產品經理、專案管理、product management、product manager、project management、project manager
  - 「資料分析」→ 資料分析、數據分析、data analysis、data analytics、data analyst
  - 「軟體工程」「software engineering」→ 軟體工程、software engineering、software engineer、軟體開發、software development（2026-12-17「台積電 軟體工程」：職缺寫 Software Engineer）
  - 2026-12-17 實測新領域後補上：「人資」→ 人資、人力資源、hr、human resources；「會計」→ 會計、accounting、審計、audit；「業務」→ 業務、sales、business development；「法務」→ 法務、legal、法律、lawyer、律師、法遵（「People Team Intern 人力資源實習生」「Trainee Lawyer Intern」原本只算「提到」或「沒提到」）
- **排除詞**（`FieldDictionary.excludedTerms`）：包含查詢詞、但意思不同的長詞，長詞優先比對掉後不算。「行政」排除行政院、行政區、行政法人（「【111年實習】行政院環境保護署」不是行政工作）。「設計」「design」排除硬體、晶片、程式的設計（IC 設計、電路設計、機構設計、程式設計、system design、physical design、design verification…）；直接查「IC 設計」不受影響。
- **多個詞的輸入**：整串是字典裡的領域時（「software engineering」）當成一個詞；否則依空白切開，每個詞各自算 queryLevel，取最低的。「nvidia 行銷」要 nvidia 和行銷都對得上，標籤仍寫「有「nvidia 行銷」實習」。
- **心得文**：root 標題有 `ScoreConfig.ESSAY_WORDS`（心得、經驗、分享、面試、日常、心路、我的、建議、值得、壓力、攻略、問號、日記、週記、周記、旅程、之旅、開箱、一天、專訪、專欄、interview、experience、tips、advice、r/），而且沒有 `RECRUIT_WORDS`（招募、徵才、徵選、開放、職缺、無經驗、不需經驗、免經驗、hiring），queryLevel 最高只算 1，標籤加「（心得文）」。心得文的標題很短（「[PM intern]我的跨領域實習」），會通過 40 字的限制被當成職缺行。
  - 心得詞與招募詞只看標題的頁面名稱，不看最後一段網站名稱：Yourator 專欄文的標題都以「｜Yourator 職涯平台專欄｜找工作、求職、徵才」結尾，網站名稱的「徵才」讓「專訪 Y 社 SEO & BD 實習生」被當成招募公告，排在「行銷」第 4 名。
  - 招募詞只看頁面名稱的前 40 個字：Instagram 貼文的標題是整段貼文，心得文第 70 字左右寫到「實習生招募流程」，原本因此不算心得文（2026-12-23）。
- **文章頁**：root 網址的路徑有 `ScoreConfig.ARTICLE_PATH_SEGMENTS`（blog、blogs、article、articles、story、stories、resources、column、columns、zuowen，整段相同），或網域是 `ARTICLE_HOSTS`（medium.com、vocus.cc、matters.town、threads.com、threads.net，含子網域），而且標題的頁面名稱沒有招募詞時，queryLevel 最高只算 1，標籤加「（文章）」。2026-12-17：「PM＋台北」前 10 名有 104 college「/blog/story/…從零到一的 PM 實習成長旅程」、兩篇讀不到的 Medium（標題只有「Medium」，標題詞抓不到）、Yourator「/articles/」專欄；人資、會計、業務、法務的前 10 名也有方格子、「實習周記」、HENNGE 部落格「實習日記」、Cake「/resources/」。不列 post、posts 與 dcard.tw：Facebook 實習社團、Dcard 實習板的貼文多半是真的職缺。
- **付費實習方案**：root 網域是 `ScoreConfig.PAID_PROGRAM_HOSTS`（internsinasia.com、goabroad.com，含子網域），queryLevel 最高只算 1，標籤加「（付費實習方案）」。這類仲介要學生付費安排實習，頁面列的是方案而不是職缺。2026-12-23「設計」前 5 名有 Interns in Asia 的方案頁。
- **相似工作推薦頁**：root 標題有 `ScoreConfig.SIMILAR_JOBS_WORDS`（相似的工作、相似工作、相似職缺、similar jobs），queryLevel 最高只算 1，標籤加「（相似工作推薦）」。104「與「【商務PM】實習生」相似的工作」標題裡的職缺只是比對基準，頁面列的是別的職缺（資安、AIoT）；而且 104 讀不到、清單每天變，沒辦法驗證。
- **學校的實習制度說明頁**：root 標題有 `ScoreConfig.SCHOOL_PROGRAM_WORDS`（實習課程、實習辦法、實習專區、實習制度），而且沒有 `RECRUIT_WORDS`，queryLevel 最高只算 1，標籤加「（實習制度說明）」。2026-12-17 評估：「設計」第 1 名是「中國科技大學視覺傳達設計系｜實習專區」，頁面是實習制度與成果，沒有可以申請的職缺。有招募詞的不受影響（「公共電視學生實習辦法（114年下學期2-6月實習生招募）」）。
- **系所的實習制度說明頁**：root 標題有系所名稱（`DEPARTMENT_PATTERN`：學系、系所，或「大學／科大／學院」後 12 字內的「系」，「系統」「系列」不算）、沒有 `RECRUIT_WORDS`、沒有 `DEPARTMENT_POST_MARKS`（「【」「公司」「事務所」），而且 root 的小標與內文出現的 `DEPARTMENT_BOARD_WORDS`（招募、徵才、徵選、誠徵、職缺、招聘、hiring）少於 `DEPARTMENT_BOARD_MIN_WORDS`（2）種時，queryLevel 最高只算 1，標籤加「（實習制度說明）」。
  - 2026-12-23「會計」前 10 名有東海「會計學系 - 義工及實習」（常見問題頁，0 種）、「實習 | 銘傳大學會計系」（盤點實習、報稅服務隊介紹，只有導覽列的「徵才」），改完後降到第 20、22 名。
  - 標題同樣只有系名、但列了招募中實習的「輔仁大學會計學系」（4 種）、世新 SuperMedia（2 種）不受影響；系辦轉貼的單則公告（「【實習機會】宇航整合行銷有限公司校外實習 – 公共關係暨廣告學系」）用「【」「公司」排除。
  - 未解決：「實習 | 廣告暨策略行銷學系」（銘傳）內文有多種招募詞，仍排「行銷」第 1 名，但近期公告不是行銷實習。
- **queryLevel 與係數**：

| 值 | 條件 | 係數 | 標籤 |
| --- | --- | --- | --- |
| 3 | root（使用者點進去看到的頁面）有職缺行 | ×1 | 有「行銷」實習 |
| 2 | root 沒有，depth 1 子頁面有職缺行（要再點一次） | ×0.6 | 子頁有「行銷」實習 |
| 1 | 有提到查詢詞，但沒有和實習詞同一行（root、子頁或 Tavily 摘要） | ×0.15 | 提到「行銷」 |
| 0 | 都沒有 | ×0.1 | 未提到「行銷」 |

- **網頁讀不到**（root 改用 Tavily 的標題與摘要，§11）：同樣規則套在 Tavily 內容上，但內容沒辦法驗證，再乘 `UNVERIFIED_FACTOR`（0.6），標籤後面加「（網頁讀不到，依搜尋摘要）」。
- 只影響排序，不改 treeScore、不刪除結果。

**為什麼這樣判斷（2026-12-06，快取的「行銷」17 筆）**：

1. 最早只看「查詢詞在不在標題」，結果使用者點進去發現：
   - 1111 的「「行銷｜學生實習」職缺」：程式讀到的是防爬蟲驗證頁（47 字），標題來自 Tavily；使用者打開看到的是人力資源、行政助理職缺。
   - 逢甲行銷系「企業實習」頁：「行銷」出現 7 次，全部是導覽列的系名，沒有任何行銷實習。
2. 改用職缺行後：CareerOS、LinkedIn、104、全球實習聯盟、政大職涯平台的 root 各有 5～38 行職缺行（總表本身沒有問題，裡面確實列了行銷實習生）；逢甲行銷系、Careerjet 是 0；1111、Cake、Yourator、Glassdoor、Indeed、Threads 讀不到。
3. 結果：前 5 名都是點進去就有行銷實習的頁面；讀不到的 8 筆在第 6～13 名；逢甲行銷系從第 9 名降到第 14 名。
4. 曾考慮的訊號：「應徵／Apply」字樣不可靠（政大職涯平台列了真的職缺卻沒有，CareerOS 抓到「請勿投遞」）；schema.org `JobPosting` 結構化資料最可靠，但這 17 筆的可讀頁面都沒有，10 組測試查詢的資料中也只有 3.7% 的可讀頁面有，決定不做（§16 #5）。

**沿革**：

1. 原本是排序層級（先比 queryLevel：標題含查詢詞 2、內文 1、沒有 0）。分層會讓 245.7 分排在 21.0 分後面，畫面上像排序錯誤。
2. 改成乘在 treeScore 上的係數（§6.10、§14 #12）。當時比較過 ×1／×0.5／×0.2、×1／×0.3／×0.1、加法 +60／+20／0，前兩組前 5 名相同，加法會讓總表更前面。
3. 再改成用職缺行判斷（§14 #13），係數改為上表；2026-12-06 用 13 組測試查詢掃過 `UNVERIFIED_FACTOR`（0.3～1.0）與 `CHILD_DECAY`（0.1～0.5），P@5 都不變，維持原值（docs/tuning-log.md）。
4. 2026-12-17 加入心得文、排除詞、多個詞的輸入（§14 #14）。快取資料：「PM」前 10 名有 9 筆是面試分享、Medium、Reddit；「行政」第 1 名是港版 Indeed 的問答文「可以點搵行政助理實習？」、第 6 名是行政院環保署；「nvidia 行銷」10 筆全部是 0（整串當成一個詞）。改完後 PM 前 5 名有 4 筆是職缺或職缺列表，「nvidia 行銷」找到「資策會誠徵社群行銷助理實習生（NVIDIA 專案）」。標題有問號的真職缺（「數據分析實習生招募…你準備好了嗎？」）因為有招募詞，不會被誤判。
5. 2026-12-17「提到」的係數由 0.3 改為 0.15，並加入相似工作推薦頁（§14 #15）。CareerOS、LinkedIn 這類總表的 treeScore 有 230～330（一般職缺頁 40～100），只提到查詢詞時乘 0.3 仍排第 1（行政、聯發科）或第 2～3（輝達、software engineering）。用快取模擬：0.2 時仍在第 2～3 名；0.15 時都不再是第 1（行政的 CareerOS 第 5、聯發科的 LinkedIn 第 3、輝達的 CareerOS 掉出前 5），空出的名次都由有職缺行的頁面遞補；0.1 會和「未提到」一樣。快取的 5 筆 104 相似工作頁全部被判成有職缺行，改完後降到第 12～18 名。
6. 2026-12-17 Stage 7 評估後加入技能詞、學校實習制度頁（§14 #16，同時加入 §5.1 的 Q5、§6.12 的非台灣頁面）。13 組重跑、新進前 5 名另外盲測標記：P@5 0.28 → 0.40（Python 0 → 2、Python＋台北 0 → 3、行政 1 → 4）。設計仍是 0，前 8 名多半是今年暑期、截止日已過的公告；使用者決定不用「今年暑期」「停止招募」「內文截止日」判斷過期（docs/tuning-log.md）。
7. 2026-12-17 加入文章頁、心得詞只看頁面名稱、新領域比對詞（§14 #17）。18 組查詢（13 組評估查詢、PM＋台北、人資、會計、業務、法務）前 10 名有 15 筆文章沒被抓到；改完後這些文章最高只算「提到」，原本排在它們後面的職缺往前（和碩「專案管理實習生」、「國際業務開發實習生 BD / Sales Intern」、「Trainee Lawyer Intern」）。「PM」第 5～9 名仍是文章：候選頁只有 4 個有 PM 職缺行，後面的名次沒有職缺可以遞補（候選不足，不是排序問題）。13 組評估查詢用既有的盲測標記重算 P@5：0.415 → 0.446（2 筆沒標記的算不適合）。
8. 2026-12-23 修正五個問題（§14 #18）：內文停止招募／截止日已過算過期（§6.12）、付費實習方案、半形字算 0.5 字、系所實習制度頁、更多國外地名（§6.12），以及合併候選時文章排最後（§5.3）。每修一項都用 18 組查詢重跑、比較前 5 名，新進前 5 名的頁面另外標記在 `eval/labels-tuning.csv`（非盲測）。13 組評估查詢 P@5：0.415 → 0.446；沒有任何一組變差（docs/tuning-log.md）。
9. 2026-12-24 「設計」加入排除詞（§14 #19），同時加入 §5.4 的實習站與 §6.12 的已下架、實習結束日。13 組評估查詢 P@5：0.446 → 0.492；沒有任何一組變差（docs/tuning-log.md）。

### 6.12 過期公告、非台灣頁面與重複轉貼（Stage 3 起）

**可能已過期**（`ExpiryDetector`）：root 標題裡最大的年份早於今年（台北時間），排序分數再乘 `EXPIRED_FACTOR`（0.5），結果上顯示「可能已過期（2025）」。

- 西元：2010～2039（「2025年暑期實習生」「Summer 2027」）。
- 民國：三位數加「年」「年度」（「111年實習」→ 2022）；加「學年」「學年度」時算到隔年（114 學年是 2025 年 8 月到 2026 年 7 月 → 2026）。
- 一個標題有好幾個年份時取最大的（「2026 外商實習…2027 實習在收」算 2027）。
- 只看標題：內文常有「成立於 2015 年」等和職缺無關的年份。
- 標題沒有年份、網址在新聞區（`NAME_NEWS_PATHS`：/news/、/newsroom/、/News_Archive/…）時，看網址裡的日期（`20050902`、`/2019/`、`2019-03-05`）。單獨的四位數可能是文章編號，不算。證據（2026-12-24）：「友達光電」第 2、4、5 名是官網 2004～2009 年的新聞，標題都沒有年份。
- **內文已截止**（2026-12-23 加入，`ExpiryDetector.closedNote`）：root 的小標與內文符合下列任一項，也乘 `EXPIRED_FACTOR`，顯示「可能已過期（停止招募）」或「可能已過期（2026/05/08 截止）」：
  - 有 `CLOSED_WORDS`（停止招募）。Yourator 職缺關閉後頁面仍在，只多一行「停止招募」。
  - `DEADLINE_WORDS`（截止、deadline、until、收件、報名、apply by）後 `DEADLINE_WINDOW_CHARS`（20）字內的完整日期（年月日都有：2026/05/08、2026年10月28日、April 15, 2026、15 April 2026）中最晚的一個早於今天，而且整頁沒有今天以後的完整日期。沒有年份的日期（「12/31 截止」）不算，判斷不出來。
  - 證據：「設計」前 5 名的九典「收件截止日期 2026/05/08」寫在 h3，所以小標也要看；TDRI 2026 暑期實習「deadline April 15, 2026」；長庚、Yourator 的「停止招募」。改完後這些頁面都離開前 5 名，標記為適合的頁面沒有一筆受影響。
  - 2026-12-17 使用者原本決定不用內文判斷（§6.11 沿革 6）；2026-12-23「設計」前 5 名仍是 0，改為採用。
- **截止日的寫法**（2026-12-24 補充）：
  - 日期寫在「截止」前面也算（「2026/12/23收件截止」），中間最多 `DEADLINE_BEFORE_CHARS`（8）字；只有「止」的不算，常是實習期間。root 標題也一起看。
  - 認得民國日期（「116年1月31日」）與「即日起至 2026/4/20」。頁尾的「115-12-24」不算。
  - 日期是一段範圍時用結束日（「2026/12/01~12/31」是 12/31）。
  - 判斷「整頁有沒有今天以後的日期」時不看實習期間：「期間」那一行（報名期間除外），以及超過 `APPLY_PERIOD_MAX_DAYS`（90）天的範圍。
  - 「歡迎報名！」換行後的日期是公告日，不是截止日；沒有截止日、公告日超過 `POSTING_MAX_AGE_DAYS`（180）天時顯示「可能已過期（2022/02/16 公告）」。
  - 系所公告彙整頁（標題只有系所名稱、內文招募詞多）有很多則公告，最晚的截止日超過 `BOARD_MAX_AGE_DAYS`（365）天才算過期。
- **網頁已下架**（2026-12-24 加入）：root 回 404 或 410（`GONE_STATUS`）也乘 `EXPIRED_FACTOR`，顯示「可能已過期（網頁已下架）」。403、429、逾時不算：網站擋程式，職缺可能還在。證據：18 組查詢前 10 名讀不到的 57 頁中有 11 頁是 404／410。
- **實習已結束**（2026-12-24 加入，`INTERN_END_PATTERN`）：內文「實習結束時間」後的民國日期早於今天，顯示「可能已過期（2026/09/30 實習結束）」。大港青年實習站的職缺頁沒有截止日，只有這個欄位。

**可能不在台灣**（`ForeignDetector`）：只看 root 的標題與網域，排序分數再乘 `NON_TAIWAN_FACTOR`（0.3），結果上顯示「可能不在台灣」。

- 標題有出國實習的詞（`FOREIGN_INTERN_WORDS`：美國實習、赴美、海外實習、國外實習、日本實習、赴日、overseas internship、intern abroad）→ 算，就算標題也有台灣地名。2026-12-23「會計」前 10 名有「CIEE Taiwan on Instagram:【美國實習】財務會計 Accounting Intern」，是台灣單位招募去美國的實習。
- 標題有台灣的地名（`TAIWAN_WORDS`：台灣、臺灣、Taiwan、六都、新竹、在台）→ 不算。新加坡學校介紹學生來台實習的「Taiwan & Quantum Frontiers…」不會被標記。
- 標題有簡體字詞（`SIMPLIFIED_WORDS`：实习、职位、运营、数据、简历、招聘信息）→ 算。
- 標題有國外地名（`FOREIGN_PLACE_WORDS`：對岸、港澳、新加坡；2026-12-23 加入美國、紐約、加州、日本、東京、韓國、英國、澳洲、加拿大、德國、法國、菲律賓、越南、泰國、印尼、馬來西亞等中英文地名）→ 算；後面接 `FOREIGN_PLACE_EXCEPT_NEXT`（商、語、文、際）的不算：「香港商」「新加坡商」「上海商銀」是在台灣登記的公司，「英國語文學系」「日文」是科系或語言，「書法國際碩士班」裡的「法國」不是地名。2026-12-23「設計」前 5 名有 Cake 的「菲律賓工作機會」列表，改完後降到第 22 名。
- 未解決：標題沒有地名的國外實習（legalaidnyc 的法務實習）抓不到。
- 網域結尾是 .cn、.hk、.sg、.mo（`FOREIGN_HOST_SUFFIXES`）→ 算。
- 證據（2026-12-17 Stage 7 評估，13 組查詢的 241 個候選頁）：抓到 36 個，全部確實不是台灣的實習（實习僧、超級簡歷、BOSS直聘、人民網、香港政府新聞稿、北京實習活動的 IG 貼文…），沒有誤判。「新媒體」第 4、5 名、「設計」第 5 名都是這類頁面。
- 不直接刪除：判斷錯時使用者仍看得到，只是排在後面。

**重複轉貼**（`DuplicateFolder`）：同一則公告被好幾個網站刊登時，只留排名最前面的一筆，其他的網址放在 `reposts`，結果上顯示「另有 1 個網頁刊登：osa.nycu.edu.tw」。兩筆要同時符合：

1. 標題相同：依「|」「 - 」切開後取最長的一段（去掉網站名稱），只留文字和數字，至少 `DUPLICATE_MIN_TITLE_CHARS`（10）個字。「Instagram」「實習資訊」這種短標題，不同網頁也會一樣。
2. root 內文的字元 bigram Jaccard 相似度至少 `DUPLICATE_BODY_SIMILARITY`（0.5）。同一系所網站上標題都是系名的不同頁面不會被合併。

**證據（2026-12-17，快取的 13 組測試查詢與 nvidia、輝達、台積電、聯發科）**：

- 標題年份早於 2026 的 11 筆都確實是舊公告：「設計＋暑期」第 1 名是 2025 年、第 4 名是 2024 年的台灣設計研究院公告（2026 年的排第 3）；「資料分析」第 2 名是 2025 年的計畫；行政院環保署是 111 年。改完後 2026 年的台灣設計研究院公告排第 2，舊年份排第 5、6。
- nycu.edu.tw 和 osa.nycu.edu.tw 的「NVIDIA Taiwan 2026 Student Internship」在 3 個 nvidia 查詢裡同時佔了兩個名次，合併成一筆。
- 不用標題相似度（不要求完全相同）：1111 同版型的不同職缺頁（「「行銷實習生」職缺- 2026年11月熱門工作機會」）、Medium 的 Part1 和 Part4、不同年份的同一計畫，相似度都超過 0.6，會被誤判為重複。
- §15 原本把「依日期標示可能已過期」列為不做：當時「行銷」17 筆裡沒有過期的。13 組查詢的資料裡有 11 筆，所以改做；1111、Cake 標題的「2026年11月」是每月自動更新的字樣，一律是今年，不會被標成過期。

### 6.13 名稱查詢：公司、機構、實驗室（NameQuery）

2026-12-24 加入。使用者輸入「永豐金控」時，應該看到永豐金控的實習或徵才頁；輸入「soslab」時，應該看到那個實驗室的網站。領域查詢看的是「適不適合無經驗學生」，名稱查詢先看「是不是這個單位」，所以規則分開。

**什麼算名稱**：單一個詞，而且不是 `FieldDictionary` 的領域、技能或職務（結尾是「師」「助理」「設計」…）。字典裡的公司（台積電、NVIDIA）算名稱。名稱加領域（「永豐金控 行銷」「nvidia 行銷」）時，名稱要看得出是公司或機構：字典裡的公司、`NAME_HOSTS` 的開頭，或結尾是「銀行」「科技」「研究院」等；「行銷 社群經營」不算名稱查詢。結尾的「實驗室」「老師」「教授」「lab」去掉後才是名稱。

**頁面類型與計分**：`rankScore = (treeScore + 加分) × 係數`

| 類型 | 判斷 | 加分 | 查詢相關度係數 |
| --- | --- | --- | --- |
| 官方網站 | 網域有這個名稱（soslab.nccu.edu.tw），或標題是「名稱＋徵才詞」的短標題（永豐金控人才招募）；查實驗室時，學校網站上標題是該名稱的頁面 | 60，treeScore 最低算 0 | 1 |
| 徵才頁 | 標題有名稱和徵才詞：求職平台、學校轉貼 | 20 | 最低 0.6 |
| 標題有名稱 | — | 20 | 最低 0.3 |
| 其他 | — | 0 | 同 §6.11，但完全沒提到是 0.01 |
| 只列在內文 | 名稱只出現在內文，標題和網域都看不出是這個單位（職缺總表、新聞標籤頁） | 0 | 最高 0.15（`NAME_NOT_IN_TITLE_MAX_FACTOR`） |

- 過期、非台灣、偏好、網頁讀不到的係數照乘。
- 名稱加領域時：該單位的頁面沒提到該領域再乘 0.6（`NAME_WITHOUT_FIELD_FACTOR`）；只有領域、沒提到該單位的頁面是 0.1；兩邊都沒有才是 0.01。
- 官方頁的 treeScore 最低算 0：徵才頁會列出要求年資的正職，綠藤生機「加入我們」頁因此是 −53 分。
- 「只列在內文」的例外：標題有簡稱或英文名（「2026 SinoPac 永豐暑期實習計畫」）、網頁在官網網域、檔案沒有標題（PDF 的標題就是網址）時不降。
- 知道官網網域時（`NAME_HOSTS`，或名稱本身是英文）只認網域，標題像官方頁也不算：「長榮航空/飛行機師招募」其實在別的協會網站。
- 不算官方：求職平台、社群、新聞網站，官網的新聞區（趨勢科技 2019 年的徵才新聞稿），以及心得文、文章。
- 同名的國外單位很多（soslab 有韓國公司、miulab 有杭州公司），所以網域比對還要是 .tw 或內容提到台灣；內文是韓文的算非台灣。
- 同一個官方網域只有分數最高的一頁拿 60 分，其他頁降為徵才頁；有實習職缺行、標題又不同的不受限制。和徵才無關的官方頁（國衛院的儀器中心、癌症新聞，各在不同子網域）整組結果只留一頁拿 60 分。
- 同一單位的其他寫法一起比對（永豐金控 → 永豐金、永豐銀行；中研院資訊所 → 中央研究院資訊科學研究所；國網中心 ↔ 國家高速網路與計算中心，簡稱與全名雙向），不用「永豐」，因為永豐餘是別的公司。
- 官網與實驗室的查詢各只取前 5 筆，不擠掉實習查詢的結果。取之前先把看得出是官網的結果移到最前面（`officialFirst`，所有名稱查詢的結果都適用）：資誠、勤業眾信、緯創的官網都在第 6～9 筆。
- 標題最後一段是網站名稱、而且就是該單位時也算官方（「加入王品 - 王品集團」），名稱後面只能是英文或 `NAME_SITE_SUFFIX_WORDS`（人力資源、人才、招募…）；「信義房屋房訊知識」是旗下新聞站，不算。
- 查的就是平台公司時，它的介紹、徵才子網域算官方（about.dcard.tw），論壇文章標題最後的「| Dcard」不算標題有名稱。
- **只影響名稱查詢**：18 組測試查詢的名次與分數逐筆不變。

---

## 7. 讀取網頁與建樹

| 參數 | 值 | 說明 |
| --- | --- | --- |
| `MAX_DEPTH` | 2 | root 是 0，最多展開到 depth 2 |
| `MAX_CHILDREN` | 5 | 每頁最多 5 個子連結 |
| `FETCH_TIMEOUT_MS` | 5000 | 單頁連線加讀取的逾時 |
| `THREAD_POOL` | 16 | `Executors.newFixedThreadPool` |
| `QUERY_DEADLINE_MS` | 30000 | 整次查詢的上限；超過時，只用已經讀到的頁面計分 |
| `SITE_RANK_DEADLINE_MS` | 120000 | Stage 2（`rank-sites`）建樹的上限；離線展示、網址較多，所以比查詢寬鬆 |
| `MAX_CONCURRENT_PER_HOST` | 1 | 同一網站同時最多幾個連線 |
| `PER_HOST_MIN_INTERVAL_MS` | 1000 | 同一網站兩次請求的最短間隔（只限真正連網，讀快取不受影響） |
| `HOST_COOLDOWN_AFTER_429_MS` | 60000 | 網站回 429 後暫停對它送請求；期間的請求直接視為失敗（原因：「HTTP 429 後暫停讀取此網站」） |
| `ROOT_RETRY_ON_TIMEOUT` | 1 | root 逾時時重試一次；其他失敗（403、429、404）不重試 |
| User-Agent | 一般瀏覽器字串 | 減少被回 403 |

**建樹順序**：一層一層建（所有 root → 所有 depth 1 → 所有 depth 2）。同一層的頁面平行讀取；選子連結、寫入 `visited` 都在主執行緒依樹的順序進行，所以結果不受讀取快慢影響。送出順序在各棵樹之間輪流，分散同一網站的請求。

**對網站的禮貌**：被拒絕（403、429、防爬蟲驗證頁）時不重試、不嘗試繞過。2026-12-05 實測：同時 2 個連線、不設間隔時，Cake 在約 80 個請求內開始回 403、429；間隔 0.5 秒時約 60 個請求後仍會回 429，所以改為間隔 1 秒，並在 429 後暫停。Demo 前先跑一次讓 HTML 快取（1 天）存好。

### 7.1 子連結選擇規則（HTMLHandler.getSubLinks）

1. 排除：`#` 開頭、`javascript:`、`mailto:`、`tel:`、非 http(s)；圖片、文件、壓縮檔、影音（`SUBLINK_EXCLUDE_EXTENSIONS`，含 `.pdf`、`.zip`、`.odt` 等）；網址或連結文字含 login、signup、privacy、cookie、登入、註冊等（`SUBLINK_EXCLUDE_TOKENS`）；社群網站 facebook.com、instagram.com、youtube.com、line.me 等（`SUBLINK_EXCLUDE_HOSTS`，比對 host）。
2. 用 `absUrl("href")` 轉成絕對網址，再依 §5.3 正規化；正規化後重複的只留一個。
3. 排除這棵樹的 `visited` 裡已經有的網址，以及這頁自己。
4. 排除上一層被網站拒絕（403、429、防爬蟲驗證頁）的頁面所在的上層路徑（例：`/jobs/for-it` 被拒絕，下一層就不選 `www.cake.me/jobs/` 底下的連結），名額由其他連結遞補。
5. 依下列順序排序：
   1. 連結文字或網址含實習相關詞（實習、intern、job、職缺、徵才、career）的優先；
   2. 其次是同網站（去掉 `www.` 後相同，或互為子網域）；
   3. 最後依連結在頁面上出現的順序。
6. 依序挑前 5 個，但**同一個上層路徑最多先挑 2 個**（`MAX_CHILDREN_PER_PATH`）；不夠 5 個時，才依序遞補被跳過的連結。原因：求職網站的導覽列（`/jobs/for-it`、`/jobs/for-design`…）都含 job，不限制時 5 個名額全被導覽列佔走（2026-12-05 實測 Cake 職缺頁）。

### 7.2 編碼與 HTML 快取

- 解碼順序：HTTP header 的 charset → `<meta charset>` → 預設 UTF-8（支援 Big5）。
- 讀到的 HTML 存到 `cache/html/<hash>.html`，有效期 1 天。這樣 Demo 時重跑結果穩定，也比較快。

### 7.3 讀得到但不能用的頁面

HTTP 200 不代表內容可以計分。HTMLHandler 讀到頁面後依序檢查，符合任一條就視為讀取失敗（處理方式同 §11 的「解析失敗」）：

| 狀況 | 判斷方式（`ScoreConfig`） | 實例 |
| --- | --- | --- |
| 防爬蟲驗證頁 | 標題含 "just a moment"、"access denied" 等（`BOT_CHALLENGE_TITLE_TOKENS`）。**不嘗試繞過** | Cloudflare 驗證頁 |
| 軟 404 | 標題含 "404"、"not found"、「找不到」、「頁面不存在」等（`SOFT_404_TITLE_TOKENS`） | 國泰世華、富邦的舊徵才網址 |
| 內容過少 | title + h1～h3 + 內文的非空白字元少於 150（`MIN_CONTENT_CHARS`），多半是 JavaScript 動態載入 | Shopee 徵才頁、Yourator 搜尋頁、Hahow |

`MIN_CONTENT_CHARS` 的依據：2026-12-05 實測 20 個網址，JavaScript 空殼頁 0～93 字，正常頁面 841 字以上。內容由 JavaScript 載入、但外框文字超過門檻的頁面（例如 Google Careers 學生頁）無法用這個方法判斷，只能在挑選 Stage 1 網址時排除；Stage 3 起由 Tavily 的 raw_content 補足。

---

## 8. 網站（Stage 5）

### 8.1 架構

proposal 原本的 Swing 介面改為網站，沿用 repo 既有的 Spring Boot + Thymeleaf 架構（HW8）。Business Logic Layer 和 Business Object 不變，只換 Presentation Layer。

套件結構（`com.example.search`）：`controller/`、`service/`、`model/`，新增 `core/`（Node、Tree、Keyword、BoManager、ScoreConfig）、`command/`（Facade、Command）、`cli/`。

| 層 | Class / 檔案 | 職責 |
| --- | --- | --- |
| Presentation | `templates/index.html`（Thymeleaf）、`static/style.css` | 頁面：輸入框、地區與期別下拉選單、「自動延伸一輪」勾選框、結果清單（可展開成樹）、相關詞按鈕 |
| | SearchController（`@Controller`，既有） | 處理頁面請求，組成 SearchRequest 並呼叫 Facade；取代 proposal 的 ViewControl 與 Mediator |
| | ApiController（`@RestController`） | §8.2 的 JSON API |
| | CliRunner | `rank-pages`、`rank-sites` 指令模式（Stage 1、2 展示用） |
| Business Logic | Facade（Singleton，用 Spring `@Service` 實作） | `distribute(Signal, SearchRequest)` |
| | AbstractCommand / SearchCommand / RelatedCommand | Command Pattern |
| | QueryExpander、FieldDictionary | §5.1 |
| | TavilySearchService（既有，擴充） | §5.2（取代 proposal 的 SearchApiClient） |
| | HTMLHandler | §7 |
| | PreferenceMatcher | §6.8 |
| | RelatedTermExtractor | §4.4 |
| Business Object | SearchRequest、UserPreference（enum Region、Period） | 查詢與偏好 |
| | SearchResult | url、title、content、rawContent、tavilyRank |
| | Keyword、Node、Tree、BoManager、ScoreConfig | 同 proposal，並加上 §6、§7 的修改 |

### 8.2 REST API

| Method | Path | 參數 | 回傳 |
| --- | --- | --- | --- |
| GET | `/api/search` | `q`、`region`、`period`、`expand`（true/false） | `{ results: [TreeDTO], relatedTerms: [String], meta: {queries, elapsedMs, partial} }` |
| GET | `/api/stage1` | 無（使用伺服器上的 URL 檔） | Stage 1 排名表與關鍵字次數 |
| GET | `/api/stage2` | 無 | Stage 2 排名與樹狀結構 |

`TreeDTO`：`rank`、`url`、`title`、`domain`、`lang`、`treeScore`、`rankScore`、`rankFactor`、`baseScore`、`nameBonus`（§6.13）、`tavilyRank`（0 表示實習站，§5.4）、`queryLevel`、`queryTag`、`unverified`、`expiredYear`（§6.12，0 表示沒有）、`reposts[]`（§6.12，重複轉貼的其他網址）、`prefLevel`、`prefTags[]`、`round`、`root: NodeDTO`；另外有 `snippet`（Tavily 摘要）、`pages` / `failedPages`（讀到的頁數 / 讀取失敗的頁數）。
`NodeDTO`：`url`、`title`、`depth`、`nodeScore`、`keywordCounts: {kw: {title, head, body}}`、`expCount`、`children[]`；另外有 `fetched`、`error`、`fallback`（root 讀取失敗、改用 Tavily 內容時的來源，例如 `Tavily raw_content`；這時 `error` 保留原本的失敗原因）。實作上 `keywordCounts` 是陣列 `keywords: [{keyword, group, weight, title, head, body, score}]`，與 Stage 2 共用。
`meta` 另外有 `expandQueries`（自動延伸送出的查詢）、`failedQueries`、`candidates`（建樹的網址數，含 round 1）、`pagesFetched`、`pagesFailed`。改用 Tavily 內容的 root 不算「讀到」。
`TreeDTO` 的 `round` 是 0 或 1，round 1 另有 `roundTerm`（來自哪個相關詞）；另外有 `queryLevel`、`queryTag`（§6.11）。
`/api/search` 另外接受 `related`（點選的相關詞，最多 30 字）。

- 錯誤回應：`{ "error": "訊息" }`；輸入不合法（空白、超過 30 字、不支援的地區或期別）回 400，Tavily 無法使用而且沒有快取回 503。
- `region`、`period` 接受 enum 名稱（`TAIPEI`、`CENTRAL`、`SUMMER`，不分大小寫）或中文（`台北`、`中部`、`暑期`），空白是「不限」。
- 首頁 `/?q=…&region=…&period=…` 只帶入表單的值，結果由前端呼叫 `/api/search` 取得（才能顯示 loading、停用按鈕），網址可以直接分享。

### 8.3 前端

- 結果樹用 `<details>`/`<summary>` 巢狀呈現，展開後每個節點顯示關鍵字次數表。
- 搜尋中顯示 loading，按鈕停用：結果區顯示骨架列與經過秒數。骨架延遲 300 ms 才出現，讀快取很快回來時不會閃一下。
- 手機寬度也要能用（細節見 §8.5）。
- 「顯示計分細節」開關，**預設關閉**（記在瀏覽器）：關閉時只顯示名次、標題、網址、查詢相關度、偏好標籤、摘要；打開時多出分數（rankScore 與算式）、Tavily 原始名次與名次變化、送出的查詢、樹狀結構與關鍵字次數表。Demo Stage 3、4 前要先打開。
- 查詢相關度標籤：有相關實習（而且網頁讀得到）＝綠、子頁才有或網頁讀不到＝一般、只是提到或沒提到＝灰。
- 可能已過期：鏽色「可能已過期（2025）」標籤。可能不在台灣：鏽色「可能不在台灣」標籤。重複轉貼：摘要下方一行「另有 N 個網頁刊登：網域、網域」，網域連到該網址。
- 「自動延伸一輪」只在計分細節打開時顯示（會多扣 credit，屬於 Stage 4 的展示功能）；相關詞一直顯示。
- 相關詞先顯示 4 個，其餘收在「更多」（後端仍回傳最多 `RELATED_MAX_TERMS` 個）。
- 搜尋中按鈕變成「取消」（中斷請求）；上一頁、下一頁沿用存在瀏覽器歷史裡的結果，不重新搜尋；被限流（429）時依 `Retry-After` 倒數，倒數期間搜尋按鈕停用。已取消、錯誤、倒數結束時，訊息下方有「重新搜尋」或「再試一次」按鈕，重跑目前網址的查詢。
- 結果卡的年資標籤：**只看根頁面**（搜尋結果那一頁）的 `expCount`，大於 0 時顯示鏽色「要求工作經驗」；等於 0 不顯示，避免讓人以為保證不要求經驗（子頁面可能是別的職缺，年資句只在計分細節的樹裡看得到）。偏好的「未標示」標籤不顯示。
- 首頁、Stage 1、Stage 2 共用 `tree.js`（關鍵字表、樹狀結構、搜尋中畫面）。
- 外觀規則以根目錄的 `DESIGN.md` 為準。

### 8.4 部署

- 用 `Dockerfile` 做多階段建置（先用 Maven 打包，再用 JRE 執行）。
  - 執行階段用 `eclipse-temurin:17-jre`、非 root 使用者；複製 `data/`（Stage 1、2 的網址檔），`cache/` 可寫入。
  - `.dockerignore` 排除 `secret.properties`、`.env`、`cache/`、`.git/` 等，金鑰只能用環境變數傳入。
  - 埠號用平台給的環境變數 `PORT`（`server.port=${PORT:8081}`）。
- 部署平台在第 13 週選定（Render、Railway、Fly.io 擇一，先確認免費方案的限制，例如閒置休眠、記憶體大小）。
  - 2026-12-06 查到的免費方案：Render 免費 512 MB、0.1 CPU，閒置 15 分鐘休眠、喚醒約 1 分鐘，檔案系統不保留（快取重啟後清空）；Railway 免費方案每月 1 美元額度（另有 30 天、5 美元試用）；Fly.io 新帳號多半沒有免費額度。
  - **2026-12-06 決定用 Render 免費方案**（Stage 6 的 PWA 需要 HTTPS 公開網址）。設定寫在根目錄的 `render.yaml`（Blueprint）：Docker、新加坡區域、部署 `main` 分支、push 後自動重新部署；`TAVILY_API_KEY` 在 Render 後台輸入，`CLIENT_IP_HEADER=X-Forwarded-For`。
  - 閒置休眠與快取清空的影響：Demo 前 5 分鐘先開一次網址喚醒，再把要展示的查詢各跑一次放進快取。
- **記憶體**（2026-12-06 實測，讀快取）：「行銷」+ 自動延伸（約 310 頁）、偏好搜尋、`/api/stage2` 三種請求，heap 上限 150 MB 都能跑完，整個程序最多 294 MB（上限 200 MB 時 345 MB）。Dockerfile 設定 heap 為容器記憶體的 50%（512 MB → 256 MB）、SerialGC，並限制執行緒堆疊、metaspace 與程式碼快取，512 MB 的方案夠用。
- `TAVILY_API_KEY` 設在平台的環境變數裡。
- 防止被濫用：每個 IP 每分鐘最多 5 次搜尋。
  - 只限制 `/api/search`（點選相關詞、自動延伸都算 1 次）；首頁與 Stage 1、2 不限制。
  - 滑動視窗（最近 60 秒），記憶體內計算；被拒絕的請求不算次數。
  - 超過時回 429，`{ "error": "搜尋太頻繁：每分鐘最多 5 次，請 N 秒後再試" }`，並帶 `Retry-After` header；前端直接顯示這段訊息。
  - 次數在 `application.properties` 的 `app.rate-limit.per-minute`。部署在反向代理後面時，設定環境變數 `CLIENT_IP_HEADER=X-Forwarded-For`，改用 header 的第一個位址當用戶端 IP（用戶端可以偽造，只能擋一般濫用）。

### 8.5 行動化（Stage 6）

目標：學生用手機打開網址就能搜尋，也可以「加到主畫面」，之後像 App 一樣從桌面圖示開啟。用 PWA（Progressive Web App）達成，同一份程式同時支援電腦與手機，不另外開發原生 App。

- **手機版介面**
  - 首頁、`/stage1`、`/stage2` 在寬 360～414 px 的螢幕都能操作，不出現整頁橫向捲動；寬表格（關鍵字次數表）放在可以橫向捲動的容器裡。
  - 按鈕、相關詞、展開樹的點擊範圍至少 44×44 px。
  - 搜尋框用 `type="search"`、`enterkeyhint="search"`；輸入框字級至少 16 px（避免 iOS 自動放大）。
  - 結果列表在手機上單欄顯示；標籤（分數、名次變化、偏好）自動換行。
  - 搜尋後收起地區、期別篩選列（點搜尋框時再出現；有選地區或期別時保持顯示），讓第一筆結果出現在第一個畫面裡。
- **PWA**
  - `manifest.webmanifest`：名稱、短名稱、圖示（192、512 px，另有 maskable）、`display: standalone`、主題色。
  - Service worker：預先快取頁面外框（HTML、CSS、圖示），離線時顯示「需要網路才能搜尋」；**不快取 `/api/` 的回應**（搜尋結果要即時，也避免占用手機空間）。
  - PWA 必須在 HTTPS 下才能安裝，所以要先部署（§8.4）；`localhost` 也算安全來源，可以在電腦上測試。
- **驗收**
  - 用 Playwright 以 iPhone SE（375×667）、Pixel 7（412×915）的尺寸截圖，檢查三個頁面沒有橫向捲動、文字沒有被截斷。
  - 在真的手機上開部署後的網址：搜尋、點相關詞、展開樹都能操作；Android Chrome 與 iOS Safari 都能加到主畫面，從圖示開啟時沒有瀏覽器網址列。
- **Demo**：用手機開公開網址（可以投影手機畫面），從主畫面圖示開啟並搜尋一次。
- **實作**（2026-12-06）：`static/manifest.webmanifest`（`application/manifest+json`，由 `server.mime-mappings` 設定）、`static/icons/`（192、512、maskable 512、apple-touch-icon 180）、`static/sw.js`（快取版本 `shell-v1`；頁面先走網路、離線時回 `offline.html`；外框檔案先走網路再更新快取；`/api/` 不經過 service worker）。本機以 Chromium DevTools 檢查：安裝錯誤 0 個、service worker 接管頁面、離線時顯示離線頁。

---

## 9. Stage 7：與 LLM、Tavily 比較

### 9.1 Prompt 模板

```
你是協助台灣大學生找實習的助理。使用者沒有相關工作經驗。
請找出「{領域}」相關、適合無經驗學生的台灣實習頁面，列出 5 個網址並說明理由。
規則：
1. 優先公司官網的實習計畫頁，其次是 104、1111、Yourator、CakeResume、LinkedIn 的實習職缺。
2. 排除實習心得、課程廣告、補習班、教學文、懶人包。
3. 排除要求 1 年以上工作經驗的職缺。
4. 優先顯示「無經驗可」、「不限科系」，以及寫明津貼、實習期間、應徵方式的頁面。
{若有偏好} 5. 優先 {地區} 與 {期別} 的實習。
請只列出你確定存在的網址。
```

### 9.2 比較方式

2026-12-17 決定：只比較 Claude 的兩種用法，不收集 ChatGPT、Gemini、DeepSeek（組員之後要補，只要照同樣格式放進 `eval/llm/<service>/`，評估程式會一起算）。

- **對象**（4 個）：

| 對象 | 怎麼取得 |
| --- | --- |
| 本系統 | 本機伺服器 `/api/search` 的前 5 名，存在 `eval/system/<query>.json` |
| Tavily 原始排序 | 同一次搜尋中 Tavily 的原始名次（`tavilyRank`，多個查詢合併去重後的順序；0 是實習站的職缺，不列入）前 5 名，存在 `eval/tavily/<query>.json` |
| Claude（無搜尋） | 每組查詢開一個全新的 Claude 子代理（看不到其他對話），只給 §9.1 的 prompt，不能用任何工具，只能靠模型本身的知識 |
| Claude（有搜尋） | 同上，但可以用網頁搜尋與讀取網頁，接近現在的 claude.ai |

  Claude 的輸出存在 `eval/llm/claude-nosearch/<query>.md`、`eval/llm/claude-search/<query>.md`，檔案開頭寫日期、模型版本與用法。不用參與開發的那個 Claude 對話直接回答：它看過本系統的快取結果，答案會受影響。

- **查詢**：§10.2 的 10 組，加上 3 組偏好（行銷＋台北＋暑期、Python＋台北、設計＋暑期），共 13 組。
- **指標**（每組取前 5）：

| 指標 | 定義 |
| --- | --- |
| P@5 | 前 5 名中，標記為「適合無經驗學生的實習頁」的比例 |
| 有效連結率 | 網址可以正常開啟（HTTP 200），而且不是錯誤頁、職缺已關閉頁的比例；LLM 常會編造網址。網站擋下自動讀取（403、429、驗證頁）時無法判斷，不算進分母，另外列出數量 |
| 年資誤收數 | 前 5 名中，要求 1 年以上經驗的職缺數 |
| 偏好符合率 | 有設定偏好的查詢中，前 5 名符合地區或期別的比例 |
| 時效 | 前 5 名中，招募期間已經過期的數量 |

- **標記（P@5、時效）**：由另開的 Claude 標記 agent 盲測：每組查詢的所有網址合併、去重、打亂順序，標記者不知道網址來自哪個對象。每個網址都要實際打開，依下列標準標記 1／0 並寫一句理由：
  1. 點進去的頁面上（或點一次就到的地方）有和查詢領域相關、現在或即將可以申請的實習；
  2. 沒有要求 1 年以上工作經驗；
  3. 是台灣的實習（或可在台灣遠端）；
  4. 不是心得文、課程廣告、懶人包、新聞報導。
  
  打不開或讀不到內容的網址標 0，理由寫「無法開啟」。標記存在 `eval/labels.csv`（`query,url,suitable,expired,reason,labeler`）。報告註明「AI 盲測標記」；組員可以抽樣確認，報告附上一致率。
- **自動檢查**：`eval/evaluate.py` 用標記檔與抓下來的頁面計算有效連結率、年資誤收（§6.4 的 pattern）、偏好符合率（§6.8 的字典），輸出 `eval/report.md`。
- 結果整理成表格和圖，放進期末報告。

---

## 10. 測試與驗收

### 10.1 單元測試（JUnit 5）

| 對象 | 測試內容 |
| --- | --- |
| countKeywords | 長詞優先（「暑期實習」、"summer internship"）；內文上限 10 次；`intern` 不會比對到 `internal` |
| 年資 regex | `exp-samples.tsv` 的 195 句全部判斷正確（`ExperiencePatternTest`）。重點案例：「需 2 年以上相關工作經驗」、「兩年以上行銷經驗」、「相關經驗 1 年」、"3+ years of experience"、"at least 2 years" 會命中；「經驗不拘」、「具相關經驗佳」、「具 1 年以上相關經驗者佳」、「公司成立 10 年以上」、"experience is a plus"、"up to 1 year of experience" 不會命中 |
| calculateTreeScore | proposal 範例 A=36、B=16、C=8；1 個 12 分子頁面和 5 個 12 分子頁面的貢獻相同，都是 6 |
| PreferenceMatcher | 選台北時，「新北市板橋」和 "New Taipei" 不會被當成台北，判為 NEARBY（同在北部）；「高雄」判為 CONFLICT；"Taipei" 判為 MATCH；選中部時「彰化」判為 MATCH；竹南（苗栗）不是新竹 |
| Region | 20 個縣市各屬於一個區域、都有同義詞；區域的 Q4 用主要城市 |
| BoManager.rank | 依 rankScore（treeScore × 查詢相關度係數 × 偏好係數）排序；負分用除的；沒有查詢時係數是 1；低於門檻的樹偏好係數最多 1 |
| QueryRelevance | root 有職缺行（查詢詞＋實習詞同一行）是 3、只有子頁有是 2、只是提到是 1、沒有是 0；標題依「 | 」切段，網站名稱裡的查詢詞不算；字典翻譯也算；英文用字邊界（`PM` 不會比對到 `3pm`、`intern` 不會比對到 `internal`）；讀不到的 root 再乘 UNVERIFIED_FACTOR；超過 40 字的行不算（Tavily 摘要除外）；行政、PM、資料分析、軟體工程使用 relevanceTerms；心得文（面試經驗分享、r/、實習日記、專訪…）、文章頁（/blog/、/articles/、medium.com…；Dcard、Facebook 貼文不算）、104 相似工作頁與學校實習制度頁（實習專區、實習課程…）最高 1，有招募詞的不算，網站名稱裡的「徵才」不算；人資、會計、業務、法務的同義詞（人力資源、lawyer、審計、sales）；「行政院」不算行政；硬體、晶片的設計不算「設計」，查「IC 設計」不受影響；「nvidia 行銷」兩個詞都要對得上；輝達、NVIDIA 互相比對；技能詞（Python）有實習職缺行＋內文有技能就算 3，JavaScript 不算 Java；半形字元算 0.5 字；付費實習方案網域、系所制度頁（內文招募詞少於 2 種）最高只算「提到」，輔仁會計系這種實習訊息版與系辦轉貼的單則公告不受影響 |
| ExpiryDetector | 西元、民國年份；民國學年算到隔年；取最大年份；範圍外的數字（2000、32000、120）不算；內文「停止招募」、截止日已過（數字與英文日期）算過期；截止日在今天以後、沒有年份、日期不在截止詞附近、整頁還有之後的日期時不算；實習結束時間已過算過期；日期在「截止」前面、民國日期、範圍用結束日、即日起至；明年的實習期間不算還在收件；公告日不是截止日，超過 180 天算舊公告；標題沒有年份時看新聞區網址的日期，文章編號與新聞區以外的網址不算 |
| ForeignDetector | 簡體字標題、國外地名（菲律賓、美國、New York、Tokyo）、.cn／.hk／.sg 網域算非台灣；「香港商」「美國商會」「英國語文學系」「日文」「書法國際」不算；標題有台灣地名時不算，但「美國實習」「海外實習」不受台灣地名影響；英文地名要有字邊界（Korean 不算 Korea） |
| DuplicateFolder | 標題與內文都相同的轉貼合併到排名前面的那筆；標題相同但內文不同的不合併；短標題（Instagram）不合併 |
| KeywordCount | h1～h3 每個關鍵字最多算 5 次、內文最多 10 次 |
| RelatedTermExtractor | df 相同時保留長詞；df 較高的短詞保留；過濾掉查詢詞、關鍵字、地區期別、數字和停用詞；開頭或結尾是虛字的片段（的工、個月）、通用詞（參與、團隊、university、email）不算；df 按網站計算（同一網站多頁只算 1）；只看前 10 名；最多 8 個 |
| SearchCommand（Stage 4） | 自動延伸送出 2 個查詢、和 round 0 去重合併、標示 round 與相關詞；點選相關詞時查詢是「原始輸入 相關詞」；合併候選時文章頁排最後、名額不夠時先捨棄 |
| SearchCommand（§5.4、§6.12） | 實習站職缺接在 Tavily 候選後面、不改變 Tavily 名次、用列表上的標題、不展開子連結；404 標「網頁已下架」，403 不標 |
| InputParser | 去掉「實習」「職缺」；地區、期別轉成偏好；選單優先；「台中銀行」「校外實習」「internal audit」不拆；只有「實習」時照原樣 |
| NameQuery | 領域、技能、職務不算名稱；產生的查詢；同單位的其他寫法（不含永豐餘）；官方網站、徵才頁、心得文、官網新聞稿的分類；國外同名單位不算；同網域只有一頁拿滿加分；領域查詢的分數不變；公司加領域的排序（兩者都有 > 只有公司 > 只有領域 > 都沒有）；職缺總表排在該公司自己的公告後面，標題有簡稱、英文名或沒有標題的不降；簡稱與全名雙向比對；知道官網網域時只認網域；和徵才無關的官方頁只留一頁；官網結果移到最前面；標題最後一段是該單位的網站名稱；平台公司的官網與論壇分開 |
| InternSiteService | 只挑職稱同時有查詢詞與實習詞的職缺；跨列表去重、最多 5 筆；讀不到的列表略過並回報不完整；逾時時保留已讀到的列表（固定 HTML，不連網路） |
| QueryExpander | 中文輸入、英文輸入、字典查不到、有偏好四種情況，產生的查詢都正確；公司名（NVIDIA → 輝達 實習）；多個詞逐詞翻譯；Q5 只搜尋 Yourator、Cake（include_domains）；非台灣頁面乘 0.3 |
| URL 正規化 | 去掉 fragment、utm、ref、locale/lang/hsLang 參數後，視為同一個網址；其他參數保留 |
| getSubLinks | §7.1 的排除規則、排序（實習詞 → 同網站 → 出現順序）、同一上層路徑最多先挑 2 個 |
| RateLimiter | 每個 IP 60 秒內最多 5 次；不同 IP 各自計算；過期後空出名額；被拒絕的不算次數；閒置的 IP 會被清掉；第 6 次回 429 而且不呼叫 Tavily |
| TreeBuilder | 最多到 depth 2；visited 避免迴圈與重複；失敗的子頁面列出但不算平均；每棵樹各自的 visited；超過時限時 partial；上一層被拒絕的路徑不再選；root 逾時重試一次、403 不重試（用假的 HTMLHandler，不連網路） |

### 10.2 整合驗收

- 10 組測試查詢：行銷、Python、設計、財務、資料分析、PM、行政、新媒體、software engineering、marketing。
- 每組的前 5 名中，至少 3 筆是適合無經驗學生的實習頁；10 組中至少 7 組，本系統的 P@5 不低於 Tavily 原始排序。
- 其中 3 組加上偏好（例如「行銷 + 台北 + 暑期」），前 5 名中至少 3 筆標示符合偏好。
- 每次調整權重，都在 `docs/tuning-log.md` 記錄調整前後的差異。

---

## 11. 錯誤處理

| 狀況 | 處理 |
| --- | --- |
| 輸入空白 | 前端不送出並顯示提示；後端回 400 |
| 沒設定 TAVILY_API_KEY、API 錯誤（401/429/5xx） | 有快取就用快取；沒有就回 503 並顯示「搜尋服務暫時無法使用」 |
| Tavily 沒有結果 | 顯示「找不到結果」 |
| 實習站列表讀不到或超過 10 秒（§5.4） | 用已經讀到的列表與 Tavily 的結果繼續，`meta.failedQueries` 加上「大港青年實習站」 |
| 單頁 403、逾時、解析失敗、§7.3 的不能用頁面 | root 改用 raw_content 或 content 計分（Stage 1、2 沒有 Tavily，列為讀取失敗並排在最後）；子頁面略過，不算進平均 |
| 整次查詢超過 `QUERY_DEADLINE_MS` | 取消還沒完成的任務，用已完成的部分排序，回傳 `partial: true` |
| 網站回 429（請求太頻繁） | 不重試；這個網站暫停 `HOST_COOLDOWN_AFTER_429_MS`，期間的子頁面直接列為失敗 |

---

## 12. 非功能需求

- 沒有快取時，單次查詢在 30 秒內回傳；有快取時在 10 秒內。
- 最壞情況的頁數：30 個 root ×（1 + 5 + 25）= 930 頁。實測太慢的話，先把 depth 2 的子連結上限降到 3（只要改 ScoreConfig 一個地方）。
- API key 不能出現在前端程式碼、回應內容或 git 紀錄裡。

---

## 13. 時程（修訂建議）

| 週次 | 工作 | Stage |
| --- | --- | --- |
| 第 9 週 | 繳 proposal；實測 Tavily 回傳的內容與 raw_content；收集中英年資句型各 20 句（已完成：195 句，見 `docs/exp-regex-tuning.md`） | — |
| 第 10 週 | 計分、`rank-pages` 指令模式 | 1 |
| 第 11 週 | 建樹、`rank-sites`、子連結選擇規則 | 2 |
| 第 12 週 | TavilySearchService、查詢擴展（中英）、偏好排序、Spring Boot API | 3 |
| 第 13 週 | 相關詞擷取與自動延伸；前端；Docker 部署 | 4、5 |
| 第 14 週 | 部署；手機版介面與 PWA；調權重；收集 LLM 輸出並比較；修 bug | 5、6、7 |
| 第 15 週 | Demo（12 分鐘） | — |

---

## 14. 與 proposal 的差異

1. **子頁面分數由加總改為平均**（§6.7）。原本的公式中，每往下一層頁面數量最多 ×5、衰減只有 ×0.5，淨效果是每層 ×2.5，入口頁會因為子頁面多而拿高分。
2. **加入地區與期別的優先排序**（F2、§6.8～6.10）。原本「可擴增功能」裡的地區篩選改為必做，而且做成優先排序，不刪除結果。
3. **支援英文頁面**（§5.1、§6.1～6.4、§6.8）。
4. **搜尋 API 定為 Tavily**（§5.2）。Tavily 沒有相關搜尋，所以 Stage 4 改成從網頁內容擷取相關詞，並可以自動延伸搜尋一輪（§4.4）。
5. **介面由 Swing 改為網站**（§8），以符合 Stage 5；ViewControl 和 Mediator 由 SearchController 與前端取代。
6. **新增 Stage 1、2 的指令模式**，輸出每個關鍵字的次數與樹狀結構（§4.1、§4.2），符合老師要求的輸出格式。
7. **新增 LLM 比較**（§9），2026-12-06 起改為 Stage 7。
8. **子連結選擇規則**（§7.1）與 **Tavily 原始名次比較**（F3）。
9. **年資扣分不包含「具相關經驗佳」**（§6.4）。
10. **加入查詢相關度排序與 h1～h3 次數上限**（§6.3、§6.11）。原本的計分不看使用者輸入的詞，實習總表會排在真正相關的職缺頁前面。
11. **Stage 6 改為行動化**（§8.5），依老師新版的 Stage 清單；LLM 比較改為 Stage 7。
12. **排序由分層改為單一分數**（§6.10）：查詢相關度與偏好從排序層級改成乘在 treeScore 上的係數，全部結果一起排序。
13. **查詢相關度改看職缺行**（§6.11）：從「查詢詞在不在標題」改成「點進去的頁面有沒有一行同時寫著查詢詞和實習」，並對讀不到的網頁打折。
14. **心得文、過期公告、重複轉貼、公司名**（§5.1、§6.11、§6.12）：心得文最高只算「提到」；標題年份早於今年的乘 0.5；同一則公告只留一筆；字典加入公司名稱，多個詞的輸入每個詞都要對得上。
15. **「提到」係數 0.3 → 0.15、相似工作推薦頁最高只算「提到」**（§6.11）：只提到查詢詞的大型總表不再排第 1。
16. **求職平台查詢、非台灣頁面、學校實習制度頁**（§5.1、§6.11、§6.12）：Stage 7 評估中 Python、設計排名最差。多送一個只搜尋 Yourator、Cake 的查詢（每次搜尋多 1 credit）；對岸、港澳、新加坡的頁面乘 0.3；學校的實習制度說明頁最高只算「提到」；技能詞（Python、Java、SQL、Excel）不要求和「實習」同一行。
17. **文章頁、相關詞雜訊、新領域比對詞**（§4.4、§6.11）：使用者查「PM＋台北」時前 10 名有 104 college、Medium、Yourator 專欄等文章。網址是部落格、專欄路徑或文章平台的頁面最高只算「提到」；心得詞只看標題的頁面名稱；相關詞去掉通用詞與切在詞中間的片段；人資、會計、業務、法務補上同義詞。
18. **內文過期、付費方案、系所制度頁、更多國外地名、文章排最後**（§5.3、§6.11、§6.12）：「設計」前 5 名仍是 0、「PM」第 5～9 名是文章、英文職缺標題超過 40 字、「會計」前 10 名有系所制度頁、美國的實習沒被標成「可能不在台灣」。內文「停止招募」或截止日已過也算過期；半形字算 0.5 字；系所頁內文招募詞少於 2 種最高只算「提到」；加入美日韓歐與東南亞地名；合併候選時文章排最後。Q5 改要 20 筆試過但變差，沒有採用。
19. **直接讀取實習站、網頁已下架、設計的排除詞**（§5.4、§6.11、§6.12）：「設計」前 5 名仍是 0，原因是候選裡沒有開放中的職缺。加入大港青年實習站的公開列表；404／410 與實習結束日已過算過期；硬體、晶片的設計不算「設計」。`EXPIRED_FACTOR` 維持 0.5（試算 0.3 沒有改善）。
20. **名稱查詢**（§5.1、§6.13）：輸入公司或實驗室名稱時，官網常常不在候選裡，不相關但「實習」很多的文章反而排在前面。多送找官網的查詢，官方網站與徵才頁加分，沒提到該單位的頁面壓低。
21. **讀懂輸入**（§4.3、§6.13）：輸入「永豐金控 實習」時「實習」被當成查詢詞，公司規則失效、官網消失。搜尋前先去掉這類詞，地區、期別轉成偏好；公司加領域也套用名稱查詢。
22. **名稱查詢的總表與舊新聞**（§6.12、§6.13）：用 20 個沒測過的名稱測試時，職缺總表、新聞標籤頁、2005 年的官網新聞排在前面。只在內文列出名稱的頁面最高 0.15，新聞區網址的舊日期算過期，並補上簡稱與官網網域對照。
23. **官網被自己的筆數上限切掉**（§6.13）：找官網的查詢只取前 5 筆，但官網常在第 6～9 筆。改成先把官網移到最前面再取，並從標題的網站名稱認官網，不必每家公司都加對照表。
24. **截止日的各種寫法與薪資頁**（§6.11、§6.12）：台灣高鐵第 1 名前一天就截止卻沒標過期，因為日期寫在「截止」前面、頁面又有明年的實習期間；反過來，還在收件的台積電學年實習被公告日誤判成過期。薪資情報頁（比薪水）不是職缺，最高只算「提到」。

## 15. 不在範圍

- 依實習類型（暑期、學期）分組顯示
- 全職職缺
- 中文、英文以外的語言，以及台灣以外的地區
- 使用者帳號、收藏、投遞
- 執行 JavaScript 的動態網頁讀取（讀不到時改用 Tavily 的 raw_content）
- 原生 App（iOS、Android）：Stage 6 用 PWA 達成，不另外開發原生 App

## 16. 待決事項

| # | 問題 | 決定時間 |
| --- | --- | --- |
| 1 | Tavily 免費額度是否夠開發與 Demo 使用 | 第 9 週 |
| 2 | ~~部署平台~~：2026-12-06 決定用 Render（§8.4） | 第 13 週 |
| 3 | `PREF_MIN_SCORE`、偏好字典、FieldDictionary 的最終內容 | 第 14 週 |
| 4 | 老師是否接受「手機版網頁＋PWA」作為 Stage 6 的 Mobilize（或要求原生 App） | Demo 前 |
| 5 | ~~要不要用 schema.org `JobPosting`（可申請的職缺、有截止日）加權~~：2026-12-06 決定不做。13 組測試查詢 304 筆結果中，讀得到的 135 頁只有 5 頁（3.7%）帶 JobPosting，加權幾乎沒有作用；「應徵／Apply」字樣也不可靠（§6.11） | 調權重時 |
