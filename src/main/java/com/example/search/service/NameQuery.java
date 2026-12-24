package com.example.search.service;

import com.example.search.core.DictionaryMatcher;
import com.example.search.core.LanguageDetector;
import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.core.UrlNormalizer;
import com.example.search.model.SearchResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * §6.13 名稱查詢：輸入的是公司、機構或實驗室（「永豐金控」「soslab」），不是領域或技能。
 * <ul>
 *   <li>判斷：單一個詞，而且不是 FieldDictionary 裡的領域或技能（字典裡的公司算名稱）。</li>
 *   <li>多送的查詢：「{名稱} 徵才 官網」；英文名稱或寫明實驗室時再加「{名稱} 實驗室」。</li>
 *   <li>同一單位的其他寫法（永豐金控 → 永豐金、永豐銀行…）一起比對。</li>
 *   <li>官方網站、徵才頁加分，而且不因為沒有「實習」而被係數壓低；完全沒提到這個單位的頁面壓得更低。</li>
 * </ul>
 */
public final class NameQuery {

    private static final Pattern HANGUL = Pattern.compile("[\\uac00-\\ud7a3]");
    private static final Pattern NEWS_PATH = Pattern.compile(
            "/(?:" + String.join("|", ScoreConfig.NAME_NEWS_PATHS) + ")(?:[_-][\\w-]*)?(?:[/?#]|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern JOB_URL = Pattern.compile(
            "[/.](?:" + String.join("|", ScoreConfig.NAME_JOB_URL_WORDS) + ")(?:[/.?#]|$)", Pattern.CASE_INSENSITIVE);
    private static final DictionaryMatcher JOB = new DictionaryMatcher(Map.of("job", ScoreConfig.NAME_JOB_WORDS), false);
    private static final DictionaryMatcher TAIWAN = new DictionaryMatcher(Map.of("tw", ScoreConfig.TAIWAN_WORDS), false);

    private static final String SITE_SUFFIX = " 徵才 官網";
    private static final String LAB_SUFFIX = " 實驗室";

    private final String name;
    private final boolean lab;
    private final Set<String> terms = new LinkedHashSet<>();
    private final Set<String> hostTokens = new LinkedHashSet<>();
    private final Set<String> aliasHosts = new LinkedHashSet<>();
    /** 標題有這些字時也看得出是這個單位（「2026 SinoPac 永豐暑期實習計畫」），但不算標題有名稱、不加分。 */
    private final Set<String> titleWords = new LinkedHashSet<>();
    private final DictionaryMatcher matcher;

    private NameQuery(String name, boolean lab) {
        this.name = name;
        this.lab = lab;
        terms.add(name);
        (LanguageDetector.containsHan(name) ? FieldDictionary.lookupEnglish(name) : FieldDictionary.lookupChinese(name))
                .ifPresent(terms::add);
        for (String t : List.copyOf(terms)) terms.addAll(variants(t));
        for (String t : terms) {
            String s = TextNormalizer.normalize(t).toLowerCase(Locale.ROOT).replaceAll("[\\s.&'-]", "");
            if (s.matches("[a-z0-9]{" + ScoreConfig.NAME_HOST_MIN_CHARS + ",}")) hostTokens.add(s);
        }
        ScoreConfig.NAME_HOSTS.forEach((prefix, h) -> {
            if (terms.stream().anyMatch(t -> t.startsWith(prefix))) {
                aliasHosts.addAll(h);
                titleWords.add(prefix);
            }
        });
        titleWords.addAll(aliasHosts);
        matcher = new DictionaryMatcher(Map.of("n", List.copyOf(terms)), false);
    }

