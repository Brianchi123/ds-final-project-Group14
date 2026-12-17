# Stage 7：本系統、Tavily 與 Claude 的比較

依 spec §9.2 產生（`python3 eval/evaluate.py report`）。標記由另開的 Claude agent 盲測完成（**AI 盲測標記**，標記者看不到網址來自哪個對象）。

- 查詢：13 組（§10.2 的 10 組，加上 3 組有偏好的查詢），每組取前 5 名。
- Claude 兩種用法都是全新的子代理（claude-opus-5-5），只給 §9.1 的 prompt；「無搜尋」不能用任何工具，「有搜尋」可以用網頁搜尋與讀取網頁。原始回答在 `eval/llm/`。

## 總表

| 對象 | P@5 | 有效連結率 | 年資誤收 | 偏好符合率 | 已過期 |
| --- | --- | --- | --- | --- | --- |
| 本系統 | 0.28 | 91%（11 個被擋）| 1 | 40% | 14 |
| Tavily 原始排序 | 0.12 | 98%（12 個被擋）| 0 | 35% | 19 |
| Claude（無搜尋） | 0.05 | 100%（18 個被擋）| 12 | 25% | 0 |
| Claude（有搜尋） | 0.55 | 81%（2 個被擋）| 2 | 65% | 23 |

- **P@5**：標記為「適合無經驗學生的實習頁」的筆數 ÷ 5，13 組平均。回答不到 5 個網址時，缺的算 0。
- **有效連結率**：HTTP 200、不是軟 404，而且頁面沒有寫「停止招募」等字樣的比例。被網站擋下自動讀取（403、429、驗證頁）的網址無法判斷，不算進分母，括號裡是被擋的數量。
- **年資誤收**：頁面裡有要求 1 年以上經驗的句子（用網站本身的 §6.4 句型判斷）的筆數。
- **偏好符合率**：3 組有偏好的查詢中，頁面寫到所選地區或期別的比例（用 §6.8 的字典判斷，每個維度各算一次）。
- **已過期**：標記者判斷招募期間已經過了的筆數。

## 各查詢的適合筆數（滿分 5）

| 查詢 | 本系統 | Tavily 原始排序 | Claude（無搜尋） | Claude（有搜尋） |
| --- | --- | --- | --- | --- |
| 行銷 | 3 | 1 | 1 | 2 |
| Python | 0 | 0 | 0 | 3 |
| 設計 | 0 | 0 | 0 | 1 |
| 財務 | 1 | 0 | 0 | 2 |
| 資料分析 | 1 | 0 | 0 | 3 |
| PM | 1 | 0 | 0 | 2 |
| 行政 | 1 | 1 | 0 | 4 |
| 新媒體 | 2 | 1 | 0 | 4 |
| software engineering | 3 | 3 | 2 | 3 |
| marketing | 3 | 1 | 0 | 2 |
| 行銷＋台北＋暑期 | 3 | 1 | 0 | 1 |
| Python＋台北 | 0 | 0 | 0 | 5 |
| 設計＋暑期 | 0 | 0 | 0 | 4 |

## 各對象的前 5 名

### 行銷

**本系統**

1. ✗ https://adv.mcu.edu.tw/%E5%AF%A6%E7%BF%92 — 銘傳廣告系實習公告板，近期公告為影視、博物館、社福實習，無明確開放中的行銷實習
2. ✗ http://english.fju.edu.tw/practice_area_detail_e.asp?OFI_No=3 — 輔大英文系 2022 年前實習專區，截止日都已過，非現行職缺（已過期）
3. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
4. ✓ https://careers.sap.com/job/Taipei-SAP-Taiwan-iXp-Intern-Marketing-Intern-11073/1410690333 — SAP 台北行銷實習，2026-11-24 刊登、限學生、無年資年數要求，可應徵
5. ✓ https://tmrmds.co/job-offer-ms-intern — 臺灣行銷研究行銷企劃實習，台北可遠端、時薪 200、無年資要求，直接寄履歷應徵

**Tavily 原始排序**

1. ✗ https://pc.wp.shu.edu.tw?p=1616 — 世新公廣系 2024-02 轉貼的行銷實習公告，已近三年，無法確認仍在招募
2. ✗ https://ann.cc.ntu.edu.tw/nasattach/81000/29205_0718027899.pdf — ManpowerGroup 110 年實習公告 PDF，110/6/11 已截止（已過期）
3. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
4. ✗ https://maggie-chiang-blog.medium.com/%E5%AF%A6%E7%BF%92%E6%97%A5%E8%AA%8C-b92b7edf625c — 無法開啟：Medium 403，本地內文為 Cloudflare 阻擋頁（自動讀取被擋（HTTP 403））
5. ✗ https://adv.mcu.edu.tw/%E5%AF%A6%E7%BF%92 — 銘傳廣告系實習公告板，近期公告為影視、博物館、社福實習，無明確開放中的行銷實習

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=行銷實習 — 無法開啟：104 擋自動化工具，WebFetch 403、本地內文也是阻擋頁（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/search/job?ks=行銷實習 — 無法開啟：1111 搜尋頁只有安全驗證，讀不到職缺
3. ✗ https://www.yourator.co/jobs?term[]=行銷&position[]=intern — Yourator 行銷實習搜尋頁，讀不到任何職缺內容
4. ✗ https://www.yourator.co/jobs — Yourator 一般職缺頁，頁面讀不到任何職缺
5. ✓ https://www.cake.me/jobs/行銷實習 — Cake 搜尋頁直接列出多筆台北行銷實習，皆標示不限年資（自動讀取被擋（HTTP 403））

**Claude（有搜尋）**

1. ✗ https://www.greenvines.com.tw/pages/internship-winter — 綠藤 2027 寒假實習（含社群行銷），收件 11/2 截止已過（已過期）
2. ✗ https://www.dentsu.com/tw/zh/news-releases/2026-04-14-2026-northstar-internship — 電通 2026 北極星實習新聞稿，報名 5/6 已截止（已過期）
3. ✓ https://www.yourator.co/companies/Dcard/jobs/6900 — Yourator Dcard 行銷實習生，台北、時薪 210、無年資要求，2026-12-07 更新仍可應徵
4. ✗ https://www.yourator.co/companies/PChome/jobs/40581 — PChome 行銷實習生職缺標示停止招募（頁面寫「停止招募」；已過期）
5. ✓ https://www.yourator.co/companies/may4s/jobs/47654 — Yourator 伊原力科技行銷實習生，台北、時薪 230–300、限在學生無年資要求，仍可應徵

### Python

**本系統**

1. ✗ https://www.chickpt.com.tw/job-R240j6xP40nJ — 華碩雲端 QA(Python) 實習生，刊登於 6 年前、時薪 150 低於現行基本工資，非現行職缺
2. ✗ https://tw.indeed.com/q-python%E5%AF%A6%E7%BF%92-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
3. ✗ https://www.1111.com.tw/search/job?page=1&ks=python+%E5%AF%A6%E7%BF%92 — 無法開啟（1111 搜尋頁卡在安全驗證，讀不到職缺）
4. ✗ https://tw.indeed.com/q-python-%E5%AF%A6%E7%BF%92-l-%E5%8F%B0%E5%8C%97%E5%B8%82-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
5. ✗ https://www.im.tku.edu.tw/wp-content/uploads/2025/03/%E4%B8%AD%E8%8F%AF%E9%9B%BB%E4%BF%A1%E5%85%AC%E5%8F%B8114%E5%B9%B4%E7%AC%AC2%E6%AC%A1%E5%AF%A6%E7%BF%92%E7%94%9F%E9%81%B4%E9%81%B8%E7%B0%A1%E7%AB%A0.pdf — 中華電信 114 年（2025）第 2 次實習生遴選簡章，招募期早已過（已過期）

