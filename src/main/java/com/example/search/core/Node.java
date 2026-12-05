package com.example.search.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 一個網頁節點。Stage 1 只用 root（depth 0）；Stage 2 起會掛上 children。 */
public class Node {
    private final String url;
    private final int depth;

    private String title = "";
    private String headText = "";
    private String bodyText = "";
    private boolean fetched;
    private String error;
    /** 內容不是自己讀到的，而是改用 Tavily 的 raw_content 或 content 時，記下來源（§5.2）。 */
    private String fallback;

    private final Map<Keyword, KeywordCount> keywordCounts = new LinkedHashMap<>();
    private int expCount;
    private double nodeScore;
    private double treeScore;

    private final List<Node> children = new ArrayList<>();

    public Node(String url, int depth) {
        this.url = url;
        this.depth = depth;
    }

    /** 設定讀到的內容（原始文字，尚未正規化）。 */
    public void setContent(String title, String headText, String bodyText) {
        this.title = title == null ? "" : title;
        this.headText = headText == null ? "" : headText;
        this.bodyText = bodyText == null ? "" : bodyText;
        this.fetched = true;
        this.error = null;
        this.fallback = null;
    }

    /**
     * §5.2、§6.5：root 讀取失敗時，改用 Tavily 的內容計分。節點視為有內容（fetched），
     * 但保留原本的失敗原因（error）與內容來源（fallback），讓輸出可以註明。
     *
     * @param source 內容來源，例如 "Tavily raw_content"
     */
    public void setFallbackContent(String title, String bodyText, String error, String source) {
        setContent(title, "", bodyText);
        this.error = error;
        this.fallback = source;
    }

    public void markFailed(String error) {
        this.fetched = false;
        this.error = error;
        this.fallback = null;
    }

    /**
     * §6.5：nodeScore = Σ_k w_k·(3·c_title + 2·c_head + min(c_body, 10)) − 5·e(n)。
     * 同時把每個關鍵字的次數存進 keywordCounts、年資句數存進 expCount。
     */
    public double calculateNodeScore() {
        keywordCounts.clear();
        expCount = 0;
        nodeScore = 0;
        if (!fetched) {
            return 0;
        }
        String t = TextNormalizer.normalize(title);
        String h = TextNormalizer.normalize(headText);
        String b = TextNormalizer.normalize(bodyText);

        KeywordCounter counter = KeywordCounter.DEFAULT;
        Map<Keyword, Integer> ct = counter.count(t);
        Map<Keyword, Integer> ch = counter.count(h);
        Map<Keyword, Integer> cb = counter.count(b);

        double score = 0;
        // 依關鍵字表順序存放，輸出時比較好讀
        for (Keyword k : ScoreConfig.KEYWORDS) {
            KeywordCount kc = new KeywordCount(ct.getOrDefault(k, 0), ch.getOrDefault(k, 0), cb.getOrDefault(k, 0));
            if (kc.isZero()) continue;
            keywordCounts.put(k, kc);
            score += kc.score(k.weight());
        }

        // 年資句：標題、標題列、內文都看
        expCount = ExperienceDetector.count(t + "\n" + h + "\n" + b);
        score -= ScoreConfig.EXP_PENALTY * expCount;

        nodeScore = score;
        return score;
    }

    /** §6.6：只有 root 有網域加分。 */
    public double getDomainBonus() {
        return depth == 0 ? DomainBonus.of(url) : 0;
    }

    /**
     * §6.7：treeScore(n) = nodeScore(n) + B(n) + 0.5 · avg_{m ∈ validChildren(n)} treeScore(m)。
     * <p>以 post-order 由葉節點往上算。validChildren 只含成功讀到內容的子節點；沒有時最後一項是 0。
     * 子頁面取平均而不是加總，貢獻只看品質，不會因為子頁面多就變大（spec §14-1）。
     * 這個節點本身讀取失敗時 treeScore 是 0（網域加分也不給）。
     */
    public double calculateTreeScore() {
        if (!fetched) {
            treeScore = 0;
            return 0;
        }
        double sum = calculateNodeScore() + getDomainBonus();
        double childSum = 0;
        int valid = 0;
        for (Node child : children) {
            if (!child.isFetched()) continue;
            childSum += child.calculateTreeScore();
            valid++;
        }
        if (valid > 0) sum += ScoreConfig.CHILD_DECAY * (childSum / valid);
        treeScore = sum;
        return sum;
    }

    public void addChild(Node child) { children.add(child); }

    public String getUrl() { return url; }
    public int getDepth() { return depth; }
    public String getTitle() { return title; }
    public String getHeadText() { return headText; }
    public String getBodyText() { return bodyText; }
    public String getFallback() { return fallback; }
    public boolean isFetched() { return fetched; }
    public String getError() { return error; }
    public Map<Keyword, KeywordCount> getKeywordCounts() { return Collections.unmodifiableMap(keywordCounts); }
    public int getExpCount() { return expCount; }
    public double getNodeScore() { return nodeScore; }
    public double getTreeScore() { return treeScore; }
    public List<Node> getChildren() { return Collections.unmodifiableList(children); }
}