    /**
     * 輸入有一個名稱時回傳 NameQuery：單獨一個名稱，或一個名稱加領域、技能（「永豐金控 行銷」）。
     * 加領域時名稱要看得出是公司或機構：「行銷 社群經營」的「社群經營」不是。其他情況是 empty，照原本的規則。
     */
    public static Optional<NameQuery> of(String query) {
        String q = query.strip().replaceAll("\\s+", " ");
        String core = q;
        boolean lab = false;
        for (String s : ScoreConfig.NAME_LAB_SUFFIXES) {
            if (core.toLowerCase(Locale.ROOT).endsWith(s) && core.length() > s.length()) {
                String head = core.substring(0, core.length() - s.length());
                if (s.charAt(0) < 128 && !head.endsWith(" ")) continue;
                core = head.strip();
                lab = true;
                break;
            }
        }
        if (core.isEmpty()) return Optional.empty();
        if (core.indexOf(' ') < 0) {
            return FieldDictionary.isField(core) ? Optional.empty() : Optional.of(new NameQuery(core, lab));
        }
        List<String> names = Arrays.stream(core.split(" ")).filter(w -> !FieldDictionary.isField(w)).toList();
        return names.size() == 1 && looksLikeOrganisation(names.get(0))
                ? Optional.of(new NameQuery(names.get(0), lab)) : Optional.empty();
    }

    private static boolean looksLikeOrganisation(String w) {
        return FieldDictionary.isCompany(w) || ScoreConfig.NAME_HOSTS.keySet().stream().anyMatch(w::startsWith)
                || ScoreConfig.NAME_ORGANISATION_SUFFIXES.stream().anyMatch(s -> w.length() > s.length() && w.endsWith(s));
    }

    public String name() {
        return name;
    }

    /** §5.1 多送的查詢。 */
    public List<String> queries() {
        List<String> out = new ArrayList<>();
        if (lab || (!LanguageDetector.containsHan(name) && !FieldDictionary.isCompany(name))) out.add(name + LAB_SUFFIX);
        if (!lab) out.add(name + SITE_SUFFIX);
        return out;
    }

    /** 是 {@link #queries()} 產生的查詢（只取前 {@link ScoreConfig#NAME_QUERY_RESULTS} 筆）。 */
    public static boolean isNameQuery(String query) {
        return query.endsWith(SITE_SUFFIX) || query.endsWith(LAB_SUFFIX);
    }

    public Set<String> terms() {
        return terms;
    }

