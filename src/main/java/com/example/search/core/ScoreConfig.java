package com.example.search.core;

import java.util.List;

/** 所有計分參數集中在這裡（§6、§7）。第 14 週用測試查詢調整。 */
public final class ScoreConfig {

    private ScoreConfig() {
    }

    // ---- §6.3 位置加權與次數上限 ----
    public static final double TITLE_FACTOR = 3;
    public static final double HEAD_FACTOR = 2;
    /**
     * h1～h3 每個關鍵字最多算幾次。2026-12-06 實測「行銷」：實習職缺總表 careeros.cc 的 h1～h3 有 47 個「實習」，
     * 沒有上限時光這個詞就拿 321 分，把真正和查詢相關的職缺頁擠到第 7 名以後。
     */
    public static final int HEAD_CAP = 5;
    public static final int BODY_CAP = 10;

    // ---- §6.4 年資要求扣分 ----
    // 句型依 2026-12-05 收集的 195 句真實職缺調整（台灣就業通開放資料、Greenhouse/Lever 公開職缺、Cake），
    // 樣本在 src/test/resources/exp-samples.tsv，過程記錄在 docs/exp-regex-tuning.md。
    // 所有 pattern 都套用在 TextNormalizer 正規化後的文字（NFKC、小寫）。
    public static final double EXP_PENALTY = 5;

    private static final String ZH_NUM = "[0-9一二兩三四五六七八九十]+";
    private static final String EN_NUM = "(?:\\d+(?:\\.\\d+)?|one|two|three|four|five|six|seven|eight|nine|ten)";
    /** 3、3+、2-4、2~4、2–4、3-5+、2 to 4 */
    private static final String EN_RANGE = EN_NUM + "\\s*\\+?\\s*(?:(?:-|–|~|to)\\s*" + EN_NUM + "\\s*\\+?\\s*)?";
    /** years、yrs、years’ */
    private static final String EN_YEARS = "(?:years?|yrs?)(?:['’]s?)?";
    /** 子句內不能跨越的分隔符號（不含「、」，因為「系統、網路相關工作經驗」是同一個條件）。 */
    private static final String NOT_DELIM = "[^,，。;；()（）【】\\[\\]]";

    /**
     * 一條年資句型。
     *
     * @param name          名稱（測試與除錯用）
     * @param regex         句型
     * @param clauseContext 非 null 時，命中處所在的子句還必須含有這些詞之一，才算年資要求
     */
    public record ExpRule(String name, String regex, String clauseContext) {
    }

    public static final List<ExpRule> EXP_RULES = List.of(
            // 「N 年以上」：子句要有經驗相關的詞（或「具」），避免「公司成立 10 年以上」
            new ExpRule("zh-年以上", ZH_NUM + "\\s*年以上", "經驗|工作|年資|實務|資歷|從事|擔任|經歷|背景|實績|具"),
            new ExpRule("zh-相關經驗N年", "相關(?:工作)?經驗\\s*" + ZH_NUM + "\\s*年", null),
            // 「需具 N 年…經驗」「具備5年零售經驗」「需具飯店房務一年相關經驗」
            new ExpRule("zh-需具N年經驗", "(?:需|須|具|要求)" + NOT_DELIM + "{0,15}?" + ZH_NUM + "\\s*年"
                    + NOT_DELIM + "{0,15}?經驗", null),
            // "3+ years of experience"、"2~4 years of hands-on experience"、"3+ years cloud infra (aws) experience"
            new ExpRule("en-N-years-experience", "(?<![\\w.])" + EN_RANGE + EN_YEARS
                    + "\\s+(?:of\\s+)?(?:[\\w/&.+()-]+\\s+){0,6}?experiences?\\b", null),
            // 條列項目開頭："7+ years in risk management"、"5 years of android development"
            new ExpRule("en-bullet-N-years", "^\\W*(?:about|over|more than|at least|minimum(?: of)?)?\\s*"
                    + EN_RANGE + EN_YEARS + "\\s+(?:of|in|with|as)\\b", null),
            // 不含 "over"："serving clients for over 10 years" 是公司介紹；條列開頭的 "over 5 years" 由上一條處理
            new ExpRule("en-at-least-N-years", "\\b(?:at least|minimum(?: of)?|more than)\\s+"
                    + EN_NUM + "\\s*\\+?\\s*" + EN_YEARS, null)
    );

    /** 句子裡有這些（regex）就整句不扣分。 */
    public static final List<String> EXP_EXCEPTIONS = List.of(
            "不拘", "不限", "無經驗", "無相關經驗", "免經驗", "no experience",
            // 下限是 0："0 years"、"0–5 years"（前面不能是數字，避免 "10 years"）
            "(?<![\\d.])0\\s*(?:\\+|-|–|~|to)?\\s*(?:\\d+\\s*)?(?:years?|yrs?)",
            // 上限而不是門檻："up to 1 year"、"no more than two years"
            "\\b(?:up to|no more than|not more than|less than|under)\\s+" + EN_NUM + "\\s*" + EN_YEARS
    );

    /** 加分條件：出現在命中處之後、同一個子句內，就不算門檻（「2 年以上經驗者佳」、"2+ years preferred"）。 */
    public static final String EXP_PLUS_MARKER =
            "(?:者)?(?:尤佳|為佳|較佳|更佳|佳)(?=$|[\\s!！*])|優先|加分"
                    + "|\\b(?:is |are )?(?:strongly )?(?:preferred|a plus|an advantage|a bonus|nice to have|desirable)\\b";

    /** 子句分隔符號（決定加分條件與 clauseContext 的範圍）。 */
    public static final String EXP_CLAUSE_DELIMITER = "[,，。;；()（）【】\\[\\]]";

    // ---- §6.6 網域加分 ----
    public static final double BONUS_CAREER_DOMAIN = 20;
    public static final double BONUS_JOB_PLATFORM = 10;
    public static final List<String> CAREER_URL_TOKENS = List.of("intern", "internship", "careers", "recruit");
    /** 求職平台的網域（比對 host 結尾）。CakeResume 已改名 Cake，兩個網域都算。 */
    public static final List<String> JOB_PLATFORM_HOSTS = List.of(
            "104.com.tw", "1111.com.tw", "yourator.co", "cakeresume.com", "cake.me", "linkedin.com");

    // ---- §6.7 treeScore（Stage 2 使用）----
    public static final double CHILD_DECAY = 0.5;

    // ---- §7 建樹（Stage 2 起）----
    /** root 是 depth 0，最多展開到 depth 2。 */
    public static final int MAX_DEPTH = 2;
    /** 每頁最多選幾個子連結。 */
    public static final int MAX_CHILDREN = 5;
    /** Stage 3 整次查詢的時限；超過時只用已經讀到的頁面計分。 */
    public static final long QUERY_DEADLINE_MS = 30_000;
    /** Stage 2（rank-sites）建樹的時限。Stage 2 是離線展示，網址多、沒有快取時會比較久，所以比查詢寬鬆。 */
    public static final long SITE_RANK_DEADLINE_MS = 120_000;
    /**
     * 同一個網站同時最多幾個連線、兩次請求的最短間隔。2026-12-05 實測：同時 2 個連線、不設間隔時，
     * Cake 在約 80 個請求內開始回 403、429；間隔 0.5 秒時約 60 個請求後仍會回 429。被擋時不重試、也不嘗試繞過。
     */
    public static final int MAX_CONCURRENT_PER_HOST = 1;
    public static final long PER_HOST_MIN_INTERVAL_MS = 1000;
    /** 網站回 429（請求太頻繁）後，暫停對它送請求的時間；期間的請求直接視為失敗。 */
    public static final long HOST_COOLDOWN_AFTER_429_MS = 60_000;
    /** root 讀取逾時時重試的次數（只有逾時才重試；403、429 不重試）。整棵樹都靠 root，所以值得多等一次。 */
    public static final int ROOT_RETRY_ON_TIMEOUT = 1;

