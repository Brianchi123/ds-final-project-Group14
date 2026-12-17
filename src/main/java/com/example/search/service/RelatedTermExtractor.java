package com.example.search.service;

import com.example.search.core.Keyword;
import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * §4.4 從本輪排序前 10 名的網頁擷取相關詞（Tavily 不回傳相關搜尋，所以自己從內容推導）。
 * <ol>
 *   <li>收集前 {@link ScoreConfig#RELATED_TOP_TREES} 棵樹的 root 與 depth 1 頁面的 title、h1～h3、內文。</li>
 *   <li>候選詞：中文是連續 2～4 個漢字的 n-gram；英文是轉小寫後 1～2 個單字的片語（含停用詞的不算）。</li>
 *   <li>df_top(t) = t 出現在前 10 名中幾個不同的網站（樹）；只保留 df_top ≥ {@link ScoreConfig#RELATED_MIN_DF}。
 *       2026-12-06 實測「行銷」：按網頁算時前 8 個是「政策、管理、研究、葡萄牙…」（同一網站的導覽列、頁尾重複計算），
 *       按網站算是「ai、品牌、工具、教育、數位、數據…」。</li>
 *   <li>長詞和它包含的短詞 df 相同時，只保留長詞（保留「數位行銷」，丟掉「數位行」）。</li>
 *   <li>過濾：查詢本身的詞、關鍵字表的詞、地區與期別字典的詞、純數字、中文停用詞。
 *       候選詞拿掉這些已知詞之後剩不到 2 個字（例如「行銷實習」= 查詢詞 + 關鍵字）也丟掉。
 *       中文候選詞開頭或結尾是虛字、量詞（{@link ScoreConfig#RELATED_ZH_EDGE_CHARS}，「的工」「個月」）也丟掉。</li>
 *   <li>依 df_top 由高到低，同分時字數多的在前，取前 {@link ScoreConfig#RELATED_MAX_TERMS} 個。</li>
 * </ol>
 */
public class RelatedTermExtractor {

    public record Term(String term, int df) {
    }

    private static final Pattern HAN_RUN = Pattern.compile("\\p{IsHan}+");
    /** 英文片語只在同一段連續文字內組合（標點、換行、漢字都會斷開）。 */
    private static final Pattern EN_SEGMENT = Pattern.compile("[a-z0-9][a-z0-9+#.'\\- ]*");
    private static final Pattern EN_WORD = Pattern.compile("[a-z][a-z0-9+#]*(?:[.\\-][a-z0-9+#]+)*");

    /** 關鍵字表、地區、期別字典的詞（正規化後）。 */
    private static final Set<String> DICTIONARY_TERMS = dictionaryTerms();

    /**
     * @param ranked     本輪排序後的樹
     * @param queryTerms 查詢本身的詞（輸入、字典翻譯、點選的相關詞），這些詞不會被當成相關詞
     */
    public List<Term> extract(List<Tree> ranked, Collection<String> queryTerms) {
        // df 以「不同的網站（樹）」計算：同一棵樹的 root 與子頁共用導覽列、頁尾，按網頁算時一個網站就能讓 df 到 6
        Map<String, Integer> df = new HashMap<>();
        for (Tree t : ranked.subList(0, Math.min(ranked.size(), ScoreConfig.RELATED_TOP_TREES))) {
            Set<String> site = new HashSet<>();
            for (String page : pages(List.of(t))) site.addAll(candidates(page));
            for (String x : site) df.merge(x, 1, Integer::sum);
        }

        List<String> frequent = new ArrayList<>();
        for (Map.Entry<String, Integer> e : df.entrySet()) {
            if (e.getValue() >= ScoreConfig.RELATED_MIN_DF) frequent.add(e.getKey());
        }
        Set<String> shadowed = shadowedByLonger(frequent, df);
        frequent.removeIf(shadowed::contains);

        Set<String> known = new HashSet<>(DICTIONARY_TERMS);
        for (String q : queryTerms) {
            String n = TextNormalizer.normalize(q);
            known.add(n);
            for (String part : n.split("\\s+")) if (!part.isEmpty()) known.add(part);
        }

        List<Term> terms = new ArrayList<>();
        for (String s : frequent) {
            if (!isNoise(s, known)) terms.add(new Term(s, df.get(s)));
        }
        terms.sort(Comparator.comparingInt(Term::df).reversed()
                .thenComparing(Comparator.comparingInt((Term t) -> t.term().length()).reversed())
                .thenComparing(Term::term));
        return terms.size() > ScoreConfig.RELATED_MAX_TERMS ? terms.subList(0, ScoreConfig.RELATED_MAX_TERMS) : terms;
    }

    /** 前 N 棵樹的 root 與 depth 1 頁面（有內容的），每頁一段正規化後的文字。 */
    static List<String> pages(List<Tree> ranked) {
        List<String> pages = new ArrayList<>();
        for (Tree t : ranked.subList(0, Math.min(ranked.size(), ScoreConfig.RELATED_TOP_TREES))) {
            Node root = t.getRoot();
            if (root.isFetched()) pages.add(text(root));
            for (Node c : root.getChildren()) {
                if (c.isFetched()) pages.add(text(c));
            }
        }
        return pages;
    }

    /** 一個頁面的所有候選詞（同一頁出現多次只算一次）。 */
    static Set<String> candidates(String normalizedText) {
        Set<String> out = new HashSet<>();
        Matcher han = HAN_RUN.matcher(normalizedText);
        while (han.find()) {
            String run = han.group();
            for (int n = ScoreConfig.RELATED_ZH_MIN_LEN; n <= ScoreConfig.RELATED_ZH_MAX_LEN; n++) {
                for (int i = 0; i + n <= run.length(); i++) out.add(run.substring(i, i + n));
            }
        }
        Matcher seg = EN_SEGMENT.matcher(normalizedText);
        while (seg.find()) {
            List<String> words = new ArrayList<>();
            Matcher w = EN_WORD.matcher(seg.group());
            while (w.find()) words.add(w.group());
            for (int i = 0; i < words.size(); i++) {
                for (int n = 1; n <= ScoreConfig.RELATED_EN_MAX_WORDS && i + n <= words.size(); n++) {
                    List<String> phrase = words.subList(i, i + n);
                    if (phrase.stream().anyMatch(ScoreConfig.RELATED_EN_STOPWORDS::contains)) break;
                    out.add(String.join(" ", phrase));
                }
            }
        }
        return out;
    }

    /**
     * 被更長、df 相同的候選詞包含的短詞（它只是長詞的一部分）。
     * 從每個長詞列舉它的子字串（中文）或單字（英文），而不是兩兩比較，候選詞很多時也夠快。
     */
    static Set<String> shadowedByLonger(Collection<String> frequent, Map<String, Integer> df) {
        Set<String> shadowed = new HashSet<>();
        for (String l : frequent) {
            int d = df.get(l);
            List<String> parts = new ArrayList<>();
            if (isHan(l)) {
                for (int n = ScoreConfig.RELATED_ZH_MIN_LEN; n < l.length(); n++) {
                    for (int i = 0; i + n <= l.length(); i++) parts.add(l.substring(i, i + n));
                }
            } else if (l.contains(" ")) {
                parts.addAll(List.of(l.split(" ")));
            }
            for (String p : parts) {
                Integer pd = df.get(p);
                if (pd != null && pd == d) shadowed.add(p);
            }
        }
        return shadowed;
    }

    /** 純數字、開頭或結尾是虛字、含停用詞、是已知詞的一部分、或拿掉已知詞後剩不到 2 個字。 */
    static boolean isNoise(String s, Set<String> known) {
        if (s.matches("[0-9.+#\\-]+")) return true;
        if (isHan(s)) {
            if (ScoreConfig.RELATED_ZH_EDGE_CHARS.indexOf(s.charAt(0)) >= 0
                    || ScoreConfig.RELATED_ZH_EDGE_CHARS.indexOf(s.charAt(s.length() - 1)) >= 0) return true;
            for (String stop : ScoreConfig.RELATED_ZH_STOPWORDS) if (s.contains(stop)) return true;
            String rest = s;
            for (String k : known) {
                if (k.contains(s)) return true;
                if (isHan(k)) rest = rest.replace(k, "");
            }
            return rest.length() < 2;
        }
        // 英文：每個單字都是已知詞（或已知片語的一部分）就丟掉，例如 "marketing intern"
        Set<String> knownWords = new HashSet<>();
        for (String k : known) {
            if (!isHan(k)) knownWords.addAll(List.of(k.split("\\s+")));
        }
        if (known.contains(s)) return true;
        for (String w : s.split(" ")) {
            if (!knownWords.contains(w) && w.length() >= 2) return false;
        }
        return true;
    }

    private static boolean isHan(String s) {
        return s.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN);
    }

    private static String text(Node n) {
        return TextNormalizer.normalize(n.getTitle() + "\n" + n.getHeadText() + "\n" + n.getBodyText());
    }

    private static Set<String> dictionaryTerms() {
        Set<String> s = new LinkedHashSet<>();
        for (Keyword k : ScoreConfig.KEYWORDS) s.add(TextNormalizer.normalize(k.term()));
        for (List<String> syn : ScoreConfig.REGION_SYNONYMS.values()) {
            for (String t : syn) s.add(TextNormalizer.normalize(t));
        }
        for (List<String> syn : ScoreConfig.PERIOD_SYNONYMS.values()) {
            for (String t : syn) {
                if (!t.matches(".*[.{}\\[\\]].*")) s.add(TextNormalizer.normalize(t));   // regex 的同義詞略過
            }
        }
        return s;
    }
}
