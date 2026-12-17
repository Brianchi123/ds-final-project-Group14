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

## 2026-12-06：10 組測試查詢的基準 P@5，評估 UNVERIFIED_FACTOR、QUERY_FACTOR

**方法**：10 組查詢＋3 組偏好（行銷＋台北＋暑期、Python＋台北、設計＋暑期），共 304 筆結果。用離線程式直接呼叫 `SearchCommand`：Tavily 關閉、只讀 `cache/tavily`（34 個檔案，跑之前和之後都是 34，沒有送出新的查詢），HTML 只讀 `cache/html`（沒有快取的頁面就當作讀不到）。係數不影響 treeScore，所以改係數時用同一份 treeScore 重新排序，結果和重跑完全相同。

**判斷「適合」**：點進去的頁面（root；讀不到時看 Tavily 內容）有沒有列出和查詢相符、學生可以申請的實習。心得、面試經驗、課程頁、討論串、系所首頁都算不適合。1111 搜尋頁一律算不適合（使用者實測：「行銷學生實習」點進去看到的是行政助理）。已經過期的實習公告（例如 2024、2025 年的台灣設計研究院暑期實習）暫時算適合。

**基準前 5 名**（rankScore 排序；U＝root 讀不到，依 Tavily 內容）：

| 查詢 | 前 5 名（Tavily 原始名次） |
| --- | --- |
| 行銷／marketing | careeros 總表(11)、LinkedIn Summer Marketing Intern(13)、go.104 internship(2)、gift.org.tw(12)、政大職涯平台(9) |
| Python | 臺大引水人 Inference Technologies(5)、臺大引水人 John Ju(10)、小雞上工 QA(Python)實習生(4)、政大資科系公告(16)、yes123 星展 Tech Internship(22) |
| 設計 | 大港青年 平面設計實習生(19)、TDRI 2026 暑期實習(10)、中科大室設系實習資訊(1)、Yourator YOTTA 設計實習生(9)、朝陽 特力暑期實習(8) |
| 財務 | go.104 intern(11)、ACCA Internship(6)、iAgora Finance(9)、文化財金系企業實習資訊(10)、臺大院訊 台積電實習經驗談(8) |
| 資料分析 | 中山 凱基數據分析實習生(2)、Yourator 昕力資料分析實習生(7)、實踐 麗嬰房數據分析實習生(1)、中山 DuPont 資料分析實習生 U(4)、臺大資料科學實習資訊(22) |
| PM | 1111 職點 PM Intern 面試經驗(8)、Reddit U(10)、Threads internx PM 篇 U(13)、Medium 實習心得 U(7)、Medium 實習心得 U(19) |
| 行政 | careeros 總表(8)、香港 Indeed 行政助理實習文章(20)、talentex.tw(27)、ECCT 實習文章(21)、臺大 檔案管理局實習(24) |
| 新媒體 | 銘傳新媒體系實習徵才(7)、華視新媒體部實習職務(1)、世新 SuperMedia 實習生(4)、Yourator Tenten 新媒體營運實習生(8)、政大 城邦暑期實習(15) |
| software engineering | LinkedIn 實習工程師(5)、Skyline Google SWE 實習(18)、dev.to Google 面試準備(13)、LinkedIn Summer Internship U(22)、清大轉發 Google 實習(23) |
| 行銷＋台北＋暑期 | 銘傳廣告系實習(3)、careeros(15)、LinkedIn(12)、gift.org.tw(17)、政大職涯平台(6)：5 筆都是 prefLevel +2 |
| Python＋台北 | Inference(6)、John Ju(13)、小雞上工 QA(5)、小雞上工 軟體測試(23)、政大資科系(21)：5 筆都是 prefLevel +1 |
| 設計＋暑期 | 北科互動系 TDRI 2025(18)、大港青年(23)、TDRI 2026(8)、海大 TDRI 2024(11)、長庚 TDRI 2026(14)：5 筆都是 prefLevel +1 |

**P@5（本系統／Tavily 原始排序）**：

