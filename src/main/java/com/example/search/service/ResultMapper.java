package com.example.search.service;

import com.example.search.core.Keyword;
import com.example.search.core.KeywordCount;
import com.example.search.core.Node;
import com.example.search.core.Tree;
import com.example.search.model.KeywordStat;
import com.example.search.model.NodeResult;
import com.example.search.model.SiteRankResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 把 Node、Tree 轉成輸出用的 record（JSON 與 console 共用）。 */
public final class ResultMapper {

    private ResultMapper() {
    }

    public static List<KeywordStat> keywordStats(Node n) {
        List<KeywordStat> stats = new ArrayList<>();
        for (Map.Entry<Keyword, KeywordCount> e : n.getKeywordCounts().entrySet()) {
            Keyword k = e.getKey();
            KeywordCount c = e.getValue();
            stats.add(new KeywordStat(k.term(), k.group(), k.weight(),
                    c.getTitle(), c.getHead(), c.getBody(), c.score(k.weight())));
        }
        return stats;
    }

    public static NodeResult node(Node n) {
        List<NodeResult> children = new ArrayList<>();
        for (Node c : n.getChildren()) children.add(node(c));
        return new NodeResult(n.getUrl(), n.getTitle(), n.getDepth(), n.getNodeScore(),
                n.isFetched() ? n.getDomainBonus() : 0, n.getTreeScore(), n.isFetched(), n.getError(),
                n.getFallback(), n.getExpCount(), keywordStats(n), children);
    }

    public static SiteRankResult site(int rank, Tree t) {
        int ok = 0;
        int failed = 0;
        for (Node n : t.toList()) {
            if (n.isFetched()) ok++;
            else failed++;
        }
        Node root = t.getRoot();
        return new SiteRankResult(rank, root.getUrl(), root.getTitle(), t.getScore(), root.isFetched(),
                root.getError(), ok, failed, node(root));
    }
}