**Tavily 原始排序**

1. ✗ https://www.ithome.com.tw/pr/163240 — iThome 廠商新聞稿，Python 上手實作班課程廣告
2. ✗ https://www.facebook.com/groups/788089225913260/posts/1621666129222228 — FB 社團貼文只讀到標題（StarRoad Python 實習），看不到地點、日期與內容，無法確認仍可申請（自動讀取被擋（HTTP 400））
3. ✗ https://teep.studyintaiwan.org/program/1860 — 中正大學 TEEP 計畫需 Python，但申請期限 2026/10/31 已過（已過期）
4. ✗ https://www.pj-worklife.com.tw/data-analyst-learn — 個人部落格的數據分析學習心得文，沒有實習職缺
5. ✗ https://m.zhipin.com/zhaopin/906978b6ce246b751nJ53dq7EQ~~ — 無法開啟（BOSS直聘只顯示載入中，讀不到內容）

**Claude（無搜尋）**

1. ✗ https://www.buildyourfuture.withgoogle.com/ — 無法開啟（憑證錯誤，改無 www 只讀到標題，無本地內文）（自動讀取被擋（HTTP 0））
2. ✗ https://careers.mediatek.com/ — 無法開啟（重新導向過多，無本地內文）（自動讀取被擋（HTTP 307））
3. ✗ https://www.104.com.tw/jobs/search/?keyword=Python%20實習 — 無法開啟（104 搜尋頁 403，本地內文是自動化阻擋頁）（自動讀取被擋（HTTP 403））
4. ✗ https://www.yourator.co/jobs — Yourator 職缺頁只有導覽列，頁面上沒有列出任何職缺
5. ✗ https://www.cake.me/jobs — Cake 職缺搜尋頁，列出的職缺中沒有 Python 實習（有年資要求）

**Claude（有搜尋）**

1. ✓ https://www.yourator.co/companies/taiwanmobile/jobs/26757 — 台灣大哥大 IT 實習生，資料建模組需 Python 基礎、無年資要求，時薪 200–300，仍可應徵
2. ✓ https://www.yourator.co/companies/7ELEVEn/jobs/43717 — 統一超商技術一TEAM實習生，需 Java/Python 基礎、無年資要求，台北時薪 214，仍可應徵
3. ✓ https://www.cake.me/companies/dcfintech/jobs/qr_intern — 衍盛金融科技量化交易實習生，需 Python、不限年資，台北時薪 200–350，仍可應徵
4. ✗ https://www.yourator.co/companies/MacroMicro/jobs/47306 — MacroMicro 數據工程實習生（Python），頁面標示停止招募（頁面寫「停止招募」；已過期）
5. ✗ https://www.yourator.co/companies/jpcco/jobs/46816 — 佳必琪 AI 應用實習（Python），頁面標示停止招募（頁面寫「停止招募」；已過期）

### 設計

**本系統**

1. ✗ https://www.cute.edu.tw/dvcd/practice.html — 中國科大視傳系實習制度與成果頁，沒有開放申請的職缺
2. ✗ https://www.internsinasia.com/industry-destination/engineering-advanced-manufacturing-internship-in-taiwan — 海外付費實習仲介的工程製造方案介紹頁，沒有具體職缺
3. ✗ https://www.cgu.edu.tw/id/Subject/Detail/76252?nodeId=4003 — 系網轉貼 TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）
4. ✗ https://www.instagram.com/p/DcSuiV6GXeF — IG 貼文為 TDRI 實習心得分享，不是招募
5. ✗ https://www.instagram.com/p/DZ4v51eiVco — 北京小米總部 2026 暑期實習招募，非台灣且 6/24 已截止（已過期）

**Tavily 原始排序**

1. ✗ https://www.cgu.edu.tw/id/Contents?nodeId=10135 — 長庚工設系實習課程制度說明，沒有可申請的職缺
2. ✗ https://ccdi.ntou.edu.tw/p/405-1066-97235,c3949.php?Lang=zh-tw — 系網轉貼 TDRI 2024 暑期實習公告，報名已於 2024/4/24 截止（已過期）
3. ✗ https://tenten.co/page/career/ui-ux-design-intern — 無法開啟（網頁 404，本地內文只有 Cloudflare 驗證頁）（自動讀取被擋（HTTP 403））
4. ✗ https://www.mojodesign.com.tw/post/%E3%80%90%E6%B4%BB%E5%8B%95%E3%80%912026%E6%9A%91%E6%9C%9F%E5%AF%A6%E7%BF%92-%E6%8B%9B%E5%8B%9F%E4%B8%AD%EF%BC%88%E5%AE%A4%E5%85%A7%E8%A8%AD%E8%A8%88%E3%80%81%E5%BB%BA%E7%AF%89%E3%80%81%E6%99%AF%E8%A7%80%E7%B3%BB%EF%BC%89 — 默覺室內設計 2026 暑期實習，報名已於 2026/05/27 截止（已過期）
5. ✗ https://www.cgu.edu.tw/id/Subject/Detail/76252?nodeId=4003 — 系網轉貼 TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/ — 無法開啟（104 首頁被擋，讀不到內容）（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/ — 1111 人力銀行首頁，沒有列出實習職缺
3. ✗ https://www.yourator.co/ — Yourator 首頁，沒有列出實習職缺
4. ✗ https://www.cake.me/ — Cake 首頁，沒有列出相關實習職缺（有年資要求）
5. ✗ https://www.linkedin.com/jobs/ — LinkedIn 職缺首頁／登入頁，沒有列出職缺

**Claude（有搜尋）**

1. ✗ https://tdri.org.tw/zh-TW/participate/internship2027 — 網址導回 TDRI 首頁，頁面上沒有實習內容
2. ✗ https://www.104.com.tw/job/92v24 — 無法開啟（104 職缺頁被擋，讀不到內容）（自動讀取被擋（HTTP 403））
3. ✗ https://www.yourator.co/companies/Yourator/jobs/36894 — Yourator 平面設計實習職缺，頁面標示停止招募（頁面寫「停止招募」；已過期）
4. ✗ https://www.yourator.co/companies/shopline/jobs/28267 — SHOPLINE UI/UX 設計實習職缺，頁面標示停止招募（頁面寫「停止招募」；已過期）
5. ✓ https://tenten.co/internship — tenten 設計實習招募頁，常態招募、無年資與身分限制，附 CakeResume 應徵連結（自動讀取被擋（HTTP 403））

### 財務

**本系統**

