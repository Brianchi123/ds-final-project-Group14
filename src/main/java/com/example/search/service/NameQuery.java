package com.example.search.service;

import com.example.search.core.DictionaryMatcher;
import com.example.search.core.LanguageDetector;
import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.core.UrlNormalizer;

import java.util.ArrayList;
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
            "/(?:" + String.join("|", ScoreConfig.NAME_NEWS_PATHS) + ")(?:[/?#]|$)", Pattern.CASE_INSENSITIVE);
    private static final DictionaryMatcher JOB = new DictionaryMatcher(Map.of("job", ScoreConfig.NAME_JOB_WORDS), false);
    private static final DictionaryMatcher TAIWAN = new DictionaryMatcher(Map.of("tw", ScoreConfig.TAIWAN_WORDS), false);

    private static final String SITE_SUFFIX = " 徵才 官網";
    private static final String LAB_SUFFIX = " 實驗室";

    private final String name;
    private final boolean lab;
    private final Set<String> terms = new LinkedHashSet<>();
    private final Set<String> hostTokens = new LinkedHashSet<>();
    private final Set<String> aliasHosts = new LinkedHashSet<>();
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
            if (name.startsWith(prefix)) aliasHosts.addAll(h);
        });
        matcher = new DictionaryMatcher(Map.of("n", List.copyOf(terms)), false);
    }

    /** 輸入是名稱時回傳 NameQuery；是領域、技能，或好幾個詞時是 empty（照原本的規則）。 */
    public static Optional<NameQuery> of(String query) {
        String q = query.strip().replaceAll("\\s+", " ");
        String core = q;
        boolean lab = false;
        for (String s : ScoreConfig.NAME_LAB_SUFFIXES) {
            if (core.toLowerCase(Locale.ROOT).endsWith(s) && core.length() > s.length()) {
                String head = core.substring(0, core.length() - s.length()).strip();
                if (s.charAt(0) < 128 && !core.substring(0, core.length() - s.length()).endsWith(" ")) continue;
                core = head;
                lab = true;
                break;
            }
        }
        if (core.isEmpty() || core.indexOf(' ') >= 0 || FieldDictionary.isField(core)) return Optional.empty();
        return Optional.of(new NameQuery(core, lab));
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
        }
        return out;
    }

    /** 判斷這一頁和該單位的關係，寫進 tree。 */
    public void apply(Tree tree, String snippet) {
        Node root = tree.getRoot();
        String text = TextNormalizer.normalize(root.getTitle() + "\n" + root.getHeadText() + "\n" + root.getBodyText()
                + "\n" + (snippet == null ? "" : snippet));
        boolean korean = HANGUL.matcher(text).results().limit(ScoreConfig.NAME_FOREIGN_MIN_CHARS).count()
                >= ScoreConfig.NAME_FOREIGN_MIN_CHARS;
        if (korean) tree.setNonTaiwan(true);
        tree.setNamePage(kind(root, text, korean));
    }

    private Tree.NamePage kind(Node root, String text, boolean korean) {
        if (korean) return Tree.NamePage.NONE;
        String host = UrlNormalizer.host(root.getUrl()).toLowerCase(Locale.ROOT);
        boolean thirdParty = QueryRelevance.hostIn(root.getUrl(), ScoreConfig.NAME_THIRD_PARTY_HOSTS);
        boolean news = NEWS_PATH.matcher(root.getUrl()).find();
        if (!thirdParty && !news) {
            // 同名的國外單位很多（soslab 有韓國公司、miulab 有杭州公司），所以要有台灣的證據
            if (hostHas(host, hostTokens) && (host.endsWith(".tw") || !TAIWAN.find(text).isEmpty())) return Tree.NamePage.OFFICIAL;
            if (hostHas(host, aliasHosts) && !matcher.find(text).isEmpty()) return Tree.NamePage.OFFICIAL;
        }
        if (QueryRelevance.capNote(root) != null) return Tree.NamePage.NONE;   // 心得文、文章提到公司不算
        boolean school = host.endsWith(".edu.tw");
        boolean inTitle = false;
        for (String seg : QueryRelevance.TITLE_SEPARATOR.split(root.getTitle())) {
            String s = TextNormalizer.normalize(seg).strip();
            if (matcher.find(s).isEmpty()) continue;
            inTitle = true;
            boolean nameFirst = startsWithName(s)
                    && QueryRelevance.width(s) <= QueryRelevance.width(name) + ScoreConfig.NAME_TITLE_EXTRA_CHARS;
            if (lab && school && nameFirst) return Tree.NamePage.OFFICIAL;   // 學校網站上的老師頁、實驗室頁
            if (JOB.find(s).isEmpty()) continue;
            return nameFirst && !thirdParty && !school && !news ? Tree.NamePage.OFFICIAL : Tree.NamePage.JOBS;
        }
        if (!inTitle) return Tree.NamePage.NONE;
        // 「玉山銀行｜徵才中－104人力銀行」：名稱和徵才詞在不同段
        return JOB.find(TextNormalizer.normalize(root.getTitle())).isEmpty() ? Tree.NamePage.TITLE : Tree.NamePage.JOBS;
    }

    /**
     * 同一個官方網域只有分數最高的一頁拿官網加分，其他頁（FAQ、不同參數的首頁）降為徵才頁，不佔滿前幾名；
     * 有實習職缺行、標題又不同的頁面不受限制。
     */
    public static void limitOfficialPages(List<Tree> trees) {
        Set<String> seen = new HashSet<>();
        trees.stream().filter(t -> t.getNamePage() == Tree.NamePage.OFFICIAL)
                .sorted(Comparator.comparingDouble(Tree::getRankScore).reversed())
                .forEach(t -> {
                    String host = UrlNormalizer.host(t.getRoot().getUrl()).replaceFirst("^www\\.", "");
                    boolean again = !seen.add(host);
                    boolean sameTitle = !seen.add(host + "\n" + t.getRoot().getTitle());
                    if (sameTitle || (again && t.getQueryLevel() < QueryRelevance.ROOT_POSTING)) {
                        t.setNamePage(Tree.NamePage.JOBS);
                    }
                });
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
