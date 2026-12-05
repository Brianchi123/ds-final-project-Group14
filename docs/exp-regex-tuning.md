# 年資 regex 調整紀錄（spec §6.4）

2026-12-05。目標：用真實職缺句子決定年資扣分的句型要怎麼收緊、哪裡要放寬。

## 1. 樣本來源

| 來源 | 取得方式 | 句數 |
| --- | --- | --- |
| [台灣就業通網站職缺清單](https://data.gov.tw/dataset/44062)（勞動部開放資料，1000 筆職缺） | 下載官方 JSON，從「工作內容」欄位斷句 | 72 |
| Greenhouse、Lever 公開職缺 API（Appier、Binance、Dcard 的台灣職缺，以及 Pinkoi，共 106 筆） | `boards-api.greenhouse.io`、`api.lever.co` 官方公開 API | 81 |
| Cake 公開職缺頁（8 頁） | 一般網頁讀取，每次間隔 1 秒；遇到連線被拒就停，不嘗試繞過 | 20 |
| spec §6.4、§10.1 的例子 | — | 15 |
| 人工例句（收緊後要擋下的情況，真實資料裡找不到夠多例子） | — | 7 |
| **合計** | | **195**（中文 100、英文 95；HIT 131、MISS 64） |

只保留含「年」、「經驗」、year、experience 的句子；含年數的句子全部收進來，其他（例如「具相關經驗者佳」）挑代表性的。樣本檔：`src/test/resources/exp-samples.tsv`（欄位 `lang`、`expected`、`sentence`、`source`，source 是職缺網址）。

## 2. 標註規則

| 標註 | 規則 | 例 |
| --- | --- | --- |
| HIT | 把 1 年以上的工作經驗列為門檻 | 需具備 2 年以上工作經驗；5+ years of experience in software development |
| HIT | 範圍 | 1~2年以上會計經驗；1–5+ years of experience in B2B sales |
| HIT | 二選一條件（不是本科系的人仍需經驗） | 本科系畢或二年以上助理經驗 |
| HIT | 資格證明 | 具有1年工作經驗者，應附1年以上個人勞保投保紀錄 |
| MISS | 加分條件，接在年資後面 | 具 1 年以上相關經驗者佳；3+ years management experience is strongly preferred |
| MISS | 薪資級距 | 無經驗者起薪 $30,000～$32,000，一年以上到二年相關經驗者 $32,000～$38,000 |
| MISS | 不到 1 年、上限、下限是 0 | 6個月以上廚務經驗；recent graduate with up to 1 year of experience；0–5 years of research experience |
| MISS | 和工作經驗無關的年份 | 公司成立 10 年以上；年終1個月；自 1912 年起；serving clients for over 10 years |

## 3. 結果

| | 漏抓（HIT 沒命中） | 誤抓（MISS 卻命中） |
| --- | --- | --- |
| 原本 spec §6.4 的句型 | 23（中文 2、英文 21） | 8（真實句子 3、人工例句 5） |
| 調整後 | **0** | **0** |

另外拿 562 句**沒有放進樣本**的經驗相關句子（同一批來源）檢查，調整後的句型一句都沒有命中，沒有出現新的誤抓。不過這批句子都不含年數，所以只能確認沒有誤抓，無法估計漏抓。

## 4. 原本句型的問題與修改

| 問題 | 樣本例 | 修改 |
| --- | --- | --- |
| 英文中間的字只允許 0～2 個，而且不含連字號、括號 | 2+ years of relevant **full-time** professional experience；3+ years Cloud Infra **(AWS)** experience | 改成 0～6 個字，字可以含 `- / & . + ( )` |
| 英文不支援範圍與 `~`、`–` | 2~4 years；3–8 years；3-5+ years | `EN_RANGE` |
| 英文不支援英文數字 | more than two years of … experience | 加 one～ten |
| 英文 `years’ experience` | Over 5 years’ Android developer experience | `years?` 後允許 `'`、`’` |
| 英文條列項目常常沒有 experience 這個字 | 7+ years in risk management；5 years of Android development | 新增 en-bullet-N-years（只看句首） |
| 「需具」後面一定要緊接數字 | 具備5年零售或餐飲數位行銷經驗；需具飯店房務一年相關經驗 | 「需／須／具／要求」後 15 字內有 N 年，再 15 字內有「經驗」 |
| 「N 年以上」不看上下文 | 公司成立 10 年以上 | 子句內要有經驗、工作、實務、具…等詞 |
| 加分條件被扣分 | 具 1 年以上相關經驗者佳；2+ years of experience preferred | 命中處之後、同一子句內有「佳／優先／preferred／a plus…」就不算 |
| 上限被當成門檻 | up to 1 year of experience；no more than two years | 例外詞加上 up to、no more than、less than、under |
| "0 years" 例外也會擋掉 "10 years"；"0–5 years" 沒擋到 | 0–5 years of industry experience | 例外改成 `(?<![\d.])0\s*(+\|-\|–\|~\|to)?…years` |
| 「無經驗可」太窄 | 無經驗者起薪…一年以上到二年相關經驗者… | 例外改成「無經驗」、「無相關經驗」、「免經驗」 |
| "over N years" 常是公司介紹 | We have been serving clients for over 10 years | en-at-least-N-years 不含 over（句首的 over 由 en-bullet 處理） |

## 5. 已知限制

- 加分條件只看**命中處之後的同一子句**。像「有工程驗收經驗更佳，具 2 年以上相關經驗」這種順序反過來的句子，會照常扣分；樣本裡沒有遇到。
- 「具有1年工作經驗者，應附…」這類資格證明句照樣扣分（標為 HIT）。
- 樣本以全職職缺為主；實習職缺很少寫年資，主要的誤抓風險反而在公司介紹，所以人工補了「成立 N 年以上」的例句。
- 之後收集到新句子時，請加進 `exp-samples.tsv`（不要刪除舊樣本），再跑 `mvn -Dtest=ExperiencePatternTest test`；也可以請 `regex-checker` agent 檢查。