1. ✗ https://tc100.chihlee.edu.tw/p/406-1010-131833,r19.php — 凱基銀行 2027 實習含財務分析實習生，但校內收件截止 2026/10/28 已過（已過期）
2. ✓ https://www.iagora.com/work/en/internships/taiwan — iAgora 台灣實習列表，直接列出台北 Finance Intern（2027/1 起），未見年資要求（有年資要求）
3. ✗ https://fin.nfu.edu.tw/zh_tw/intern/%5B%E8%87%BA%E7%81%A3%E4%BC%81%E9%8A%80%5D115%E5%AD%B8%E5%B9%B4%E5%BA%A6%E4%B8%8B%E5%AD%B8%E6%9C%9F%E5%AF%A6%E7%BF%92%E6%8B%9B%E5%8B%9F%EF%BC%8D%E6%9C%AC%E7%B3%BB3%E5%90%8D-%E5%A0%B1%E5%90%8D%E5%89%8D%E8%AB%8B%E7%A2%BA%E8%AA%8D%E9%8C%84%E5%8F%96%E5%BE%8C%E5%8F%AF%E7%A2%BA%E5%AF%A6%E5%A0%B1%E5%88%B0-28183708 — 臺灣企銀實習，限虎尾科大財金系，報名截止 2026/10/23 已過（已過期）
4. ✗ https://www.cm.nsysu.edu.tw/p/406-1024-386157,r159.php?Lang=zh-tw — 美好證券助理財務顧問實習生，履歷收件至 2026/12/16 已截止（已過期）
5. ✗ https://www.linkedin.com/jobs/view/4365471003 — 無法開啟（LinkedIn 404，本地內文為找不到頁面）（HTTP 404）

**Tavily 原始排序**

1. ✗ https://www.cm.nsysu.edu.tw/p/406-1024-364433,r161.php?Lang=zh-tw — 中鋼財務／會計實習，申請截止 2025/11/16 已過（已過期）
2. ✗ https://www.wondercv.com/xiaozhao/southern-finance-group-accounting-intern-guangzhou-13492-08c11e — 廣州財務實習，非台灣，頁面標示已過期（已過期）
3. ✗ https://www.canarywharfian.co.uk/jobs/nomura/2027-investment-banking-summer-internship-program-taiwan/300403e7-5b66-49c5-9992-9d07111e0c85 — 無法開啟（404，本地內文也是 Page Not Found）（找不到頁面（軟 404））
4. ✗ https://www.instagram.com/p/Dd07zjbCA-- — 聯合國大學財務中心遠端實習，非台灣單位，截止 2026/10/4 已過（已過期）
5. ✗ https://www.cm.nsysu.edu.tw/p/406-1024-386157,r159.php?Lang=zh-tw — 美好證券助理財務顧問實習生，履歷收件至 2026/12/16 已截止（已過期）

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=財務實習 — 無法開啟（104 搜尋頁，WebFetch 403、本地內文為自動化阻擋頁）（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/search/job?ks=財務實習 — 無法開啟（1111 搜尋頁只顯示安全驗證，讀不到職缺）
3. ✗ https://www.linkedin.com/jobs/search/?keywords=Finance%20Intern&location=Taiwan — 無法開啟（LinkedIn 429，本地內文為空）（自動讀取被擋（HTTP 429））
4. ✗ https://www.yourator.co/jobs — Yourator 職缺總覽頁，只有導覽列，沒有列出任何職缺
5. ✗ https://www.cake.me/jobs — Cake 職缺總覽頁，列出的職缺沒有財務實習（有年資要求）

**Claude（有搜尋）**

1. ✓ https://tshr.taishinholdings.com.tw/Intern — 新光金 2027 Early Win 職場體驗計畫招募中，含銀行／證券職務，無年資要求
2. ✗ https://www.dbs.com/newsroom/20260311_TW_DBS_HR_summer_internship — 星展台灣 2026 暑期實習新聞稿，報名至 2026/4/6 已截止（已過期）
3. ✗ https://www.greenvines.com.tw/pages/internship-winter — 綠藤 2027 寒假實習含財會實習生，但收件截止 11/2 已過（已過期）
4. ✓ https://www.yourator.co/companies/hourloop/jobs/42163 — Yourator 職缺，Hour Loop 台北財務分析助理實習，時薪 200、無年資要求，仍可應徵
5. ✗ https://www.yourator.co/companies/OakMega/jobs/47475 — Yourator OakMega 財會實習，頁面標示停止招募（頁面寫「停止招募」；已過期）

### 資料分析

**本系統**

1. ✓ https://ocean.nsysu.edu.tw/p/406-1271-384105,r3558.php?Lang=zh-tw — 中山海科系轉知凱基金控 2027 數據分析實習生（2027/1–6 月），附 104 原始職缺，未列年資要求
2. ✗ https://tw.linkedin.com/jobs/view/data-analyst-intern-at-appier-4465032223 — 無法開啟（LinkedIn 404，本地內文為找不到頁面）（HTTP 404）
3. ✗ https://www.instagram.com/carplus_career — 格上租車 IG 招募帳號首頁，沒有列出資料分析實習
4. ✗ https://www.linkedin.com/jobs/view/4346260492 — 無法開啟（LinkedIn 404，本地內文為找不到頁面）（HTTP 404）
5. ✗ https://www.karkidi.com/job-details/77387-data-analyst-intern-job — 轉貼 Appier Data Analyst Intern，刊登於 2024/4/25，非目前職缺

**Tavily 原始排序**

1. ✗ https://vicedu.com/vic_class1-%E6%95%B0%E6%8D%AE%E5%88%86%E6%9E%90%E5%AE%9E%E4%B9%A0 — 加拿大補習班數據分析實習課程廣告
2. ✗ https://www.instagram.com/p/C76lv-zSAZh — 臺大職涯中心數據分析實習生，2024/6/23 截止已過（已過期）
3. ✗ https://www.karkidi.com/job-details/77387-data-analyst-intern-job — 轉貼 Appier Data Analyst Intern，刊登於 2024/4/25，非目前職缺
4. ✗ https://www.highmarkcareer.cn/qzjl/14852.html — 中國求職服務網站的留學生數據分析實習準備文章
5. ✗ https://www.104.com.tw/jobs/search?keyword=%E8%B3%87%E6%96%99%E7%A7%91%E5%AD%B8+%E6%95%B8%E6%93%9A%E5%88%86%E6%9E%90+%E5%88%86%E6%9E%90&ro=2 — 無法開啟（104 搜尋頁，WebFetch 403、本地內文為自動化阻擋頁）（自動讀取被擋（HTTP 403））

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=資料分析實習 — 無法開啟（104 搜尋頁，WebFetch 403、本地內文為自動化阻擋頁）（自動讀取被擋（HTTP 403））
2. ✗ https://www.yourator.co/jobs — Yourator 職缺總覽頁，只有導覽列，沒有列出任何職缺
3. ✗ https://www.cake.me/jobs — Cake 職缺總覽頁，列出的職缺沒有資料分析實習（有年資要求）
4. ✗ https://www.linkedin.com/jobs/ — LinkedIn 職缺首頁，沒有列出職缺
5. ✗ https://www.1111.com.tw/ — 1111 首頁，沒有列出職缺

**Claude（有搜尋）**

