---
name: 實習搜尋
description: 給無經驗大學生的台灣實習搜尋引擎，排序依據攤開在紙面上
colors:
  ledger-green: "#2f5d50"
  ledger-green-deep: "#244a40"
  ledger-wash: "#e3ece8"
  rust: "#a3461a"
  rust-wash: "#f6e7dd"
  alarm-red: "#b3261e"
  plum: "#6a4c93"
  plum-wash: "#efe9f6"
  desk: "#f4f1ea"
  paper: "#fffdf8"
  ink: "#1d1d1b"
  pencil: "#6f6a60"
  rule-line: "#d9d3c5"
  field-line: "#8f887b"
typography:
  display:
    fontFamily: "Georgia, \"Times New Roman\", serif"
    fontSize: "56px"
    fontWeight: 700
    lineHeight: 1.1
    letterSpacing: "-1px"
  headline:
    fontFamily: "Georgia, \"Times New Roman\", serif"
    fontSize: "36px"
    fontWeight: 700
    lineHeight: 1.1
    letterSpacing: "-1px"
  display-mobile:
    fontFamily: "Georgia, \"Times New Roman\", serif"
    fontSize: "40px"
    fontWeight: 700
    lineHeight: 1.1
  headline-mobile:
    fontFamily: "Georgia, \"Times New Roman\", serif"
    fontSize: "28px"
    fontWeight: 700
    lineHeight: 1.15
  input:
    fontFamily: "-apple-system, BlinkMacSystemFont, \"Segoe UI\", \"PingFang TC\", \"Noto Sans TC\", \"Microsoft JhengHei\", sans-serif"
    fontSize: "17px"
    fontWeight: 400
    lineHeight: 1.4
  meta:
    fontFamily: "-apple-system, BlinkMacSystemFont, \"Segoe UI\", \"PingFang TC\", \"Noto Sans TC\", \"Microsoft JhengHei\", sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.6
  title:
    fontFamily: "-apple-system, BlinkMacSystemFont, \"Segoe UI\", \"PingFang TC\", \"Noto Sans TC\", \"Microsoft JhengHei\", sans-serif"
    fontSize: "18px"
    fontWeight: 600
    lineHeight: 1.45
  body:
    fontFamily: "-apple-system, BlinkMacSystemFont, \"Segoe UI\", \"PingFang TC\", \"Noto Sans TC\", \"Microsoft JhengHei\", sans-serif"
    fontSize: "16px"
    fontWeight: 400
    lineHeight: 1.6
  label:
    fontFamily: "-apple-system, BlinkMacSystemFont, \"Segoe UI\", \"PingFang TC\", \"Noto Sans TC\", \"Microsoft JhengHei\", sans-serif"
    fontSize: "13px"
    fontWeight: 400
    lineHeight: 1.5
  data:
    fontFamily: "ui-monospace, Menlo, Consolas, monospace"
    fontSize: "12.5px"
    fontWeight: 400
    lineHeight: 1.5
rounded:
  sm: "6px"
  md: "10px"
  pill: "999px"
spacing:
  xs: "6px"
  sm: "10px"
  md: "16px"
  lg: "28px"
  xl: "48px"
components:
  button-primary:
    backgroundColor: "{colors.ledger-green}"
    textColor: "{colors.paper}"
    rounded: "{rounded.md}"
    padding: "0 26px"
    height: "48px"
  button-primary-hover:
    backgroundColor: "{colors.ledger-green-deep}"
  input-search:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "14px 16px"
    height: "48px"
  chip-neutral:
    backgroundColor: "{colors.desk}"
    textColor: "{colors.pencil}"
    rounded: "{rounded.pill}"
    padding: "1px 8px"
  chip-match:
    backgroundColor: "{colors.ledger-wash}"
    textColor: "{colors.ledger-green}"
    rounded: "{rounded.pill}"
  chip-conflict:
    backgroundColor: "{colors.rust-wash}"
    textColor: "{colors.rust}"
    rounded: "{rounded.pill}"
  term-button:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ledger-green}"
    rounded: "{rounded.pill}"
    padding: "3px 12px"
  result-sheet:
    backgroundColor: "{colors.paper}"
    rounded: "{rounded.md}"
    padding: "18px 20px"
