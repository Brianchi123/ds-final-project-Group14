package com.example.search.core;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * §6.4 年資要求句偵測：每句要求經驗的句子算 1 次（同一句命中多個句型仍只算 1 次）。
 * 句型、例外詞、加分條件都在 {@link ScoreConfig}。輸入文字必須先經過 {@link TextNormalizer#normalize(String)}。
 *
 * <p>判斷一句話：
 * <ol>
 *   <li>含例外詞（不拘、無經驗、up to 1 year…）→ 不扣分。</li>
 *   <li>逐一比對句型；每個命中處再檢查它所在的子句：
 *     <ul>
 *       <li>句型有 clauseContext 時，子句必須含有其中一個詞；</li>
 *       <li>命中處之後、同一子句內出現加分條件（佳、優先、preferred…）→ 這個命中不算。</li>
 *     </ul>
 *   </li>
 *   <li>只要有一個命中通過檢查，這句就是年資要求。</li>
 * </ol>
 */
public final class ExperienceDetector {

    private ExperienceDetector() {
    }

    private record CompiledRule(String name, Pattern pattern, Pattern context) {
    }

    private static final List<CompiledRule> RULES = ScoreConfig.EXP_RULES.stream()
            .map(r -> new CompiledRule(r.name(), Pattern.compile(r.regex()),
                    r.clauseContext() == null ? null : Pattern.compile(r.clauseContext())))
            .toList();

    private static final List<Pattern> EXCEPTIONS = ScoreConfig.EXP_EXCEPTIONS.stream()
            .map(Pattern::compile).toList();

    private static final Pattern PLUS = Pattern.compile(ScoreConfig.EXP_PLUS_MARKER);
    private static final Pattern DELIM = Pattern.compile(ScoreConfig.EXP_CLAUSE_DELIMITER);

    /** 斷句：中英文句末標點、分號、換行；英文句點後面要接空白或結尾，避免切到 "3.5"。 */
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[。！？!?；;\\n]+|\\.(?=\\s|$)");

    public static int count(String normalizedText) {
        if (normalizedText == null || normalizedText.isEmpty()) return 0;
        int n = 0;
        for (String sentence : SENTENCE_SPLIT.split(normalizedText)) {
            if (isRequirement(sentence)) n++;
        }
        return n;
    }

    public static boolean isRequirement(String sentence) {
        return matchedRule(sentence) != null;
    }

    /** 回傳讓這句被判為年資要求的句型名稱；不是年資要求時回傳 null。除錯與測試用。 */
    public static String matchedRule(String sentence) {
        if (sentence == null || sentence.isBlank()) return null;
        for (Pattern ex : EXCEPTIONS) {
            if (ex.matcher(sentence).find()) return null;
        }
        for (CompiledRule rule : RULES) {
            Matcher m = rule.pattern().matcher(sentence);
            while (m.find()) {
                int clauseStart = clauseStart(sentence, m.start());
                int clauseEnd = clauseEnd(sentence, m.end());
                if (rule.context() != null
                        && !rule.context().matcher(sentence.substring(clauseStart, clauseEnd)).find()) {
                    continue;
                }
                if (PLUS.matcher(sentence.substring(m.end(), clauseEnd)).find()) {
                    continue;
                }
                return rule.name();
            }
        }
        return null;
    }

    /** 命中處前面最近一個分隔符號的下一個位置。 */
    private static int clauseStart(String s, int from) {
        int start = 0;
        Matcher d = DELIM.matcher(s);
        while (d.find() && d.end() <= from) start = d.end();
        return start;
    }

    /** 命中處後面第一個分隔符號的位置。 */
    private static int clauseEnd(String s, int from) {
        Matcher d = DELIM.matcher(s);
        return d.find(from) ? d.start() : s.length();
    }
}
