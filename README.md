# 無經驗學生實習搜尋引擎（資料結構期末專案 Group 14）

使用者輸入領域、技能，或公司、實驗室名稱（例如「行銷」、「Python」、「永豐金控」），系統用 Tavily 搜尋候選網頁，自己讀取每個網頁與它的子連結並建成樹，再依我們的計分規則，把**適合沒有經驗的大學生、在台灣的實習頁**排在前面。支援繁體中文與英文頁面。

網站：<https://intern-search.onrender.com>（免費方案，閒置後第一次開啟約需 1 分鐘）

完整規格見 [`docs/spec.md`](docs/spec.md)，調整紀錄見 [`docs/tuning-log.md`](docs/tuning-log.md)，簡報在 [`docs/slides/`](docs/slides/)。

## 進度（對照老師的 Stage 1～6，另加 Stage 7）

| Stage | 內容 | 狀態 |
| --- | --- | --- |
| 1 Page Ranking | `rank-pages`：只讀 root，依關鍵字次數算 nodeScore 並排序，列出每個關鍵字的次數 | 完成 |
| 2 Site Ranking | `rank-sites`：每個網址展開成樹（depth 2、每頁最多 5 個子連結），post-order 計算 treeScore | 完成 |
| 3 搜尋與排序 | 查詢擴展 → Tavily 搜尋 → 建樹 → 排序；顯示 Tavily 原始名次與名次變化；地區、期別偏好優先 | 完成 |
| 4 相關關鍵字 | 從前 10 名網頁擷取相關詞，可點擊重搜或自動延伸一輪 | 完成 |
| 5 上線 | REST API + 單頁前端、每 IP 次數限制，用 Docker 部署到 Render（`render.yaml`） | 完成 |
| 6 行動化 | 手機版介面＋PWA（加到主畫面，像 App 一樣開啟） | 完成 |
| 7 與 LLM、Tavily 比較（延伸） | 同一組 13 個查詢比較本系統、Tavily 原始排序與 Claude，報告見 [`eval/report.md`](eval/report.md) | 完成 |

首頁 `/` 就是搜尋頁，勾選「顯示計分細節」可以看到分數算式、名次變化與樹狀結構；JSON API 是 `/api/search?q=行銷&region=TAIPEI&period=SUMMER`。
Stage 4：結果上方的相關詞按鈕會以「行銷 + 相關詞」重新搜尋（`&related=品牌`）；勾選「自動延伸一輪」（`&expand=true`）會取前 2 個相關詞各多搜尋一次，多用 2 個 credit、多約 20 秒。

## 環境需求

- Java 17 以上、Maven 3.9
- Tavily API key（Stage 3 起才需要；Stage 1、2 不呼叫 Tavily）。每次搜尋送 3～6 個查詢，每個查詢扣 1 credit；結果快取在 `cache/tavily/`（7 天），重複查詢不扣 credit。沒有金鑰也沒有快取時，搜尋回「搜尋服務暫時無法使用」（503）。

## 設定 API 金鑰

金鑰**沒有**放在 repo 裡，二選一：

**方法 1：環境變數**
```bash
# macOS / Linux
export TAVILY_API_KEY=tvly-xxxxxxxx
# Windows PowerShell
$env:TAVILY_API_KEY="tvly-xxxxxxxx"
```

**方法 2：secret.properties**（已列在 `.gitignore`）
在專案根目錄新增 `secret.properties`：
```
tavily.apiKey=tvly-xxxxxxxx
```

`secret.properties`、`.env`、`cache/`、`out/` 都不能 commit。

## 執行

```bash
mvn spring-boot:run      # 網站：http://localhost:8081
mvn test                 # 跑全部單元測試（不連網路、不呼叫 Tavily）
mvn package              # 打包成 target/app.jar
```

### Stage 1、2（指令模式）

```bash
java -jar target/app.jar rank-pages data/stage1_urls.txt   # Stage 1：排名與每個關鍵字的次數，另存 out/stage1.json
java -jar target/app.jar rank-sites data/stage1_urls.txt   # Stage 2：排名與樹狀結構，另存 out/stage2.json
```

網站上也可以展示：頁面 `/stage1`、`/stage2`；JSON `/api/stage1`、`/api/stage2`。

- `data/stage1_urls.txt` 由組員人工挑選 10～15 個網址，涵蓋官網實習頁、求職平台、政府實習平台、心得文、課程廣告，檔案註解寫明每個網址的類別（挑選規則見 spec §4.1）。
- 讀到的 HTML 快取在 `cache/html/`（1 天），Demo 時重跑結果穩定。Stage 2 第一次（沒有快取）約 45 秒、讀約 190 頁，**Demo 前先跑一次**。
- 同一網站同時最多 1 個連線、每秒最多 1 個請求；網站回 429 時暫停 60 秒、不重試（spec §7）。
- 被擋（403、防爬蟲驗證頁）、軟 404、需要 JavaScript 才有內容的網址，列為「讀取失敗」並寫出原因，排在最後（spec §7.3）。讀取失敗的子頁面仍列在樹上，但不算進父節點的平均。

### Stage 5（Docker）

```bash
docker build -t intern-search .
docker run -p 8081:8081 -e TAVILY_API_KEY=tvly-xxxxxxxx intern-search   # http://localhost:8081
```

