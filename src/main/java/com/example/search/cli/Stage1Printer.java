package com.example.search.cli;

import com.example.search.model.KeywordStat;
import com.example.search.model.PageRankResult;
import com.example.search.model.Stage1Report;

import java.io.PrintStream;

/** 把 Stage 1 結果印成 §4.1 的 console 表格。 */
public final class Stage1Printer {

    private Stage1Printer() {
    }

    public static void print(Stage1Report report, PrintStream out) {
        out.println(pad("Rank", 6) + pad("Score", 9) + "URL");
        for (PageRankResult r : report.results()) {
            String score = r.fetched() ? fmt(r.score()) : "--";
            out.println(pad(String.valueOf(r.rank()), 6) + pad(score, 9) + r.url());
        }
        out.println();

        for (PageRankResult r : report.results()) {
            out.println("[" + r.rank() + "] " + r.url());
            if (!r.title().isBlank()) out.println("    標題：" + r.title());
            if (!r.fetched()) {
                out.println("    讀取失敗：" + r.error());
                out.println();
                continue;
            }
            if (r.keywords().isEmpty()) {
                out.println("    （沒有比對到任何關鍵字）");
            } else {
                out.println("    " + pad("keyword", 26) + pad("title", 7) + pad("head", 6) + pad("body", 6) + "score");
                for (KeywordStat k : r.keywords()) {
                    out.println("    " + pad(k.keyword(), 26) + pad(String.valueOf(k.title()), 7)
                            + pad(String.valueOf(k.head()), 6) + pad(String.valueOf(k.body()), 6) + fmt(k.score()));
                }
            }
            out.printf("    年資要求句：%d 句（-%s）   網域加分：+%s   nodeScore：%s%n",
                    r.expCount(), fmt(r.expCount() * com.example.search.core.ScoreConfig.EXP_PENALTY),
                    fmt(r.domainBonus()), fmt(r.nodeScore()));
            out.println();
        }
        out.printf("共 %d 個網址，耗時 %d ms%n", report.results().size(), report.elapsedMs());
    }

    static String fmt(double d) {
        return String.format("%.1f", d);
    }

    /** 以顯示寬度補空白：中日韓全形字元算 2 格。 */
    static String pad(String s, int width) {
        int w = displayWidth(s);
        StringBuilder sb = new StringBuilder(s);
        for (int i = w; i < width; i++) sb.append(' ');
        if (w >= width) sb.append(' ');
        return sb.toString();
    }

    static int displayWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            w += isWide(cp) ? 2 : 1;
            i += Character.charCount(cp);
        }
        return w;
    }

    private static boolean isWide(int cp) {
        return (cp >= 0x1100 && cp <= 0x115F) || (cp >= 0x2E80 && cp <= 0xA4CF)
                || (cp >= 0xAC00 && cp <= 0xD7A3) || (cp >= 0xF900 && cp <= 0xFAFF)
                || (cp >= 0xFE30 && cp <= 0xFE4F) || (cp >= 0xFF00 && cp <= 0xFF60)
                || (cp >= 0xFFE0 && cp <= 0xFFE6);
    }
}
