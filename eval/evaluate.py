#!/usr/bin/env python3
"""Stage 7 評估（spec §9.2）。

用法：
  python3 eval/evaluate.py prepare   # 取各對象前 5 名 → 抓網頁 → 自動檢查 → 產生盲測清單
  python3 eval/evaluate.py report    # 讀 eval/labels.csv → 算指標 → 輸出 eval/report.md

prepare 的輸出：
  eval/top5.json                 每組查詢、每個對象的前 5 名與自動檢查結果
  eval/label-tasks/<slug>.tsv    給標記 agent 的盲測清單（去重、打亂，不含來源）
  eval/cache/                    抓下來的網頁（不 commit）

自動檢查（年資句、地區、期別、頁面能不能用）呼叫 eval/EvalCheck.java，用的是網站本身的 Java 規則，
所以先要 `mvn -q compile`。
"""
import csv
import hashlib
import json
import random
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import quote, urlsplit, urlunsplit, unquote

ROOT = Path(__file__).resolve().parent.parent
EVAL = ROOT / "eval"
CACHE = EVAL / "cache"
TOP_N = 5
SEED = 20261217

# 頁面還在，但職缺已經關閉的字樣（判斷「有效連結」用）
CLOSED_WORDS = ["停止招募", "職缺已關閉", "此職缺已關閉", "職缺已下架", "已下架", "已額滿", "已招滿", "招募已結束",
                "no longer accepting", "no longer available", "job is closed", "position has been filled"]

SUBJECT_NAMES = {
    "system": "本系統",
    "tavily": "Tavily 原始排序",
    "claude-nosearch": "Claude（無搜尋）",
    "claude-search": "Claude（有搜尋）",
}

# 網址到空白、引號、全形標點、Markdown 粗體（**）為止；Yourator 的 term[]= 參數要保留方括號
URL_RE = re.compile(r"https?://(?:\[\]|[^\s<>\"'`）)\]【】，。、*（])+")


def queries():
    return json.loads((EVAL / "queries.json").read_text(encoding="utf-8"))


def clean_url(u):
    u = u.strip().rstrip(".,;:!?*_")
    return u


def url_key(u):
    """比對同一個網址用：不分 http/https、去掉 www.、結尾斜線、#片段，路徑先解碼。"""
    p = urlsplit(u)
    host = p.netloc.lower()
    if host.startswith("www."):
        host = host[4:]
    path = unquote(p.path).rstrip("/")
    return urlunsplit(("", host, path, p.query, "")).lstrip("/")


def llm_urls(md_text):
    """LLM 回答裡依出現順序取前 5 個不重複網址（front matter 除外）。"""
    body = md_text.split("\n---\n", 1)[1] if md_text.startswith("---") else md_text
    seen, out = set(), []
    for m in URL_RE.finditer(body):
        u = clean_url(m.group(0))
        k = url_key(u)
        if k in seen:
            continue
        seen.add(k)
        out.append(u)
        if len(out) == TOP_N:
            break
    return out


def subjects_for(slug):
    """回傳 {對象: [前 5 名網址]}。eval/llm/ 底下每個資料夾都是一個對象（之後補其他 LLM 也一樣）。"""
    res = {}
    sysf = EVAL / "system" / f"{slug}.json"
    if sysf.exists():
        d = json.loads(sysf.read_text(encoding="utf-8"))
        res["system"] = [r["url"] for r in sorted(d["results"], key=lambda r: r["rank"])[:TOP_N]]
    tavf = EVAL / "tavily" / f"{slug}.json"
    if tavf.exists():
        res["tavily"] = [r["url"] for r in json.loads(tavf.read_text(encoding="utf-8"))[:TOP_N]]
    for d in sorted((EVAL / "llm").iterdir()):
        f = d / f"{slug}.md"
        if d.is_dir() and f.exists():
            res[d.name] = llm_urls(f.read_text(encoding="utf-8"))
    return res


def fetch(url, meta):
    """用 curl 抓網頁（跟著轉址、20 秒逾時），結果記在 eval/cache/fetch.json，已抓過就不重抓。"""
    if url in meta:
        return meta[url]
    h = hashlib.sha1(url.encode()).hexdigest()[:16]
    html = CACHE / f"{h}.html"
    cmd = ["curl", "-sL", "--max-time", "20", "--compressed", "-o", str(html),
           "-w", "%{http_code}\t%{url_effective}",
           "-A", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                 "(KHTML, like Gecko) Chrome/131.0 Safari/537.36",
           "-H", "Accept-Language: zh-TW,zh;q=0.9,en;q=0.8",
           quote(url, safe=":/?&=%#+~@!$,;*'()[]")]  # 網址裡的中文先做百分比編碼
    out = subprocess.run(cmd, capture_output=True, text=True).stdout
    status, final = (out.split("\t", 1) + [""])[:2] if out else ("000", "")
    meta[url] = {"hash": h, "status": int(status or 0), "final": final}
    print(f"  {status} {url}", flush=True)
    return meta[url]