| 查詢 | 本系統 | Tavily |
| --- | --- | --- |
| 行銷 | 5 | 2 |
| Python | 5 | 3 |
| 設計 | 5 | 5 |
| 財務 | 3 | 2 |
| 資料分析 | 5 | 5 |
| PM | 1 | 1 |
| 行政 | 1 | 3 |
| 新媒體 | 5 | 3 |
| software engineering | 4 | 2 |
| marketing | 5 | 2 |
| 行銷＋台北＋暑期 | 5 | 3 |
| Python＋台北 | 5 | 3 |
| 設計＋暑期 | 5 | 5 |

- 10 組中 8 組 P@5 ≥ 3（PM、行政沒有達到）；9 組不低於 Tavily（行政低於 Tavily）。§10.2 的「至少 7 組不低於 Tavily」有達到。
- 3 組偏好查詢的前 5 名都標示符合偏好。

**UNVERIFIED_FACTOR 掃描**（0.3、0.4、0.5、0.6、0.7、0.8、1.0）：13 組的 P@5 全部不變。

- 原因：root 讀不到時只有 Tavily 摘要可以計分，沒有子頁面、內容短，treeScore 本來就低。queryLevel 3 的 123 筆讀不到的結果，treeScore 中位數 26（四分位 21～32）；讀得到的 73 筆中位數 89（49～139）。就算係數是 1，也很少擠進前 5 名。
- 只有前 5 名名單有變：設計（≥0.8 時 JL DESIGN 的 FB 暑期實習貼文取代特力暑期實習，兩筆都是適合的實習）、software engineering（≥0.8 時 LinkedIn Google SWE 職缺取代清大轉發，兩筆都適合）、資料分析（1.0 時 Cake 搜尋頁取代臺大資料科學實習資訊）。
- 第 6～10 名的影響：調高時，1111 搜尋頁、Reddit、Medium 心得會排到讀得到的 queryLevel 1 頁面前面（例：Python 在 1.0 時，1111 排在 foundit 的 SWE 實習前面）；調低到 0.3 時，FB 社團裡真的職缺（財務的 Pinkoi Finance Intern）會排到財金系首頁後面。兩個方向各有好壞。

**QUERY_FACTOR 掃描**（一次改一個值）：queryLevel 1 改 0.2 或 0.4、queryLevel 2 改 0.5、queryLevel 0 改 0.05，P@5 全部不變。queryLevel 2 改 0.8 時財務從 3 變 4（大港青年實習站擠掉台積電實習經驗談），但 304 筆中只有這 1 筆是 queryLevel 2，而且使用者最重視「點進去就看得到」，不值得為 1 筆調整。

- 參數：無（`UNVERIFIED_FACTOR` 0.6、`QUERY_FACTOR` {0.1, 0.3, 0.6, 1.0}、`PREF_MATCH_FACTOR` 1.2、`PREF_CONFLICT_FACTOR` 0.6 都維持不變）
- 原因：上面的掃描範圍內，P@5 都沒有改善
- 結果：10 組中 0 組變好、0 組變差
- 決定：保留目前的數值

## 2026-12-06：干擾詞權重 −2 → −4（試驗）

- 參數：`ScoreConfig.KEYWORDS` 干擾詞組（心得、課程、補習、教學、懶人包、review、course、tutorial、bootcamp）的權重：−2 → −4
- 原因：前 5 名中還有心得、面試經驗文章（PM 第 1 名 1111 職點面試經驗、財務第 5 名台積電實習經驗談、software engineering 第 3 名 dev.to 面試準備、行政第 2 名香港 Indeed 文章）。
- 結果：10 組中 0 組變好、0 組變差（13 組的 P@5 都一樣）。上面這 4 篇文章都沒有離開前 5 名：它們的標題、h1～h3 寫的是「經驗分享」「經驗談」「面試準備」，不在干擾詞表裡。反而是系所頁面被扣分，因為導覽列有「課程」「教學」：師大設計系「產業實習」26.9 → −0.1（第 8 → 25 名）、世新新聞系「媒體實習」43.8 → 9.2（第 10 → 17 名）、長庚「實習公告」（設計＋暑期）第 5 → 8 名。只有 1111opt「實習回憶」（第 8 → 23 名）是降對了。
- 決定：還原

## 2026-12-06：CHILD_DECAY 0.5 → 0.4／0.3／0.2／0.1（試驗）

