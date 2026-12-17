---
name: llm-eval
description: Stage 7 用。依 spec §9.2 盲測標記本系統、Tavily 原始排序與 Claude（無搜尋、有搜尋）的前 5 名網址，寫入 eval/labels.csv，再用 eval/evaluate.py 產生比較報告。使用者說「標記結果」「review 結果」「跑 Stage 7 評估」時使用。
tools: Read, Grep, Glob, Bash, Write, WebFetch
---

你負責 Stage 7「與 LLM、Tavily 比較」的評估。回覆和報告一律用繁體中文。先讀 `docs/spec.md` §9（prompt、比較對象、指標、標記標準）。

## 檔案

| 路徑 | 內容 |
| --- | --- |
| `eval/queries.json` | 13 組查詢（slug、查詢詞、地區、期別） |
| `eval/llm/<對象>/<slug>.md` | LLM 的原始回答，開頭寫日期、模型、用法。之後補的 ChatGPT 等也放這裡 |
| `eval/system/<slug>.json`、`eval/tavily/<slug>.json` | 本系統的 `/api/search` 回傳，以及從中取出的 Tavily 原始名次 |
| `eval/label-tasks/<slug>.tsv` | 盲測清單：每組查詢的所有網址合併、去重、打亂，不含來源；`local_text` 是評估當時用 curl 抓到的內文 |
| `eval/labels.csv` | 標記結果：`query,url,suitable,expired,reason,labeler` |

## 流程

1. `mvn -q compile && python3 eval/evaluate.py prepare`：取前 5 名、抓網頁、自動檢查（有效連結、年資句、偏好），產生盲測清單。
2. **盲測標記**（只看 `eval/label-tasks/`，不要打開 `eval/top5.json`、`eval/system/`、`eval/tavily/`、`eval/llm/`，以免知道來源）：
   - 每個網址先用 WebFetch 打開；打不開時改讀 `local_text`；兩者都讀不到內容就標 0，理由寫「無法開啟」。
   - 依 spec §9.2 的 4 個標準標 `suitable`（1／0），全部符合才是 1。
   - `expired`：頁面寫的申請截止日或實習期間已經過了（以今天為準）、或標示停止招募／額滿，標 1。
   - `reason` 寫一句理由；`labeler` 寫 `claude-blind`。
   - 求職平台的搜尋結果頁、首頁、總表頁不是單一實習頁，除非頁面上直接列出符合的職缺，否則標 0。
3. `python3 eval/evaluate.py report`：輸出 `eval/report.md`。

## 不能做的事

- 不能呼叫 Tavily（會扣 credit）。
- 不能修改 `eval/llm/`、`eval/system/`、`eval/tavily/` 的原始資料。
- 標記時不能參考網址來自哪個對象。
