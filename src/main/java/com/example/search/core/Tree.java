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
    /** §6.11 查詢相關度：2 = 查詢詞在 root 的標題或 h1～h3，1 = 只在內文或子頁，0 = 沒有（Stage 1、2 一律 0）。 */
    private int queryLevel;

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
    public int getPrefLevel() { return prefLevel; }
    public void setPrefLevel(int prefLevel) { this.prefLevel = prefLevel; }
    public int getQueryLevel() { return queryLevel; }
    public void setQueryLevel(int queryLevel) { this.queryLevel = queryLevel; }
}