    // ---- §5.3 網址正規化 ----
    /**
     * 正規化時去掉的查詢參數（另外所有 utm_* 也會去掉）。
     * 追蹤參數：fbclid、gclid、ref；語言版本：locale、lang、hl、hsLang（同一頁的不同語言視為同一頁）。參數名稱不分大小寫。
     * 2026-12-05 實測：Cake 的導覽列連結都帶 ?ref=…、每頁都有 ?locale=ja 等語言版本，不去掉時同一頁會被讀好幾次。
     */
    public static final java.util.Set<String> DROP_QUERY_PARAMS = java.util.Set.of(
            "fbclid", "gclid", "ref", "locale", "lang", "hl", "hslang");

    // ---- §7.1 子連結選擇規則 ----
    /** 連結文字或網址含這些詞的子連結優先。 */
    public static final List<String> SUBLINK_PRIORITY_TOKENS = List.of("實習", "intern", "job", "職缺", "徵才", "career");
    /**
     * 同一個上層路徑（例如 /jobs/）最多先選幾個，其他名額留給不同路徑的連結；不夠 MAX_CHILDREN 個時才依序遞補。
     * 2026-12-05 實測：求職網站的導覽列（/jobs/for-it、/jobs/for-design…）都含 job，不限制時 5 個名額全被導覽列佔走。
     */
    public static final int MAX_CHILDREN_PER_PATH = 2;
    /** 連結文字或網址含這些詞就排除（小寫比對）。 */
    public static final List<String> SUBLINK_EXCLUDE_TOKENS = List.of(
            "login", "log-in", "signin", "sign-in", "signup", "sign-up", "logout", "privacy", "cookie",
            "登入", "註冊", "登出", "隱私");
    /** 這些網站的連結排除（比對 host 結尾）。 */
    public static final List<String> SUBLINK_EXCLUDE_HOSTS = List.of(
            "facebook.com", "instagram.com", "twitter.com", "x.com", "threads.net", "line.me",
            "youtube.com", "youtu.be", "tiktok.com", "pinterest.com");
    /** 網址路徑以這些副檔名結尾就排除（圖片、文件、壓縮檔、影音）。 */
    public static final List<String> SUBLINK_EXCLUDE_EXTENSIONS = List.of(
            ".jpg", ".jpeg", ".png", ".gif", ".svg", ".webp", ".ico", ".pdf", ".zip", ".rar", ".7z",
            ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".odt", ".ods", ".odp", ".mp4", ".mp3", ".mov");

    // ---- §7 讀取網頁 ----
    public static final int FETCH_TIMEOUT_MS = 5000;
    public static final int THREAD_POOL = 16;
    public static final int MAX_BODY_BYTES = 3 * 1024 * 1024;
    public static final long HTML_CACHE_TTL_MS = 24L * 60 * 60 * 1000;
    /**
     * title + h1～h3 + 內文的非空白字元少於這個數，視為內容過少（多半是 JavaScript 動態載入）。
     * 2026-12-05 實測 13 個網址：JavaScript 空殼頁 25～93 字，正常頁面 841 字以上；中文字密度高，短的實習頁也可能只有 150 多字。
     */
    public static final int MIN_CONTENT_CHARS = 150;
    /** 標題含這些字（小寫比對）視為「找不到頁面」，即使 HTTP 狀態是 200。 */
    public static final List<String> SOFT_404_TITLE_TOKENS = List.of(
            "404", "not found", "找不到", "頁面不存在", "網頁不存在", "無法找到");
    /** 標題含這些字視為防爬蟲驗證頁（例如 Cloudflare）。我們不嘗試繞過，直接視為讀取失敗。 */
    public static final List<String> BOT_CHALLENGE_TITLE_TOKENS = List.of(
            "just a moment", "attention required", "access denied", "請稍候");
    public static final String USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    // ---- §4.3、§5 搜尋（Stage 3）----
    /** F1：查詢最多幾個字（去掉前後空白後）。 */
    public static final int QUERY_MAX_LENGTH = 30;
    /**
     * §5.1 Q5 只搜尋這些網域（Tavily include_domains）。
     * 2026-12-17 實測：限定五個求職平台時，回來的多半是 104 課程頁、Cake 文章、LinkedIn 個人頁與對岸文章；
     * 只限 Yourator、Cake 時，「Python 實習生」有 4 筆、「設計 實習生」有 5 筆真正的實習職缺。
     * 104、1111 的職缺本來就會出現在一般查詢裡。
     */
    public static final List<String> PLATFORM_QUERY_HOSTS = List.of("yourator.co", "cake.me");

    /**
     * §6.12 網頁回這些狀態碼代表已下架，算可能已過期。403、429、逾時不算：網站擋程式，職缺可能還在。
     * 2026-12-24：18 組查詢前 10 名讀不到的 57 頁中有 11 頁是 404／410（LinkedIn、Cake、iAgora 已關閉的職缺）。
     */
    public static final List<Integer> GONE_STATUS = List.of(404, 410);

    /**
     * §5.4 直接讀取的實習站：Tavily 沒有索引到職缺頁，但公開列出職缺、程式讀得到的網站。
     * 2026-12-24：「設計」試了 5 種 Tavily 查詢，帶回的多是已下架的職缺；大港青年實習站（高雄市政府青年局）
     * 有開放中的平面設計實習。
     */
    public static final String INTERN_SITE_NAME = "大港青年實習站";
    /** 職缺列表：主題 1 設計、2 行銷管理、3 財會、5 軟體科技（4 餐旅、6 高科技製造、7 新興產業和我們的領域無關）。 */
    public static final List<String> INTERN_SITE_LISTS = List.of(1, 2, 3, 5).stream()
            // 每頁 100 筆時軟體科技列表常超過 FETCH_TIMEOUT_MS；50 筆已涵蓋前三個主題的全部職缺
            .map(n -> "https://youth.kcg.gov.tw/intern/InternshipJobOpportunityList.aspx?n=230&subject=" + n
                    + "&page=1&pagesize=50").toList();
    /** 列表頁裡的一列職缺，以及列裡的職缺連結（title 屬性是職稱）、公司、地區、待遇。 */
    public static final String INTERN_SITE_ROW = "tr:has(a[href*=InternshipJobOpportunity.aspx])";
    public static final String INTERN_SITE_LINK = "a[href*=InternshipJobOpportunity.aspx]";
    public static final String INTERN_SITE_COMPANY = "i";
    public static final List<String> INTERN_SITE_DETAILS = List.of("td[data-title=工作區域]", "td[data-title=工作待遇]");
    /** 每次查詢最多加入幾筆，不讓單一網站佔滿結果。 */
    public static final int INTERN_SITE_MAX_POSTINGS = 5;
    /** 讀列表頁的總時限；和 Tavily 查詢同時進行。 */
    public static final long INTERN_SITE_DEADLINE_MS = 10_000;
    /**
     * 實習站的職缺頁不展開子連結：職缺內容都在同一頁，子連結是站內選單與別家的職缺；而且同一網站每秒只能讀一頁，
     * 5 筆職缺的子頁會佔住執行緒。2026-12-24 空快取搜尋「設計」：展開兩層時只讀到 107 頁（沒有實習站時 310 頁）。
     */
    public static final int INTERN_SITE_MAX_DEPTH = 0;