- 參數：`ScoreConfig.CHILD_DECAY`：0.5 → 0.4、0.3、0.2、0.1（子頁面仍取平均）
- 原因：使用者希望點進去的那一頁（root）對排序影響更大；「行銷」前 5 名的子頁貢獻佔 treeScore 的 3%～40%。
- 方法：同一支離線程式與標註，每個值重新編譯、重跑 13 組（treeScore 會變，所以不是只重排）。`cache/tavily` 前後都是 34 個檔案。
- 結果：13 組的 P@5 在 5 個值下全部相同（行銷 5、Python 5、設計 5、財務 3、資料分析 5、PM 1、行政 1、新媒體 5、SE 4、marketing 5、三組偏好都是 5）。10 組中 0 組變好、0 組變差。
  - 前 5 名只有名次互換，沒有進榜或出榜：設計（≤0.4 時 TDRI 和大港青年互換第 1、2 名）、Python（≤0.2 時小雞上工 QA 實習生升到第 1 名）、行銷＋台北＋暑期（≤0.2 時 careeros 和銘傳廣告系互換第 1、2 名）、設計＋暑期、software engineering（0.1 時 LinkedIn Summer Internship 升到第 3 名、dev.to 降到第 4 名）。
  - 第 6～10 名：資料分析在 ≤0.4 時，Apple Finance Data Analyst Intern（適合）取代清華職涯發展組（queryLevel 0）進到第 10 名；新媒體在 ≤0.2 時 Cake 媒體實習搜尋頁取代世新新聞系媒體實習；財務在 ≤0.2 時成大會計系和大港青年互換第 6、7 名。沒有明顯變好或變差。
  - 影響小的原因：排序主要由 queryLevel 係數（root 有沒有職缺行）和 root 本身的 nodeScore 決定，子頁平均乘上 0.5 之後，很少大到可以改變前 5 名的順序。「點進去那一頁最重要」已經由 queryLevel 3 的 ×1 和 2 的 ×0.6 反映。
- 決定：保留 0.5（數據沒有顯示哪個值比較好；改成 0.3 也不會變差，若要依原則改，需同時更新 spec §6.7 與 `TreeScoreTest` 的 proposal 範例 A=36、B=16、C=8）

## 2026-12-06：職缺行限 40 字、修正相關度比對詞（公式修改，使用者決定）

- 修改（spec §6.11）：
  - `ScoreConfig.POSTING_LINE_MAX_CHARS` = 40：超過 40 字的行不算職缺行；Tavily 摘要沒有分行，不套用。
  - `FieldDictionary.relevanceTerms`：行政 → administrative、admin（取代 administration）；PM 加產品經理、專案管理、product/project management/manager；資料分析加數據分析、data analysis/analytics/analyst。只影響相關度判斷，送給 Tavily 的查詢不變（快取仍可用）。
- 原因：ranking-tuner 的公式修改建議 1～4（心得文的長句被算成職缺行；administration 比對到機關名稱；PM、數據分析的同義詞不足）。
- 驗證：同一支離線程式只讀快取（`cache/tavily` 前後都是 34 個檔），13 組重跑。第一版連 Tavily 摘要也套用 40 字限制，PM 從 1 降到 0（Threads 上真的招募貼文被排出前 5 名），改成只限制讀得到的網頁後：

| 查詢 | Tavily | 修改前 | 修改後 |
| --- | --- | --- | --- |
| 行銷 | 2 | 5 | 5 |
| Python | 3 | 5 | 5 |
| 設計 | 5 | 5 | 5 |
| 財務 | 2 | 3 | 4 |
| 資料分析 | 5 | 5 | 5 |
| PM | 1 | 1 | 2 |
| 行政 | 3 | 1 | 2 |
| 新媒體 | 3 | 5 | 5 |
| software engineering | 2 | 4 | 4 |
| marketing | 2 | 5 | 5 |
| 行銷＋台北＋暑期 | 3 | 5 | 5 |
| Python＋台北 | 3 | 5 | 5 |
| 設計＋暑期 | 5 | 5 | 5 |