1. ✓ https://www.tvbs.com.tw/careers/hiring.html?tab=2 — TVBS 校園徵才頁列出資料分析工程師實習生，科系不拘、無年資要求（有年資要求）
2. ✓ https://www.cake.me/companies/ASML-Taiwan/jobs/j00349763-internship-cs-hmi-npi-data-analyst-intern-hsinchu-f5667968c3149db1244b1485ec7095 — Cake ASML 新竹 Data Analyst Intern，不限年資，仍可快速應徵
3. ✗ https://www.cake.me/companies/micron-technology/jobs/6113227b-3d29-4601-873e-080ecb35920d-2027-springsemester-intern-c-5d76ffc5288be2cf67a48f3a61962a — Cake 美光企業發展實習，屬投資併購分析，非資料分析職務
4. ✓ https://www.cake.me/companies/logitech/jobs/bfbeaf7b529c1001cda46700d63f0000-spring-internship-transformation-in-68b9229e677ff370cbabea5a717874 — Cake Logitech 新竹春季實習，工作含營運數據分析與儀表板，不限年資
5. ✗ https://www.cake.me/companies/upyoung/jobs/strategic-investment-and-industry-analysis-specialist-fa5 — Cake 上洋策略投資與產業分析實習，屬投資研究，非資料分析職務

### PM

**本系統**

1. ✗ https://www.1111.com.tw/search/job?page=2&ks=%E5%AD%B8%E7%94%9FIT%E5%AF%A6%E7%BF%92 — 無法開啟（1111 搜尋頁卡在安全驗證，讀不到職缺）
2. ✓ https://imd.ntub.edu.tw/p/406-1043-115195,r717.php?Lang=zh-tw — 北商資管系轉貼三竹資訊產品規劃部實習（協助 PM），無年資要求，未標截止
3. ✗ https://college.104.com.tw/blog/story/m-journey-zero-to-one — 無法開啟（104 Campus 部落格頁只讀到網站標題空殼）
4. ✗ https://medium.com/onedegree-tech-blog/pm-%E5%AF%A6%E7%BF%92%E5%B0%8F%E7%99%BD%E4%B8%80%E5%B9%B4%E4%B8%8D%E5%B0%88%E6%A5%AD%E7%B6%93%E9%A9%97%E5%88%86%E4%BA%AB-ce37eb504254 — 無法開啟（Medium 被 Cloudflare 擋；標題為 PM 實習經驗分享心得文）（自動讀取被擋（HTTP 403））
5. ✗ https://medium.com/appxtech/pm-intern-%E6%88%91%E7%9A%84%E8%B7%A8%E9%A0%98%E5%9F%9F%E5%AF%A6%E7%BF%92part4-%E8%A8%88%E7%95%AB%E8%B6%95%E4%B8%8D%E4%B8%8A%E8%AE%8A%E5%8C%96-6c78b5cbe089 — 無法開啟（Medium 被 Cloudflare 擋；標題為 PM 實習心得系列文）（自動讀取被擋（HTTP 403））

**Tavily 原始排序**

1. ✗ https://college.104.com.tw/blog/story/m-journey-zero-to-one — 無法開啟（104 Campus 部落格頁只讀到網站標題空殼）
2. ✗ https://www.threads.com/@chaoyen.life/post/DgOR9rTiNWj/%E5%88%86%E4%BA%AB%E9%97%9C%E6%96%BC%E9%80%99%E4%BB%BD%E8%81%B7%E7%BC%BA%E7%9A%84-faqq1-%E9%80%99%E4%BB%BD%E5%B7%A5%E4%BD%9C%E6%98%AF%E8%B2%A0%E8%B2%AC%E4%B8%8A%E6%9E%B6%E5%95%86%E5%93%81%E7%87%9F%E9%81%8B%E9%9B%BB%E5%95%86%E5%97%8E%E4%B8%8D%E6%98%AF%E4%BD%A0%E6%98%AF%E5%BB%BA%E7%BD%AE%E7%B6%AD%E9%81%8B%E5%B9%B3%E5%8F%B0%E7%9A%84-pm%E4%BD%BF%E7%94%A8%E9%80%99%E5%80%8B%E9%9B%BB%E5%95%86%E5%B9%B3%E5%8F%B0%E5%81%9A%E7%94%9F%E6%84%8F%E7%9A%84%E4%BD%BF%E7%94%A8%E8%80%85%E6%98%AF%E5%90%84%E5%9C%8B%E5%88%86%E5%85%AC%E5%8F%B8%E7%9A%84%E6%B5%B7%E5%A4%96%E6%A5%AD%E5%8B%99%E5%9C%98%E9%9A%8A%E4%B9%9F%E6%98%AF%E4%BD%A0%E7%9A%84%E5%90%8C%E4%BA%8B — Threads 貼文談正職 PM 職缺 FAQ，非實習職缺且需相關經驗
3. ✗ https://iipp.stpi.niar.org.tw — 國科會 IIPP 僅限海外大學國際學生、研究機構實習，非 PM 實習
4. ✗ https://medium.com/onedegree-tech-blog/pm-%E5%AF%A6%E7%BF%92%E5%B0%8F%E7%99%BD%E4%B8%80%E5%B9%B4%E4%B8%8D%E5%B0%88%E6%A5%AD%E7%B6%93%E9%A9%97%E5%88%86%E4%BA%AB-ce37eb504254 — 無法開啟（Medium 被 Cloudflare 擋；標題為 PM 實習經驗分享心得文）（自動讀取被擋（HTTP 403））
5. ✗ https://www.1111.com.tw/search/job?page=2&ks=%E5%AD%B8%E7%94%9FIT%E5%AF%A6%E7%BF%92 — 無法開啟（1111 搜尋頁卡在安全驗證，讀不到職缺）

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=PM實習 — 無法開啟（104 搜尋頁 403、快取為自動化阻擋頁）（自動讀取被擋（HTTP 403））
2. ✗ https://www.yourator.co/jobs — Yourator 職缺列表空殼頁，未列出具體職缺
3. ✗ https://www.cake.me/jobs — Cake 熱門職缺列表頁，未見 PM 實習職缺（有年資要求）
4. ✗ https://www.linkedin.com/jobs/ — LinkedIn 求職首頁，未列出具體職缺
5. ✗ https://www.google.com/about/careers/applications/students/ — Google 學生職涯入口頁，未列出任何台灣 PM 實習職缺

**Claude（有搜尋）**

1. ✓ https://job-boards.greenhouse.io/tomofunfurbo/jobs/8035306003 — Greenhouse Tomofun 專案企劃實習生（PM Intern），台北、無年資要求，仍可應徵
2. ✓ https://job-boards.greenhouse.io/aift/jobs/5034883004 — Greenhouse AIFT Web3 產品管理實習，台北、無年資要求，仍可應徵
3. ✗ https://job-boards.greenhouse.io/tomofunfurbo/jobs/7788343003 — Tomofun 產品行銷實習（Product Marketing），屬行銷而非產品經理／專案經理
4. ✗ https://www.yourator.co/companies/PERFECTcorp/jobs/48753 — Yourator 玩美移動產品管理實習，頁面標示停止招募（頁面寫「停止招募」；已過期）
5. ✗ https://www.yourator.co/companies/STO/jobs/47444 — Yourator 司圖科技產品&專案經理實習，頁面標示停止招募（頁面寫「停止招募」；已過期）

