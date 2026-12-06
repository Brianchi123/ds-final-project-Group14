package com.example.search.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * §5.1 常見領域的中英對照（約 40 組），用來產生另一種語言的查詢。
 * 程式語言、工具類（Python、Excel…）中文頁面也直接寫英文，所以中文那一側也是英文。
 * 最終內容在第 14 週用測試查詢確認（spec §16）。
 */
public final class FieldDictionary {

    /** 中文 → 英文（英文一律小寫）。 */
    private static final Map<String, String> ZH_TO_EN = new LinkedHashMap<>();
    private static final Map<String, String> EN_TO_ZH = new LinkedHashMap<>();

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
        for (String[] p : pairs) {
            ZH_TO_EN.put(p[0], p[1]);
            EN_TO_ZH.putIfAbsent(p[1], p[0]);
        }
        // 常見英文同義寫法
        EN_TO_ZH.put("data analyst", "資料分析");
        EN_TO_ZH.put("ux", "使用者體驗");
        EN_TO_ZH.put("hr", "人資");
        EN_TO_ZH.put("swe", "軟體工程");
    }

    /**
     * §6.11 判斷查詢相關度用的比對詞，取代上面的單一翻譯（不影響送給 Tavily 的查詢）。
     * 2026-12-06 用 10 組測試查詢發現：
     * 「行政」的 administration 會比對到 Tourism Administration 等機關名稱；
     * 「PM」只有 pm，比對不到 Product Management Intern；「資料分析」比對不到「數據分析實習生」。
     */
    private static final Map<String, List<String>> RELEVANCE_TERMS = Map.of(
            "行政", List.of("administrative", "admin"),
            "pm", List.of("產品經理", "專案管理", "product management", "product manager",
                    "project management", "project manager"),
            "資料分析", List.of("數據分析", "data analysis", "data analytics", "data analyst"));

    private FieldDictionary() {
    }

    /** 查詢相關度的比對詞（不含輸入本身）；沒有特別列出時是 empty，改用 toEnglish／toChinese 的翻譯。 */
    public static Optional<List<String>> relevanceTerms(String query) {
        return Optional.ofNullable(RELEVANCE_TERMS.get(query.strip().toLowerCase(Locale.ROOT)));
    }

    /** 中文輸入 → 英文；查不到時是 empty。 */
    public static Optional<String> toEnglish(String zh) {
        return Optional.ofNullable(ZH_TO_EN.get(zh.strip()));
    }

    /** 英文輸入（不分大小寫）→ 中文；查不到時是 empty。 */
    public static Optional<String> toChinese(String en) {
        return Optional.ofNullable(EN_TO_ZH.get(en.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")));
    }

    public static int size() {
        return ZH_TO_EN.size();
    }
}
