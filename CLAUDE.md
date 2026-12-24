# CLAUDE.md

資料結構期末專案（Group 14）：**無經驗學生實習搜尋引擎**。使用者輸入領域或技能，系統用 Tavily 搜尋，再依我們自己的計分規則，把適合無經驗大學生的台灣實習頁排在前面。

- **規格以 `docs/spec.md` 為準。** 實作與 spec 衝突時，先問，不要自行改規格；確定要改時，同一個變更也要更新 spec。
- 回覆、註解、UI 文字、commit 訊息都用繁體中文；程式識別字用英文。

## 指令

```bash
mvn spring-boot:run      # 啟動，http://localhost:8081（埠號在 application.properties）
mvn test                 # 跑全部測試
mvn -Dtest=ClassName test
```

- 需要 Java 17 以上、Maven 3.9。
- Tavily key 放在環境變數 `TAVILY_API_KEY`，或根目錄的 `secret.properties`（`tavily.apiKey=...`）。

## 架構

Spring Boot 3.3 + Thymeleaf，套件 `com.example.search`：

| 套件 | 內容 |
| --- | --- |
| `controller/` | `SearchController`（首頁）、`StagePageController`、`ApiController`（`/api/search`、`/api/stage1`、`/api/stage2`） |
| `service/` | `TavilySearchService`（呼叫 Tavily、快取）、`InternSiteService`（直接讀實習站列表，spec §5.4）、QueryExpander、FieldDictionary、HTMLHandler、TreeBuilder、InputParser（整理輸入，spec §4.3）、QueryRelevance、NameQuery（公司、實驗室名稱，spec §6.13）、PreferenceMatcher、RelatedTermExtractor |
| `model/` | SearchResult、SearchRequest、UserPreference（Region、Period）、DTO |
| `core/` | Keyword、Node、Tree、BoManager、ScoreConfig：計分與樹，是這門課的重點 |
| `command/` | Facade（Singleton）、AbstractCommand、SearchCommand、RelatedCommand（Command Pattern） |
| `cli/` | `rank-pages`、`rank-sites`（Stage 1、2 的輸出） |
| `config/` | `WebConfig`、`SearchRateLimitInterceptor`、`RateLimiter`：`/api/search` 每個 IP 每分鐘最多 5 次（Stage 5） |

老師的評分分成 Stage 1～6（Stage 6 是行動化），另外 Stage 7 是本組延伸的 LLM 比較；對照表在 spec §2。每個 Stage 都要能單獨展示。

## 規則

- **計分參數只放在 `ScoreConfig`**（權重、係數、上限、年資扣分、網域清單、地區與期別字典），其他地方不能寫死數字。
- **treeScore 的子頁面分數取平均**：`nodeScore + B + 0.5 × avg(子頁面 treeScore)`，用 post-order 計算。不要改回加總（原因見 spec §14-1）。
- 關鍵字比對一律**長詞優先**；英文用字邊界（`(?<![a-z0-9])…(?![a-z0-9])`，等同 `\b`），不分大小寫；文字先做 NFKC 正規化。
- 子連結要自己用 Jsoup 擷取並建成 Tree，**不要**改用 Tavily 的 `/crawl`、`/map`（Stage 2 的評分重點）。
- Tavily 的 `score` 只用來記錄原始名次，**不能**參與我們的排序。
- 網路讀取要有 timeout，一個頁面讀取失敗不能讓整次查詢失敗（處理方式見 spec §11）。
- **前端外觀以根目錄的 `DESIGN.md` 為準**（設計系統：顏色、字級、元件、Do's and Don'ts）。改 Thymeleaf 頁面或 `style.css` 前先讀它；重點規則：不要加不必要的次要標籤與說明文字，讓版面自己說明。

## 測試

- 計分、regex、樹、排序、偏好比對都要有 JUnit 單元測試；必測案例列在 spec §10.1。
- **測試不能呼叫真的 Tavily 或連網路**：用 Mockito mock `TavilySearchService`，HTML 用 `src/test/resources/` 裡的固定檔案。
- Tavily 每次搜尋都會扣 credit。開發時要開快取（`cache/`），不要寫迴圈大量呼叫。

## Claude Code 工具

| 類型 | 名稱 | 用途 |
| --- | --- | --- |
| MCP | `tavily`（`.mcp.json`） | 實測 Tavily 查詢、查看 raw_content。key 從環境變數 `TAVILY_API_KEY` 讀取，**會扣 credit**，用完就關 |
| MCP | `context7`（`.mcp.json`） | 查 Spring Boot、Jsoup、Jackson 等函式庫的最新文件，不用 key |
| MCP | `playwright`（`.mcp.json`） | Stage 5：用瀏覽器實際操作網頁 UI、截圖驗證。第一次執行會透過 `npx` 下載 |
| Agent | `ranking-tuner` | 用 10 組測試查詢調整 ScoreConfig，記錄到 `docs/tuning-log.md` |
| Agent | `regex-checker` | 檢查中英年資 regex 有沒有漏抓或誤抓（樣本在 `src/test/resources/exp-samples.tsv`） |
| Agent | `llm-eval` | Stage 7：評估 LLM 輸出，產生 `eval/report.md` |
| Agent | `impeccable-*`（5 個） | impeccable skill 叫用的子 agent（素材製作、設計系統紀錄、完成度審查、手動文字修改、動畫審查），做 Stage 5 網站介面時使用 |
| Skill | `/code-review`、`/security-review` | 開 PR 前檢查；security-review 特別檢查 API key 有沒有外洩 |
| Skill | `impeccable`（`.claude/skills/impeccable/`） | 設計、檢查、修飾前端 UI（Thymeleaf 頁面與 CSS）。從個人環境複製進來，更新時要手動同步 |

MCP 需要 Node.js（`npx`）。第一次開啟專案時，Claude Code 會詢問是否信任 `.mcp.json` 裡的伺服器。

## 不能做的事

- 不能 commit `secret.properties`、`.env`、`cache/`、任何 API key；key 也不能出現在前端或 log。
- 不要直接 push 到 `main`，除非使用者明確要求；組員協作請用分支加 PR。
