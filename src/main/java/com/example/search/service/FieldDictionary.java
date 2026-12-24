package com.example.search.service;

import com.example.search.core.LanguageDetector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * §5.1 常見領域與公司名稱的中英對照，用來產生另一種語言的查詢。
 * 程式語言、工具類（Python、Excel…）中文頁面也直接寫英文，所以中文那一側也是英文。
 * 多個詞的輸入（「nvidia 行銷」）整串查不到時，逐詞翻譯。
 */
public final class FieldDictionary {

    /** 中文 → 英文（英文一律小寫）。 */
    private static final Map<String, String> ZH_TO_EN = new LinkedHashMap<>();
    private static final Map<String, String> EN_TO_ZH = new LinkedHashMap<>();
    private static final Set<String> COMPANIES = new HashSet<>();

    static {
        String[][] pairs = {
                {"行銷", "marketing"}, {"數位行銷", "digital marketing"}, {"社群行銷", "social media marketing"},
                {"新媒體", "new media"}, {"公關", "public relations"}, {"品牌", "branding"},
                {"業務", "sales"}, {"財務", "finance"}, {"會計", "accounting"}, {"金融", "banking"},
                {"投資", "investment"}, {"資料分析", "data analysis"}, {"數據分析", "data analytics"},
                {"資料科學", "data science"}, {"人工智慧", "artificial intelligence"}, {"機器學習", "machine learning"},
                {"軟體工程", "software engineering"}, {"軟體開發", "software development"}, {"前端", "frontend"},
                {"後端", "backend"}, {"資訊安全", "cybersecurity"}, {"資訊工程", "computer science"},
                {"設計", "design"}, {"平面設計", "graphic design"}, {"使用者體驗", "ux design"},
                {"產品經理", "product manager"}, {"專案管理", "project management"}, {"行政", "administration"},
                {"人資", "human resources"}, {"法務", "legal"}, {"顧問", "consulting"}, {"研究", "research"},
                {"電機", "electrical engineering"}, {"機械", "mechanical engineering"}, {"半導體", "semiconductor"},
                {"生技", "biotechnology"}, {"供應鏈", "supply chain"}, {"物流", "logistics"},
                {"客服", "customer service"}, {"翻譯", "translation"}, {"編輯", "editorial"},
                {"影音", "video production"}, {"教育", "education"},
                // 中文頁面也寫英文的技能
                {"Python", "python"}, {"Java", "java"}, {"SQL", "sql"}, {"Excel", "excel"}, {"PM", "pm"},
                {"UI/UX", "ui/ux"},
        };
        // 公司名稱（使用者會輸入「輝達」或「NVIDIA」，兩種都要能比對）
        String[][] companies = {
                {"輝達", "nvidia"}, {"台積電", "tsmc"}, {"聯發科", "mediatek"}, {"鴻海", "foxconn"},
                {"華碩", "asus"}, {"宏碁", "acer"}, {"廣達", "quanta"}, {"仁寶", "compal"}, {"緯創", "wistron"},
                {"和碩", "pegatron"}, {"聯電", "umc"}, {"日月光", "ase"}, {"美光", "micron"}, {"英特爾", "intel"},
                {"高通", "qualcomm"}, {"微軟", "microsoft"}, {"台達電", "delta electronics"},
                {"中華電信", "chunghwa telecom"}, {"趨勢科技", "trend micro"}, {"蝦皮", "shopee"},
        };
        for (String[][] list : List.of(pairs, companies)) {
            for (String[] p : list) {
                ZH_TO_EN.put(p[0], p[1]);
                EN_TO_ZH.putIfAbsent(p[1], p[0]);
            }
        }
        for (String[] p : companies) {
            COMPANIES.add(p[0].toLowerCase(Locale.ROOT));
            COMPANIES.add(p[1]);
        }
        COMPANIES.add("台積");
        COMPANIES.add("臺積電");
        // 常見英文同義寫法
        EN_TO_ZH.put("data analyst", "資料分析");
        EN_TO_ZH.put("ux", "使用者體驗");
        EN_TO_ZH.put("hr", "人資");
        EN_TO_ZH.put("swe", "軟體工程");
        ZH_TO_EN.put("台積", "tsmc");
        ZH_TO_EN.put("臺積電", "tsmc");
    }

