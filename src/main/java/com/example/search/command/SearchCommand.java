package com.example.search.command;

import com.example.search.core.BoManager;
import com.example.search.core.LanguageDetector;
import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.core.UrlNormalizer;
import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.model.SearchResult;
import com.example.search.model.TreeResult;
import com.example.search.service.DuplicateFolder;
import com.example.search.service.ExpiryDetector;
import com.example.search.service.ForeignDetector;
import com.example.search.service.HTMLHandler;
import com.example.search.service.InputParser;
import com.example.search.service.InternSiteService;
import com.example.search.service.NameQuery;
import com.example.search.service.PreferenceMatcher;
import com.example.search.service.QueryExpander;
import com.example.search.service.QueryRelevance;
import com.example.search.service.RelatedTermExtractor;
import com.example.search.service.ResultMapper;
import com.example.search.service.TavilySearchService;
import com.example.search.service.TavilyUnavailableException;
import com.example.search.service.TreeBuilder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stage 3 搜尋（§5），加上 Stage 4 的相關詞與自動延伸（§4.4）：
 * <ol>
 *   <li>QueryExpander 產生 2～4 個查詢</li>
 *   <li>TavilySearchService 每個查詢取 10 筆（有快取）</li>
 *   <li>依正規化網址去重，最多 {@link ScoreConfig#MAX_CANDIDATES} 筆，記下 Tavily 原始名次</li>
 *   <li>TreeBuilder 每筆結果建一棵樹（root 讀不到時改用 raw_content、content）</li>
 *   <li>QueryRelevance 計算 queryLevel（§6.11）、PreferenceMatcher 計算 prefLevel、ExpiryDetector 標出可能已過期的公告、
 *       ForeignDetector 標出可能不在台灣的實習（§6.12）</li>
 *   <li>BoManager.rank() 排序；DuplicateFolder 把重複轉貼收到排名最前面的那筆底下（§6.12）</li>
 *   <li>RelatedTermExtractor 從前 10 名擷取相關詞；勾選自動延伸時，取前 2 個相關詞各送一個查詢（round 1），
 *       新結果去重、建樹、計分後和 round 0 合併重新排序</li>
 * </ol>
 * Tavily 的 score 不參與排序，只用來記錄原始名次。
 */
public class SearchCommand extends AbstractCommand {

    static final String GONE_NOTE = "網頁已下架";

    private final TavilySearchService tavily;
    private final HTMLHandler handler;
    private final InternSiteService internSite;
    private final long deadlineMs;
    private final Clock clock;
    private final QueryExpander expander = new QueryExpander();
    private final PreferenceMatcher matcher = new PreferenceMatcher();
    private final RelatedTermExtractor extractor = new RelatedTermExtractor();

    /** 一筆候選結果與它來自哪一輪。 */
    private record Source(SearchResult result, int round, String roundTerm) {
    }

    /** 一輪搜尋的結果。 */
    private record Round(List<Tree> trees, List<Source> sources, boolean partial, int fetched, int failed) {
        static final Round EMPTY = new Round(List.of(), List.of(), false, 0, 0);
    }

    public SearchCommand(TavilySearchService tavily, HTMLHandler handler) {
        this(tavily, handler, ScoreConfig.QUERY_DEADLINE_MS);
    }

    /** deadlineMs：round 0 的時限（測試用，正式使用 {@link ScoreConfig#QUERY_DEADLINE_MS}）。 */
    public SearchCommand(TavilySearchService tavily, HTMLHandler handler, long deadlineMs) {
        this(tavily, handler, deadlineMs, Clock.system(ZoneId.of("Asia/Taipei")));
    }

    /** clock：判斷「今年」用（§6.12；測試固定日期）。 */
    public SearchCommand(TavilySearchService tavily, HTMLHandler handler, long deadlineMs, Clock clock) {
        this.tavily = tavily;
        this.handler = handler;
        this.internSite = new InternSiteService(handler);
        this.deadlineMs = deadlineMs;
        this.clock = clock;
    }

    /**
     * @throws TavilyUnavailableException round 0 的所有查詢都失敗，而且沒有快取（§11：回 503）
     */
    @Override
    public SearchResponse execute(SearchRequest input) {
        long start = System.currentTimeMillis();
        SearchRequest request = InputParser.parse(input);
        QueryRelevance relevance = new QueryRelevance(request.query());
        List<String> failed = new ArrayList<>();

        // ---- round 0 ----
        List<String> queries = expander.expand(request);
        InternSiteService.Search site = internSite.start(relevance);   // 和 Tavily 查詢同時進行
        List<List<SearchResult>> perQuery = limitNameQueries(searchAll(queries, failed), queries, failed,
                NameQuery.of(request.query()));
        if (perQuery.isEmpty()) throw new TavilyUnavailableException("所有查詢都失敗，也沒有快取");
        List<SearchResult> candidates = append(merge(perQuery, ScoreConfig.MAX_CANDIDATES),
                sitePostings(site, start, failed));
        if (candidates.isEmpty()) {
            return new SearchResponse(List.of(), List.of(), new SearchResponse.Meta(queries, List.of(), failed,
                    System.currentTimeMillis() - start, false, 0, 0, 0));
        }
        long remaining = Math.max(0, deadlineMs - (System.currentTimeMillis() - start));
        Round round0 = buildRound(candidates.stream().map(r -> new Source(r, 0, null)).toList(), remaining,
                request, relevance);

        NameQuery.limitOfficialPages(round0.trees());
        BoManager bo = new BoManager();
        bo.addAll(round0.trees());
        List<Tree> ranked = bo.rank();

        // ---- 相關詞（只從 round 0 擷取）----
        List<String> related = extractor.extract(ranked, queryTerms(request)).stream()
                .map(RelatedTermExtractor.Term::term).toList();

        // ---- round 1：自動延伸 ----
        List<String> expandQueries = new ArrayList<>();
        Round round1 = Round.EMPTY;
        if (request.expand() && ScoreConfig.MAX_ROUNDS >= 1 && !related.isEmpty()) {
            List<String> terms = related.subList(0, Math.min(ScoreConfig.EXPAND_TERMS, related.size()));
            for (String t : terms) expandQueries.add(expandQuery(request.query(), t));
            List<List<SearchResult>> answers = searchEach(expandQueries, failed);

            Set<String> seen = new HashSet<>();
            for (SearchResult r : candidates) seen.add(UrlNormalizer.normalize(r.url()));
            List<Source> fresh = new ArrayList<>();
            for (int i = 0; i < terms.size(); i++) {
                for (SearchResult r : answers.get(i)) {
                    if (fresh.size() >= ScoreConfig.MAX_CANDIDATES) break;
                    if (seen.add(UrlNormalizer.normalize(r.url()))) fresh.add(new Source(r, 1, terms.get(i)));
                }
            }
            if (!fresh.isEmpty()) {
                round1 = buildRound(fresh, ScoreConfig.EXPAND_DEADLINE_MS, request, relevance);
                bo.addAll(round1.trees());
                List<Tree> all = new ArrayList<>(round0.trees());
                all.addAll(round1.trees());
                NameQuery.limitOfficialPages(all);
                ranked = bo.rank();
            }
        }

        // ---- 輸出 ----
        Map<Tree, Source> sources = new IdentityHashMap<>();
        for (Round r : List.of(round0, round1)) {
            for (int i = 0; i < r.trees().size(); i++) sources.put(r.trees().get(i), r.sources().get(i));
        }
        List<TreeResult> results = new ArrayList<>();
        int rank = 1;
        for (DuplicateFolder.Group g : DuplicateFolder.fold(ranked)) {
            Tree t = g.kept();
            Source s = sources.get(t);
            PreferenceMatcher.Result pref = matcher.match(t, s.result().content(), request.preference());
            List<String> reposts = g.reposts().stream().map(r -> r.getRoot().getUrl()).toList();
            results.add(toResult(rank++, t, s, pref, relevance, reposts));
        }
        return new SearchResponse(results, related, new SearchResponse.Meta(queries, expandQueries, failed,
                System.currentTimeMillis() - start, round0.partial() || round1.partial(),
                round0.trees().size() + round1.trees().size(),
                round0.fetched() + round1.fetched(), round0.failed() + round1.failed()));
    }

    /** 等實習站的結果；有列表讀不到或超過時限時記進 failed，用已經讀到的繼續（§11）。 */
    private static List<SearchResult> sitePostings(InternSiteService.Search site, long start, List<String> failed) {
        InternSiteService.Result r = site.await(ScoreConfig.INTERN_SITE_DEADLINE_MS - (System.currentTimeMillis() - start));
        if (!r.complete()) failed.add(ScoreConfig.INTERN_SITE_NAME);
        return r.postings();
    }

    /** §5.4：實習站的職缺接在 Tavily 的候選後面，不佔它的名額；Tavily 已經有的網址不重複加。 */
    static List<SearchResult> append(List<SearchResult> candidates, List<SearchResult> extra) {
        Set<String> seen = new HashSet<>();
        for (SearchResult r : candidates) seen.add(UrlNormalizer.normalize(r.url()));
        List<SearchResult> out = new ArrayList<>(candidates);
        for (SearchResult r : extra) if (seen.add(UrlNormalizer.normalize(r.url()))) out.add(r);
        return out;
    }

    /** 建樹，並計算每棵樹的 queryLevel 與 prefLevel。 */
    private Round buildRound(List<Source> sources, long deadline, SearchRequest request, QueryRelevance relevance) {
        List<TreeBuilder.Seed> seeds = sources.stream().map(s -> seed(s.result())).toList();
        TreeBuilder.Result built = new TreeBuilder(handler).buildSeeds(seeds, deadline);
        int year = Year.now(clock).getValue();
        for (int i = 0; i < built.trees().size(); i++) {
            Tree t = built.trees().get(i);
            String snippet = sources.get(i).result().content();
            matcher.apply(t, snippet, request.preference());
            t.setExpiredYear(ExpiryDetector.expiredYear(t.getRoot().getTitle(), t.getRoot().getUrl(), year));
            // 截止日常寫在小標（九典「// 收件截止日期 //」是 h3）或標題（「高鐵全年實習方案招募(2026/12/23收件截止)」）
            t.setExpiredNote(HTMLHandler.isGone(t.getRoot().getError()) ? GONE_NOTE : ExpiryDetector.closedNote(
                    t.getRoot().getTitle() + "\n" + t.getRoot().getHeadText() + "\n" + t.getRoot().getBodyText(),
                    // 系所彙整頁有很多則公告，最晚的截止日超過一年才算過期
                    QueryRelevance.isDepartmentBoard(t.getRoot())
                            ? LocalDate.now(clock).minusDays(ScoreConfig.BOARD_MAX_AGE_DAYS) : LocalDate.now(clock)));
            t.setNonTaiwan(ForeignDetector.isNonTaiwan(t.getRoot().getTitle(), t.getRoot().getUrl()));
            relevance.apply(t, snippet);   // 在 setNonTaiwan 之後：名稱查詢會再標記國外同名單位（§6.13）
        }
        return new Round(built.trees(), sources, built.partial(), built.pagesFetched(), built.pagesFailed());
    }

    /** §6.13：名稱查詢把官網的結果移到各查詢最前面；官網、實驗室的查詢只取前幾筆，不擠掉實習查詢的結果。 */
    private static List<List<SearchResult>> limitNameQueries(List<List<SearchResult>> perQuery, List<String> queries,
                                                             List<String> failed, Optional<NameQuery> name) {
        if (name.isEmpty()) return perQuery;
        List<String> ok = queries.stream().filter(q -> !failed.contains(q)).toList();
        List<List<SearchResult>> out = new ArrayList<>();
        for (int i = 0; i < perQuery.size(); i++) {
            List<SearchResult> l = name.get().officialFirst(perQuery.get(i));
            boolean nameQuery = NameQuery.isNameQuery(ok.get(i));
            out.add(nameQuery ? l.subList(0, Math.min(ScoreConfig.NAME_QUERY_RESULTS, l.size())) : l);
        }
        return out;
    }

    /** 平行送出查詢；失敗（而且沒有快取）的查詢記進 failed，只回傳成功的結果。 */
    private List<List<SearchResult>> searchAll(List<String> queries, List<String> failed) {
        List<List<SearchResult>> ok = new ArrayList<>();
        List<Optional<List<SearchResult>>> answers = search(queries);
        for (int i = 0; i < queries.size(); i++) {
            if (answers.get(i).isPresent()) ok.add(answers.get(i).get());
            else failed.add(queries.get(i));
        }
        return ok;
    }

    /** 同上，但失敗的查詢回傳空清單，維持和 queries 一一對應。 */
    private List<List<SearchResult>> searchEach(List<String> queries, List<String> failed) {
        List<List<SearchResult>> out = new ArrayList<>();
        List<Optional<List<SearchResult>>> answers = search(queries);
        for (int i = 0; i < queries.size(); i++) {
            if (answers.get(i).isEmpty()) failed.add(queries.get(i));
            out.add(answers.get(i).orElse(List.of()));
        }
        return out;
    }

    private List<Optional<List<SearchResult>>> search(List<String> queries) {
        return queries.parallelStream()
                .map(q -> {
                    try {
                        Optional<String> platform = QueryExpander.platformText(q);
                        return Optional.of(platform.isPresent()
                                ? tavily.search(platform.get(), ScoreConfig.PLATFORM_QUERY_HOSTS)
                                : tavily.search(q));
                    } catch (TavilyUnavailableException e) {
                        return Optional.<List<SearchResult>>empty();
                    }
                })
                .toList();
    }

    /** 不能當成相關詞的「查詢本身的詞」：原始輸入與它的翻譯、點選的相關詞。 */
    private static Set<String> queryTerms(SearchRequest request) {
        Set<String> terms = new LinkedHashSet<>(QueryRelevance.terms(request.query()));
        if (request.relatedTerm() != null) terms.add(request.relatedTerm());
        return terms;
    }

    /**
     * 延伸查詢：「原始輸入 相關詞 實習」；相關詞已經包含原始輸入時（「數位行銷」包含「行銷」）只用「相關詞 實習」。
     */
    static String expandQuery(String query, String term) {
        String q = TextNormalizer.normalize(query);
        return TextNormalizer.normalize(term).contains(q) ? term + " 實習" : query + " " + term + " 實習";
    }

    /**
     * §5.3：依正規化網址去重，最多 limit 筆。各查詢的結果輪流取（Q1 第 1 名、Q2 第 1 名、…、Q1 第 2 名…），
     * 讓 Q3、Q4 的結果不會被前面的查詢擠掉；同一網址以第一次出現為準。
     * 心得文與文章頁（{@link QueryRelevance#isArticlePage}）排在所有其他結果後面，名額不夠時先捨棄它們
     * （2026-12-23「PM」第 5～9 名是文章，Q5 的職缺被擠出候選）。tavilyRank 改成合併後的名次。
     */
    static List<SearchResult> merge(List<List<SearchResult>> perQuery, int limit) {
        Map<String, SearchResult> merged = new LinkedHashMap<>();
        int longest = perQuery.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (List<SearchResult> list : perQuery) {
                if (i >= list.size()) continue;
                SearchResult r = list.get(i);
                merged.putIfAbsent(UrlNormalizer.normalize(r.url()), r);
            }
        }
        List<SearchResult> ordered = new ArrayList<>();
        List<SearchResult> articles = new ArrayList<>();
        for (SearchResult r : merged.values()) {
            (QueryRelevance.isArticlePage(r.title(), r.url()) ? articles : ordered).add(r);
        }
        ordered.addAll(articles);
        List<SearchResult> out = new ArrayList<>();
        for (SearchResult r : ordered) {
            if (out.size() >= limit) break;
            out.add(r.withTavilyRank(out.size() + 1));
        }
        return out;
    }

    /** root 讀不到時依序改用 raw_content、content（§5.2）。 */
    private static TreeBuilder.Seed seed(SearchResult r) {
        if (r.tavilyRank() == 0) {
            return new TreeBuilder.Seed(r.url(), r.title(), r.content(), ScoreConfig.INTERN_SITE_NAME, true,
                    ScoreConfig.INTERN_SITE_MAX_DEPTH);
        }
        if (!r.rawContent().isBlank()) return new TreeBuilder.Seed(r.url(), r.title(), r.rawContent(), "Tavily raw_content");
        if (!r.content().isBlank()) return new TreeBuilder.Seed(r.url(), r.title(), r.content(), "Tavily content");
        return TreeBuilder.Seed.of(r.url());
    }

    private static TreeResult toResult(int rank, Tree t, Source s, PreferenceMatcher.Result pref,
                                       QueryRelevance relevance, List<String> reposts) {
        SearchResult r = s.result();
        Node root = t.getRoot();
        int ok = 0;
        int failed = 0;
        for (Node n : t.toList()) {
            if (n.isFetched() && n.getFallback() == null) ok++;
            else failed++;
        }
        String title = root.getTitle().isBlank() ? r.title() : root.getTitle();
        String host = UrlNormalizer.host(root.getUrl());
        String domain = host.startsWith("www.") ? host.substring(4) : host;
        String lang = LanguageDetector.pageLang(root.getTitle() + "\n" + root.getBodyText() + "\n" + r.content());
        return new TreeResult(rank, root.getUrl(), title, domain, lang, t.getScore(),
                t.getRankScore(), t.getRankFactor(), t.getBaseScore(), ScoreConfig.nameBonus(t.getNamePage()), r.tavilyRank(),
                t.getQueryLevel(), relevance.tag(t), t.isUnverified(),
                t.getExpiredYear(), t.getExpiredNote(), t.isNonTaiwan(), reposts, t.getPrefLevel(), pref.tags(), s.round(),
                s.roundTerm(), r.content(), ok, failed, ResultMapper.node(root));
    }
}