    /** §5.2：每個查詢向 Tavily 要幾筆結果。 */
    /**
     * 2026-12-23 試過 Q5 要 20 筆：Tavily 回的不是原本 10 筆再多 10 筆，而是另一組結果，原本前 10 筆的好職缺
     * （Cake 社群行銷實習生、SWAG 行政工讀生）不見了；合併時 Q5 也只有前 6～8 筆進得了候選。P@5 0.446 → 0.338，改回 10。
     */
    public static final int TAVILY_MAX_RESULTS = 10;
    /** §5：多個查詢合併、去重後，最多建幾棵樹。 */
    public static final int MAX_CANDIDATES = 30;
    /** §5.2：Tavily 回應快取的有效期（7 天）。過期的快取在 API 無法使用時仍會拿來用（§11）。 */
    public static final long TAVILY_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000;
    /** 呼叫 Tavily 的連線與讀取逾時。include_raw_content 會讓回應變慢，所以比讀網頁寬鬆。 */
    public static final int TAVILY_CONNECT_TIMEOUT_MS = 5000;
    public static final int TAVILY_READ_TIMEOUT_MS = 20_000;

    // ---- §4.4 相關詞與反覆搜尋（Stage 4）----
    /** 從本輪排序前幾名的樹擷取相關詞。 */
    public static final int RELATED_TOP_TREES = 10;
    /** 候選詞至少要出現在幾個不同的網站（df_top，同一棵樹只算一次）。 */
    public static final int RELATED_MIN_DF = 3;
    /** 最多回傳幾個相關詞。 */
    public static final int RELATED_MAX_TERMS = 8;
    /** 中文 n-gram 的長度範圍。 */
    public static final int RELATED_ZH_MIN_LEN = 2;
    public static final int RELATED_ZH_MAX_LEN = 4;
    /** 英文片語最多幾個單字。 */
    public static final int RELATED_EN_MAX_WORDS = 2;
    /** 「自動延伸一輪」取前幾個相關詞，各送一個查詢。 */
    public static final int EXPAND_TERMS = 2;
    /** 最多延伸幾輪（控制 Tavily 用量與等待時間）。 */
    public static final int MAX_ROUNDS = 1;
    /** 延伸那一輪建樹的時限（round 0 已經用掉 QUERY_DEADLINE_MS 的額度）。 */
    public static final long EXPAND_DEADLINE_MS = 20_000;

    /** 中文停用詞：候選詞含有其中任一個就丟掉。多半是一般用語、網站導覽列與職缺通用詞。 */
    public static final List<String> RELATED_ZH_STOPWORDS = List.of(
            "我們", "你們", "您的", "公司", "可以", "相關", "以及", "或是", "提供", "進行", "透過", "需要", "具備",
            "能力", "工作", "經驗", "時間", "地點", "更多", "了解", "歡迎", "資訊", "服務", "所有", "首頁", "登入",
            "註冊", "關於", "聯絡", "隱私", "版權", "條款", "搜尋", "職缺", "查看", "立即", "申請", "應徵", "網站",
            "平台", "平臺", "會員", "熱門", "最新", "分享", "其他", "如何", "什麼", "如果", "沒有", "這個", "一個",
            "目前", "今天", "年月", "小時", "以上", "以下", "我的", "中心", "活動", "最佳", "推薦", "免費", "台灣",
            "臺灣", "職務", "人才", "企業", "求職", "履歷", "薪資", "待遇", "面議", "條件", "內容", "說明",
            "機會", "有限", "股份", "人員", "加入", "成為", "一起", "專區",
            // 2026-12-17：13 組測試查詢的相關詞多半是這些通用動詞、名詞（「參與、協助、使用、團隊、大學、招募」）
            "參與", "協助", "使用", "執行", "操作", "學習", "問題", "合作", "團隊", "大學", "發展", "個人", "一般",
            "投遞", "招募", "徵才", "計畫", "產業", "領域", "資源", "事務", "體驗", "未來", "需求", "介紹", "國際",
            "專業", "類別", "一次", "創新", "不同", "中文", "英文", "代表", "全球", "不只", "快速", "事項", "尋找",
            "價值", "加分", "夥伴", "彈性", "開始", "作業", "畢業", "即日起", "主要", "多元", "部門", "職涯", "環境",
            "基本", "安排", "完成", "具有", "完整", "希望", "特別", "累積", "挑戰", "交流", "參考");

    /**
     * 中文候選詞的第一個或最後一個字是這些虛字、量詞時丟掉：n-gram 切在詞中間（「的工」「個月」「與行銷」）。
     * 2026-12-17「設計」的相關詞有「的工、個人、個月」；國字數字擋掉地址的「三段」。
     */
    public static final String RELATED_ZH_EDGE_CHARS = "的與和及或在是了個一之為於等並也就都而所把被對從其每各二三四五六七八九十第";

    /** 英文停用詞：片語裡任一個單字是停用詞就丟掉。 */
    public static final java.util.Set<String> RELATED_EN_STOPWORDS = java.util.Set.of(
            "a", "an", "the", "and", "or", "for", "with", "of", "to", "in", "on", "at", "by", "from", "as", "is",
            "are", "be", "was", "were", "it", "its", "this", "that", "these", "those", "our", "your", "you", "we",
            "us", "they", "their", "will", "can", "may", "all", "any", "more", "most", "new", "about", "into",
            "not", "no", "yes", "if", "but", "so", "than", "then", "also", "other", "such", "have", "has", "had",
            "do", "does", "get", "how", "what", "who", "when", "where", "why", "which", "out", "up", "over",
            "per", "via", "etc", "home", "search", "login", "log", "sign", "privacy", "policy", "terms", "cookie",
            "cookies", "contact", "view", "see", "apply", "job", "jobs", "work", "company", "team", "help",
            "taiwan", "taipei", "page", "click", "here", "read", "now", "today", "free", "top", "best", "find",
            "min", "max", "full", "time", "year", "years", "month", "months", "day", "days", "ago", "hour", "hours",
            "company's", "companies", "people", "student", "students", "program", "programs",
            // 2026-12-17：測試查詢的相關詞有 university、english、email、using、copyright 這類通用詞
            "university", "english", "email", "using", "across", "support", "reserved", "rights", "service",
            "services", "copyright", "details", "related", "professional", "application", "applications",
            "process", "information", "experience", "opportunities", "opportunity", "please", "talent",
            "candidates", "candidate", "career", "careers", "innovative", "https", "http", "www", "next",
            "date", "close", "customers", "communicate", "recruitment", "structured");