    /**
     * §6.11 判斷查詢相關度用的比對詞，取代上面的單一翻譯（不影響送給 Tavily 的查詢）。
     * 2026-12-06 用 10 組測試查詢發現：
     * 「行政」的 administration 會比對到 Tourism Administration 等機關名稱；
     * 「PM」只有 pm，比對不到 Product Management Intern；「資料分析」比對不到「數據分析實習生」。
     * 2026-12-17：「軟體工程」比對不到 Software Engineer Intern；人資、會計、業務、法務補同義詞。
     */
    private static final Map<String, List<String>> RELEVANCE_TERMS = Map.of(
            "行政", List.of("administrative", "admin"),
            "pm", List.of("產品經理", "專案管理", "product management", "product manager",
                    "project management", "project manager"),
            "資料分析", List.of("數據分析", "data analysis", "data analytics", "data analyst"),
            // 2026-12-17「台積電 軟體工程」：職缺寫 Software Engineer，比對不到 software engineering
            "軟體工程", List.of("software engineering", "software engineer", "軟體開發", "software development"),
            "software engineering", List.of("軟體工程", "software engineer", "軟體開發", "software development"),
            // 2026-12-17 實測人資、會計、業務、法務：「People Team Intern 人力資源實習生」「Trainee Lawyer Intern」
            // 「審計服務實習生」只提到同義詞，被算成沒提到或只是提到
            "人資", List.of("人力資源", "hr", "human resources"),
            "會計", List.of("accounting", "審計", "audit"),
            "業務", List.of("sales", "business development"),
            "法務", List.of("legal", "法律", "lawyer", "律師", "法遵"));

    /** 硬體、晶片、程式的「設計」（{@link #EXCLUDED_TERMS}）。 */
    private static final List<String> NON_VISUAL_DESIGN = List.of(
            "ic設計", "ic 設計", "晶片設計", "電路設計", "機構設計", "系統設計", "程式設計", "軟體設計",
            "system design", "ic design", "chip design", "circuit design", "physical design", "hardware design",
            "design verification", "analog design", "mixed signal design", "software design");

    /**
     * §6.11 排除詞：包含查詢詞、但意思不同的長詞，長詞優先比對掉後不算查詢詞。
     * 2026-12-17 快取資料：「行政」第 6 名是「【111年實習】行政院環境保護署」，標題的職缺行來自機關名稱。
     * 2026-12-24：「設計」第 1 名是 NVIDIA「System Design Intern」（伺服器硬體，要求電機／資工系）；
     * 硬體、晶片、程式的設計不是「設計」領域。查「IC 設計」本身不受影響（排除詞只看輸入的詞）。
     */
    private static final Map<String, List<String>> EXCLUDED_TERMS = Map.of(
            "行政", List.of("行政院", "行政區", "行政法人"),
            "設計", NON_VISUAL_DESIGN,
            "design", NON_VISUAL_DESIGN);

    /** 字典沒有翻譯、但看得出是領域的詞，不當成公司名稱。 */
    private static final List<String> EXTRA_FIELDS = List.of(
            "實習", "工讀", "intern", "護理", "攝影", "餐飲", "旅遊", "觀光", "傳播", "新聞", "記者", "社工", "心理",
            "法律", "會展", "活動", "企劃", "美編", "插畫", "動畫", "遊戲", "剪輯", "採購", "品管", "建築", "室內",
            "土木", "化工", "化學", "生物", "藥學", "醫學", "統計", "數學", "經濟", "國貿", "外貿", "英文", "日文",
            "韓文", "教學", "工程", "程式", "網頁", "網路", "資安", "資訊", "電商", "零售", "門市", "金工",
            "engineer", "developer", "design", "marketing", "analyst", "react", "c++", "c#", "javascript", "typescript",
            "golang", "rust", "go", "kotlin", "swift", "php", "ruby", "c", "r", "matlab", "vue", "angular", "node.js",
            "docker", "android", "ios", "autocad", "solidworks", "illustrator", "premiere", "tableau", "ui", "qa", "linux", "aws", "figma", "photoshop", "ai", "seo", "data");
    /** 結尾是這些的是職務或領域（「護理師」「英文教學」「網頁設計」），不是公司名稱。 */
    private static final List<String> FIELD_SUFFIXES = List.of("師", "員", "助理", "設計", "工程", "企劃", "行銷", "教學",
            "分析", "管理", "實習", "實習生", "工讀", "工讀生");