---

# Design System: 實習搜尋

## Overview

**Creative North Star: "The Research Notebook"**

整個網站像一本攤在桌上的研究筆記本：米白的桌面上放著一張紙，紙上寫著搜尋結果。每一筆結果旁邊的分數、名次變化、關鍵字次數，就像用筆在頁邊做的註記，清楚但不搶戲。這是一個「Operate」介面：學生要很快看出哪幾筆值得點，Demo 時也要讓人看懂排序是怎麼算出來的。

密度中等偏高、裝飾極少。紙張、墨水、一支綠色的筆是全部的材料；顏色只用來表達意思（符合、衝突、延伸），不用來裝飾。版面本身負責說明，不靠額外的標籤與說明文字。

**Key Characteristics:**
- 米白桌面（desk）上的一張紙（paper），細線分隔，沒有陰影
- 一個強調色：帳簿綠，用在動作與「符合」
- 襯線字 logo 是唯一的展示字體；其餘全部是系統無襯線字
- 數字一律等寬對齊（tabular numerals），像帳本
- 名次、分數、樹狀結構的位置固定，讀者靠位置就知道它是什麼

## Colors

紙與墨水的中性色，加上一支帳簿綠的筆；鏽色、紫色只出現在有意義的狀態。

### Primary
- **Ledger Green 帳簿綠**：搜尋按鈕、連結、相關詞、名次圓點、「符合偏好」與名次上升。代表「可以採取的動作」與「好的訊號」。
- **Ledger Green Deep 深帳簿綠**：主要按鈕的 hover。
- **Ledger Wash 淡綠**：名次圓點底色、符合偏好的標籤底色、搜尋框 focus 的外框。

### Secondary
- **Rust 鏽色**：偏好衝突、名次下降、警告（超過時限、查詢失敗）。只表示「要注意」，不表示錯誤。
- **Rust Wash 淡鏽**：衝突標籤底色。

### Tertiary
- **Plum 梅紫**：只用在「自動延伸」找到的結果（round 1），讓它和原始結果分得開。
- **Plum Wash 淡紫**：延伸標籤底色。

### Neutral
- **Desk 桌面**：頁面底色、一般標籤底色。
- **Paper 紙**：結果清單、輸入框、表格等內容的底色。
- **Ink 墨水**：主要文字、搜尋框外框。
- **Pencil 鉛筆灰**：次要文字（網址以外的說明、表頭、摘要）。
- **Rule Line 格線**：分隔線、表格線、樹狀結構的縱線。
- **Field Line 欄框**：下拉選單等可操作欄位的外框（在紙色上 3.46:1，符合 3:1）；格線太淡，不用在控制項上。
- **Alarm Red 警示紅**：只用在負分（干擾詞、年資扣分）。讀取失敗不是使用者的錯，用鉛筆灰斜體，不用紅色。

### Named Rules
**The One Pen Rule.** 帳簿綠是唯一的強調色，只用在動作與正面訊號；任何畫面上的綠色面積都不超過一成。

**The Meaning-Only Color Rule.** 鏽色、梅紫、警示紅各自只有一個意思，不拿來裝飾或區分版面。

## Typography

**Display Font:** Georgia（中文字由系統的襯線字補上）
**Body Font:** 系統無襯線字（-apple-system、PingFang TC、Noto Sans TC、微軟正黑體）
**Label/Mono Font:** ui-monospace，只用在網址與數據

**Character:** 襯線字 logo 給一點書本的溫度，其他文字全部交給系統字，讀起來像工具而不是海報。

### Hierarchy
- **Display**（700、56px，手機 40px）：只用在首頁置中的 logo。
- **Headline**（700、36px，手機 28px）：有結果時縮小的 logo，以及 Stage 1、2 頁面的標題。
- **Title**（600、18px）：每筆結果的標題，可點擊。
- **Body**（400、16px、1.6）：一般文字；摘要用 14px 鉛筆灰，最多 3 行。
- **Label**（400、12.5～13px）：標籤、表頭、樹狀結構的註記。
- **Data**（等寬 12.5px）：網址。