    // ---- §6.8 偏好比對 ----
    /** treeScore 低於這個值的樹，不會因為符合偏好而往前排（prefLevel 最多 0、偏好係數最多 1）。 */
    public static final double PREF_MIN_SCORE = 10;

    // ---- §6.10 排序分數 = treeScore × 查詢相關度係數 × 偏好係數 ----
    /**
     * 查詢相關度係數，index 是 queryLevel（§6.11）：0 = 沒提到、1 = 提到但沒和實習詞同一行、
     * 2 = 只有第一層子頁有職缺行、3 = 點進去的頁面就有職缺行。
     * 1 由 0.3 改為 0.15（2026-12-17）：CareerOS、LinkedIn 這類總表 treeScore 有 230～330，只提到查詢詞時乘 0.3
     * 仍排第 1（行政、聯發科）；0.15 時都不再是第 1，空出的名次由有職缺行的頁面遞補。
     */
    private static final double[] QUERY_FACTOR = {0.1, 0.15, 0.6, 1.0};

    /** root 讀不到、改用 Tavily 標題與摘要判斷時再乘這個係數：內容沒辦法驗證（§6.11）。 */
    public static final double UNVERIFIED_FACTOR = 0.6;

    /** §6.11 職缺行的實習詞：和查詢詞出現在同一行時，算是一筆相關的實習。英文用字邊界，所以 intern、internship 都要列。 */
    public static final List<String> POSTING_WORDS = List.of("實習", "intern", "interns", "internship", "internships");

    /**
     * 職缺行最多幾個字（NFKC 後的字元數）。職缺標題通常很短（「電商與數位行銷實習生」），
     * 心得文的句子很長（「拿到第一份 PM intern offer 之前…」），超過的行不算職缺行（§6.11）。
     */
    public static final int POSTING_LINE_MAX_CHARS = 40;

    /**
     * 算職缺行長度時，半形字（英數字、空白、半形符號；NFKC 後的 ASCII）每個算這麼多字。
     * 2026-12-23：英文職缺標題常超過 40 個字元（「(Taiwan) Campus Recruiting -2027 P&G Internship Program -Sales Intern」
     * 69 個字元），只算「提到」；半形算半字後是 34.5 字。
     */
    public static final double POSTING_LINE_HALF_WIDTH = 0.5;

    /**
     * §6.11 心得文：root 標題有這些詞、又沒有 {@link #RECRUIT_WORDS}，查詢相關度最高只算「提到」。
     * 2026-12-17 快取資料：「PM」前 10 名有 9 筆是面試分享、Medium、Reddit 的標題，例如
     * 「PM Intern 面試經驗分享」「[PM intern]我的跨領域實習」「給 PM 實習生的建議 : r/ProductManagement」。
     * 「?」是 NFKC 後的全形問號：問答文（「可以點搵行政助理實習？」）。
     */
    public static final List<String> ESSAY_WORDS = List.of(
            "心得", "經驗", "分享", "面試", "日常", "心路", "我的", "建議", "值得", "壓力", "攻略", "?",
            "日記", "週記", "周記", "旅程", "之旅", "開箱", "一天", "專訪", "專欄",
            "interview", "experience", "tips", "advice", "r/",
            // 2026-12-24：「台積電 軟體工程」第 1 名是國外網站的「TSMC Internship 2027–2028: Deadlines & How to Apply」
            "how to");

    /**
     * §6.11 文章頁：root 網址的路徑有這些段落（整段相同、不分大小寫），比照心得文最高只算「提到」。
     * 2026-12-17 快取資料：17 組查詢前 10 名有 15 筆文章的標題沒有心得詞，例如 104 college
     * 「/blog/story/…從零到一的 PM 實習成長旅程」、Yourator「/articles/666 專訪 Y 社實習生」（4 組查詢前 4 名）、
     * HENNGE「/blog/ 新手業務開發的實習日記」、Cake「/resources/ 大學生怎麼找實習工作」。
     * 不列 post、posts：Facebook 實習社團與公司的招募公告也用這個路徑。
     */
    public static final List<String> ARTICLE_PATH_SEGMENTS = List.of(
            "blog", "blogs", "article", "articles", "story", "stories", "resources", "column", "columns", "zuowen");

    /**
     * §6.11 文章平台：root 網域是這些（或其子網域）就算文章頁。Medium 讀不到時標題只有「Medium」，標題詞抓不到。
     * 不列 dcard.tw：實習板的貼文多半是職缺（「台北 / 走著瞧 / Data Operation Intern」）。
     */
    public static final List<String> ARTICLE_HOSTS = List.of(
            "medium.com", "vocus.cc", "matters.town", "threads.com", "threads.net");

    /** 標題有這些詞就不算心得文：真的職缺標題也可能有問號或「經驗」（「數據分析實習生招募…你準備好了嗎？」「歡迎無經驗」）。 */
    public static final List<String> RECRUIT_WORDS = List.of(
            "招募", "徵才", "徵選", "開放", "職缺", "無經驗", "不需經驗", "免經驗", "hiring");

    /**
     * §6.11 薪資情報頁：列的是別人回報的薪水，不是職缺，查詢相關度最高只算「提到」。
     * 2026-12-24「裕隆集團」第 1、2 名與「陽明海運」第 1 名是比薪水的「…實習生 薪水情報」。
     */
    public static final List<String> SALARY_PAGE_WORDS = List.of("薪水情報", "薪資情報", "薪資調查", "薪資公開", "比薪水");

    /**
     * §6.11 相似工作推薦頁：root 標題有這些詞時，查詢相關度最高只算「提到」。
     * 104「與「【商務PM】實習生」相似的工作」：標題裡的職缺只是比對基準，頁面列的是別的職缺（資安、AIoT），
     * 而且讀不到、清單每天變（2026-12-17 快取有 5 筆，全部被標題或摘要判成有職缺行）。
     */
    public static final List<String> SIMILAR_JOBS_WORDS = List.of("相似的工作", "相似工作", "相似職缺", "similar jobs");

    /**
     * §6.12 標題裡最大的年份早於今年，可能是過期公告，排序分數再乘這個係數。
     * 2026-12-17 快取資料：「設計＋暑期」第 1 名是 2025 年、第 4 名是 2024 年的台灣設計研究院公告，
     * 同一計畫的 2026 年公告排第 3。
     */
    public static final double EXPIRED_FACTOR = 0.5;

    /**
     * §6.12 頁面內文有這些字就算已過期（Yourator「停止招募」、政大職涯平台「本職缺已停止招募」）。
     * 2026-12-23：18 組查詢前 10 名有 14 筆，有標記的全部是「不適合」。
     */
    public static final List<String> CLOSED_WORDS = List.of("停止招募");

