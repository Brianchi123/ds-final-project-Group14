package com.example.search.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 一棵網站樹：root 是一個起始網址（Stage 1、2 來自網址檔，Stage 3 起來自 Tavily），
 * 往下是子頁面（§7，最多到 depth 2、每頁 5 個）。每棵樹有自己的 visited，避免連回重複的網頁。
 */
public class Tree {

    private final Node root;
    /** 已經放進這棵樹的網址（正規化後，§5.3）。 */
    private final Set<String> visited = new HashSet<>();
    /** §6.8 偏好符合程度（Stage 3 起使用；Stage 2 一律 0）。 */
    private int prefLevel;
    /** §6.11 查詢相關度：3 = root 有職缺行，2 = 只有子頁有，1 = 只有提到，0 = 沒有；
     *  {@link #NO_QUERY} 表示沒有查詢（Stage 1、2），係數是 1。 */
    private int queryLevel = NO_QUERY;
    /** §6.11 queryLevel 因為 root 是心得文或相似工作推薦頁而降到 1 時，註明原因；沒有降級時是 null。 */
    private String capNote;
    /** §6.12 標題年份早於今年時是那個年份（可能已過期）；0 表示沒有。 */
    private int expiredYear;
    private String expiredNote;
    private boolean nonTaiwan;
    /** §6.8 偏好係數（Stage 1、2 與沒選偏好時是 1）。 */
    private double prefFactor = 1.0;

    /** §6.13 名稱查詢時，這一頁和該單位的關係；null 表示不是名稱查詢。 */
    public enum NamePage {
        /** 官方網站或官方徵才頁。 */ OFFICIAL,
        /** 別人刊登的徵才頁。 */ JOBS,
        /** 標題有這個名稱。 */ TITLE,
        /** 其他頁面。 */ NONE
    }

    private NamePage namePage;
    private int nameLevel;
    private int fieldLevel = NO_FIELD;
    /** 名稱只出現在內文（職缺總表、標籤頁），標題和網域都看不出是這個單位。 */
    private boolean onlyListed;
    /** 名稱查詢只有名稱、沒有加領域。 */
    public static final int NO_FIELD = -1;

    public static final int NO_QUERY = -1;

    public Tree(String rootUrl) {
        this.root = new Node(rootUrl, 0);
        visit(rootUrl);
    }

    /** 把網址加進 visited；原本沒有時回傳 true。 */
    public boolean visit(String url) {
        return visited.add(UrlNormalizer.normalize(url));
    }

    public boolean isVisited(String url) {
        return visited.contains(UrlNormalizer.normalize(url));
    }

    public Set<String> getVisited() {
        return Collections.unmodifiableSet(visited);
    }

    /** 以 post-order 計算整棵樹的分數（§6.7）。 */
    public double calculateScore() {
        return root.calculateTreeScore();
    }

    /** root 的 treeScore（要先呼叫 {@link #calculateScore()}）。 */
    public double getScore() {
        return root.getTreeScore();
    }

    /** 以 pre-order 列出所有節點，用於顯示與除錯。 */
    public List<Node> toList() {
        List<Node> list = new ArrayList<>();
        Deque<Node> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            Node n = stack.pop();
            list.add(n);
            List<Node> children = n.getChildren();
            for (int i = children.size() - 1; i >= 0; i--) stack.push(children.get(i));
        }
        return list;
    }

    public Node getRoot() { return root; }
    public NamePage getNamePage() { return namePage; }
    public void setNamePage(NamePage namePage) { this.namePage = namePage; }
    /** 名稱、領域各自的查詢相關度等級（{@link ScoreConfig#nameFactor}）。 */
    public void setNameLevels(int nameLevel, int fieldLevel) {
        this.nameLevel = nameLevel;
        this.fieldLevel = fieldLevel;
    }
    public void setOnlyListed(boolean onlyListed) { this.onlyListed = onlyListed; }
    public int getPrefLevel() { return prefLevel; }
    public void setPrefLevel(int prefLevel) { this.prefLevel = prefLevel; }
    public int getQueryLevel() { return queryLevel; }
    public void setQueryLevel(int queryLevel) { this.queryLevel = queryLevel; }
    public String getCapNote() { return capNote; }
    public void setCapNote(String capNote) { this.capNote = capNote; }
    public int getExpiredYear() { return expiredYear; }
    public void setExpiredYear(int expiredYear) { this.expiredYear = expiredYear; }
    /** §6.12 內文看起來已不收人的原因（「停止招募」「2026/05/08 截止」）；沒有時是 null。 */
    public String getExpiredNote() { return expiredNote; }
    public void setExpiredNote(String expiredNote) { this.expiredNote = expiredNote; }
    public boolean isNonTaiwan() { return nonTaiwan; }
    public void setNonTaiwan(boolean nonTaiwan) { this.nonTaiwan = nonTaiwan; }
    public double getPrefFactor() { return prefFactor; }
    public void setPrefFactor(double prefFactor) { this.prefFactor = prefFactor; }

    /**
     * 查詢相關度係數 × 偏好係數；root 讀不到（用 Tavily 內容）時再乘 {@link ScoreConfig#UNVERIFIED_FACTOR}，
     * 可能已過期時再乘 {@link ScoreConfig#EXPIRED_FACTOR}，可能不在台灣時再乘 {@link ScoreConfig#NON_TAIWAN_FACTOR}。
     */
    public double getRankFactor() {
        double f = prefFactor;
        if (expiredYear > 0 || expiredNote != null) f *= ScoreConfig.EXPIRED_FACTOR;
        if (nonTaiwan) f *= ScoreConfig.NON_TAIWAN_FACTOR;
        if (queryLevel == NO_QUERY) return f;
        double q = namePage == null ? ScoreConfig.queryFactor(queryLevel)
                : ScoreConfig.nameFactor(namePage, queryLevel, nameLevel, fieldLevel, onlyListed);
        if (isUnverified()) q *= ScoreConfig.UNVERIFIED_FACTOR;
        return q * f;
    }

    /**
     * 加分前的分數：一般就是 treeScore。官方徵才頁會列出要求年資的正職，扣到負分不代表頁面不對，最低算 0（§6.13）。
     */
    public double getBaseScore() {
        return namePage == NamePage.OFFICIAL ? Math.max(0, getScore()) : getScore();
    }

    /** root 的內容來自 Tavily（網頁讀不到），查詢相關度沒辦法用真的網頁驗證。 */
    public boolean isUnverified() {
        return root.getFallback() != null;
    }

    /**
     * §6.10 排序分數。treeScore 是負的時候改用除的：負分乘上小於 1 的係數會變得比較不負、反而往前排，
     * 除以係數才能讓係數小的一樣往後排。
     * 名稱查詢（§6.13）先加上官網或徵才頁的加分，再乘係數。
     */
    public double getRankScore() {
        double s = getBaseScore() + ScoreConfig.nameBonus(namePage);
        double f = getRankFactor();
        return s >= 0 ? s * f : s / f;
    }
}