### 行政

**本系統**

1. ✓ https://eng.ntut.edu.tw/p/406-1091-156032,r2180.php?Lang=zh-tw — 北科轉貼 Vuori Taiwan 行政實習生，台北、在學生即可，未標截止
2. ✗ http://pmp.thu.edu.tw/web/news/list.php?cid=9 — 東海行政系實習公告列表，各機構實習細節在附件，看不出有行政類職缺
3. ✗ https://www.1111.com.tw/search/job?page=1&ks=%E4%BA%BA%E8%B3%87%E5%AF%A6%E7%BF%92%E7%94%9F%2F%E5%B7%A5%E8%AE%80%E7%94%9F — 無法開啟（1111 搜尋頁卡在安全驗證，讀不到職缺）
4. ✗ https://www.oia.ncu.edu.tw/en/international-students/degree-students/scholarships.html?view=category&id=25 — 無法開啟（憑證錯誤且無本地內文；網址為獎學金頁）（自動讀取被擋（HTTP 0））
5. ✗ https://cd.nccu.edu.tw/news/view/1598 — 政大轉貼北市青年局國際實習生計畫，申請期限 4/7 已過（已過期）

**Tavily 原始排序**

1. ✗ https://course.thu.edu.tw/view/107/2/2104 — 東海行政實習（二）課程介紹頁，非職缺
2. ✓ https://eng.ntut.edu.tw/p/406-1091-156032,r2180.php?Lang=zh-tw — 北科轉貼 Vuori Taiwan 行政實習生，台北、在學生即可，未標截止
3. ✗ https://rtv.ntua.edu.tw/manager_admin/new_file_download.php?Pact=FileDownLoad&Pval=357956 — TaiwanPlus 2023 暑期實習說明 PDF，梯次已過且非行政職（已過期）
4. ✗ https://tecs.nknu.edu.tw/WccafpsFs/cmsfiles/files/113%E5%B9%B4%E8%BC%94%E5%B0%8E%E6%95%99%E5%B8%AB%E6%89%8B%E5%86%8A.pdf — 高師大教育實習輔導教師手冊，非實習職缺
5. ✗ https://www.csie.ncku.edu.tw/media/post/files/%E8%A1%8C%E6%94%BF%E9%99%A2%E8%BE%B2%E6%A5%AD%E5%A7%94%E5%93%A1%E6%9C%83%E6%9E%97%E5%8B%99%E5%B1%80110%E5%B9%B4%E5%BA%A6%E6%9A%91%E6%9C%9F%E5%AF%A6%E7%BF%92%E5%AD%B8%E7%94%9F%E6%8B%9B%E5%8B%9F%E4%BD%9C%E6%A5%AD%E8%A6%81%E9%BB%9E.pdf — 林務局 110 年度暑期實習招募要點，年度已過（已過期）

**Claude（無搜尋）**

1. ✗ https://rich.yda.gov.tw/ — RICH 職場體驗網首頁，未直接列出具體職缺
2. ✗ https://www.104.com.tw/jobs/search/?keyword=行政實習 — 無法開啟（104 搜尋頁 403、快取為自動化阻擋頁）（自動讀取被擋（HTTP 403））
3. ✗ https://www.cake.me/jobs — Cake 熱門職缺列表頁，未見行政實習職缺（有年資要求）
4. ✗ https://www.yourator.co/jobs — Yourator 職缺列表空殼頁，未列出具體職缺
5. ✗ https://www.linkedin.com/jobs/ — LinkedIn 求職首頁，未列出具體職缺

**Claude（有搜尋）**

1. ✓ https://careers.apac.deloitte.com/Taiwan/job/Intern%EF%BC%8DInvestment-&-Registration%EF%BC%8DTax%EF%BC%8DT&L/798-en_US — Deloitte 台北投資與登記實習，申請文件準備等行政工作、無年資要求，仍可應徵
2. ✓ https://careers.apac.deloitte.com/Taiwan/job/Intern%EF%BC%8DInvestment-and-Work-Permit-Affairs%EF%BC%8DTax%EF%BC%8DT&L/829-en_US — Deloitte 台北投資與工作許可實習，以行政作業為主、無年資要求，仍可應徵（有年資要求）
3. ✓ https://www.bizlinktech.com/de/open-positions/hr-and-administrative-intern — BizLink 人資與行政實習生，台南、無年資要求，2026-04 刊登仍有 Apply Now
4. ✓ https://careers.apac.deloitte.com/Taiwan/job/Intern%EF%BC%8DBusiness-Process-Solutions%EF%BC%8DTax%EF%BC%8DT&L/650-en_US — Deloitte 台北稅務 BPS 實習，文件整理與行政工作為主、無年資要求，仍可應徵
5. ✗ https://job-boards.greenhouse.io/appier/jobs/6612688 — Appier 業務助理實習，以銷售支援為主，非行政職

### 新媒體

**本系統**

1. ✓ https://www.cts.com.tw/internship/positions/new-media — 華視新媒體部實習職務（影音內容管理），限在學、無年資要求，未標截止
2. ✓ https://dma.wp.shu.edu.tw/%E3%80%90%E5%AF%A6%E7%BF%92%E8%B3%87%E8%A8%8A%E3%80%91supermedia-%E6%96%B0%E5%AA%92%E9%AB%94ai%E6%95%B8%E4%BD%8D%E6%87%89%E7%94%A8%E5%AF%A6%E7%BF%92%E7%94%9F%E8%A8%88%E5%8A%83 — 世新系網轉貼 SuperMedia 新媒體 AI 實習生，限學生、無年資要求、未標截止
3. ✗ https://www.ace.ntnu.edu.tw/index.php/2025/11/11/2025ptsorg — 無法開啟（網頁與本地內文皆為 404）（找不到頁面（軟 404））
4. ✗ http://qh.people.com.cn/BIG5/n2/2025/0609/c378418-41253770.html — 人民網青海頻道 2025 暑期實習招募，非台灣且期間已過（已過期）
5. ✗ https://www.facebook.com/story.php?story_fbid=1033238792254863&id=100067062542666 — FB 貼文只讀到標題，為赴北京企業實習的經驗分享，非台灣招募（自動讀取被擋（HTTP 400））

**Tavily 原始排序**

1. ✗ https://www.facebook.com/story.php?story_fbid=1033238792254863&id=100067062542666 — FB 貼文只讀到標題，為赴北京企業實習的經驗分享，非台灣招募（自動讀取被擋（HTTP 400））
2. ✗ https://szyouth.suzhou.gov.cn/wap/notice/detail/id-1065.html — 蘇州共青團新媒體運營實習，非台灣且 2025/1/15 已截止（已過期）
3. ✗ https://www.facebook.com/GCITNCCUTW/videos/-introducing-gcit-fall-2026-course-domestic-internship-gain-first-hand-practical/1581256430360025 — 政大 GCIT 國內實習課程介紹影片，不是職缺
4. ✓ https://www.cts.com.tw/internship/positions/new-media — 華視新媒體部實習職務（影音內容管理），限在學、無年資要求，未標截止
5. ✗ https://aeo.uibe.edu.cn/front/zwxx.jspa?xqzwId=28417&zpxxId=118176 — 北京公司新媒體運營實習，非台灣（2021 年刊登）

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/ — 無法開啟（104 首頁被擋，讀不到內容）（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/ — 1111 人力銀行首頁，沒有列出實習職缺
3. ✗ https://www.yourator.co/ — Yourator 首頁，沒有列出實習職缺
4. ✗ https://www.cake.me/ — Cake 首頁，沒有列出相關實習職缺（有年資要求）
5. ✗ https://rich.wda.gov.tw/ — 無法開啟（網域解析失敗，也沒有本地內文）（自動讀取被擋（HTTP 0））