    /**
     * §6.12 截止日：這些詞後面 {@link #DEADLINE_WINDOW_CHARS} 字內的完整日期（有年、月、日）當成截止日。
     * 最晚的截止日早於今天、而且頁面上沒有任何今天以後的完整日期時，算已過期。
     * 2026-12-23：18 組查詢前 10 名有 22 筆（TDRI 2026 暑期 4/15、九典 5/8、凱基 2027 實習校內收件 10/28），
     * 有標記的全部是「不適合」；「設計」前 8 名有 6 筆是這種。
     */
    public static final List<String> DEADLINE_WORDS = List.of("截止", "deadline", "until", "收件", "報名", "apply by",
            "即日起至", "即日起到", "即日起~");
    public static final int DEADLINE_WINDOW_CHARS = 20;
    /** 這些詞也常出現在標題結尾（「歡迎報名！」），後面的日期要在同一行才算。 */
    public static final List<String> DEADLINE_SAME_LINE_WORDS = List.of("報名", "收件");
    /** 日期範圍超過這麼多天時是實習期間，不是收件期間。 */
    public static final int APPLY_PERIOD_MAX_DAYS = 90;
    /** 日期範圍前面這麼多字內有 {@link #APPLY_PERIOD_WORDS} 時（「報名期間：」）一律是收件期間。 */
    public static final int APPLY_LABEL_CHARS = 6;
    /** 系所公告彙整頁：最晚的截止日超過這麼多天才算過期。 */
    public static final int BOARD_MAX_AGE_DAYS = 365;
    /** 沒有截止日、只有公告日的招募公告，超過這麼多天算過期（2022 年的富邦、2025 年的奧美公告）。 */
    public static final int POSTING_MAX_AGE_DAYS = 180;
    /** 「期間」那一行有這些詞時是收件期間，不是實習期間。 */
    public static final List<String> APPLY_PERIOD_WORDS = List.of("報名", "申請", "收件", "招募", "徵才", "應徵", "投遞", "截止");
    /** 日期寫在「截止」前面時，中間最多幾個字（「(一)下午五點截止」）。 */
    public static final int DEADLINE_BEFORE_CHARS = 8;

    /**
     * §6.12 實習結束日（民國年-月-日）早於今天時算已過期。大港青年實習站的職缺頁沒有截止日，但有這個欄位：
     * 2026-12-24「產品設計實習生」仍在列表上，實習結束時間是 115-09-30。
     */
    public static final String INTERN_END_PATTERN = "實習結束時間:?\\s*(\\d{3})-(\\d{1,2})-(\\d{1,2})";

    /**
     * §6.11 付費實習方案（海外實習仲介）：root 網域是這些時，查詢相關度最高只算「提到」。
     * 2026-12-23：internsinasia 是「設計」「設計＋暑期」第 1 名（工程製造方案介紹頁、有 Programs & pricing），
     * goabroad 的 Atlas Internships 在「會計」前 30 名。
     */
    public static final List<String> PAID_PROGRAM_HOSTS = List.of("internsinasia.com", "goabroad.com");

    /**
     * §6.12 可能不在台灣的實習，排序分數再乘這個係數。
     * 2026-12-17 評估資料：13 組查詢的 241 個候選頁有 36 個是對岸、香港、新加坡的頁面（實习僧、超級簡歷、BOSS直聘、
     * 香港政府新聞稿…），「新媒體」第 4、5 名、「設計」第 5 名都是。
     */
    public static final double NON_TAIWAN_FACTOR = 0.3;

    /** §6.12 標題有這些簡體字詞就算非台灣（台灣不會這樣寫）。 */
    public static final List<String> SIMPLIFIED_WORDS = List.of("实习", "职位", "运营", "数据", "简历", "招聘信息");

    /**
     * §6.12 標題有這些地名就算非台灣。後面接「商」的不算：「香港商」「新加坡商」「上海商銀」是在台灣登記的公司。
     */
    public static final List<String> FOREIGN_PLACE_WORDS = List.of(
            "北京", "上海", "深圳", "廣州", "广州", "杭州", "蘇州", "苏州", "南京", "成都", "武漢", "武汉",
            "重慶", "重庆", "天津", "青海", "大連", "大连", "香港", "澳門", "澳门", "新加坡", "中國大陸",
            "Beijing", "Shanghai", "Shenzhen", "Hong Kong", "Singapore",
            // 2026-12-23：「會計」前 10 名有 CIEE「【美國實習】財務會計 Accounting Intern」，「設計」前 5 名有 Cake 菲律賓職缺列表
            "美國", "紐約", "加州", "舊金山", "矽谷", "日本", "東京", "大阪", "韓國", "首爾", "英國", "倫敦",
            "澳洲", "雪梨", "加拿大", "德國", "法國", "菲律賓", "越南", "泰國", "印尼", "馬來西亞",
            "USA", "United States", "New York", "California", "San Francisco", "Silicon Valley", "Tokyo", "Japan",
            "Korea", "Seoul", "London", "Sydney", "Australia", "Canada", "Germany", "Philippines", "Manila",
            "Vietnam", "Thailand", "Indonesia", "Malaysia",
            // 2026-12-24：「台積電 軟體工程」第 1 名是台積電在波蘭徵才的 LinkedIn 職缺
            "波蘭", "荷蘭", "Poland", "Netherlands", "Dresden", "Arizona");

    /**
     * §6.12 地名後面接這些字不算：「美國商會」「英國語文學系」「日文」「書法國際碩士班」（「法國」）。
     */
    public static final String FOREIGN_PLACE_EXCEPT_NEXT = "商語文際";

    /**
     * §6.12 標題有這些詞就算非台灣，就算標題也有台灣地名：「CIEE Taiwan on Instagram:【美國實習】…」
     * 是台灣單位招募去美國的實習。
     */
    public static final List<String> FOREIGN_INTERN_WORDS = List.of(
            "美國實習", "赴美", "海外實習", "國外實習", "日本實習", "赴日", "overseas internship", "intern abroad");

    /** §6.12 網域結尾是這些就算非台灣（host 結尾比對）。 */
    public static final List<String> FOREIGN_HOST_SUFFIXES = List.of(".cn", ".hk", ".sg", ".mo");

    /** §6.12 標題有這些詞時不算非台灣：「Taiwan & Quantum Frontiers」是新加坡學校介紹學生來台灣實習。 */
    public static final List<String> TAIWAN_WORDS = List.of(
            "台灣", "臺灣", "Taiwan", "台北", "臺北", "新北", "桃園", "新竹", "台中", "臺中", "台南", "臺南", "高雄", "在台");

    /**
     * §6.11 學校的實習制度說明頁：root 標題有這些詞、又沒有 {@link #RECRUIT_WORDS}，查詢相關度最高只算「提到」。
     * 2026-12-17 評估資料：「設計」第 1 名是「中國科技大學視覺傳達設計系｜實習專區」（實習制度與成果，沒有可申請的職缺）。
     * 有招募詞的不受影響：「公共電視學生實習辦法（114年下學期2-6月實習生招募）」。
     */
    public static final List<String> SCHOOL_PROGRAM_WORDS = List.of("實習課程", "實習辦法", "實習專區", "實習制度");

    /**
     * §6.11 系所頁：標題有系所名稱（「輔仁大學會計學系」「實習 | 銘傳大學會計系」）。「系統」「系列」不算。
     */
    public static final String DEPARTMENT_PATTERN = "學系|系所|(大學|科大|學院)[^|｜\\-]{0,12}系(?![統列])";

