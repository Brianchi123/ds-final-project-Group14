package com.example.search.service;

import com.example.search.core.ScoreConfig;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.stream.Collectors;

/**
 * §7 讀取網頁。
 * <ul>
 *   <li>編碼：Jsoup 依序採用 HTTP header 的 charset → &lt;meta charset&gt; → UTF-8（Big5 頁面可正確解碼）。</li>
 *   <li>快取：解碼後的 HTML 以 UTF-8 存到 {@code cache/html/<sha1>.html}，有效期 1 天（§7.2）。</li>
 * </ul>
 */
public class HTMLHandler {

    private static final String URL_MARKER = "<!-- final-url: ";

    private final Path cacheDir;

    public HTMLHandler() {
        this(Path.of("cache", "html"));
    }

    public HTMLHandler(Path cacheDir) {
        this.cacheDir = cacheDir;
    }

    public PageContent fetch(String url) throws IOException {
        Document doc = readCache(url);
        if (doc == null) {
            Connection.Response res = Jsoup.connect(url)
                    .userAgent(ScoreConfig.USER_AGENT)
                    .header("Accept-Language", "zh-TW,zh;q=0.9,en;q=0.8")
                    .timeout(ScoreConfig.FETCH_TIMEOUT_MS)
                    .maxBodySize(ScoreConfig.MAX_BODY_BYTES)
                    .followRedirects(true)
                    .execute();
            doc = res.parse();
            doc.setBaseUri(res.url().toString());
            writeCache(url, doc);
        }
        PageContent page = extract(url, doc);
        String reason = unusableReason(page);
        if (reason != null) throw new UnusablePageException(reason);
        return page;
    }

    /**
     * 檢查頁面內容能不能用來計分；可以用時回傳 null，不能用時回傳原因。
     * 依序檢查：防爬蟲驗證頁 → 軟 404（HTTP 200 但標題寫找不到頁面）→ 內容過少（多半是 JavaScript 動態載入）。
     */
    public static String unusableReason(PageContent page) {
        String title = page.title() == null ? "" : page.title().toLowerCase(java.util.Locale.ROOT);
        for (String t : ScoreConfig.BOT_CHALLENGE_TITLE_TOKENS) {
            if (title.contains(t)) return "被防爬蟲驗證頁擋下";
        }
        for (String t : ScoreConfig.SOFT_404_TITLE_TOKENS) {
            if (title.contains(t)) return "找不到頁面（軟 404）";
        }
        long chars = (page.title() + page.headText() + page.bodyText()).codePoints()
                .filter(cp -> !Character.isWhitespace(cp)).count();
        if (chars < ScoreConfig.MIN_CONTENT_CHARS) {
            return "內容過少（" + chars + " 字，可能需要 JavaScript 才能顯示）";
        }
        return null;
    }

    /** 從 Jsoup 文件抽出 title、h1～h3、內文。公開給測試用。 */
    public static PageContent extract(String url, Document doc) {
        String title = doc.title();
        String head = doc.select("h1, h2, h3").stream()
                .map(Element::text)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining("\n"));

        String body = "";
        if (doc.body() != null) {
            Element clone = doc.body().clone();
            clone.select("script, style, noscript, template, svg, iframe, h1, h2, h3").remove();
            body = blockText(clone);
        }
        return new PageContent(url, doc.location(), title, head, body, doc);
    }

    /** 像 Element.text()，但區塊元素與 &lt;br&gt; 之間插入換行，讓年資句可以正確斷句。 */
    static String blockText(Element root) {
        StringBuilder sb = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(org.jsoup.nodes.Node node, int depth) {
                if (node instanceof TextNode tn) {
                    sb.append(tn.text());
                } else if (node instanceof Element el && (el.isBlock() || el.nameIs("br"))) {
                    sb.append('\n');
                }
            }

            @Override
            public void tail(org.jsoup.nodes.Node node, int depth) {
                if (node instanceof Element el && el.isBlock()) {
                    sb.append('\n');
                }
            }
        }, root);
        return sb.toString();
    }

    // ---------------- 快取 ----------------

    private Path cacheFile(String url) {
        return cacheDir.resolve(sha1(url) + ".html");
    }

    private Document readCache(String url) {
        Path f = cacheFile(url);
        try {
            if (!Files.exists(f)) return null;
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis();
            if (age > ScoreConfig.HTML_CACHE_TTL_MS) return null;
            String content = Files.readString(f, StandardCharsets.UTF_8);
            String finalUrl = url;
            if (content.startsWith(URL_MARKER)) {
                int end = content.indexOf(" -->\n");
                if (end > 0) {
                    finalUrl = content.substring(URL_MARKER.length(), end);
                    content = content.substring(end + 5);
                }
            }
            // 已經是 UTF-8 字串，直接解析即可，不會再被 <meta charset=big5> 影響
            return Jsoup.parse(content, finalUrl);
        } catch (IOException e) {
            return null;
        }
    }

    private void writeCache(String url, Document doc) {
        try {
            Files.createDirectories(cacheDir);
            String content = URL_MARKER + doc.location() + " -->\n" + doc.outerHtml();
            Files.writeString(cacheFile(url), content, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 快取失敗不影響結果
        }
    }

    public static String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
