package com.example.search.cli;

import com.example.search.core.UrlNormalizer;
import com.example.search.model.KeywordStat;
import com.example.search.model.NodeResult;
import com.example.search.model.SiteRankResult;
import com.example.search.model.Stage2Report;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 把 Stage 2 結果印成 §4.2 的樹狀格式：
 * <pre>
 * #1  treeScore 41.5  https://careers.example.com/summer-intern
 * └─ [d0] nodeScore 16.0 (+20)  暑期實習 t1 | 不限科系 b1
 *    ├─ [d1] nodeScore 11.0  /jobs/marketing  實習 t1 | 工作內容 b1
 *    │   └─ [d2] nodeScore 4.0  /apply  應徵方式 h1
 *    └─ [d1] 讀取失敗（HTTP 404）  /about
 * </pre>
 * t = title 次數、h = h1～h3 次數、b = 內文次數。
 */
public final class Stage2Printer {

    private Stage2Printer() {
    }

    public static void print(Stage2Report report, PrintStream out) {
        out.println(Stage1Printer.pad("Rank", 6) + Stage1Printer.pad("TreeScore", 11)
                + Stage1Printer.pad("頁數", 8) + "URL");
        for (SiteRankResult r : report.results()) {
            String score = r.fetched() ? Stage1Printer.fmt(r.treeScore()) : "--";
            out.println(Stage1Printer.pad(String.valueOf(r.rank()), 6) + Stage1Printer.pad(score, 11)
                    + Stage1Printer.pad(r.pages() + "/" + (r.pages() + r.failedPages()), 8) + r.url());
        }
        out.println();

        for (SiteRankResult r : report.results()) {
            out.println("#" + r.rank() + "  treeScore " + (r.fetched() ? Stage1Printer.fmt(r.treeScore()) : "--")
                    + "  " + r.url());
            if (r.title() != null && !r.title().isBlank()) out.println("    標題：" + r.title());
            printNode(r.root(), UrlNormalizer.host(r.url()), "", true, out);
            out.println();
        }
        out.println("（t = title 次數、h = h1～h3 次數、b = 內文次數；讀取失敗的子頁面不算進平均）");
        out.printf("共 %d 個網站，讀到 %d 頁、失敗 %d 頁，耗時 %d ms%s%n",
                report.results().size(), report.pagesFetched(), report.pagesFailed(), report.elapsedMs(),
                report.partial() ? "（超過時限，部分頁面未讀取）" : "");
    }

    private static void printNode(NodeResult n, String rootHost, String indent, boolean last, PrintStream out) {
        StringBuilder line = new StringBuilder(indent).append(last ? "└─ " : "├─ ")
                .append("[d").append(n.depth()).append("] ");
        if (n.fetched()) {
            line.append("nodeScore ").append(Stage1Printer.fmt(n.nodeScore()));
            if (n.domainBonus() != 0) line.append(" (+").append(Stage1Printer.fmt(n.domainBonus())).append(")");
        } else {
            line.append("讀取失敗（").append(n.error()).append("）");
        }
        if (n.depth() > 0) line.append("  ").append(label(n.url(), rootHost));
        String kw = keywords(n);
        if (!kw.isEmpty()) line.append("  ").append(kw);
        out.println(line);

        String childIndent = indent + (last ? "   " : "│  ");
        List<NodeResult> children = n.children();
        for (int i = 0; i < children.size(); i++) {
            printNode(children.get(i), rootHost, childIndent, i == children.size() - 1, out);
        }
    }

    /** 和 root 同網站時只顯示路徑，否則顯示完整網址；太長時截斷。 */
    static String label(String url, String rootHost) {
        String s = url;
        if (UrlNormalizer.host(url).equals(rootHost)) {
            int i = url.indexOf("://");
            int slash = i >= 0 ? url.indexOf('/', i + 3) : -1;
            s = slash >= 0 ? url.substring(slash) : "/";
        }
        return s.length() > 70 ? s.substring(0, 67) + "..." : s;
    }

    /** 「暑期實習 t1 | 不限科系 b1 | 年資句 1」 */
    static String keywords(NodeResult n) {
        List<String> parts = new ArrayList<>();
        for (KeywordStat k : n.keywords()) {
            StringBuilder sb = new StringBuilder(k.keyword());
            if (k.title() > 0) sb.append(" t").append(k.title());
            if (k.head() > 0) sb.append(" h").append(k.head());
            if (k.body() > 0) sb.append(" b").append(k.body());
            parts.add(sb.toString());
        }
        if (n.expCount() > 0) parts.add("年資句 " + n.expCount());
        return String.join(" | ", parts);
    }
}