    /**
     * §6.11 系所頁的招募詞：標題沒有 {@link #RECRUIT_WORDS}、內文出現的這些詞少於 {@link #DEPARTMENT_BOARD_MIN_WORDS} 種時，
     * 當成實習制度說明頁，查詢相關度最高只算「提到」。
     * 2026-12-23「會計」前 10 名有東海「會計學系 - 義工及實習」（常見問題頁，0 種）、「實習 | 銘傳大學會計系」
     * （盤點實習、報稅服務隊的介紹，只有導覽列的「徵才」1 種）；同樣標題只有系名的「輔仁大學會計學系」
     * 是徵才／實習訊息版，列了招募中的實習（4 種），不受影響。
     */
    public static final List<String> DEPARTMENT_BOARD_WORDS = List.of("招募", "徵才", "徵選", "誠徵", "職缺", "招聘", "hiring");
    public static final int DEPARTMENT_BOARD_MIN_WORDS = 2;

    /**
     * 標題有這些字的系所頁是系辦轉貼的單則公告（世新「【實習機會】宇航整合行銷有限公司校外實習 – 公共關係暨廣告學系」），
     * 不算系所制度頁。
     */
    public static final List<String> DEPARTMENT_POST_MARKS = List.of("【", "公司", "事務所");

    /**
     * §6.11 技能詞：寫在職缺的條件欄，很少和「實習」寫在同一行（「【學生實習】資訊處AI助理工程師-實習生」的條件寫
     * 「熟悉 Python」）。查詢是這些詞時，頁面有實習職缺行、而且內文有這個詞，就算有職缺行。
     * 2026-12-17：Yourator 上中租、倍倫科技的 Python 實習職缺因為不同行，只算「提到」，排第 12、16 名。
     */
    public static final List<String> SKILL_TERMS = List.of("python", "java", "sql", "excel");

    /** §6.12 重複轉貼：去掉網站名稱後的標題至少幾個字才比較（「Instagram」「實習資訊」這種短標題，不同網頁也會一樣）。 */
    public static final int DUPLICATE_MIN_TITLE_CHARS = 10;

    /** §6.12 標題相同、而且 root 內文的字元 bigram Jaccard 相似度至少這麼多，才算同一則公告。 */
    public static final double DUPLICATE_BODY_SIMILARITY = 0.5;

    // ---- §4.3 讀懂輸入 ----
    /** 輸入裡只表示「要找實習」的詞，去掉後才是領域或名稱。長的在前面。 */
    public static final List<String> INPUT_INTENT_WORDS = List.of(
            "實習機會", "實習職缺", "實習計畫", "工作機會", "實習生", "工讀生", "實習", "工讀", "職缺", "徵才", "招募",
            "internships", "internship", "interns", "intern", "jobs", "job", "hiring");
    /** 「實習」前面是這些詞時不拆：「校外實習」去掉實習後不是領域。 */
    public static final List<String> INPUT_KEEP_BEFORE_INTENT = List.of(
            "校外", "海外", "國外", "寒假", "短期", "長期", "帶薪", "有薪", "線上", "企業", "政府", "大學生", "無經驗", "全職", "兼職");
    /** 輸入裡的期別詞 → 期別偏好。 */
    public static final java.util.Map<String, List<String>> INPUT_PERIOD_WORDS = java.util.Map.of(
            "暑期", List.of("暑期", "暑假", "暑期實習", "暑假實習", "暑期實習生", "summer"),
            "學期", List.of("學期", "學期間", "學期實習", "學年實習"));

    // ---- §6.13 名稱查詢（公司、機構、實驗室）----
    /**
     * 官方網站與官方徵才頁的加分。徵才頁的「實習」次數少，樹分數常只有 0～30，沒有加分時排不過轉貼的公告。
     * 2026-12-24 用 12 個名稱測試 0／20／40／60／80／120：官方頁進前 3 名的有 3／8／9／10／10／10 個，取最小的 60。
     */
    public static final double NAME_OFFICIAL_BONUS = 60;
    /** 標題有名稱的頁面（別人刊登的徵才頁、介紹頁）的加分。 */
    public static final double NAME_TITLE_BONUS = 20;
    /** 徵才頁、標題有名稱的頁面，查詢相關度係數最低是這麼多（沒有實習職缺行時也不會被壓到 0.15）。 */
    public static final double NAME_JOBS_MIN_FACTOR = 0.6;
    public static final double NAME_TITLE_MIN_FACTOR = 0.3;
    /** 完全沒提到這個單位的頁面。領域查詢是 0.1；名稱查詢用 0.1 時，不相關但「實習」很多的文章仍排在前 5 名。 */
    public static final double NAME_ABSENT_FACTOR = 0.01;

    /**
     * 名稱只出現在內文、標題和網域都看不出是這個單位的頁面，係數最高是這麼多：職缺總表、新聞標籤頁只列出公司一次，也會有實習職缺行。
     * 2026-12-24「資誠」第 1 名是 41 家公司的職缺總表，「全聯」第 1 名是自由時報的「實習生」標籤頁。
     * 和 {@link #QUERY_FACTOR} 的「只是提到」相同；0.3 時標籤頁仍在全聯的前 5 名。
     */
    public static final double NAME_NOT_IN_TITLE_MAX_FACTOR = 0.15;

    public static double nameBonus(Tree.NamePage p) {
        if (p == Tree.NamePage.OFFICIAL) return NAME_OFFICIAL_BONUS;
        return p == Tree.NamePage.JOBS || p == Tree.NamePage.TITLE ? NAME_TITLE_BONUS : 0;
    }

    /**
     * 公司加領域（「永豐金控 行銷」）時，公司的頁面沒提到該領域再乘這個係數。
     */
    public static final double NAME_WITHOUT_FIELD_FACTOR = 0.6;

    /**
     * @param queryLevel 所有詞的最低等級（§6.11）
     * @param nameLevel  名稱自己的等級
     * @param fieldLevel 其他詞的最低等級；只有名稱時是 {@link Tree#NO_FIELD}
     * @param onlyListed 名稱只出現在內文，標題和網域都沒有
     */
    public static double nameFactor(Tree.NamePage p, int queryLevel, int nameLevel, int fieldLevel, boolean onlyListed) {
        // 名稱和領域只對上一邊的頁面，和領域查詢的「沒提到」一樣是 0.1；兩邊都沒有才壓到最低
        boolean absent = nameLevel == 0 && fieldLevel <= 0;
        double f = absent ? NAME_ABSENT_FACTOR : queryFactor(queryLevel);
        double field = p != Tree.NamePage.NONE && fieldLevel == 0 ? NAME_WITHOUT_FIELD_FACTOR : 1;
        return field * switch (p) {
            case OFFICIAL -> 1;
            case JOBS -> Math.max(f, NAME_JOBS_MIN_FACTOR);
            case TITLE -> Math.max(f, NAME_TITLE_MIN_FACTOR);
            case NONE -> onlyListed ? Math.min(f, NAME_NOT_IN_TITLE_MAX_FACTOR) : f;
        };
    }

