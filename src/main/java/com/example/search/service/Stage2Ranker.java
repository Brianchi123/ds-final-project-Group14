package com.example.search.service;

import com.example.search.core.BoManager;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import com.example.search.model.SiteRankResult;
import com.example.search.model.Stage2Report;

import java.io.IOException;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Stage 2：Site Ranking。每個網址建成一棵樹，依 treeScore 排序（§4.2、§6.7、§7）。 */
public class Stage2Ranker {

    private final HTMLHandler handler;

    public Stage2Ranker() {
        this(new HTMLHandler());
    }

    public Stage2Ranker(HTMLHandler handler) {
        this.handler = handler;
    }

    public Stage2Report run(Path urlFile) throws IOException {
        return run(urlFile.toString(), Stage1Ranker.readUrlFile(urlFile));
    }

    public Stage2Report run(String source, List<String> urls) {
        long start = System.currentTimeMillis();
        TreeBuilder.Result built = new TreeBuilder(handler).build(urls, ScoreConfig.SITE_RANK_DEADLINE_MS);

        BoManager bo = new BoManager();
        bo.addAll(built.trees());
        List<SiteRankResult> results = new ArrayList<>();
        int rank = 1;
        for (Tree t : bo.rank()) {
            results.add(ResultMapper.site(rank++, t));
        }
        return new Stage2Report(OffsetDateTime.now().toString(), source, System.currentTimeMillis() - start,
                built.partial(), built.pagesFetched(), built.pagesFailed(), results);
    }
}