**Claude（有搜尋）**

1. ✓ https://careers.linecorp.com/jobs/3158 — LINE 台灣 2027 影音製作中心實習（直播節目製播），無年資要求，可應徵
2. ✓ https://careers.linecorp.com/jobs/3159 — LINE 台灣 2027 影音 IP 企劃實習，含社群圖文與剪輯，無年資要求，可應徵
3. ✓ https://job-boards.greenhouse.io/appier/jobs/8491017 — Appier Creative Content Intern，台北、在學生、做短影音與社群內容，仍可申請
4. ✗ https://www.greenvines.com.tw/pages/internship-winter — 綠藤 2027 寒假實習含社群內容職缺，但 11/2 已截止收件（已過期）
5. ✓ https://careeros.cc/job-radar/jobs/taiwan-mobile-5uh38rpq — 台灣大 MyVideo 影音行銷實習（彙整頁，今日確認仍在官方頁），台北、初階

### software engineering

**本系統**

1. ✓ https://www.iagora.com/work/en/internships/taiwan/taipei — iAgora 台北實習列表，直接列出多個軟體工程實習（RDSS、DBS 等）
2. ✓ https://jobs.anitab.org/companies/google-24698/jobs/90600901-software-engineering-intern-phd-summer-2027 — Google 軟體工程實習（PhD，2027 暑期）台北／板橋，無年資要求，申請至 2027/4/30
3. ✗ https://tw.indeed.com/q-%E8%BB%9F%E9%AB%94%E5%B7%A5%E7%A8%8B%E5%B8%AB%E5%AF%A6%E7%BF%92-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
4. ✗ https://www.glassdoor.com/Job/taipei-engineering-intern-jobs-SRCH_IL.0,6_IM1132_KO7,25.htm — 無法開啟（Glassdoor 403，本地內文是 Cloudflare 阻擋頁）（自動讀取被擋（HTTP 403））
5. ✓ https://www.google.com/about/careers/applications/jobs/results/104551723757904582-software-engineering-intern — Google 軟體工程實習（PhD，2027 暑期）台北／板橋，無年資要求，申請至 2027/4/30

**Tavily 原始排序**

1. ✗ https://engineering.linecorp.com/zh-hant/blog/ncku-line-visit-2023 — LINE 工程部落格 2023 年實習心得分享，沒有可申請職缺
2. ✗ https://tw.indeed.com/q-%E8%BB%9F%E9%AB%94%E5%B7%A5%E7%A8%8B%E5%B8%AB%E5%AF%A6%E7%BF%92-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
3. ✓ https://www.joinrs.com/it/jobs/4222988 — Google 軟體工程實習（PhD，2027 暑期）台灣，無年資要求，仍開放
4. ✓ https://www.digiwin.com.tw/hr/school/ELITE — 鼎新數智實習計畫有軟體工程師職缺、無年資要求；秋季梯已截止，一年制 2–5 月開放報名
5. ✓ https://tcsl.ndhu.edu.tw/p/406-1196-260963,r6908.php?Lang=zh-tw — 東華轉知 IBM 高雄 Application Developer Intern，無年資要求，履歷隨到隨審

**Claude（無搜尋）**

1. ✗ https://www.google.com/about/careers/applications/students/ — Google 學生招募總覽頁，沒有列出職缺也沒有台灣地點
2. ✓ https://www.linkedin.com/jobs/search/?keywords=software%20engineer%20intern&location=Taiwan — LinkedIn 台灣搜尋頁直接列出 113 個軟體工程實習職缺
3. ✗ https://www.yourator.co/jobs — Yourator 職缺頁只有導覽列，頁面上沒有列出任何職缺
4. ✓ https://www.cake.me/jobs — Cake 職缺搜尋頁直接列出 Google 台灣軟體工程實習（PhD，2027 暑期）（有年資要求）
5. ✗ https://www.104.com.tw/ — 無法開啟（104 首頁 403，本地內文是自動化阻擋頁；且為平台首頁）（自動讀取被擋（HTTP 403））

**Claude（有搜尋）**

1. ✓ https://www.yourator.co/companies/8d8a33fc/jobs/47374 — 人工智能股份有限公司專案系統開發實習生，Java/SQL、無年資要求，台北，仍可應徵
2. ✗ https://recruittaiwan.trendmicro.com/ — 趨勢科技 2026 暑期實習，招募期至 2026/5/31 已過（已過期）
3. ✗ https://www.google.com/about/careers/applications/jobs/results/85430979253936838-software-engineering-intern-summer-2027 — Google 職缺頁顯示 Job not found，職缺已下架（已過期）
4. ✓ https://freehire.me/jobs/shi-xi-sheng-qiang-li-mu-ji-jing-cheng-ji-tuan-2027shi-xi-sheng-zhao-mu-c-net-java-zi-liao-ku-app-xian-zai-tou-di-ma-shang-mian-shi-systex-jing-cheng-zi-xun-vueixp2o — 精誠資訊 2027 程式開發實習生，前後端開發、無年資要求，台北內湖，開放中
5. ✓ https://freehire.me/jobs/2027-shi-xi-ji-hua-you-xian-huo-de-bi-ye-yu-pin-ji-hui-ruan-ti-kai-fa-zu-shi-xi-yi-nian-zhi-xue-qi-zhi-zeng-ni-qiang-gu-fen-you-xian-gong-si-zictd4dp — 增你強 2027 軟體開發組實習，需 Java/JS 基礎、無年資要求，台北內湖，開放中

### marketing

**本系統**

1. ✗ https://adv.mcu.edu.tw/%E5%AF%A6%E7%BF%92 — 銘傳廣告系實習公告板，近期公告為影視、博物館、社福實習，無明確開放中的行銷實習
2. ✗ http://english.fju.edu.tw/practice_area_detail_e.asp?OFI_No=3 — 輔大英文系 2022 年前實習專區，截止日都已過，非現行職缺（已過期）
3. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
4. ✓ https://careers.sap.com/job/Taipei-SAP-Taiwan-iXp-Intern-Marketing-Intern-11073/1410690333 — SAP 台北行銷實習，2026-11-24 刊登、限學生、無年資年數要求，可應徵
5. ✓ https://tmrmds.co/job-offer-ms-intern — 臺灣行銷研究行銷企劃實習，台北可遠端、時薪 200、無年資要求，直接寄履歷應徵

**Tavily 原始排序**