- 新標註：TVBS Data Intern、政大「人工智慧與大數據分析實習生」、中研院統計所 2025 Internship、成大會計系「徵才實習」列表 = 適合；中山醫「【111年實習】行政院環境保護署」= 不適合（「行政」是比對到「行政院」）。
- 結果：3 組變好、0 組變差。10 組中 9 組 P@5 ≥ 3 的目標仍未達成的是 PM、行政；行政仍低於 Tavily。
- 還沒解決：心得文的標題很短（「[PM intern]我的跨領域實習」「PM Intern 面試經驗分享」），仍會被標題算成職缺行；「行政院」「行政管理」等詞會被當成「行政」；重複公告與過期公告。
- 決定：保留。

## 2026-12-17：心得文、排除詞、過期、重複轉貼、公司名（公式修改，使用者決定）

- 修改（spec §5.1、§6.11、§6.12）：
  - 心得文：root 標題有 `ESSAY_WORDS`、沒有 `RECRUIT_WORDS` 時 queryLevel 最高 1。
  - 排除詞：「行政」排除行政院、行政區、行政法人。
  - 過期：標題最大年份早於今年 × `EXPIRED_FACTOR` 0.5。
  - 重複轉貼：標題（去掉網站名）相同、內文 bigram Jaccard ≥ 0.5 時合併。
  - 公司名：FieldDictionary 加 20 家公司；多個詞的輸入逐詞翻譯、每個詞各自算 queryLevel 取最低。
  - 「軟體工程」相關度比對詞加 software engineer、軟體開發、software development。
- 驗證：離線程式只讀快取（快取複製到暫存資料夾、不呼叫 Tavily），13 組重跑；另外用約 22 credit 實測 輝達、台積電、聯發科、台積電 軟體工程（11 次搜尋，`cache/tavily` 44 → 55 個檔）。
- 規則誤判檢查（13 組＋nvidia 的前 15 名）：
  - 心得文規則抓到 25 筆，加上招募詞例外後，真的職缺（JL DESIGN 開放徵選、數據分析實習生招募…你準備好了嗎？、NVIDIA 2026 校園招募…？）都沒有被誤判。
  - 過期規則抓到 11 筆，都是舊公告；1111、Cake 的「2026年11月」是今年，不受影響。
  - 重複：只用標題相似度（≥ 0.6）會誤判 1111 同版型的不同職缺、Medium Part1／Part4，所以要求標題相同＋內文相近。
- 有變化的查詢，前 5 名（依標題與網址判斷是否點進去就有相關實習；1111、104 列表頁讀不到，無法確認）：

| 查詢 | 修改前前 5 名 | 修改後前 5 名 |
| --- | --- | --- |
| PM | 1111 面試分享、Reddit、SurveyCake、Threads PM 篇、Medium 心得 | SurveyCake、Threads PM 篇、1111 面試分享（心得文）、104「【商務PM】實習生」相似職缺、1111「PM實習」列表 |
| 行政 | 港版 Indeed 問答、CareerOS、台灣微軟、PTT 心得、Vuori 行政實習生 | CareerOS（提到）、台灣微軟、Vuori 行政實習生、SAP Contract Management Intern、台橡行政助理實習生 |
| 設計＋暑期 | 台設院 2025、大港青年、台設院 2026、台設院 2024、長庚 | 大港青年、台設院 2026、長庚、臺中科大實習資訊、台設院 2025（過期） |
| 資料分析 | 第 2 名是 TVBS 2025 計畫 | TVBS 2025 降到第 5（過期） |
| nvidia 行銷（學期） | 10 筆全部「未提到」 | 第 1 名中央資管、第 4 名資策會「社群行銷助理實習生（NVIDIA 專案）」 |

- 公司名實測：
  - 輝達：nycu.edu.tw 與 osa.nycu.edu.tw 合併成一筆；前 5 名有 2～3 筆是 NVIDIA 的實習公告，另有 CareerOS 總表、104 相似職缺（不是 NVIDIA）。
  - 台積電：前 5 名都是台積電實習（中央大學、亞東科大 2027 學年實習、TSMC DNA Internship、ASU）。
  - 聯發科：MediaTek 官網、Internships.com、東華電機「聯發科技招募積體電路佈局實習」；第 1 名是 LinkedIn 總表（只提到）。
  - 台積電 軟體工程：第 1 名「IT Internship Recruitment (Software…)」；其他多半只提到，因為 Tavily 回的多是台積電整體的實習公告。
