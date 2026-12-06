# 排序調整紀錄

每次調整 ScoreConfig 或排序規則，都在這裡記錄調整前後的差異（spec §10.2）。

## 2026-12-06：查詢相關度排序（§6.11）＋ h1～h3 次數上限（§6.3）

**問題**：搜尋「行銷」時，前幾名是不分領域的實習總表與求職平台首頁，「行銷」只出現在內文。原因：

1. nodeScore 只看固定的關鍵字表，不看使用者輸入的詞。
2. h1～h3 的次數沒有上限：careeros.cc 的 h1～h3 有 47 個「實習」，光這個詞就 321 分。

**修改**：

- `ScoreConfig.HEAD_CAP = 5`：h1～h3 每個關鍵字最多算 5 次。
- 排序改成 queryLevel → prefLevel → treeScore（`BoManager.RANKING`）；queryLevel 由 `QueryRelevance` 計算。

**測試查詢**：「行銷」（無偏好），使用同一份 Tavily 與 HTML 快取，候選 17 筆。

| 名次 | 修改前 | treeScore | 修改後 | queryLevel | treeScore |
| --- | --- | --- | --- | --- | --- |
| 1 | careeros.cc 2027 實習職缺總表 | 497.7 | tw.linkedin.com Summer Marketing Intern 職缺 | 2 | 215.1 |
| 2 | go.104.com.tw Top internship Jobs | 200.7 | gift.org.tw 全球專業實習聯盟平臺 | 2 | 175.5 |
| 3 | gift.org.tw 全球專業實習聯盟平臺 | 176.2 | glassdoor.com internship marketing Jobs | 2 | 41.0 |
| 4 | cd.nccu.edu.tw 政大職涯平台 | 139.1 | tw.indeed.com Marketing Intern 職缺 | 2 | 41.0 |
| 5 | glassdoor.com internship marketing Jobs | 41.0 | 1111.com.tw「行銷｜學生實習」職缺 | 2 | 34.0 |

- 前 5 名中標題含「行銷／marketing」的：修改前 1 筆 → 修改後 5 筆（gift.org.tw 的 h1～h3 有「行銷」）。
- careeros.cc：497.7 → 245.7，排第 12（queryLevel 1）；go.104.com.tw 排第 13、政大職涯平台排第 14。
- 不分領域的平台首頁（careerjet.com.tw 兩筆、104 學生頁）queryLevel 0，排在最後。

**還要觀察**：

- 心得文仍可能排很前面：開「自動延伸一輪」後，「簡單 JAN DAN 實習心得」（jandancare.com）排第 4（107.0 分，queryLevel 2）。干擾詞「心得」權重只有 −2，抵不過核心詞的分數；之後調權重時一併處理。

- 「行銷 實習生 招募」（Q2）Tavily 回 0 筆，可能要改成「行銷 實習生」；等 10 組測試查詢跑完再決定。
- 求職平台的職缺列表頁（LinkedIn、1111、Cake）現在排很前面；它們是「行銷實習職缺」沒錯，但不是單一職缺頁。Stage 6 評估 P@5 時再看要不要處理。

- 相關詞雜訊（2026-12-06，impeccable 評分時發現）：「行銷」＋台北＋暑期的相關詞出現「也可」、「人的」、「需求」，Render 上則有 university、building、facebook。要補 `RELATED_ZH_STOPWORDS`／`RELATED_EN_STOPWORDS`，或檢查 n-gram 是否切到半個詞；調權重時一起處理。前端目前先只顯示前 4 個。
