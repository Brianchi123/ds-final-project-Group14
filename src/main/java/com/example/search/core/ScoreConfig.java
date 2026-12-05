package com.example.search.core;

import java.util.List;

/** 所有計分參數集中在這裡（§6、§7）。第 14 週用測試查詢調整。 */
public final class ScoreConfig {

    private ScoreConfig() {
    }

    // ---- §6.3 位置加權與次數上限 ----
    public static final double TITLE_FACTOR = 3;
    public static final double HEAD_FACTOR = 2;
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