1. ✗ https://pc.wp.shu.edu.tw?p=1616 — 世新公廣系 2024-02 轉貼的行銷實習公告，已近三年，無法確認仍在招募
2. ✗ https://ann.cc.ntu.edu.tw/nasattach/81000/29205_0718027899.pdf — ManpowerGroup 110 年實習公告 PDF，110/6/11 已截止（已過期）
3. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
4. ✗ https://maggie-chiang-blog.medium.com/%E5%AF%A6%E7%BF%92%E6%97%A5%E8%AA%8C-b92b7edf625c — 無法開啟：Medium 403，本地內文為 Cloudflare 阻擋頁（自動讀取被擋（HTTP 403））
5. ✗ https://adv.mcu.edu.tw/%E5%AF%A6%E7%BF%92 — 銘傳廣告系實習公告板，近期公告為影視、博物館、社福實習，無明確開放中的行銷實習

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=行銷實習 — 無法開啟：104 擋自動化工具，WebFetch 403、本地內文也是阻擋頁（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/search/job?ks=行銷實習 — 無法開啟：1111 搜尋頁只有安全驗證，讀不到職缺
3. ✗ https://www.1111.com.tw/ — 1111 人力銀行首頁，未列出具體實習職缺
4. ✗ https://www.yourator.co/jobs — Yourator 一般職缺頁，頁面讀不到任何職缺
5. ✗ https://www.cake.me/jobs — Cake 一般職缺頁，列出的行銷實習在雅加達，無台灣行銷實習（有年資要求）

**Claude（有搜尋）**

1. ✓ https://www.pgcareers.com/global/en/taiwan-greater-china — P&G 台灣 2027 校園招募，有 Brand Intern，申請至 12/18 仍開放
2. ✓ https://www.yourator.co/companies/Dcard/jobs/6900 — Yourator Dcard 行銷實習生，台北、時薪 210、無年資要求，2026-12-07 更新仍可應徵
3. ✗ https://sites.google.com/view/lioncampus-publicisgroupetw/%E7%94%B3%E8%AB%8B%E5%AF%A6%E7%BF%92 — 陽獅獅塾實習計畫，申請 2026/03/31 已截止（已過期）
4. ✗ https://www.dentsu.com/tw/zh/news-releases/2026-04-14-2026-northstar-internship — 電通 2026 北極星實習新聞稿，報名 5/6 已截止（已過期）
5. ✗ https://www.yourator.co/companies/PChome/jobs/40581 — PChome 行銷實習生職缺標示停止招募（頁面寫「停止招募」；已過期）

### 行銷（台北）（暑期）

**本系統**

1. ✗ https://adv.mcu.edu.tw/%E5%AF%A6%E7%BF%92 — 銘傳廣告系實習公告板，近期公告為影視、博物館、社福實習，無明確開放中的行銷實習
2. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
3. ✓ https://careers.sap.com/job/Taipei-SAP-Taiwan-iXp-Intern-Marketing-Intern-11073/1410690333 — SAP 台北行銷實習，2026-11-24 刊登、限學生、無年資年數要求，可應徵
4. ✗ https://www.instagram.com/p/DWGWvfBlRZr — IG 貼文轉貼 NIVEA 2026 暑期行銷實習，4/26 已截止（已過期）
5. ✓ https://tmrmds.co/job-offer-ms-intern — 臺灣行銷研究行銷企劃實習，台北可遠端、時薪 200、無年資要求，直接寄履歷應徵

**Tavily 原始排序**

1. ✗ https://pc.wp.shu.edu.tw?p=1616 — 世新公廣系 2024-02 轉貼的行銷實習公告，已近三年，無法確認仍在招募
2. ✗ https://ann.cc.ntu.edu.tw/nasattach/81000/29205_0718027899.pdf — ManpowerGroup 110 年實習公告 PDF，110/6/11 已截止（已過期）
3. ✓ https://www.iagora.com/work/en/internships/marketing/taiwan/taipei — iAgora 列出 6 筆台北行銷實習（含 Gaming Marketing、SAP），限在學生無年資要求
4. ✗ https://www.instagram.com/mocky.pro — Mocky IG 帳號首頁，看不到具體實習職缺
5. ✗ https://maggie-chiang-blog.medium.com/%E5%AF%A6%E7%BF%92%E6%97%A5%E8%AA%8C-b92b7edf625c — 無法開啟：Medium 403，本地內文為 Cloudflare 阻擋頁（自動讀取被擋（HTTP 403））

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=行銷實習 — 無法開啟：104 擋自動化工具，WebFetch 403、本地內文也是阻擋頁（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/ — 1111 人力銀行首頁，未列出具體實習職缺
3. ✗ https://www.yourator.co/jobs — Yourator 一般職缺頁，頁面讀不到任何職缺
4. ✗ https://www.cake.me/jobs — Cake 一般職缺頁，列出的行銷實習在雅加達，無台灣行銷實習（有年資要求）
5. ✗ https://www.linkedin.com/jobs/ — LinkedIn 職缺首頁，未列出具體職缺

**Claude（有搜尋）**

1. ✓ https://www.pgcareers.com/global/en/taiwan-greater-china — P&G 台灣 2027 校園招募，有 Brand Intern，申請至 12/18 仍開放
2. ✗ https://www.taipeiff.taipei/tw/news/DcF8Ce56A942 — 2027 台北電影節實習（含行銷組），報名 2026/10/30 已截止（已過期）
3. ✗ https://www.yourator.co/companies/inLine/jobs/47559 — inline 2026 暑期行銷實習，標示停止招募，實習期間 2026/7–8 已過（頁面寫「停止招募」；已過期）
4. ✗ https://www.yourator.co/companies/PChome/jobs/40581 — PChome 行銷實習生職缺標示停止招募（頁面寫「停止招募」；已過期）
5. ✗ https://www.yourator.co/companies/profetai/jobs/47395 — Profet AI 行銷實習生標示停止招募（頁面寫「停止招募」；已過期）

### Python（台北）

**本系統**

1. ✗ https://tw.indeed.com/q-python%E5%AF%A6%E7%BF%92-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/search/job?page=1&ks=python+%E5%AF%A6%E7%BF%92 — 無法開啟（1111 搜尋頁卡在安全驗證，讀不到職缺）
3. ✗ https://tw.indeed.com/q-python-%E5%AF%A6%E7%BF%92-l-%E5%8F%B0%E5%8C%97%E5%B8%82-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
4. ✗ https://careers.arm.com/job/taipei/applications-engineer-intern-6-month-internship/33099/100758170192 — Arm 職缺頁顯示此職缺已不存在（404）（找不到頁面（軟 404）；已過期）
5. ✗ https://www.facebook.com/groups/788089225913260/posts/1621666129222228 — FB 社團貼文只讀到標題（StarRoad Python 實習），看不到地點、日期與內容，無法確認仍可申請（自動讀取被擋（HTTP 400））

**Tavily 原始排序**

1. ✗ https://www.ithome.com.tw/pr/163240 — iThome 廠商新聞稿，Python 上手實作班課程廣告
2. ✗ https://www.facebook.com/groups/788089225913260/posts/1621666129222228 — FB 社團貼文只讀到標題（StarRoad Python 實習），看不到地點、日期與內容，無法確認仍可申請（自動讀取被擋（HTTP 400））
3. ✗ https://teep.studyintaiwan.org/program/1860 — 中正大學 TEEP 計畫需 Python，但申請期限 2026/10/31 已過（已過期）
4. ✗ https://tw.indeed.com/q-python-%E5%AF%A6%E7%BF%92-l-%E5%8F%B0%E5%8C%97%E5%B8%82-%E8%81%B7%E7%BC%BA.html — 無法開啟（Indeed 403，本地內文是安全驗證頁）（自動讀取被擋（HTTP 403））
5. ✗ https://www.pj-worklife.com.tw/data-analyst-learn — 個人部落格的數據分析學習心得文，沒有實習職缺

