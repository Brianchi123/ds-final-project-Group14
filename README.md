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
