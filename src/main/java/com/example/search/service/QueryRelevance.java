package com.example.search.service;

import com.example.search.core.DictionaryMatcher;
import com.example.search.core.LanguageDetector;
import com.example.search.core.Node;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * §6.11 查詢相關度：使用者輸入的詞出現在哪裡。
 * <ul>
 *   <li>查詢詞 = 輸入本身，加上 FieldDictionary 的翻譯（「行銷」→ 行銷、marketing）。</li>
 *   <li>2：出現在 root 的標題或 h1～h3（root 改用 Tavily 內容時，標題是 Tavily 的 title）。</li>
 *   <li>1：只出現在 root 內文、Tavily 摘要，或 depth 1 子頁面。</li>
 *   <li>0：都沒有。</li>
 * </ul>
 * 比對規則同關鍵字（NFKC、不分大小寫、英文字邊界）。
 */
public class QueryRelevance {

    public static final int IN_TITLE = 2;
    public static final int IN_BODY = 1;
    public static final int ABSENT = 0;

    private final DictionaryMatcher matcher;
    private final String display;

    public QueryRelevance(String query) {
        Set<String> terms = terms(query);
        this.matcher = new DictionaryMatcher(Map.of("q", List.copyOf(terms)), false);
        this.display = query.strip();
    }

    /** 輸入本身 + 字典翻譯。 */
    public static Set<String> terms(String query) {
        String q = query.strip();
        Set<String> terms = new LinkedHashSet<>();
        terms.add(q);
        (LanguageDetector.containsHan(q) ? FieldDictionary.toEnglish(q) : FieldDictionary.toChinese(q))
                .ifPresent(terms::add);
        return terms;
    }

    /** 計算並寫進 tree。 */
    public int apply(Tree tree, String tavilySnippet) {
        int level = level(tree, tavilySnippet);
        tree.setQueryLevel(level);
        return level;
    }

    public int level(Tree tree, String tavilySnippet) {
        Node root = tree.getRoot();
        if (hit(root.getTitle() + "\n" + root.getHeadText())) return IN_TITLE;
        StringBuilder rest = new StringBuilder(root.getBodyText()).append('\n')
                .append(tavilySnippet == null ? "" : tavilySnippet);
        for (Node c : root.getChildren()) {
            if (c.isFetched()) rest.append('\n').append(c.getTitle()).append('\n').append(c.getHeadText())
                    .append('\n').append(c.getBodyText());
        }
        return hit(rest.toString()) ? IN_BODY : ABSENT;
    }

    /** 結果上的標籤。 */
    public String tag(int level) {
        return switch (level) {
            case IN_TITLE -> "標題含「" + display + "」";
            case IN_BODY -> "內文提到「" + display + "」";
            default -> "未提到「" + display + "」";
        };
    }

    private boolean hit(String text) {
        return !matcher.find(TextNormalizer.normalize(text)).isEmpty();
    }
}