- 金鑰只用環境變數傳入；`secret.properties`、`cache/` 不會進映像檔（`.dockerignore`）。
- 雲端平台用環境變數 `PORT` 指定埠號；部署在反向代理後面時再設 `CLIENT_IP_HEADER=X-Forwarded-For`。
- `/api/search` 每個 IP 每分鐘最多 5 次，超過時顯示「搜尋太頻繁…」（`app.rate-limit.per-minute`）。
- 記憶體：512 MB 的免費方案夠用（實測整個程式最多約 300～350 MB，spec §8.4）。
- 部署到 Render 免費方案，設定在 `render.yaml`：Render 後台選 New → Blueprint、連結這個 repo，輸入 `TAVILY_API_KEY`。之後 push 到 `main` 會自動重新部署。
- 免費方案閒置 15 分鐘會休眠（喚醒約 1 分鐘），重啟後快取清空；Demo 前先開一次網址，再把要展示的查詢跑一次。

## 計分方式（摘要）

所有參數只放在 [`core/ScoreConfig.java`](src/main/java/com/example/search/core/ScoreConfig.java)，詳細規則見 spec §6。

```
nodeScore(n) = Σ_k  w_k · ( 3·c_title(k) + 2·min(c_head(k), 5) + min(c_body(k), 10) )  −  5·e(n)
treeScore(n) = nodeScore(n) + B(n) + 0.5 · avg(成功讀到的子頁面 treeScore)
```

- **關鍵字**分四組：核心詞（實習、internship…，w=3）、條件詞（不限科系、no experience required…，w=3）、資訊詞（實習津貼、how to apply…，w=2）、干擾詞（心得、課程、tutorial…，w=−2）。
- **比對**：文字先做 NFKC 正規化；長詞優先（「暑期實習」算過就不再算「實習」）；英文用字邊界，`intern` 不會比對到 `internal`。
- **年資扣分 e(n)**：每句要求 1 年以上經驗的句子扣 5 分；「者佳」、"preferred" 等加分條件與「不拘」、"no experience" 不扣。句型依 195 句真實職缺句子調整，過程見 [`docs/exp-regex-tuning.md`](docs/exp-regex-tuning.md)。
- **網域加分 B**（只算 root）：網址含 intern、careers、recruit 等的官網 +20；求職平台（104、1111、Yourator、CakeResume、LinkedIn）+10。
- **子頁面取平均**而不是加總，入口頁不會因為子頁面多就拿高分（spec §14-1）。
- Stage 3 起依單一的**排序分數**排名，不分層（treeScore 是負的時候改用除的）：

```
rankScore = treeScore × 查詢相關度 × 偏好 × 可信度 × 過期 × 非台灣
```

| 係數 | 條件 | 值 |
| --- | --- | --- |
| 查詢相關度 | 點進去的頁面有相關實習／只有子頁有／只提到／沒提到 | 1／0.6／0.15／0.1 |
| 偏好（地區、期別各算一次） | 符合／沒寫或鄰近縣市／不符 | 1.2／1／0.6 |
| 可信度 | 網頁讀不到，只能依搜尋摘要判斷 | 0.6 |
| 過期 | 年份太舊、截止日已過、停止招募或網頁已下架 | 0.5 |
| 非台灣 | 標題或網域看起來在國外 | 0.3 |

- 輸入公司或實驗室名稱時改用 `rankScore = (treeScore + 加分) × 係數`：官方網站 +60、其他網站刊登的徵才頁 +20（spec §6.13）。
- treeScore 低於 10 的頁面不會因為符合偏好而加分。Tavily 的 `score` 不參與排序，只記錄原始名次。
- Stage 3 的 root 讀不到（403、逾時、需要 JavaScript）時，改用 Tavily 的 raw_content、content 計分，結果上會標示「改用 Tavily raw_content」。

## 專案結構

```
src/main/java/com/example/search/
├── SearchApplication.java
├── controller/   SearchController（首頁）、StagePageController（/stage1、/stage2）、ApiController（/api/*）
├── command/      Facade（Singleton）、Signal、AbstractCommand、SearchCommand、RelatedCommand（Command Pattern）
├── service/      InputParser、QueryExpander、FieldDictionary、TavilySearchService、InternSiteService、
│                 HTMLHandler（讀頁、擷取子連結）、TreeBuilder、HostThrottle、
│                 QueryRelevance、NameQuery、PreferenceMatcher、ExpiryDetector、ForeignDetector、
│                 DuplicateFolder、RelatedTermExtractor、Stage1Ranker、Stage2Ranker
├── core/         ScoreConfig、Keyword、KeywordCounter、ExperienceDetector、DictionaryMatcher、LanguageDetector、
│                 Node、Tree、BoManager、UrlNormalizer、DomainBonus
├── model/        SearchRequest、UserPreference（Region、Period）、SearchResult、SearchResponse、TreeResult、Stage1/2Report 等
├── config/       WebConfig、SearchRateLimitInterceptor、RateLimiter（每 IP 次數限制）
└── cli/          CliRunner（rank-pages、rank-sites）、Stage1Printer、Stage2Printer
src/main/resources/
├── application.properties   # 埠號 8081、tavily.apiKey
├── templates/index.html
└── static/                  # style.css、tree.js、stage1.html、stage2.html，以及 PWA 的 manifest、sw.js、offline.html、icons/
src/test/                    # JUnit 5 + Mockito；HTML 樣本在 resources/html/，Tavily 回應樣本在 resources/tavily/，年資句樣本在 resources/exp-samples.tsv
data/stage1_urls.txt         # Stage 1、2 的網址清單
docs/                        # spec.md、tuning-log.md、exp-regex-tuning.md、presentation-notes.md、slides/
eval/                        # Stage 7 的查詢、標記與比較報告
```

## 文件

- [`docs/spec.md`](docs/spec.md)：規格（以此為準）
- [`docs/exp-regex-tuning.md`](docs/exp-regex-tuning.md)：年資扣分句型的調整過程
- [`docs/tuning-log.md`](docs/tuning-log.md)：排序與權重的調整紀錄
- [`CLAUDE.md`](CLAUDE.md)：開發規則與 Claude Code 工具