    /** 「永豐金控」→ 永豐金、永豐銀行…；「中研院資訊所」→ 中央研究院資訊科學研究所。 */
    static Set<String> variants(String term) {
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, List<String>> e : ScoreConfig.NAME_SUFFIX_VARIANTS.entrySet()) {
            if (!term.endsWith(e.getKey())) continue;
            String head = term.substring(0, term.length() - e.getKey().length());
            if (head.length() >= 2) for (String s : e.getValue()) out.add(head + s);
            break;
        }
        for (Map.Entry<String, String> e : ScoreConfig.NAME_ABBREVIATIONS.entrySet()) {
            for (String t : List.copyOf(out)) if (t.contains(e.getKey())) out.add(t.replace(e.getKey(), e.getValue()));
            if (term.contains(e.getKey())) out.add(term.replace(e.getKey(), e.getValue()));
            if (term.contains(e.getValue())) out.add(term.replace(e.getValue(), e.getKey()));
        }
        return out;
    }

    /**
     * 把看得出是官網的搜尋結果移到最前面，其他維持原本的順序。官網常在「徵才 官網」查詢的第 6～9 筆
     * （資誠、勤業眾信、緯創），只取前 {@link ScoreConfig#NAME_QUERY_RESULTS} 筆時會被切掉。
     */
    public List<SearchResult> officialFirst(List<SearchResult> results) {
        List<SearchResult> out = new ArrayList<>(results.stream().filter(this::isOfficial).toList());
        for (SearchResult r : results) if (!out.contains(r)) out.add(r);
        return out;
    }

    private boolean isOfficial(SearchResult r) {
        Node n = new Node(r.url(), 0);
        n.setContent(r.title(), "", r.rawContent());
        String text = TextNormalizer.normalize(r.title() + "\n" + r.content() + "\n" + r.rawContent());
        return kind(n, text, isKorean(text)) == Tree.NamePage.OFFICIAL;
    }

    private static boolean isKorean(String text) {
        return HANGUL.matcher(text).results().limit(ScoreConfig.NAME_FOREIGN_MIN_CHARS).count() >= ScoreConfig.NAME_FOREIGN_MIN_CHARS;
    }

    /** 判斷這一頁和該單位的關係，寫進 tree。等級見 {@link ScoreConfig#nameFactor}。 */
    public void apply(Tree tree, String snippet, int nameLevel, int fieldLevel) {
        Node root = tree.getRoot();
        String text = TextNormalizer.normalize(root.getTitle() + "\n" + root.getHeadText() + "\n" + root.getBodyText()
                + "\n" + (snippet == null ? "" : snippet));
        boolean korean = isKorean(text);
        if (korean) tree.setNonTaiwan(true);
        tree.setNamePage(kind(root, text, korean));
        tree.setNameLevels(nameLevel, fieldLevel);
        tree.setOnlyListed(onlyListed(root));
    }

    /** 名稱只出現在內文：標題、網域都看不出是這個單位。沒有標題的檔案（標題就是網址）判斷不出來，不算。 */
    private boolean onlyListed(Node root) {
        String title = TextNormalizer.normalize(root.getTitle()).strip().toLowerCase(Locale.ROOT);
        if (title.isEmpty() || title.startsWith("http://") || title.startsWith("https://")) return false;
        String host = UrlNormalizer.host(root.getUrl()).toLowerCase(Locale.ROOT);
        if (hostHas(host, hostTokens) || hostHas(host, aliasHosts)) return false;
        return matcher.find(title).isEmpty() && titleWords.stream().noneMatch(title::contains);
    }

    /** 網址的路徑有新聞區（/news/、/newsroom/、/News_Archive/）。 */
    static boolean isNewsUrl(String url) {
        return url != null && NEWS_PATH.matcher(url).find();
    }

    private Tree.NamePage kind(Node root, String text, boolean korean) {
        if (korean) return Tree.NamePage.NONE;
        String host = UrlNormalizer.host(root.getUrl()).toLowerCase(Locale.ROOT);
        // 查的就是這個平台時，它的公司介紹、徵才子網域是官網（about.dcard.tw），論壇本身（www.dcard.tw）不是
        boolean thirdParty = QueryRelevance.hostIn(root.getUrl(), ScoreConfig.NAME_THIRD_PARTY_HOSTS)
                && !(hostHas(host, hostTokens) && ScoreConfig.NAME_COMPANY_SUBDOMAINS.contains(host.split("\\.")[0]));
        boolean news = isNewsUrl(root.getUrl());
        if (!thirdParty && !news) {
            // 同名的國外單位很多（soslab 有韓國公司、miulab 有杭州公司），所以要有台灣的證據
            if (hostHas(host, hostTokens) && (host.endsWith(".tw") || !TAIWAN.find(text).isEmpty())) return Tree.NamePage.OFFICIAL;
            if (hostHas(host, aliasHosts) && !matcher.find(text).isEmpty()) return Tree.NamePage.OFFICIAL;
        }
        if (QueryRelevance.capNote(root) != null) return Tree.NamePage.NONE;   // 心得文、文章提到公司不算
        boolean school = host.endsWith(".edu.tw");
        // 知道官網網域時只認網域：「長榮航空/飛行機師招募」在民航協會網站、「KKday Jobs & Careers」在 jobera.com
        boolean knownSite = !aliasHosts.isEmpty() || !hostTokens.isEmpty();
        if (!knownSite && !thirdParty && !school && !news && isSiteName(root.getTitle())) return Tree.NamePage.OFFICIAL;
        // 查的就是這個平台時，標題最後的「| Dcard」是網站名稱，論壇文章和這家公司無關
        String title = thirdParty && hostHas(host, hostTokens)
                ? QueryRelevance.pageName(TextNormalizer.normalize(root.getTitle())) : root.getTitle();
        boolean inTitle = false;
        for (String seg : QueryRelevance.TITLE_SEPARATOR.split(title)) {
            String s = TextNormalizer.normalize(seg).strip();
            if (matcher.find(s).isEmpty()) continue;
            inTitle = true;
            boolean nameFirst = startsWithName(s)
                    && QueryRelevance.width(s) <= QueryRelevance.width(name) + ScoreConfig.NAME_TITLE_EXTRA_CHARS;
            if (lab && school && nameFirst) return Tree.NamePage.OFFICIAL;   // 學校網站上的老師頁、實驗室頁
            if (JOB.find(s).isEmpty()) continue;
            return nameFirst && !knownSite && !thirdParty && !school && !news ? Tree.NamePage.OFFICIAL : Tree.NamePage.JOBS;
        }
        if (!inTitle) return Tree.NamePage.NONE;
        // 「玉山銀行｜徵才中－104人力銀行」：名稱和徵才詞在不同段
        return JOB.find(TextNormalizer.normalize(title)).isEmpty() ? Tree.NamePage.TITLE : Tree.NamePage.JOBS;
    }

    /**
     * 標題最後一段是網站名稱，而且就是這個單位：「加入王品 - 王品集團」「徵才公告｜moda — 數位發展部 Ministry of…」。
     * 名稱後面只能是英文，或徵才網站的名稱（「統一企業人力資源網」）；「信義房屋房訊知識」是旗下的房市新聞站，不算。
     */
    private boolean isSiteName(String title) {
        String[] segs = QueryRelevance.TITLE_SEPARATOR.split(TextNormalizer.normalize(title));
        if (segs.length < 2) return false;
        String last = segs[segs.length - 1].strip();
        return terms.stream().map(TextNormalizer::normalize).filter(last::startsWith).map(t -> last.substring(t.length()))
                .anyMatch(rest -> rest.chars().allMatch(c -> c < 0x80)
                        || ScoreConfig.NAME_SITE_SUFFIX_WORDS.stream().anyMatch(rest::contains));
    }

    /**
     * 同一個官方網域只有分數最高的一頁拿官網加分，其他頁（FAQ、不同參數的首頁）降為徵才頁，不佔滿前幾名；
     * 有實習職缺行、標題又不同的頁面不受限制。
     * 和徵才無關的官方頁（國衛院的儀器中心、癌症新聞，各在不同子網域）整組結果只留一頁。
     */
    public static void limitOfficialPages(List<Tree> trees) {
        Set<String> seen = new HashSet<>();
        trees.stream().filter(t -> t.getNamePage() == Tree.NamePage.OFFICIAL)
                .sorted(Comparator.comparingDouble(Tree::getRankScore).reversed())
                .forEach(t -> {
                    String host = UrlNormalizer.host(t.getRoot().getUrl()).replaceFirst("^www\\.", "");
                    boolean again = !seen.add(host);
                    boolean sameTitle = !seen.add(host + "\n" + t.getRoot().getTitle());
                    boolean posting = t.getQueryLevel() >= QueryRelevance.ROOT_POSTING;
                    boolean secondOther = !posting && !isJobPage(t.getRoot()) && !seen.add("other");
                    if (sameTitle || (again && !posting) || secondOther) {
                        t.setNamePage(Tree.NamePage.JOBS);
                    }
                });
    }

    private static boolean isJobPage(Node root) {
        return JOB_URL.matcher(root.getUrl()).find() || !JOB.find(TextNormalizer.normalize(root.getTitle())).isEmpty();
    }

    /** 網域有一段就是這個名稱（soslab.nccu.edu.tw、careers.tsmc.com）。 */
    private static boolean hostHas(String host, Set<String> hostTokens) {
        for (String label : host.split("\\.")) if (hostTokens.contains(label.replace("-", ""))) return true;
        return false;
    }

    private boolean startsWithName(String s) {
        return terms.stream().map(TextNormalizer::normalize).anyMatch(s::startsWith);
    }
}
