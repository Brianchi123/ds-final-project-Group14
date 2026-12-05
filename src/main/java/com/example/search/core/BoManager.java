package com.example.search.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 存放這次查詢（或 rank-sites）的所有 Tree，並排序（§6.10）。 */
public class BoManager {

    /**
     * §6.10：queryLevel（查詢相關度）高的在前，其次 prefLevel，最後依 treeScore 由高到低。
     * root 完全讀不到的樹（Stage 1、2 沒有 Tavily 可補）一律排在最後。
     * Stage 1、2 沒有查詢與偏好，queryLevel、prefLevel 都是 0，結果就是單純依 treeScore 排序。
     * List.sort 是穩定排序，同分時保留加入的順序。
     */
    public static final Comparator<Tree> RANKING =
            Comparator.comparing((Tree t) -> !t.getRoot().isFetched())
                    .thenComparing(Comparator.comparingInt(Tree::getQueryLevel).reversed())
                    .thenComparing(Comparator.comparingInt(Tree::getPrefLevel).reversed())
                    .thenComparing(Comparator.comparingDouble(Tree::getScore).reversed());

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
