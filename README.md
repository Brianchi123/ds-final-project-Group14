# HW8 - Lookup（Tavily Search API）

輸入關鍵字，後端呼叫 Tavily Search API，把標題、網址、摘要顯示在自己的頁面上。查無結果時會顯示「沒有找到結果」。

## 技術
- Spring Boot 3 + Thymeleaf
- Tavily Search API（`POST https://api.tavily.com/search`）

## 專案結構
```
src/main/java/com/example/search/
├── SearchApplication.java          # 主程式
├── controller/SearchController.java # 接收 ?q=，把結果交給頁面
├── service/TavilySearchService.java # 呼叫 Tavily、整理 JSON
└── model/SearchResult.java          # 標題 / 網址 / 摘要
src/main/resources/
├── application.properties
├── templates/index.html
└── static/style.css
```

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

## 執行
```bash
mvn spring-boot:run
```
（或直接在 IDE 執行 `SearchApplication.java`）

打開 http://localhost:8080

## 期末專案：Stage 1（Page Ranking）

規格見 `docs/spec.md` §4.1、§6。讀 `data/stage1_urls.txt` 的每個網址（只讀 root），依關鍵字次數計分並排序。

```bash
mvn package
java -jar target/app.jar rank-pages data/stage1_urls.txt   # 印出排名與每個關鍵字的次數，另存 out/stage1.json
mvn spring-boot:run                                        # 網站：http://localhost:8081/stage1，JSON：/api/stage1
```

- 計分參數都在 `core/ScoreConfig.java`。
- 讀到的 HTML 會快取在 `cache/html/`（1 天），Demo 時重跑結果穩定。
- 被擋（403）、找不到頁面、需要 JavaScript 才有內容的網址，會列為「讀取失敗」並寫出原因（spec §7.3）。
- 年資扣分句型的調整過程：`docs/exp-regex-tuning.md`。
