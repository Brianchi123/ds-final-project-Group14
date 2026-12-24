package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.UrlNormalizer;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
            Connection.Response res;
            try {
                res = HostThrottle.run(url, () -> Jsoup.connect(url)
                        .userAgent(ScoreConfig.USER_AGENT)
                        .header("Accept-Language", "zh-TW,zh;q=0.9,en;q=0.8")
                        .timeout(ScoreConfig.FETCH_TIMEOUT_MS)
                        .maxBodySize(ScoreConfig.MAX_BODY_BYTES)
                        .followRedirects(true)
                        .execute());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("中斷", e);
            }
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

    // ---------------- §7.1 子連結 ----------------

    private record Candidate(String url, boolean priority, boolean sameSite, int order) {
    }

    /**
     * §7.1 子連結選擇規則。回傳正規化後的網址，最多 limit 個；不會修改 visited。
     * <ol>
     *   <li>排除：# 開頭、javascript:、mailto:、tel:、非 http(s)；圖片、文件、壓縮檔；
     *       網址或連結文字含 login、signup、privacy…；社群網站。</li>
     *   <li>用 absUrl("href") 轉成絕對網址，再依 §5.3 正規化。</li>
     *   <li>排除 visited 裡已有的網址，以及這頁自己。</li>
     *   <li>排序：連結文字或網址含實習相關詞的優先 → 同網站 → 在頁面上出現的順序。</li>
     * </ol>
     */
    public static List<String> getSubLinks(PageContent page, Set<String> visited, int limit) {
        return getSubLinks(page, visited, limit, url -> false);
    }

    /** 同上，另外排除 skip 判定為 true 的網址（在取前 limit 個之前排除，空出的名額由其他連結遞補）。 */
    public static List<String> getSubLinks(PageContent page, Set<String> visited, int limit,
                                           java.util.function.Predicate<String> skip) {
        if (page.document() == null || limit <= 0) return List.of();
        String self = UrlNormalizer.normalize(page.url());
        String selfFinal = UrlNormalizer.normalize(page.finalUrl());
        String pageHost = UrlNormalizer.host(page.finalUrl() == null || page.finalUrl().isEmpty() ? page.url() : page.finalUrl());

        Set<String> seen = new LinkedHashSet<>();
        List<Candidate> candidates = new ArrayList<>();
        int order = 0;
        for (Element a : page.document().select("a[href]")) {
            String href = a.attr("href").strip();
            String hrefLower = href.toLowerCase(Locale.ROOT);
            if (href.isEmpty() || href.startsWith("#") || hrefLower.startsWith("javascript:")
                    || hrefLower.startsWith("mailto:") || hrefLower.startsWith("tel:")) {
                continue;
            }
            String abs = a.absUrl("href");
            if (abs.isEmpty()) continue;
            String url = UrlNormalizer.normalize(abs);
            String lower = url.toLowerCase(Locale.ROOT);
            if (!(lower.startsWith("http://") || lower.startsWith("https://"))) continue;
            if (url.equals(self) || url.equals(selfFinal) || visited.contains(url) || !seen.add(url)) continue;

            String text = a.text().toLowerCase(Locale.ROOT);
            if (isExcluded(url, lower, text) || skip.test(url)) continue;

            boolean priority = containsAny(lower, ScoreConfig.SUBLINK_PRIORITY_TOKENS)
                    || containsAny(text, ScoreConfig.SUBLINK_PRIORITY_TOKENS);
            boolean sameSite = sameSite(pageHost, UrlNormalizer.host(url));
            candidates.add(new Candidate(url, priority, sameSite, order++));
        }
        candidates.sort(Comparator.comparing((Candidate c) -> !c.priority())
                .thenComparing(c -> !c.sameSite())
                .thenComparingInt(Candidate::order));

        // 同一上層路徑最多先選 MAX_CHILDREN_PER_PATH 個；名額不夠時再依序遞補
        List<String> picked = new ArrayList<>();
        List<String> deferred = new ArrayList<>();
        java.util.Map<String, Integer> perPath = new java.util.HashMap<>();
        for (Candidate c : candidates) {
            if (picked.size() >= limit) break;
            int n = perPath.merge(parentPath(c.url()), 1, Integer::sum);
            if (n <= ScoreConfig.MAX_CHILDREN_PER_PATH) picked.add(c.url());
            else deferred.add(c.url());
        }
        for (String url : deferred) {
            if (picked.size() >= limit) break;
            picked.add(url);
        }
        // 維持排序後的先後順序（遞補的連結原本就排在後面時，順序不變）
        List<String> ranked = candidates.stream().map(Candidate::url).toList();
        picked.sort(Comparator.comparingInt(ranked::indexOf));
        return picked;
    }

    /** host + 上層路徑：https://www.cake.me/jobs/for-it → www.cake.me/jobs/。 */
    public static String parentPath(String url) {
        String host = UrlNormalizer.host(url);
        int i = url.indexOf("://");
        int slash = i >= 0 ? url.indexOf('/', i + 3) : -1;
        String path = slash >= 0 ? url.substring(slash).split("[?#]", 2)[0] : "/";
        return host + path.substring(0, path.lastIndexOf('/') + 1);
    }

    private static boolean isExcluded(String url, String lowerUrl, String lowerText) {
        String host = UrlNormalizer.host(url);
        for (String h : ScoreConfig.SUBLINK_EXCLUDE_HOSTS) {
            if (host.equals(h) || host.endsWith("." + h)) return true;
        }
        if (containsAny(lowerUrl, ScoreConfig.SUBLINK_EXCLUDE_TOKENS)
                || containsAny(lowerText, ScoreConfig.SUBLINK_EXCLUDE_TOKENS)) {
            return true;
        }
        String path = lowerUrl.split("\\?", 2)[0];
        for (String ext : ScoreConfig.SUBLINK_EXCLUDE_EXTENSIONS) {
            if (path.endsWith(ext)) return true;
        }
        return false;
    }

    /** 去掉 www. 後相同，或其中一個是另一個的子網域（careers.example.com 與 example.com）。 */
    static boolean sameSite(String a, String b) {
        a = a.startsWith("www.") ? a.substring(4) : a;
        b = b.startsWith("www.") ? b.substring(4) : b;
        return !a.isEmpty() && (a.equals(b) || a.endsWith("." + b) || b.endsWith("." + a));
    }

    private static boolean containsAny(String s, List<String> tokens) {
        for (String t : tokens) {
            if (s.contains(t)) return true;
        }
        return false;
    }

    /** 失敗原因（{@link #describe} 的輸出）是不是「網頁已下架」（{@link ScoreConfig#GONE_STATUS}）。 */
    public static boolean isGone(String error) {
        return error != null && ScoreConfig.GONE_STATUS.stream().anyMatch(s -> error.startsWith("HTTP " + s));
    }

    /** 把讀取失敗的例外轉成給人看的原因。 */
    public static String describe(Exception e) {
        if (e instanceof UnusablePageException) return e.getMessage();
        if (e instanceof HostThrottle.CoolingDownException) return "HTTP 429 後暫停讀取此網站";
        if (e instanceof org.jsoup.HttpStatusException h) {
            return "HTTP " + h.getStatusCode() + switch (h.getStatusCode()) {
                case 403 -> "（網站拒絕程式讀取）";
                case 429 -> "（請求太頻繁）";
                default -> "";
            };
        }
        if (e instanceof java.net.SocketTimeoutException) return "逾時";
        if (e instanceof org.jsoup.UnsupportedMimeTypeException m) return "非 HTML（" + m.getMimeType() + "）";
        if (e instanceof java.net.UnknownHostException) return "找不到主機";
        if (e.getMessage() != null && e.getMessage().contains("zero bytes")) return "連線中斷（伺服器沒有回傳內容）";
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : "：" + e.getMessage());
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