- 結果：PM、行政、設計＋暑期、nvidia 行銷變好，其他 9 組前 5 名不變。
- 還沒解決：港版 Indeed（不是台灣）仍在行政前 10 名；CareerOS、LinkedIn 這類總表在只提到查詢詞時仍可能排第 1（treeScore 很高）；104「相似工作」頁可能不是查詢的公司。

## 2026-12-17：「提到」係數 0.3 → 0.15、相似工作推薦頁（使用者決定）

- 問題：
  - CareerOS、LinkedIn 這類總表 treeScore 有 230～330，只提到查詢詞時乘 0.3 仍排第 1（行政 72.9 分、聯發科 99.4 分），一般有職缺行的頁面只有 40～100 分。
  - 104「與「X」相似的工作」頁：標題裡的職缺只是比對基準，頁面列的是別的職缺；快取 5 筆全部被判成有職缺行（PM 第 4、輝達第 3）。
- 模擬（快取 17 組，只改「提到」的係數）：

| 係數 | 前 5 名有變的查詢 | 說明 |
| --- | --- | --- |
| 0.3 | 0 | 現狀 |
| 0.2 | 5 | 總表降到第 2～3 名 |
| 0.15 | 8 | 總表都不再是第 1，遞補的都是有職缺行的頁面 |
| 0.1 | 10 | 和「未提到」相同，等級 0、1 分不出來 |

- 修改：`QUERY_FACTOR[1]` = 0.15；`SIMILAR_JOBS_WORDS` 標題的頁面最高只算「提到」。
- 驗證（離線，只讀快取）：
  - 行政：CareerOS 1 → 5；前 4 名是台灣微軟、Vuori 行政實習生、SAP、台橡行政助理實習生。
  - 聯發科：LinkedIn 總表 1 → 3；MediaTek 官網升到第 1。
  - 輝達：CareerOS、104 相似工作頁掉出前 5。
  - Python：DBS（只提到）2 → 4，1111 的 Python 實習列表升到 2、3。
  - PM：104 相似工作頁掉出前 5，遞補的是 1111「專案管理師pm 日本全職兼職」列表（品質普通，PM 的候選本身就少）。
  - 相似工作頁 5 筆都降到第 12～18 名。
- 註：software engineering 的 LinkedIn「台灣的Internship職缺」這次重跑讀到了含職缺行的子頁，等級從 1 變 2，排第 2；這是網頁讀取結果不同，不是這次修改造成的。


## 2026-12-17：Python、設計排名修正（Stage 7 評估後，使用者決定）

- 問題（Stage 7 的 AI 盲測標記，P@5 = 0.28）：Python、設計、Python＋台北、設計＋暑期都是 0。
  - Python 只有 28 個候選頁；有搜尋的 Claude 找到的 5 筆裡 4 筆在 Yourator、1 筆在 Cake，本系統一筆都沒有。
  - 技能寫在條件欄，不和「實習」同一行：Yourator 的 Python 實習職缺只算「提到」。
  - 13 組的 241 個候選頁有 36 個是對岸、港澳、新加坡的頁面（新媒體第 4、5 名、設計第 5 名）。
  - 設計第 1 名是學校的「實習專區」制度說明頁。
- 修改：
  - Q5：只搜尋 yourator.co、cake.me 的「{領域} 實習生」（每次搜尋多 1 credit）。先試五個求職平台，回來多半是 104 課程頁、Cake 文章、LinkedIn 個人頁，改成只限兩個網域。
  - 技能詞（Python、Java、SQL、Excel）：頁面有實習職缺行、內文有技能就算有職缺行。
  - 非台灣頁面 ×0.3，標「可能不在台灣」。
  - 學校實習制度頁（實習專區、實習課程、實習辦法、實習制度）最高只算「提到」。
  - 使用者決定不做：今年暑期在 9 月後算過期、頁面寫「停止招募」算過期、內文截止日已過算過期。
- 結果（13 組重跑，新進前 5 名的 35 個網址另外盲測標記）：

| 查詢 | 修改前 | 修改後 |
| --- | --- | --- |
| Python | 0 | 2 |
| Python＋台北 | 0 | 3 |
| 行政 | 1 | 4 |
| software engineering | 3 | 4 |
| 行銷＋台北＋暑期 | 3 | 2 |
| 其他 8 組 | — | 不變 |
| **P@5** | **0.28** | **0.40** |