def classpath():
    f = CACHE / "cp.txt"
    if not f.exists():
        subprocess.run(["mvn", "-q", "dependency:build-classpath", f"-Dmdep.outputFile={f}"], cwd=ROOT, check=True)
    return str(ROOT / "target" / "classes") + ":" + f.read_text().strip()


def check_pages(rows):
    """rows: (url, html 檔, region, period, txt 檔)。回傳 {(url, region, period): (unusable, exp, region, period)}。"""
    if not rows:
        return {}
    stdin = "\n".join("\t".join(r) for r in rows) + "\n"
    p = subprocess.run(["java", "-cp", classpath(), str(EVAL / "EvalCheck.java")],
                       input=stdin, capture_output=True, text=True, cwd=ROOT)
    if p.returncode != 0:
        sys.exit("EvalCheck 失敗：\n" + p.stderr[-3000:])
    out = {}
    for line, r in zip(p.stdout.splitlines(), rows):
        f = line.split("\t")
        out[(r[0], r[2], r[3])] = {"unusable": f[1], "exp": int(f[2]), "region": f[3], "period": f[4]}
    return out


def prepare():
    CACHE.mkdir(exist_ok=True)
    meta_f = CACHE / "fetch.json"
    meta = json.loads(meta_f.read_text()) if meta_f.exists() else {}
    top5 = {}
    for q in queries():
        slug = q["slug"]
        print(f"[{slug}]", flush=True)
        top5[slug] = {s: [{"url": u} for u in urls] for s, urls in subjects_for(slug).items()}
        for items in top5[slug].values():
            for it in items:
                it.update(fetch(it["url"], meta))
        meta_f.write_text(json.dumps(meta, ensure_ascii=False, indent=1))

    rows, seen = [], set()
    for q in queries():
        for items in top5[q["slug"]].values():
            for it in items:
                key = (it["url"], q["region"], q["period"])
                html = CACHE / f"{it['hash']}.html"
                if key in seen or not html.exists():
                    continue
                seen.add(key)
                rows.append((it["url"], str(html), q["region"], q["period"], str(CACHE / f"{it['hash']}.txt")))
    checks = check_pages(rows)

    for q in queries():
        for items in top5[q["slug"]].values():
            for it in items:
                c = checks.get((it["url"], q["region"], q["period"]))
                it.update(c or {"unusable": "沒有抓到內容", "exp": 0, "region": "UNKNOWN", "period": "UNKNOWN"})
                txt = CACHE / f"{it['hash']}.txt"
                text = txt.read_text(encoding="utf-8").lower() if txt.exists() else ""
                it["closed"] = next((w for w in CLOSED_WORDS if w.lower() in text), "")
                it["link"] = link_state(it)
    (EVAL / "top5.json").write_text(json.dumps(top5, ensure_ascii=False, indent=1), encoding="utf-8")

    # 盲測清單：同一組查詢的所有網址合併、去重、打亂，不寫來源
    tasks = EVAL / "label-tasks"
    tasks.mkdir(exist_ok=True)
    rng = random.Random(SEED)
    total = 0
    for q in queries():
        uniq = {}
        for items in top5[q["slug"]].values():
            for it in items:
                uniq.setdefault(url_key(it["url"]), it)
        lst = list(uniq.values())
        rng.shuffle(lst)
        total += len(lst)
        with open(tasks / f"{q['slug']}.tsv", "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f, delimiter="\t", lineterminator="\n")
            w.writerow(["url", "local_text"])
            for it in lst:
                txt = CACHE / f"{it['hash']}.txt"
                w.writerow([it["url"], str(txt.relative_to(ROOT)) if txt.exists() else ""])
    print(f"完成：{total} 個網址待標記，清單在 eval/label-tasks/")


def link_state(it):
    """ok：HTTP 200 而且不是軟 404、沒寫停止招募；dead：404、410、5xx、軟 404；closed：頁面寫停止招募等字樣；
    blocked：被網站擋下（403、429、轉址到驗證頁、連不上），無法自動確認，不算進有效連結率的分母。
    HTTP 200 但內容過少（需要 JavaScript）的頁面算 ok：網頁存在，只是 curl 讀不到內文。"""
    if it["closed"]:
        return "closed"
    if it["status"] in (404, 410) or it["status"] >= 500 or it["unusable"].startswith("找不到頁面"):
        return "dead"
    if it["status"] == 200 and not it["unusable"].startswith("被防爬蟲"):
        return "ok"
    return "blocked"


# 報告裡顯示的偏好名稱（queries.json 用的是 /api/search 的參數值）
PREF_LABELS = {"TAIPEI": "台北", "SUMMER": "暑期", "SEMESTER": "學期"}


def pref_suffix(q, fmt):
    return "".join(fmt.format(PREF_LABELS.get(q[d], q[d])) for d in ("region", "period") if q[d] != "ANY")


def pct(a, b):
    return f"{100 * a / b:.0f}%" if b else "—"


def report():
    top5 = json.loads((EVAL / "top5.json").read_text(encoding="utf-8"))
    parts = sorted((EVAL / "labels-parts").glob("*.csv"))
    if parts:  # 多個標記 agent 各自的檔案合併成 eval/labels.csv
        rows = [r for p in parts for r in csv.DictReader(open(p, encoding="utf-8"))]
        with open(EVAL / "labels.csv", "w", encoding="utf-8", newline="") as f:
            w = csv.DictWriter(f, fieldnames=["query", "url", "suitable", "expired", "reason", "labeler"])
            w.writeheader()
            w.writerows({k: r.get(k, "") for k in w.fieldnames} for r in rows)
    labels = {}
    with open(EVAL / "labels.csv", encoding="utf-8") as f:
        for r in csv.DictReader(f):
            labels[(r["query"], url_key(r["url"]))] = r
    qs = queries()
    subjects = [s for s in SUBJECT_NAMES if any(s in top5[q["slug"]] for q in qs)]
    subjects += sorted({s for q in qs for s in top5[q["slug"]]} - set(subjects))
    name = lambda s: SUBJECT_NAMES.get(s, s)

    missing = []
    stat = {s: dict(rel=0, slots=0, given=0, valid=0, checked=0, blocked=0, exp=0, expired=0, pref_hit=0, pref_slots=0) for s in subjects}
    per_query = {}
    for q in qs:
        slug = q["slug"]
        per_query[slug] = {}
        dims = [d for d in ("region", "period") if q[d] != "ANY"]
        for s in subjects:
            items = top5[slug].get(s, [])
            st = stat[s]
            st["slots"] += TOP_N
            st["given"] += len(items)
            rel = 0
            for it in items:
                lab = labels.get((slug, url_key(it["url"])))
                if lab is None:
                    missing.append((slug, it["url"]))
                    continue
                rel += int(lab["suitable"])
                st["expired"] += int(lab["expired"])
                st["valid"] += it["link"] == "ok"
                st["checked"] += it["link"] != "blocked"
                st["blocked"] += it["link"] == "blocked"
                st["exp"] += it["exp"] > 0
                for d in dims:
                    st["pref_slots"] += 1
                    st["pref_hit"] += it[d] == "MATCH"
            st["rel"] += rel
            per_query[slug][s] = rel

    L = ["# Stage 7：本系統、Tavily 與 Claude 的比較", "",
         "依 spec §9.2 產生（`python3 eval/evaluate.py report`）。標記由另開的 Claude agent 盲測完成"
         "（**AI 盲測標記**，標記者看不到網址來自哪個對象）。", "",
         f"- 查詢：{len(qs)} 組（§10.2 的 10 組，加上 3 組有偏好的查詢），每組取前 {TOP_N} 名。",
         "- Claude 兩種用法都是全新的子代理（claude-opus-5-5），只給 §9.1 的 prompt；「無搜尋」不能用任何工具，"
         "「有搜尋」可以用網頁搜尋與讀取網頁。原始回答在 `eval/llm/`。", "",
         "## 總表", "",
         "| 對象 | P@5 | 有效連結率 | 年資誤收 | 偏好符合率 | 已過期 |",
         "| --- | --- | --- | --- | --- | --- |"]
    for s in subjects:
        st = stat[s]
        L.append(f"| {name(s)} | {st['rel'] / st['slots']:.2f} | {pct(st['valid'], st['checked'])}（{st['blocked']} 個被擋）"
                 f"| {st['exp']} | {pct(st['pref_hit'], st['pref_slots'])} | {st['expired']} |")
    L += ["",
          "- **P@5**：標記為「適合無經驗學生的實習頁」的筆數 ÷ 5，13 組平均。回答不到 5 個網址時，缺的算 0。",
          "- **有效連結率**：HTTP 200、不是軟 404，而且頁面沒有寫「停止招募」等字樣的比例。"
          "被網站擋下自動讀取（403、429、驗證頁）的網址無法判斷，不算進分母，括號裡是被擋的數量。",
          "- **年資誤收**：頁面裡有要求 1 年以上經驗的句子（用網站本身的 §6.4 句型判斷）的筆數。",
          "- **偏好符合率**：3 組有偏好的查詢中，頁面寫到所選地區或期別的比例（用 §6.8 的字典判斷，每個維度各算一次）。",
          "- **已過期**：標記者判斷招募期間已經過了的筆數。", "",
          "## 各查詢的適合筆數（滿分 5）", "",
          "| 查詢 | " + " | ".join(name(s) for s in subjects) + " |",
          "| --- |" + " --- |" * len(subjects)]
    for q in qs:
        label = q["q"] + pref_suffix(q, "＋{}")
        L.append(f"| {label} | " + " | ".join(str(per_query[q['slug']].get(s, 0)) for s in subjects) + " |")

    L += ["", "## 各對象的前 5 名", ""]
    for q in qs:
        L += [f"### {q['q']}" + pref_suffix(q, "（{}）"), ""]
        for s in subjects:
            L.append(f"**{name(s)}**")
            L.append("")
            items = top5[q["slug"]].get(s, [])
            if not items:
                L += ["（沒有網址）", ""]
                continue
            for i, it in enumerate(items, 1):
                lab = labels.get((q["slug"], url_key(it["url"])), {})
                mark = {"1": "✓", "0": "✗"}.get(lab.get("suitable"), "?")
                notes = []
                if it["link"] == "closed":
                    notes.append(f"頁面寫「{it['closed']}」")
                elif it["link"] == "dead":
                    notes.append(it["unusable"] or f"HTTP {it['status']}")
                elif it["link"] == "blocked":
                    notes.append(f"自動讀取被擋（HTTP {it['status']}）")
                if it["exp"]:
                    notes.append("有年資要求")
                if lab.get("expired") == "1":
                    notes.append("已過期")
                extra = f"（{'；'.join(notes)}）" if notes else ""
                L.append(f"{i}. {mark} {it['url']} — {lab.get('reason', '')}{extra}")
            L.append("")

    L += ["## 限制", "",
          "- **標記由 AI 完成**：沒有人工判定。組員可以從 `eval/labels.csv` 抽樣確認，並記下一致率。",
          "- **只有一個時間點**：2026-12-17 是寒假實習剛截止、暑期實習還沒開放的空檔，各對象的「已過期」都會偏高。",
          "- **網頁會變**：本系統與 Tavily 的結果和 Claude 的回答是同一天取得，但網頁之後可能下架；"
          "`eval/cache/` 保留了評估當時抓到的內容（不 commit）。",
          "- **104 擋自動讀取**：curl 與 Claude 的網頁讀取都讀不到 104 的職缺頁，這些網址的「有效連結」會被算成失敗，"
          "標記者也可能讀不到內容。",
          "- **Claude 子代理可能看到專案設定**：子代理是在本專案的資料夾裡開的，可能讀到 CLAUDE.md 與記憶檔"
          "（例如有回答提到要避開 104 的「相似工作」頁），所以 Claude 的結果可能比一般使用者在 claude.ai 上得到的好一點。",
          "- **樣本小**：13 組查詢 × 5 名，差距在 0.1 以內的 P@5 不宜解讀成優劣。"]
    if missing:
        L += ["", f"## 未標記的網址（{len(missing)} 個，當作不適合）", ""]
        L += [f"- {q}: {u}" for q, u in missing]
    (EVAL / "report.md").write_text("\n".join(L) + "\n", encoding="utf-8")
    print("已輸出 eval/report.md")
    for s in subjects:
        print(f"  {name(s)}: P@5 = {stat[s]['rel'] / stat[s]['slots']:.2f}")


if __name__ == "__main__":
    {"prepare": prepare, "report": report}.get(sys.argv[1] if len(sys.argv) > 1 else "", lambda: sys.exit(__doc__))()
