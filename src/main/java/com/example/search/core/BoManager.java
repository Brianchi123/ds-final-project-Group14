package com.example.search.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 存放這次查詢（或 rank-sites）的所有 Tree，並排序（§6.10）。 */
public class BoManager {

    /**
     * §6.10：全部結果一起依排序分數（treeScore × 查詢相關度係數 × 偏好係數）由高到低。
     * root 完全讀不到的樹（Stage 1、2 沒有 Tavily 可補）一律排在最後。
     * Stage 1、2 沒有查詢與偏好，係數都是 1，結果就是單純依 treeScore 排序。
     * List.sort 是穩定排序，同分時保留加入的順序。
     */
    public static final Comparator<Tree> RANKING =
            Comparator.comparing((Tree t) -> !t.getRoot().isFetched())
                    .thenComparing(Comparator.comparingDouble(Tree::getRankScore).reversed());

    private final List<Tree> pool = new ArrayList<>();

    public void add(Tree tree) { pool.add(tree); }

    public void addAll(Collection<Tree> trees) { pool.addAll(trees); }

    /** 依 {@link #RANKING} 排序 pool，並回傳排序後的結果。 */
    public List<Tree> rank() {
        pool.sort(RANKING);
        return getBo();
    }

    /** 目前 pool 的內容（唯讀）。 */
    public List<Tree> getBo() {
        return Collections.unmodifiableList(pool);
    }
}