    private FieldDictionary() {
    }

    /** 查詢詞的排除詞；沒有時是空清單。 */
    public static List<String> excludedTerms(String word) {
        return EXCLUDED_TERMS.getOrDefault(word.strip().toLowerCase(Locale.ROOT), List.of());
    }

    /** 查詢相關度的比對詞（不含輸入本身）；沒有特別列出時是 empty，改用 toEnglish／toChinese 的翻譯。 */
    public static Optional<List<String>> relevanceTerms(String query) {
        return Optional.ofNullable(RELEVANCE_TERMS.get(query.strip().toLowerCase(Locale.ROOT)));
    }

    /**
     * 中文輸入 → 英文；查不到時是 empty。整串查不到時逐詞翻譯：
     * 中文的詞都要查得到，英文的詞照原樣（「nvidia 行銷」→ nvidia marketing）。
     */
    public static Optional<String> toEnglish(String zh) {
        Optional<String> whole = lookupEnglish(zh);
        if (whole.isPresent()) return whole;
        List<String> out = new ArrayList<>();
        for (String w : words(zh)) {
            if (!LanguageDetector.containsHan(w)) {
                out.add(w);
                continue;
            }
            Optional<String> t = lookupEnglish(w);
            if (t.isEmpty()) return Optional.empty();
            out.add(t.get());
        }
        return out.size() > 1 ? Optional.of(String.join(" ", out)) : Optional.empty();
    }

    /**
     * 英文輸入（不分大小寫）→ 中文；查不到時是 empty。整串查不到時逐詞翻譯，查不到的詞照原樣，
     * 但至少要翻到一個（「nvidia marketing」→ 輝達 行銷、「google marketing」→ google 行銷）。
     */
    public static Optional<String> toChinese(String en) {
        Optional<String> whole = lookupChinese(en);
        if (whole.isPresent()) return whole;
        List<String> out = new ArrayList<>();
        boolean any = false;
        for (String w : words(en)) {
            Optional<String> t = lookupChinese(w);
            any |= t.isPresent();
            out.add(t.orElse(w));
        }
        return any && out.size() > 1 ? Optional.of(String.join(" ", out)) : Optional.empty();
    }

    public static boolean isCompany(String word) {
        return COMPANIES.contains(word.strip().toLowerCase(Locale.ROOT));
    }

    /** 字典裡的領域或技能（不含公司）。 */
    public static boolean isField(String word) {
        String w = word.strip();
        String lower = w.toLowerCase(Locale.ROOT);
        if (isCompany(w)) return false;
        return ZH_TO_EN.keySet().stream().anyMatch(k -> k.equalsIgnoreCase(w)) || EN_TO_ZH.containsKey(lower)
                || RELEVANCE_TERMS.containsKey(lower) || EXTRA_FIELDS.contains(lower)
                || FIELD_SUFFIXES.stream().anyMatch(x -> lower.length() > x.length() && lower.endsWith(x));
    }

    /** 整串查字典（中文 → 英文），不逐詞翻譯。 */
    public static Optional<String> lookupEnglish(String zh) {
        return Optional.ofNullable(ZH_TO_EN.get(zh.strip()));
    }

    /** 整串查字典（英文 → 中文，不分大小寫），不逐詞翻譯。 */
    public static Optional<String> lookupChinese(String en) {
        return Optional.ofNullable(EN_TO_ZH.get(en.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")));
    }

    private static String[] words(String q) {
        return q.strip().split("\\s+");
    }

    public static int size() {
        return ZH_TO_EN.size();
    }
}
