package com.example.search.service;

import com.example.search.core.DictionaryMatcher;
import com.example.search.core.LanguageDetector;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Node;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.core.UrlNormalizer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * §6.11 查詢相關度：點進去的頁面上，有沒有「和查詢有關的實習」。
 * <ul>
 *   <li>查詢詞 = 輸入本身，加上 FieldDictionary 的翻譯（「行銷」→ 行銷、marketing）。</li>
 *   <li>職缺行：同一行同時有查詢詞和實習詞（{@link ScoreConfig#POSTING_WORDS}），
 *       例如「電商與數位行銷實習生」「Marketing Intern」。行 = 標題依「|」「 - 」切開的每一段、每個 h1～h3、內文的每一行。
 *       「企業實習 | 逢甲大學-行銷學系」切開後，「行銷」只在網站名稱那一段，不算。</li>
 *   <li>3：root（使用者點進去看到的頁面）有職缺行。</li>
 *   <li>2：只有 depth 1 子頁面有職缺行（要再點一次）。</li>
 *   <li>1：有提到查詢詞，但沒有和實習詞在同一行（root、子頁、Tavily 摘要）。</li>
 *   <li>0：都沒有。</li>
 * </ul>
 * root 讀不到、改用 Tavily 內容計分時，同樣規則套在 Tavily 的標題與摘要上，但內容沒辦法驗證，
 * 排序時再乘 {@link ScoreConfig#UNVERIFIED_FACTOR}（見 {@link Tree#getRankFactor()}）。
 * 比對規則同關鍵字（NFKC、不分大小寫、英文字邊界）。
 * <p>
 * 例外：
 * <ul>
 *   <li>多個詞的輸入（「nvidia 行銷」）：整串不是字典裡的領域時，依空白切成幾個詞，每個詞各自算等級，取最低的。</li>
 *   <li>排除詞（{@link FieldDictionary#excludedTerms}）：「行政院」「行政區」長詞優先比對掉，不算「行政」。</li>
 *   <li>心得文：root 標題有 {@link ScoreConfig#ESSAY_WORDS}、沒有 {@link ScoreConfig#RECRUIT_WORDS}，最高只算 1。</li>
 *   <li>文章頁：root 網址是部落格、專欄路徑或文章平台（{@link ScoreConfig#ARTICLE_PATH_SEGMENTS}、
 *       {@link ScoreConfig#ARTICLE_HOSTS}），標題沒有招募詞時最高只算 1。</li>
 *   <li>薪資情報頁：root 標題有 {@link ScoreConfig#SALARY_PAGE_WORDS}（比薪水「實習生 薪水情報」），最高只算 1。</li>
 *   <li>相似工作推薦頁：root 標題有 {@link ScoreConfig#SIMILAR_JOBS_WORDS}（104「與「X」相似的工作」），最高只算 1。</li>
 * </ul>
 */
public class QueryRelevance {

    public static final int ROOT_POSTING = 3;
    public static final int CHILD_POSTING = 2;
    public static final int MENTION = 1;
    public static final int ABSENT = 0;

    /** 標題的分隔符號：「頁面名稱 | 網站名稱」「頁面名稱 - 網站名稱」。 */
    static final Pattern TITLE_SEPARATOR = Pattern.compile("\\s[|｜\\-–—]\\s|[|｜]");
    private static final DictionaryMatcher POSTING =
            new DictionaryMatcher(Map.of("intern", ScoreConfig.POSTING_WORDS), false);
    private static final DictionaryMatcher ESSAY =
            new DictionaryMatcher(Map.of("essay", ScoreConfig.ESSAY_WORDS), false);
    private static final DictionaryMatcher RECRUIT =
            new DictionaryMatcher(Map.of("recruit", ScoreConfig.RECRUIT_WORDS), false);
    private static final DictionaryMatcher SIMILAR =
            new DictionaryMatcher(Map.of("similar", ScoreConfig.SIMILAR_JOBS_WORDS), false);
    private static final DictionaryMatcher SALARY =
            new DictionaryMatcher(Map.of("salary", ScoreConfig.SALARY_PAGE_WORDS), false);
    private static final DictionaryMatcher SCHOOL =
            new DictionaryMatcher(Map.of("school", ScoreConfig.SCHOOL_PROGRAM_WORDS), false);
    private static final Pattern DEPARTMENT = Pattern.compile(ScoreConfig.DEPARTMENT_PATTERN);
    static final String ESSAY_NOTE = "心得文";
    static final String ARTICLE_NOTE = "文章";
    static final String PAID_NOTE = "付費實習方案";
    static final String SIMILAR_NOTE = "相似工作推薦";
    static final String SALARY_NOTE = "薪資情報";
    static final String SCHOOL_NOTE = "實習制度說明";
    /** 比對結果裡代表查詢詞的名稱；排除詞用 {@link #EXCLUDED}，比對到也不算。 */
    private static final String QUERY = "q";
    private static final String EXCLUDED = "x";

    /** 每個詞一個 matcher；單一詞的輸入只有一個。 */
    private final List<DictionaryMatcher> matchers = new ArrayList<>();
    /** 和 matchers 一一對應：這個詞是不是技能詞（{@link ScoreConfig#SKILL_TERMS}）。 */
    private final List<Boolean> skills = new ArrayList<>();
    private final String display;
    /** §6.13 輸入是公司、機構或實驗室名稱時才有。 */
    private final Optional<NameQuery> name;
    /** 名稱是第幾個 matcher；-1 表示不是名稱查詢。 */
    private int nameIndex = -1;

    public QueryRelevance(String query) {
        this.name = NameQuery.of(query);
        List<String> words = words(query);
        for (String word : words) {
            Map<String, List<String>> dict = new LinkedHashMap<>();
            Set<String> terms = termsOf(word);
            boolean isName = name.isPresent() && (words.size() == 1 || word.equals(name.get().name()));
            if (isName) {
                terms.addAll(name.get().terms());
                nameIndex = matchers.size();
            }
            dict.put(QUERY, List.copyOf(terms));
            List<String> excluded = FieldDictionary.excludedTerms(word);
            if (!excluded.isEmpty()) dict.put(EXCLUDED, excluded);
            matchers.add(new DictionaryMatcher(dict, false));
            skills.add(ScoreConfig.SKILL_TERMS.contains(TextNormalizer.normalize(word).strip()));
        }
        this.display = query.strip().replaceAll("\\s+", " ");
    }

    /**
     * 輸入要分開比對的詞：整串是字典裡的領域（「software engineering」「data analyst」）時不切，
     * 否則依空白切開（「nvidia 行銷」→ nvidia、行銷）。
     */
    static List<String> words(String query) {
        String q = query.strip().replaceAll("\\s+", " ");
        if (q.indexOf(' ') < 0 || isDictionaryField(q)) return List.of(q);
        return List.of(q.split(" "));
    }

    private static boolean isDictionaryField(String q) {
        return FieldDictionary.relevanceTerms(q).isPresent()
                || FieldDictionary.lookupEnglish(q).isPresent() || FieldDictionary.lookupChinese(q).isPresent();
    }

    /** 所有比對詞（各個詞的比對詞合在一起），用來排除相關詞裡的查詢本身。 */
    public static Set<String> terms(String query) {
        Set<String> all = new LinkedHashSet<>();
        for (String w : words(query)) all.addAll(termsOf(w));
        return all;
    }

    /**
     * 一個詞的比對詞：詞本身 + 字典翻譯；{@link FieldDictionary#relevanceTerms} 有列的領域改用那份比對詞
     * （例如「行政」不用 administration，避免比對到機關名稱）。
     */
    private static Set<String> termsOf(String word) {
        Set<String> terms = new LinkedHashSet<>();
        terms.add(word);
        Optional<List<String>> override = FieldDictionary.relevanceTerms(word);
        if (override.isPresent()) {
            terms.addAll(override.get());
            return terms;
        }
        (LanguageDetector.containsHan(word) ? FieldDictionary.lookupEnglish(word) : FieldDictionary.lookupChinese(word))
                .ifPresent(terms::add);
        return terms;
    }

    /** 計算並寫進 tree（等級，以及降級的原因）。 */
    public int apply(Tree tree, String tavilySnippet) {
        int raw = rawLevel(tree, tavilySnippet);
        String note = raw > MENTION ? capNote(tree.getRoot()) : null;
        int level = note != null ? MENTION : raw;
        tree.setQueryLevel(level);
        name.ifPresent(n -> {
            int field = matchers.size() == 1 ? Tree.NO_FIELD : ROOT_POSTING;
            for (int i = 0; i < matchers.size(); i++) {
                if (i != nameIndex) field = Math.min(field, level(matchers.get(i), skills.get(i), tree, tavilySnippet));
            }
            n.apply(tree, tavilySnippet, level(matchers.get(nameIndex), false, tree, tavilySnippet), field);
        });
        tree.setCapNote(note);
        return level;
    }

    public int level(Tree tree, String tavilySnippet) {
        int raw = rawLevel(tree, tavilySnippet);
        return raw > MENTION && capNote(tree.getRoot()) != null ? MENTION : raw;
    }

    /** 標題是心得文、相似工作推薦頁或學校的實習制度說明頁，或網址是文章頁時回傳原因，否則 null。 */
    static String capNote(Node root) {
        return capNote(root.getTitle(), root.getUrl(), root.getHeadText() + "\n" + root.getBodyText());
    }

    /**
     * 只看標題與網址就知道是心得文或文章頁（{@link #capNote} 的前兩條）。§5.3 合併候選時排到最後。
     */
    public static boolean isArticlePage(String title, String url) {
        if (isEssay(title)) return true;
        String t = TextNormalizer.normalize(title == null ? "" : title);
        return isArticleUrl(url) && RECRUIT.find(pageName(t)).isEmpty();
    }

    static String capNote(String title, String url, String body) {
        if (isEssay(title)) return ESSAY_NOTE;
        String t = TextNormalizer.normalize(title == null ? "" : title);
        if (isArticleUrl(url) && RECRUIT.find(pageName(t)).isEmpty()) return ARTICLE_NOTE;
        if (hostIn(url, ScoreConfig.PAID_PROGRAM_HOSTS)) return PAID_NOTE;
        if (!SIMILAR.find(t).isEmpty()) return SIMILAR_NOTE;
        if (!SALARY.find(t).isEmpty()) return SALARY_NOTE;
        if (!SCHOOL.find(t).isEmpty() && RECRUIT.find(t).isEmpty()) return SCHOOL_NOTE;
        if (isDepartmentProgramPage(t, body)) return SCHOOL_NOTE;
        return null;
    }

    /** 每個詞各自的等級取最低：「nvidia 行銷」要 nvidia 和行銷都對得上。 */
    private int rawLevel(Tree tree, String tavilySnippet) {
        int min = ROOT_POSTING;
        for (int i = 0; i < matchers.size(); i++) {
            min = Math.min(min, level(matchers.get(i), skills.get(i), tree, tavilySnippet));
        }
        return min;
    }

    private static int level(DictionaryMatcher m, boolean skill, Tree tree, String tavilySnippet) {
        Node root = tree.getRoot();
        if (posting(m, skill, root)) return ROOT_POSTING;
        boolean child = false;
        StringBuilder all = new StringBuilder(text(root)).append('\n')
                .append(tavilySnippet == null ? "" : tavilySnippet);
        for (Node c : root.getChildren()) {
            if (!c.isFetched()) continue;
            if (posting(m, skill, c)) child = true;
            all.append('\n').append(text(c));
        }
        if (child) return CHILD_POSTING;
        return hit(m, TextNormalizer.normalize(all.toString())) ? MENTION : ABSENT;
    }

    /**
     * 標題像心得、面試分享、問答文，而且沒有招募詞。只看頁面名稱，不看網站名稱；
     * 招募詞只看頁面名稱的前 {@link ScoreConfig#POSTING_LINE_MAX_CHARS} 字：Instagram 貼文的標題是整段內文，
     * 2026-12-23「設計」第 1 名「今年暑假，我來到台灣設計研究院展開了為期兩個月的實習之旅！…實習生招募流程」
     * 的「招募」在第 70 字，是心得內容，不是招募公告。
     */
    static boolean isEssay(String title) {
        String t = pageName(TextNormalizer.normalize(title == null ? "" : title));
        String head = t.codePointCount(0, t.length()) > ScoreConfig.POSTING_LINE_MAX_CHARS
                ? t.substring(0, t.offsetByCodePoints(0, ScoreConfig.POSTING_LINE_MAX_CHARS)) : t;
        return !ESSAY.find(t).isEmpty() && RECRUIT.find(head).isEmpty();
    }

    /**
     * 標題去掉最後一段網站名稱（「頁面名稱 | 網站名稱」）；只有一段時原樣回傳。
     * 2026-12-17：Yourator 專欄文的標題都以「｜Yourator 職涯平台專欄｜找工作、求職、徵才」結尾，
     * 網站名稱的「徵才」讓心得文被當成招募公告。
     */
    static String pageName(String normalizedTitle) {
        String[] parts = TITLE_SEPARATOR.split(normalizedTitle);
        if (parts.length < 2) return normalizedTitle;
        return String.join(" | ", java.util.Arrays.copyOf(parts, parts.length - 1));
    }

    /** 網址的路徑有文章段落（/blog/、/articles/…），或網域是文章平台（medium.com…）。 */
    static boolean isArticleUrl(String url) {
        if (url == null || url.isBlank()) return false;
        if (hostIn(url, ScoreConfig.ARTICLE_HOSTS)) return true;
        // 不用 URI：Tavily 的網址可能有沒編碼的中文或空白
        String rest = url.strip();
        int scheme = rest.indexOf("://");
        if (scheme >= 0) rest = rest.substring(scheme + 3);
        int slash = rest.indexOf('/');
        if (slash < 0) return false;
        String path = rest.substring(slash).split("[?#]", 2)[0];
        for (String seg : path.toLowerCase(Locale.ROOT).split("/")) {
            if (ScoreConfig.ARTICLE_PATH_SEGMENTS.contains(seg)) return true;
        }
        return false;
    }

    /** 行的長度：全形字算 1，半形字（ASCII）算 {@link ScoreConfig#POSTING_LINE_HALF_WIDTH}。 */
    static double width(String s) {
        return s.codePoints().mapToDouble(c -> c < 0x80 ? ScoreConfig.POSTING_LINE_HALF_WIDTH : 1).sum();
    }

    /**
     * 系所的實習制度說明頁：標題有系所名稱、沒有招募詞，內文的招募詞（{@link ScoreConfig#DEPARTMENT_BOARD_WORDS}）
     * 少於 {@link ScoreConfig#DEPARTMENT_BOARD_MIN_WORDS} 種。內文招募詞多的是系辦轉知的徵才公告或實習訊息版，不算。
     */
    static boolean isDepartmentProgramPage(String normalizedTitle, String body) {
        if (!DEPARTMENT.matcher(normalizedTitle).find() || !RECRUIT.find(normalizedTitle).isEmpty()) return false;
        if (ScoreConfig.DEPARTMENT_POST_MARKS.stream().anyMatch(normalizedTitle::contains)) return false;
        String b = TextNormalizer.normalize(body == null ? "" : body).toLowerCase(Locale.ROOT);
        long kinds = ScoreConfig.DEPARTMENT_BOARD_WORDS.stream().filter(b::contains).count();
        return kinds < ScoreConfig.DEPARTMENT_BOARD_MIN_WORDS;
    }

    /**
     * 系所的公告彙整頁：標題只有系所名稱，內文招募詞很多（輔仁會計系的實習訊息版）。
     * 一頁有很多則公告，其中一則的截止日不能代表整頁過期（§6.12）。
     */
    public static boolean isDepartmentBoard(Node root) {
        String t = TextNormalizer.normalize(root.getTitle());
        if (!DEPARTMENT.matcher(t).find() || !RECRUIT.find(t).isEmpty() || !POSTING.find(t).isEmpty()) return false;
        if (ScoreConfig.DEPARTMENT_POST_MARKS.stream().anyMatch(t::contains)) return false;
        return !isDepartmentProgramPage(t, root.getHeadText() + "\n" + root.getBodyText());
    }

    /** 網域是清單裡的網域或其子網域。 */
    static boolean hostIn(String url, List<String> hosts) {
        if (url == null || url.isBlank()) return false;
        String host = UrlNormalizer.host(url).toLowerCase(Locale.ROOT);
        for (String h : hosts) {
            if (host.equals(h) || host.endsWith("." + h)) return true;
        }
        return false;
    }

    /** 有沒有一行同時出現查詢詞和實習詞。 */
    boolean hasPostingLine(Node n) {
        for (DictionaryMatcher m : matchers) {
            if (!hasPostingLine(m, n)) return false;
        }
        return true;
    }

    /** 職稱同時有查詢詞與實習詞（§5.4 從實習站的列表挑職缺）。只有職稱，所以技能詞也要直接寫在職稱裡。 */
    boolean isPostingTitle(String job) {
        String t = TextNormalizer.normalize(job).strip();
        return !POSTING.find(t).isEmpty() && matchers.stream().allMatch(m -> hit(m, t));
    }

    /** 技能詞：頁面有實習職缺行（任何職稱）、內文有這個技能就算；其他詞要在同一行。 */
    private static boolean posting(DictionaryMatcher m, boolean skill, Node n) {
        if (!skill) return hasPostingLine(m, n);
        return hasPostingLine(null, n) && hit(m, TextNormalizer.normalize(text(n)));
    }

    /** m 是 null 時只看實習詞（不限查詢詞）。 */
    private static boolean hasPostingLine(DictionaryMatcher m, Node n) {
        List<String> lines = new ArrayList<>(List.of(TITLE_SEPARATOR.split(n.getTitle())));
        lines.addAll(List.of(n.getHeadText().split("\n")));
        lines.addAll(List.of(n.getBodyText().split("\n")));
        // Tavily 摘要沒有分行（整段是一行），長度限制只套用在真的讀到的網頁
        boolean limit = n.getFallback() == null;
        for (String line : lines) {
            String t = TextNormalizer.normalize(line).strip();
            if (limit && width(t) > ScoreConfig.POSTING_LINE_MAX_CHARS) continue;
            if ((m == null || hit(m, t)) && !POSTING.find(t).isEmpty()) return true;
        }
        return false;
    }

    private static String text(Node n) {
        return n.getTitle() + "\n" + n.getHeadText() + "\n" + n.getBodyText();
    }

    /** 結果上的標籤；root 讀不到時註明是依搜尋摘要判斷。 */
    public String tag(int level, boolean unverified) {
        return tag(level, null, unverified);
    }

    /** 名稱查詢（§6.13）的官網、徵才頁直接寫出來；其他同 {@link #tag(int, String, boolean)}。 */
    public String tag(Tree t) {
        String base = tag(t.getQueryLevel(), t.getCapNote(), t.isUnverified());
        if (t.getNamePage() == Tree.NamePage.OFFICIAL) {
            return t.getQueryLevel() == ROOT_POSTING ? base + "・官方網站" : "「" + name.map(NameQuery::name).orElse(display) + "」官方網站";
        }
        if (t.getNamePage() == Tree.NamePage.JOBS && t.getQueryLevel() < CHILD_POSTING) return "「" + name.map(NameQuery::name).orElse(display) + "」徵才頁";
        return base;
    }

    /** 同上；因為心得文、相似工作推薦頁、實習制度說明頁被降級時註明（capNote）。 */
    public String tag(int level, String capNote, boolean unverified) {
        String t = switch (level) {
            case ROOT_POSTING -> "有「" + display + "」實習";
            case CHILD_POSTING -> "子頁有「" + display + "」實習";
            case MENTION -> "提到「" + display + "」";
            default -> "未提到「" + display + "」";
        };
        List<String> notes = new ArrayList<>();
        if (capNote != null) notes.add(capNote);
        if (unverified) notes.add("網頁讀不到，依搜尋摘要");
        return notes.isEmpty() ? t : t + "（" + String.join("；", notes) + "）";
    }

    /** 文字裡有查詢詞（排除詞長詞優先比對掉，不算）。 */
    private static boolean hit(DictionaryMatcher m, String normalizedText) {
        return m.find(normalizedText).contains(QUERY);
    }
}