- 還沒解決：
  - 設計、設計＋暑期仍是 0：前 8 名有 6 筆是今年暑期、截止日已過的公告（TDRI、九典建築、默覺設計），以及付費實習仲介 internsinasia。
  - Yourator 上很多職缺頁標示「停止招募」，Q5 帶進來的職缺有一部分是這種。
  - 新加坡學校的來台實習心得（nyp.edu.sg）標題沒有心得詞，Python 仍排第 3。

## 2026-12-17：文章頁、相關詞雜訊、新領域比對詞（使用者回報「PM＋台北」前 10 名有心得文）

- 問題：
  - 使用者查「PM＋台北」，前 10 名有 104 college「/blog/story/…從零到一的 PM 實習成長旅程」、Yourator「/articles/671、682」、Medium「PM intern 我的跨領域實習」。標題沒有心得詞；Medium 讀不到時標題只有「Medium」。
  - 18 組查詢（13 組評估查詢、PM＋台北，以及新測的人資、會計、業務、法務，約用 17 credit）前 10 名共有 15 筆這類文章。Yourator 專欄文 666 是「行銷」「marketing」第 4 名、「行銷＋台北＋暑期」第 3 名：標題結尾的網站名稱「找工作、求職、徵才」有招募詞，所以不算心得文。
  - 相關詞多半是通用詞：「參與、協助、使用、團隊、大學、招募、的工、個月」「university、english、email、using、copyright」。
  - 新領域的比對詞不夠：「People Team Intern 人力資源實習生」「Trainee Lawyer Intern」「審計服務實習生」只算「提到」或「沒提到」。
- 修改（使用者決定）：
  - 文章頁：網址路徑有 blog、articles、story、resources、column、zuowen 等段落，或網域是 medium.com、vocus.cc、matters.town、threads，標題沒有招募詞時最高只算「提到」，標籤加「（文章）」。不列 post、posts、dcard.tw：Facebook 實習社團、Dcard 實習板的貼文多半是真的職缺。
  - 心得詞加上日記、週記、周記、旅程、開箱、一天、專訪、專欄；「成長」不加（成長行銷是職稱）。心得詞與招募詞只看標題的頁面名稱，不看最後一段網站名稱。
  - 相關詞：停用詞補上約 70 個中文、約 40 個英文通用詞（tools 不加：「seo tools」是有意義的詞）；中文片段開頭或結尾是虛字、量詞、國字數字（的、與、個、一、三…）就丟掉。
  - 比對詞：人資 → 人力資源、hr、human resources；會計 → accounting、審計、audit；業務 → sales、business development；法務 → legal、法律、lawyer、律師、法遵。
- 結果（離線重跑 18 組）：
  - 13 組評估查詢用既有的盲測標記重算 P@5：0.415 → 0.446（2 筆沒標記的算不適合）。
  - PM＋台北前 10 名：104 college、兩篇 Medium 移出，換成「PM實習台北市士林區」1111 職缺列表、臺北青年職涯發展平臺、和碩「專案管理實習生」。
  - 人資、會計、業務、法務：方格子、「實習周記」、HENNGE「實習日記」、Cake「/resources/」、legalalphabet 部落格移出前 10 名，換成 Cake「國際業務開發實習生 BD / Sales Intern」、「Trainee Lawyer Intern」、律師事務所的徵才頁等。
  - 相關詞範例：設計「作品集、專案、流程、研究、社群、管理、規劃、辦公室」；資料分析「python、ai、excel、sql、專案、面試」；新媒體「ai、日本、業務、企劃、剪輯、創意、品牌、專案」；法務「研究、政策、管理、分析、助理、訴訟」。
- 還沒解決：
  - 「PM」第 5～9 名仍是文章（已只算「提到」或「沒提到」）：候選頁只有 4 個有 PM 職缺行，名次沒有職缺可以遞補，是候選不足的問題。
  - 會計前 10 名有學校會計系的實習說明頁（輔仁、東海、銘傳），標題沒有「實習專區、實習課程」。
  - 英文職缺標題常超過 40 字（「(Taiwan) Campus Recruiting -2027 P&G Internship Program -Sales Intern」），職缺行判斷不到，只算「提到」。