    /** 官網、實驗室的查詢只取前幾筆，不擠掉實習查詢的結果。 */
    public static final int NAME_QUERY_RESULTS = 5;
    /** 英文名稱至少幾個字才和網域比對。 */
    public static final int NAME_HOST_MIN_CHARS = 3;
    /** 內文至少這麼多韓文字就當成韓國的同名單位（soslab.co）。 */
    public static final int NAME_FOREIGN_MIN_CHARS = 20;
    /** 官方頁的標題是「名稱＋徵才詞」（永豐金控人才招募），比名稱最多長幾個字；新聞標題更長。 */
    public static final int NAME_TITLE_EXTRA_CHARS = 8;
    /** 輸入結尾是這些時當成實驗室，去掉後才是名稱。長的在前面。 */
    public static final List<String> NAME_LAB_SUFFIXES = List.of(
            "老師的實驗室", "老師實驗室", "教授實驗室", "實驗室", "研究室", "老師", "教授", "lab");
    /** 名稱加領域（「中租控股 行銷」）時，用結尾判斷哪個詞是公司或機構。 */
    public static final List<String> NAME_ORGANISATION_SUFFIXES = List.of("公司", "集團", "金控", "控股", "銀行", "證券", "人壽",
            "科技", "電子", "電腦", "電信", "半導體", "生技", "製藥", "航空", "飯店", "百貨", "博物院", "博物館", "美術館",
            "基金會", "協會", "研究院", "研究所", "大學", "醫院");
    /** 徵才頁的標題詞。 */
    public static final List<String> NAME_JOB_WORDS = List.of("徵才", "招募", "職缺", "工作機會", "加入我們", "人才", "誠徵",
            "career", "careers", "jobs", "hiring", "join us", "recruitment", "實習", "intern", "internship");
    /** 同一單位的其他寫法：把結尾換掉（永豐金控 → 永豐銀行）。長的在前面。 */
    public static final java.util.Map<String, List<String>> NAME_SUFFIX_VARIANTS = orderedMap(
            "股份有限公司", List.of(""), "有限公司", List.of(""), "公司", List.of(""),
            "金融控股", List.of("金控", "金", "銀行", "銀", "商業銀行", "證券", "金證券", "人壽", "人才"),
            "金控", List.of("金融控股", "金", "銀行", "銀", "商業銀行", "證券", "金證券", "人壽", "人才"),
            "銀行", List.of("商業銀行", "金控", "銀"),
            "集團", List.of(""));
    /** 簡稱 → 全名；輸入全名時也會比對簡稱。 */
    public static final java.util.Map<String, String> NAME_ABBREVIATIONS = java.util.Map.of(
            "中研院", "中央研究院", "資訊所", "資訊科學研究所", "工研院", "工業技術研究院",
            "資策會", "資訊工業策進會", "國衛院", "國家衛生研究院", "國研院", "國家實驗研究院",
            "國網中心", "國家高速網路與計算中心", "中科院", "國家中山科學研究院",
            "氣象署", "氣象局");   // 2023 年改制前的名稱
    /** 中文名稱開頭 → 官網網域的一段（中文名稱看不出英文網域時）；沒列的公司靠標題判斷。 */
    public static final java.util.Map<String, List<String>> NAME_HOSTS = orderedMap(
            "永豐", List.of("sinopac"), "玉山", List.of("esunbank", "esunfhc"), "國泰", List.of("cathayholdings", "cathaybk", "cathaylife"),
            "富邦", List.of("fubon"), "中信", List.of("ctbcbank", "ctbcholding"), "台新", List.of("taishinbank", "taishinholdings"),
            "工研院", List.of("itri"), "資策會", List.of("iii"), "中研院", List.of("sinica"), "誠品", List.of("eslite", "eslitecorp"),
            "中華電信", List.of("cht"), "台達電", List.of("deltaww"),
            "兆豐", List.of("megabank", "megaholdings"), "元大", List.of("yuanta"), "凱基", List.of("kgi", "kgibank"),
            "資誠", List.of("pwc"), "勤業眾信", List.of("deloitte"), "安侯建業", List.of("kpmg"),
            "鴻海", List.of("foxconn", "honhai"), "廣達", List.of("quantatw"), "緯創", List.of("wistron"), "宏碁", List.of("acer"),
            "華碩", List.of("asus"), "聯發科", List.of("mediatek"), "聯電", List.of("umc"), "日月光", List.of("aseglobal"),
            "友達", List.of("auo"), "群創", List.of("innolux"), "台灣大哥大", List.of("taiwanmobile"), "遠傳", List.of("fetnet"),
            "統一企業", List.of("uni-president"), "全聯", List.of("pxmart"), "蝦皮", List.of("shopee"), "奧美", List.of("ogilvy"),
            "長榮航空", List.of("evaair"), "中華航空", List.of("china-airlines"), "雄獅", List.of("liontravel"),
            "國衛院", List.of("nhri"), "國研院", List.of("niar"), "國網中心", List.of("nchc"), "中央氣象署", List.of("cwa"));
    /**
     * 官網的新聞區不算官方徵才頁。2026-12-24「趨勢科技」：2019、2021 年的徵才新聞稿拿到官網加分，排在 2026 年的實習公告前面。
     */
    public static final List<String> NAME_NEWS_PATHS = List.of("news", "newsroom", "press", "press-release", "press-releases", "media");
    /** 網站名稱是「名稱＋這些詞」時是該單位的徵才網站。 */
    public static final List<String> NAME_SITE_SUFFIX_WORDS = List.of("人力資源", "人才", "招募", "徵才", "官網", "全球資訊網");
    /** 官網網址有這些段落時是徵才頁（careers.fubon.com、/hr/intern…）；標題有徵才詞也算。 */
    public static final List<String> NAME_JOB_URL_WORDS = List.of(
            "career", "careers", "job", "jobs", "hr", "ehr", "recruit", "recruitment", "campus_recruitment", "intern", "interns",
            "internship", "internships", "joinus", "join-us", "join_us", "hiring", "human-resources");
    /** 平台公司自己的介紹、徵才子網域。 */
    public static final List<String> NAME_COMPANY_SUBDOMAINS = List.of("about", "career", "careers", "jobs", "hr", "recruit");
    /** 求職平台、社群、新聞、百科：不會是官方網站。 */
    public static final List<String> NAME_THIRD_PARTY_HOSTS = List.of(
            "104.com.tw", "1111.com.tw", "518.com.tw", "yourator.co", "cakeresume.com", "cake.me", "linkedin.com",
            "chickpt.com.tw", "yes123.com.tw", "indeed.com", "glassdoor.com", "facebook.com", "instagram.com",
            "threads.com", "threads.net", "youtube.com", "ptt.cc", "dcard.tw", "wikipedia.org", "udn.com", "ctee.com.tw",
            "yahoo.com", "cna.com.tw", "ltn.com.tw", "chinatimes.com", "newtalk.tw", "moneydj.com", "tavily.com",
            "salary.tw", "businessweekly.com.tw", "medium.com",
            "careeros.cc", "jobera.com", "internships.com");

    public static double queryFactor(int queryLevel) {
        return QUERY_FACTOR[Math.max(0, Math.min(queryLevel, QUERY_FACTOR.length - 1))];
    }

    /** 偏好係數：每個維度（地區、期別）各自相乘；未標示或選「不限」是 ×1（§6.8）。 */
    public static final double PREF_MATCH_FACTOR = 1.2;
    public static final double PREF_CONFLICT_FACTOR = 0.6;

