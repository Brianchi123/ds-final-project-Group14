package com.example.search.service;

import com.example.search.core.TextNormalizer;

import com.example.search.core.ScoreConfig;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * §6.12 可能已過期的公告：標題裡最大的年份早於今年。
 * <ul>
 *   <li>西元：2010～2039（「2025年暑期實習生」「Summer 2027」）。</li>
 *   <li>民國：三位數加「年」「年度」（「111年實習」→ 2022）；加「學年」「學年度」時算到隔年
 *       （114 學年是 2025 年 8 月到 2026 年 7 月 → 2026）。</li>
 * </ul>
 * 一個標題有好幾個年份時取最大的（「2026 外商實習…2027 實習在收」算 2027）。
 * <p>
 * 內文（{@link #closedNote}）：有「停止招募」，或截止日已過（見 {@link ScoreConfig#DEADLINE_WORDS}）。
 */
public final class ExpiryDetector {

    private static final Pattern AD = Pattern.compile("(?<!\\d)(20[1-3]\\d)(?!\\d)");
    private static final Pattern ROC = Pattern.compile("(?<!\\d)(1[0-4]\\d)\\s*(學年度|學年|年度|年)");
    private static final int ROC_OFFSET = 1911;

    private ExpiryDetector() {
    }

    /** 標題裡最大的年份（西元）；沒有年份時是 0。 */
    public static int latestYear(String title) {
        if (title == null || title.isBlank()) return 0;
        String t = TextNormalizer.normalize(title);
        int max = 0;
        Matcher m = AD.matcher(t);
        while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
        m = ROC.matcher(t);
        while (m.find()) {
            int year = Integer.parseInt(m.group(1)) + ROC_OFFSET + (m.group(2).startsWith("學年") ? 1 : 0);
            max = Math.max(max, year);
        }
        return max;
    }

    /** 網址裡的日期：20050902（後面可以接流水號）、/2019/、/2019-03-05。單獨的四位數可能是文章編號，不算。 */
    private static final Pattern URL_DATE =
            Pattern.compile("(?<!\\d)(20[0-3]\\d)(?:(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])|/|-\\d)");

    /** 新聞區網址裡最大的年份（/News_Archive/…20050902）；不是新聞區或沒有日期時是 0。 */
    static int newsYear(String url) {
        if (!NameQuery.isNewsUrl(url)) return 0;
        int max = 0;
        Matcher m = URL_DATE.matcher(url);
        while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
        return max;
    }

    /** 標題的年份早於今年時回傳那個年份；標題沒有年份時看新聞區的網址。0 表示沒有過期。 */
    public static int expiredYear(String title, String url, int currentYear) {
        int year = latestYear(title);
        if (year == 0) year = newsYear(url);
        return year > 0 && year < currentYear ? year : 0;
    }

    /**
     * 完整日期：2026/05/08、2026-5-8、2026.05.08、2026 年 5 月 8 日、116年1月31日、April 15, 2026、15 April 2026。
     * 民國年只認「年」：頁尾的更新日期「115-12-24」不算。
     */
    private static final Pattern NUMERIC_DATE =
            Pattern.compile("(?<!\\d)(20[1-3]\\d\\s*[/.\\-年]|1[0-4]\\d\\s*年)\\s*(\\d{1,2})\\s*[/.\\-月]\\s*(\\d{1,2})(?!\\d)");
    private static final Pattern EN_DATE = Pattern.compile(
            "(?<![a-z])(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(20[1-3]\\d)"
                    + "|(?<!\\d)(\\d{1,2})\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?,?\\s+(20[1-3]\\d)");
    private static final Pattern INTERN_END = Pattern.compile(ScoreConfig.INTERN_END_PATTERN);
    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("apr", 4), Map.entry("may", 5),
            Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("aug", 8), Map.entry("sep", 9), Map.entry("sept", 9),
            Map.entry("oct", 10), Map.entry("nov", 11), Map.entry("dec", 12));

    /**
     * 內文看起來已經不收人時回傳原因（「停止招募」「2026/05/08 截止」「2026/09/30 實習結束」），否則 null。
     * 截止日：{@link ScoreConfig#DEADLINE_WORDS} 後面 {@link ScoreConfig#DEADLINE_WINDOW_CHARS} 字內的完整日期，取最晚的；
     * 早於 today、而且頁面上沒有 today 以後的完整日期才算（「報名：2026/12/01～2027/01/15」不算過期）。
     */
    public static String closedNote(String body, LocalDate today) {
        if (body == null || body.isBlank()) return null;
        String t = TextNormalizer.normalize(body).toLowerCase(Locale.ROOT);
        for (String w : ScoreConfig.CLOSED_WORDS) {
            if (t.contains(w)) return w;
        }
        Matcher end = INTERN_END.matcher(t);
        if (end.find()) {
            LocalDate d = date(String.valueOf(Integer.parseInt(end.group(1)) + ROC_OFFSET), end.group(2), end.group(3));
            if (d != null && d.isBefore(today)) return format(d) + " 實習結束";
        }
        t = withoutInternPeriod(t);
        LocalDate latestDeadline = null;
        LocalDate posted = null;
        for (String w : ScoreConfig.DEADLINE_WORDS) {
            int i = t.indexOf(w);
            while (i >= 0) {
                int from = i + w.length();
                // 日期本身最多十幾個字，視窗後面多留一點讓整個日期能比對到
                String window = t.substring(from, Math.min(t.length(), from + ScoreConfig.DEADLINE_WINDOW_CHARS + 20));
                LocalDate d = firstDate(window, ScoreConfig.DEADLINE_WINDOW_CHARS);
                if (nextLineIsAnotherField(w, window)) posted = later(posted, d);
                else latestDeadline = later(latestDeadline, d);
                i = t.indexOf(w, from);
            }
        }
        LocalDate latest = latestDate(t);
        if (latest != null && !latest.isBefore(today)) return null;
        if (latestDeadline != null) return latestDeadline.isBefore(today) ? format(latestDeadline) + " 截止" : null;
        String before = dateBeforeDeadlineNote(t, today);
        if (before != null) return before.isEmpty() ? null : before;
        return posted != null && posted.plusDays(ScoreConfig.POSTING_MAX_AGE_DAYS).isBefore(today) ? format(posted) + " 公告" : null;
    }

    /**
     * 日期寫在「截止」前面：「2026/12/23收件截止」「115年3月1日(日)截止」。中間最多 {@link ScoreConfig#DEADLINE_BEFORE_CHARS} 字。
     * 「截止日期：」「截止：12/30」的「截止」是後面日期的標題，前面的日期（多半是公告日）不算。
     * 只寫「止」的不算：「實習至 2026年8月31日止」是實習期間。
     */
    private static final Pattern DATE_BEFORE_DEADLINE = Pattern.compile(
            "(?<!\\d)(20[1-3]\\d|1[0-4]\\d)\\s*[/.\\-年]\\s*(\\d{1,2})\\s*[/.\\-月]\\s*(\\d{1,2})(?!\\d)"
                    + "[^\\d\\n。;|]{0," + ScoreConfig.DEADLINE_BEFORE_CHARS + "}?截止(?!\\s*(?:日|時|於|至|:|\\(?\\d))");

    /** 沒有這種日期時是 null；有、但還沒到時是空字串。 */
    private static String dateBeforeDeadlineNote(String t, LocalDate today) {
        LocalDate deadline = null;
        Matcher m = DATE_BEFORE_DEADLINE.matcher(t);
        while (m.find()) deadline = later(deadline, date(adYear(m.group(1)), m.group(2), m.group(3)));
        if (deadline == null) return null;
        if (!deadline.isBefore(today)) return "";
        return format(deadline) + " 截止";
    }

    /** 去掉「實習期間：2027/07/01～2028/08/31」這種行：實習在以後，不代表還在收件；「報名期間」留著。
     * 超過 {@link ScoreConfig#APPLY_PERIOD_MAX_DAYS} 天的範圍也是實習期間（「期間:116 年 7 月 1 日~117 年 8 月 31 日，請有意申請者…」）。 */
    private static String withoutInternPeriod(String t) {
        StringBuilder sb = new StringBuilder();
        Matcher m = NUMERIC_DATE.matcher(t);
        int from = 0;
        while (m.find(from)) {
            LocalDate start = date(adYear(m.group(1)), m.group(2), m.group(3));
            Matcher r = RANGE_END.matcher(t.substring(m.end(), Math.min(t.length(), m.end() + 50)));
            int end = m.end();
            if (start != null && r.find()) {
                LocalDate stop = rangeEnd(r.group(), start);
                end += r.end();
                String before = t.substring(Math.max(from, m.start() - ScoreConfig.APPLY_LABEL_CHARS), m.start());
                if (stop.isAfter(start.plusDays(ScoreConfig.APPLY_PERIOD_MAX_DAYS))
                        && ScoreConfig.APPLY_PERIOD_WORDS.stream().noneMatch(before::contains)) {
                    sb.append(t, from, m.start());
                    from = end;
                    continue;
                }
            }
            sb.append(t, from, end);
            from = end;
        }
        sb.append(t.substring(from));
        return sb.toString().lines().filter(l -> !l.contains("期間") || ScoreConfig.APPLY_PERIOD_WORDS.stream().anyMatch(l::contains))
                .collect(Collectors.joining("\n"));
    }

    /** 三位數的民國年轉成西元。 */
    private static String adYear(String year) {
        String y = year.replaceAll("\\D", "");
        return y.length() == 3 ? String.valueOf(Integer.parseInt(y) + ROC_OFFSET) : y;
    }

    private static String format(LocalDate d) {
        return String.format("%d/%02d/%02d", d.getYear(), d.getMonthValue(), d.getDayOfMonth());
    }

    private static final Pattern RANGE_END = Pattern.compile(
            "^\\s*日?\\s*(?:\\([^)\\n]{1,4}\\))?\\s*(?:\\d{1,2}:\\d{2})?\\s*(?:起)?\\s*(?:~|至|到|-|–|—)\\s*"
                    + "(?:(20[1-3]\\d\\s*[/.\\-年]|1[0-4]\\d\\s*年)\\s*)?(\\d{1,2})\\s*[/.\\-月]\\s*(\\d{1,2})(?!\\d)");

    /** 日期後面是「~2026/10/25」「~12/31」時回傳結束日（沒寫年份就用開始日的年份，跨年加一年）；不是範圍時回傳開始日。 */
    private static LocalDate rangeEnd(String after, LocalDate start) {
        if (start == null) return null;
        Matcher m = RANGE_END.matcher(after);
        if (!m.find()) return start;
        LocalDate end = date(m.group(1) != null ? adYear(m.group(1)) : String.valueOf(start.getYear()), m.group(2), m.group(3));
        if (end == null) return start;
        return m.group(1) == null && end.isBefore(start) ? end.plusYears(1) : end;
    }

    /**
     * 「歡迎報名！」換行後的日期多半是公告日。{@link ScoreConfig#DEADLINE_SAME_LINE_WORDS} 後面的日期要在同一行，
     * 除非換行前只有欄位名稱（「報名時間：」）。公告日太久以前（{@link ScoreConfig#POSTING_MAX_AGE_DAYS}）也算過期。
     */
    private static boolean nextLineIsAnotherField(String word, String window) {
        if (!ScoreConfig.DEADLINE_SAME_LINE_WORDS.contains(word)) return false;
        int nl = window.indexOf('\n');
        if (nl < 0) return false;
        Matcher m = NUMERIC_DATE.matcher(window);
        if (m.find() && m.start() < nl) return false;
        return !FIELD_LABEL.matcher(window.substring(0, nl).strip()).matches();
    }

    private static final Pattern FIELD_LABEL = Pattern.compile("(?:截止)?(?:時間|日期|期間|期限|日)\\s*[:/\\s]*|:");

    /** 從 window 開頭算 maxStart 字內開始的第一個完整日期；是一段範圍時用結束日。 */
    private static LocalDate firstDate(String window, int maxStart) {
        LocalDate best = null;
        int bestAt = Integer.MAX_VALUE;
        Matcher m = NUMERIC_DATE.matcher(window);
        if (m.find() && m.start() <= maxStart) {
            best = rangeEnd(window.substring(m.end()), date(adYear(m.group(1)), m.group(2), m.group(3)));
            bestAt = m.start();
        }
        m = EN_DATE.matcher(window);
        if (m.find() && m.start() <= maxStart && m.start() < bestAt) best = enDate(m);
        return best;
    }

    /** 頁面上最晚的完整日期；沒有時是 null。 */
    private static LocalDate latestDate(String t) {
        LocalDate max = null;
        Matcher m = NUMERIC_DATE.matcher(t);
        while (m.find()) max = later(max, date(adYear(m.group(1)), m.group(2), m.group(3)));
        m = EN_DATE.matcher(t);
        while (m.find()) max = later(max, enDate(m));
        return max;
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        if (b == null) return a;
        return a == null || b.isAfter(a) ? b : a;
    }

    private static LocalDate enDate(Matcher m) {
        if (m.group(1) != null) return date(m.group(3), String.valueOf(MONTHS.get(m.group(1))), m.group(2));
        return date(m.group(6), String.valueOf(MONTHS.get(m.group(5))), m.group(4));
    }

    private static LocalDate date(String y, String mo, String d) {
        try {
            return LocalDate.of(Integer.parseInt(y), Integer.parseInt(mo), Integer.parseInt(d));
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }

    /** 最大年份早於 currentYear 時回傳那個年份，否則 0。 */
    public static int expiredYear(String title, int currentYear) {
        int y = latestYear(title);
        return y > 0 && y < currentYear ? y : 0;
    }
}