**Claude（無搜尋）**

1. ✗ https://rich.yda.gov.tw/ — 教育部 RICH 職場體驗網首頁，沒有直接列出 Python 實習
2. ✗ https://www.104.com.tw/ — 無法開啟（104 首頁 403，本地內文是自動化阻擋頁；且為平台首頁）（自動讀取被擋（HTTP 403））
3. ✗ https://www.yourator.co/ — Yourator 平台首頁，頁面上沒有列出職缺
4. ✗ https://www.cake.me/jobs — Cake 職缺搜尋頁，列出的職缺中沒有 Python 實習（有年資要求）
5. ✗ https://www.linkedin.com/jobs/ — LinkedIn 職缺首頁（登入頁），沒有列出 Python 實習

**Claude（有搜尋）**

1. ✓ https://www.digiwin.com.tw/hr/school/ELITE/ — 鼎新數智實習計畫軟體工程師職缺列 Python、無年資要求；秋季梯已截止，一年制 2–5 月開放報名
2. ✓ https://www.yourator.co/companies/7ELEVEn/jobs/43717 — 統一超商技術一TEAM實習生，需 Java/Python 基礎、無年資要求，台北時薪 214，仍可應徵
3. ✓ https://www.yourator.co/companies/taiwanmobile/jobs/26757 — 台灣大哥大 IT 實習生，資料建模組需 Python 基礎、無年資要求，時薪 200–300，仍可應徵
4. ✓ https://www.yourator.co/companies/aift/jobs/49672 — AIFT AI 資安分析實習生，需基礎 Python、無年資要求，台北時薪 210，仍可應徵
5. ✓ https://www.yourator.co/companies/aift/jobs/32816 — AIFT Web3 軟體工程實習，Python 為加分條件、只要任何程式經驗，台北時薪 200，仍可應徵

### 設計（暑期）

**本系統**

1. ✗ https://www.cute.edu.tw/dvcd/practice.html — 中國科大視傳系實習制度與成果頁，沒有開放申請的職缺
2. ✗ https://www.internsinasia.com/industry-destination/engineering-advanced-manufacturing-internship-in-taiwan — 海外付費實習仲介的工程製造方案介紹頁，沒有具體職缺
3. ✗ https://www.tdri.org.tw/zh-TW/news/674 — TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）
4. ✗ https://www.cgu.edu.tw/id/Subject/Detail/76252?nodeId=4003 — 系網轉貼 TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）
5. ✗ https://www.instagram.com/p/DcSuiV6GXeF — IG 貼文為 TDRI 實習心得分享，不是招募

**Tavily 原始排序**

1. ✗ https://www.cgu.edu.tw/id/Contents?nodeId=10135 — 長庚工設系實習課程制度說明，沒有可申請的職缺
2. ✗ https://ccdi.ntou.edu.tw/p/405-1066-97235,c3949.php?Lang=zh-tw — 系網轉貼 TDRI 2024 暑期實習公告，報名已於 2024/4/24 截止（已過期）
3. ✗ https://tenten.co/page/career/ui-ux-design-intern — 無法開啟（網頁 404，本地內文只有 Cloudflare 驗證頁）（自動讀取被擋（HTTP 403））
4. ✗ https://www.mojodesign.com.tw/post/%E3%80%90%E6%B4%BB%E5%8B%95%E3%80%912026%E6%9A%91%E6%9C%9F%E5%AF%A6%E7%BF%92-%E6%8B%9B%E5%8B%9F%E4%B8%AD%EF%BC%88%E5%AE%A4%E5%85%A7%E8%A8%AD%E8%A8%88%E3%80%81%E5%BB%BA%E7%AF%89%E3%80%81%E6%99%AF%E8%A7%80%E7%B3%BB%EF%BC%89 — 默覺室內設計 2026 暑期實習，報名已於 2026/05/27 截止（已過期）
5. ✗ https://www.cgu.edu.tw/id/Subject/Detail/76252?nodeId=4003 — 系網轉貼 TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）

**Claude（無搜尋）**

1. ✗ https://www.104.com.tw/jobs/search/?keyword=設計實習 — 無法開啟（104 搜尋頁被擋，讀不到內容）（自動讀取被擋（HTTP 403））
2. ✗ https://www.1111.com.tw/ — 1111 人力銀行首頁，沒有列出實習職缺
3. ✗ https://www.yourator.co/jobs — Yourator 職缺頁，頁面上沒有直接列出職缺
4. ✗ https://www.cake.me/jobs — Cake 職缺搜尋頁，列出的職缺中沒有設計實習（有年資要求）
5. ✗ https://www.linkedin.com/jobs/ — LinkedIn 職缺首頁／登入頁，沒有列出職缺

**Claude（有搜尋）**

1. ✗ https://tdri.org.tw/en/news/674 — TDRI 2026 暑期實習公告，報名已於 2026/4/15 截止（已過期）
2. ✓ https://www.cake.me/companies/meitu-740e16/jobs/graphic-design-intern-91e — Cake 玩美行動平面設計實習生，台北、不限年資，未標示關閉
3. ✓ https://www.cake.me/companies/upyoung/jobs/f1aae6a9-67e3-4a77-a6b7-48b07af399da-industrial-design-project-intern-3f6f42e9de510bf7903c9bb389c081 — Cake 上洋產業工業設計在校實習生，新北、不限年資，可快速應徵
4. ✓ https://www.yourator.co/companies/healthleaguex/jobs/48998 — Yourator 兼職平面設計實習，台北、時薪 205、歡迎在學生，仍可應徵
5. ✓ https://www.cake.me/companies/unme-design/jobs/brand-design-intern-19b — Cake 品牌設計實習生，台北、不限年資，頁面仍可應徵

## 限制

- **標記由 AI 完成**：沒有人工判定。組員可以從 `eval/labels.csv` 抽樣確認，並記下一致率。
- **只有一個時間點**：2026-12-17 是寒假實習剛截止、暑期實習還沒開放的空檔，各對象的「已過期」都會偏高。
- **網頁會變**：本系統與 Tavily 的結果和 Claude 的回答是同一天取得，但網頁之後可能下架；`eval/cache/` 保留了評估當時抓到的內容（不 commit）。
- **104 擋自動讀取**：curl 與 Claude 的網頁讀取都讀不到 104 的職缺頁，這些網址的「有效連結」會被算成失敗，標記者也可能讀不到內容。
- **Claude 子代理可能看到專案設定**：子代理是在本專案的資料夾裡開的，可能讀到 CLAUDE.md 與記憶檔（例如有回答提到要避開 104 的「相似工作」頁），所以 Claude 的結果可能比一般使用者在 claude.ai 上得到的好一點。
- **樣本小**：13 組查詢 × 5 名，差距在 0.1 以內的 P@5 不宜解讀成優劣。