    /**
     * 地區字典：地區名稱 → 同義詞（字面比對，不分大小寫；英文用字邊界）。比對時所有地區的同義詞一起長詞優先，
     * 所以「新北市」不會被當成「北市」、"New Taipei" 不會被當成 "Taipei"。
     */
    public static final java.util.Map<String, List<String>> REGION_SYNONYMS = orderedMap(
            "台北", List.of("台北", "臺北", "台北市", "臺北市", "Taipei", "Taipei City", "內湖", "南港", "信義區"),
            "新北", List.of("新北", "新北市", "New Taipei", "New Taipei City", "板橋", "新店", "三重", "中和", "林口"),
            "桃園", List.of("桃園", "桃園市", "中壢", "青埔", "Taoyuan"),
            "新竹", List.of("新竹", "新竹市", "新竹縣", "竹北", "竹科", "Hsinchu"),
            "台中", List.of("台中", "臺中", "台中市", "臺中市", "Taichung"),
            "台南", List.of("台南", "臺南", "台南市", "臺南市", "南科", "Tainan"),
            "高雄", List.of("高雄", "高雄市", "Kaohsiung"),
            "基隆", List.of("基隆", "基隆市", "Keelung"),
            "宜蘭", List.of("宜蘭", "宜蘭縣", "羅東", "Yilan"),
            "苗栗", List.of("苗栗", "苗栗縣", "竹南", "頭份", "Miaoli"),
            "彰化", List.of("彰化", "彰化縣", "員林", "Changhua"),
            "南投", List.of("南投", "南投縣", "埔里", "Nantou"),
            "雲林", List.of("雲林", "雲林縣", "斗六", "Yunlin"),
            "嘉義", List.of("嘉義", "嘉義市", "嘉義縣", "Chiayi"),
            "屏東", List.of("屏東", "屏東縣", "Pingtung"),
            "花蓮", List.of("花蓮", "花蓮縣", "Hualien"),
            "台東", List.of("台東", "臺東", "台東縣", "臺東縣", "Taitung"),
            "澎湖", List.of("澎湖", "澎湖縣", "馬公", "Penghu"),
            "金門", List.of("金門", "金門縣", "Kinmen"),
            "連江", List.of("連江", "連江縣", "馬祖", "南竿", "北竿", "Matsu"),
            "遠端", List.of("遠端", "遠距", "居家辦公", "remote", "WFH", "work from home"));

    /**
     * 區域 → 縣市（依國發會的北、中、南、東部分區；澎湖、金門、連江另列離島）。鍵是 Region 的 label。
     * 選整個區域時，區域內任何縣市都算符合；選單一縣市時，同區域的其他縣市算「鄰近」（不加分也不扣分，§6.8）。
     */
    public static final java.util.Map<String, List<String>> REGION_GROUPS = orderedMap(
            "北部", List.of("基隆", "台北", "新北", "桃園", "新竹", "宜蘭"),
            "中部", List.of("苗栗", "台中", "彰化", "南投", "雲林"),
            "南部", List.of("嘉義", "台南", "高雄", "屏東"),
            "東部", List.of("花蓮", "台東"),
            "離島", List.of("澎湖", "金門", "連江"));

    /** 選整個區域時，地區查詢（Q4，§5.1）用的主要城市：職缺頁很少寫「中部」，用城市名比較找得到。 */
    public static final java.util.Map<String, String> REGION_QUERY_CITY = orderedMap(
            "北部", "台北", "中部", "台中", "南部", "高雄", "東部", "花蓮", "離島", "澎湖");

    /** 期別字典：期別名稱 → 同義詞（regex，套用在正規化後的文字上；英文用字邊界）。 */
    public static final java.util.Map<String, List<String>> PERIOD_SYNONYMS = orderedMap(
            "暑期", List.of("暑期", "暑假", "夏季", "7月", "8月", "summer"),
            "學期", List.of("學期實習", "學期間", "學年實習", "每週.{0,3}[一二三四1-4]天", "上學期", "下學期",
                    "semester", "part-time during the semester"));

    /** 判斷頁面語言：漢字數 × 這個倍數 ≥ 英文字母數時視為中文（一個漢字約等於一個英文單字的資訊量）。 */
    public static final int LANG_HAN_TO_LATIN_RATIO = 5;

    private static <V> java.util.Map<String, V> orderedMap(Object... kv) {
        java.util.LinkedHashMap<String, V> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            @SuppressWarnings("unchecked") V v = (V) kv[i + 1];
            m.put((String) kv[i], v);
        }
        return java.util.Collections.unmodifiableMap(m);
    }

    // ---- §6.2 關鍵字表 ----
    public static final String GROUP_CORE = "核心詞";
    public static final String GROUP_CONDITION = "條件詞";
    public static final String GROUP_INFO = "資訊詞";
    public static final String GROUP_NOISE = "干擾詞";

    public static final List<Keyword> KEYWORDS = List.of(
            // 核心詞 w=3
            new Keyword("實習", 3, GROUP_CORE),
            new Keyword("實習生", 3, GROUP_CORE),
            new Keyword("暑期實習", 3, GROUP_CORE),
            new Keyword("學期實習", 3, GROUP_CORE),
            new Keyword("在學生", 3, GROUP_CORE),
            new Keyword("intern", 3, GROUP_CORE),
            new Keyword("internship", 3, GROUP_CORE),
            new Keyword("summer internship", 3, GROUP_CORE),
            new Keyword("student", 3, GROUP_CORE),
            // 條件詞 w=3
            new Keyword("無經驗可", 3, GROUP_CONDITION),
            new Keyword("不限科系", 3, GROUP_CONDITION),
            new Keyword("不拘經驗", 3, GROUP_CONDITION),
            new Keyword("歡迎新手", 3, GROUP_CONDITION),
            new Keyword("no experience required", 3, GROUP_CONDITION),
            new Keyword("entry level", 3, GROUP_CONDITION),
            new Keyword("all majors", 3, GROUP_CONDITION),
            new Keyword("fresh graduates welcome", 3, GROUP_CONDITION),
            // 資訊詞 w=2
            new Keyword("實習津貼", 2, GROUP_INFO),
            new Keyword("時薪", 2, GROUP_INFO),
            new Keyword("實習期間", 2, GROUP_INFO),
            new Keyword("工作內容", 2, GROUP_INFO),
            new Keyword("應徵方式", 2, GROUP_INFO),
            new Keyword("stipend", 2, GROUP_INFO),
            new Keyword("hourly", 2, GROUP_INFO),
            new Keyword("duration", 2, GROUP_INFO),
            new Keyword("responsibilities", 2, GROUP_INFO),
            new Keyword("how to apply", 2, GROUP_INFO),
            // 干擾詞 w=-2
            new Keyword("心得", -2, GROUP_NOISE),
            new Keyword("課程", -2, GROUP_NOISE),
            new Keyword("補習", -2, GROUP_NOISE),
            new Keyword("教學", -2, GROUP_NOISE),
            new Keyword("懶人包", -2, GROUP_NOISE),
            new Keyword("review", -2, GROUP_NOISE),
            new Keyword("course", -2, GROUP_NOISE),
            new Keyword("tutorial", -2, GROUP_NOISE),
            new Keyword("bootcamp", -2, GROUP_NOISE)
    );
}
