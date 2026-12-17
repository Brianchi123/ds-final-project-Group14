import com.example.search.core.ExperienceDetector;
import com.example.search.core.Node;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.UserPreference;
import com.example.search.service.HTMLHandler;
import com.example.search.service.PageContent;
import com.example.search.service.PreferenceMatcher;
import org.jsoup.Jsoup;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stage 7 評估用的檢查程式（§9.2），由 eval/evaluate.py 呼叫，不屬於網站本身。
 * 用和網站相同的規則檢查抓下來的網頁：能不能用（§11）、年資句數（§6.4）、地區與期別（§6.8）。
 *
 * 執行（單一檔案模式）：java -cp target/classes:<相依套件> eval/EvalCheck.java
 * 標準輸入每行：url \t html 檔 \t region \t period \t 純文字輸出檔
 * 標準輸出每行：url \t 不能用的原因（可用時是空字串）\t 年資句數 \t 地區狀態 \t 期別狀態
 */
public class EvalCheck {
    public static void main(String[] args) throws Exception {
        PreferenceMatcher matcher = new PreferenceMatcher();
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            String[] f = line.split("\t", -1);
            if (f.length < 5) continue;
            String url = f[0];
            // 編碼交給 Jsoup 判斷（meta charset 或 BOM），有些台灣網站還是 Big5
            PageContent page = HTMLHandler.extract(url, Jsoup.parse(Path.of(f[1]).toFile(), null, url));
            String unusable = HTMLHandler.unusableReason(page);

            Files.writeString(Path.of(f[4]),
                    page.title() + "\n\n" + page.headText() + "\n\n" + page.bodyText(), StandardCharsets.UTF_8);

            String text = TextNormalizer.normalize(page.title() + "\n" + page.headText() + "\n" + page.bodyText());
            int exp = ExperienceDetector.count(text);

            Tree tree = new Tree(url);
            Node root = tree.getRoot();
            root.setContent(page.title(), page.headText(), page.bodyText());
            PreferenceMatcher.Result r = matcher.match(tree, "",
                    new UserPreference(Region.fromParam(f[2]), Period.fromParam(f[3])));

            System.out.println(String.join("\t", url, unusable == null ? "" : unusable,
                    String.valueOf(exp), r.region().name(), r.period().name()));
        }
    }
}