### Named Rules
**The Ledger Numerals Rule.** 分數、名次、次數一律用 tabular numerals 並靠右對齊，讓上下兩列可以直接比較。

## Layout

單欄、置中，內容寬度最多 760px（Stage 1、2 的表格頁最多 980px），左右留白 20px，手機 14px。首頁沒有結果時，logo 和搜尋框垂直置中；送出查詢後版面上移，logo 縮小，結果接在搜尋框下面。

結果是一張紙上的清單，不是一疊卡片：每筆用細線分隔，左邊是名次圓點，右邊是標題、網址、註記標籤、摘要、可展開的樹。間距節奏：組內 6～10px，組與組之間 16～28px。

手機（560px 以下）：所有可點擊的東西至少 44×44px；寬表格放在可以橫向捲動的容器裡，不讓整頁橫向捲動。

## Elevation & Depth

完全平面，沒有陰影。層次靠底色區分：桌面（desk）比紙（paper）深一階，內容永遠在紙上。唯一的「浮起」是搜尋框 focus 時的 3px 淡綠外框，表示目前正在輸入。

### Named Rules
**The Flat Paper Rule.** 不用陰影、不用玻璃效果；需要分層時，換一張紙或畫一條格線。

## Shapes

溫和的圓角：容器 10px、下拉選單 6px、標籤與相關詞是膠囊形（999px）、名次是圓形。邊框一律是完整的細線（1px，搜尋框 1.5px 墨水色），不用單邊色條。

## Components

### Buttons
- **Shape:** 和搜尋框結合成一體，右側圓角 10px。
- **Primary:** 帳簿綠底、紙色字、600 字重，高度 48px。
- **Hover / Focus:** hover 換成深帳簿綠；鍵盤 focus 顯示 2px 帳簿綠外框（offset 2px）。
- **Loading:** 文字改成「搜尋中…」，停用並降低不透明度。

### Chips
- **Style:** 膠囊形，12.5px；一般註記是桌面底、鉛筆灰字、格線框。
- **State:** 符合＝淡綠底綠字；衝突＝淡鏽底鏽字；延伸＝淡紫底紫字；分數用墨水色 600 字重，後面的算式「（245.7 × 0.5）」用鉛筆灰一般字重。

### Cards / Containers
- **Corner Style:** 10px。
- **Background:** 紙色，放在桌面色上。
- **Shadow Strategy:** 無（見 Elevation & Depth）。
- **Border:** 1px 格線。
- **Internal Padding:** 18px 20px（手機 14px 12px）。

### Inputs / Fields
- **Style:** 搜尋框是紙色底、1.5px 墨水色框；下拉選單是紙色底、1px 欄框、6px 圓角。地區選單用原生 `<optgroup>` 依北、中、南、東部、離島分組，每組第一項是「整個北部」；不自製彈出面板（手機上原生選單最好按）。
- **Focus:** 整個搜尋框外圍 3px 淡綠。
- **Error:** 錯誤訊息出現在結果區的虛線框裡，說明問題與下一步。

### Navigation
- 首頁底部的頁尾連到 Stage 1、Stage 2；Stage 1、2 頁面上方用小 logo 與導覽（搜尋、Stage 1、Stage 2，目前頁加粗）連回搜尋。
- Stage 頁的每一列右側有 CSS 畫的展開箭頭，展開時旋轉。

### Score Details Toggle（計分細節開關）
- 結果數右邊的「顯示計分細節」勾選框，**預設關閉**，記在瀏覽器（localStorage）。
- 關閉時學生只看到：名次、標題、網址、查詢相關度、偏好標籤、摘要。
- 打開時多出：分數、Tavily 原始名次與名次變化（直接讀取的實習站職缺沒有 Tavily 名次，不顯示）、送出的查詢與讀到的頁數、一行圖例、樹狀結構，以及搜尋框下的「自動延伸一輪」。給 Demo 與老師看演算法用。

### Loading（搜尋中）
- 延遲 300 ms 才出現（讀快取很快時不閃）。按鈕顯示旋轉的 SVG 與「搜尋中」；結果區顯示 4 列骨架，上方一行經過秒數（「12 秒（約需 30 秒）」），超過預期時改成「比平常久，還在讀取」。
- 骨架的微光與旋轉在 `prefers-reduced-motion` 下停止。

