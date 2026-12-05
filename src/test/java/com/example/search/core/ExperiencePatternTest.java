package com.example.search.core;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 用 src/test/resources/exp-samples.tsv 的真實職缺句子檢查年資 regex（spec §6.4）。
 * 樣本來源與標註規則見 docs/exp-regex-tuning.md。
 */
class ExperiencePatternTest {

    record Sample(String lang, boolean expected, String sentence, String source) {
    }

    static List<Sample> load() throws IOException {
        List<Sample> list = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                ExperiencePatternTest.class.getResourceAsStream("/exp-samples.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#") || line.startsWith("lang\t")) continue;
                String[] f = line.split("\t", -1);
                list.add(new Sample(f[0], f[1].equals("HIT"), f[2], f.length > 3 ? f[3] : ""));
            }
        }
        return list;
    }

    @Test
    void allSamplesClassifiedCorrectly() throws IOException {
        List<Sample> samples = load();
        assertTrue(samples.size() >= 40, "樣本數太少：" + samples.size());

        List<String> missed = new ArrayList<>();      // 漏抓：應扣分卻沒命中
        List<String> falseHit = new ArrayList<>();    // 誤抓：不應扣分卻命中
        for (Sample s : samples) {
            boolean actual = ExperienceDetector.isRequirement(TextNormalizer.normalize(s.sentence()));
            if (s.expected() && !actual) missed.add("[" + s.lang() + "] " + s.sentence());
            if (!s.expected() && actual) falseHit.add("[" + s.lang() + "] " + s.sentence());
        }
        String report = String.format("樣本 %d 句：漏抓 %d、誤抓 %d%n漏抓：%n  %s%n誤抓：%n  %s",
                samples.size(), missed.size(), falseHit.size(),
                String.join("\n  ", missed), String.join("\n  ", falseHit));
        System.out.println(report);
        assertTrue(missed.isEmpty() && falseHit.isEmpty(), report);
    }
}