### Experience Chip（年資標籤）
- 搜尋結果那一頁本身抓到年資句時，顯示鏽色「要求工作經驗」；沒抓到不顯示任何標籤（不寫「不需經驗」，因為可能漏抓）。
- 偏好「未標示」不顯示；只留符合（綠＋SVG 勾號）與衝突（鏽色）。
- 查詢相關度：「有「X」實習」綠（網頁讀得到時）、「子頁有「X」實習」與網頁讀不到時墨水色、「提到「X」」「未提到「X」」灰色透明底（不是錯誤，只是分數乘上較小的係數）。
- 查詢的是公司或實驗室時：官方網站顯示「「X」官方網站」（有實習時是「有「X」實習・官方網站」），求職平台或轉貼的徵才頁顯示「「X」徵才頁」，墨水色；點進去就有實習的維持綠色。
- 標題年份早於今年時顯示鏽色「可能已過期（2025）」，內文停止招募或截止日已過時括號裡寫原因「可能已過期（停止招募）」「可能已過期（2026/05/08 截止）」「可能已過期（網頁已下架）」「可能已過期（2026/09/30 實習結束）」；看起來不是台灣的實習顯示鏽色「可能不在台灣」；心得文、文章頁（部落格、專欄、Medium）、付費實習方案、104 相似工作推薦頁、學校或系所的實習制度頁的查詢相關度標籤後面加「（心得文）」「（文章）」「（付費實習方案）」「（相似工作推薦）」「（實習制度說明）」，不另外加標籤。

### Cancel（取消）
- 搜尋中，主要按鈕變成紙色底、墨水字的「取消」，前面有旋轉圖示；按下後顯示「已取消搜尋。」與「重新搜尋」按鈕；錯誤訊息下方是「再試一次」。被限流倒數時搜尋按鈕停用。

### Mobile Filters（手機篩選列）
- 有結果時收起地區、期別選單；點搜尋框才出現，有選偏好時一直顯示。開始搜尋時收起鍵盤。

### Result Sheet（招牌元件）
一筆結果＝名次圓點＋標題＋網址（網域＋解碼後的路徑）＋一列註記標籤＋摘要（最多 3 行）＋（有重複轉貼時）一行 12.5px 鉛筆灰「另有 N 個網頁刊登：」加網域連結＋「樹狀結構」展開區。展開後每個節點縮排一層，左側一條格線表示父子關係，不另外標 depth；節點寫「頁面 分數 · 含子頁 分數」，下方是關鍵字次數表（欄名用中文：標題、小標、內文）。相關詞先顯示 4 個，其餘收在「更多」。

## Do's and Don'ts

### Do:
- **Do** 讓版面負責說明：位置、分組、層級本身就要能看出「這是名次」、「這是分數」、「這是子頁面」。
- **Do** 數字用 tabular numerals 靠右對齊。
- **Do** 只在有意思時用顏色：綠＝符合／上升，鏽＝衝突／下降，紫＝延伸，紅＝負分；讀取失敗用鉛筆灰斜體。
- **Do** 手機上所有點擊目標至少 44×44px，寬表格自己橫向捲動。
- **Do** 主題化瀏覽器預設：文字選取、游標、focus 外框都用帳簿綠系。

### Don't:
- **Don't** add unnecessary secondary labels and descriptions. Let the layout do the explaining.（不要加不必要的次要標籤與說明文字，讓版面自己說明。）
- **Don't** 重複同一件事：版面已經顯示的資訊（例如左邊的名次圓點）不要在標籤裡再寫一次。
- **Don't** 用陰影、漸層文字、玻璃效果或單邊色條。
- **Don't** 用 Unicode 符號或 emoji 代替圖示；勾號、箭頭、關閉、旋轉都用一致線寬的 SVG。
- **Don't** 把重要說明只放在 `title` 提示裡；手機與鍵盤使用者看不到。會多花費或影響結果的選項，直接寫在標籤上。
- **Don't** 在 Stage 1、2 頁面另用一套配色；三個頁面共用 style.css。
