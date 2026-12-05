package com.example.search.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.example.search.model.Stage1Report;
import com.example.search.service.Stage1Ranker;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * 指令模式（Stage 1、2 展示用），不啟動 Web 伺服器。
 * <pre>
 *   java -jar app.jar rank-pages data/stage1_urls.txt
 * </pre>
 */
public class CliRunner {

    private static final Set<String> COMMANDS = Set.of("rank-pages");

    public static boolean isCliCommand(String arg) {
        return COMMANDS.contains(arg);
    }

    public int run(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        try {
            return switch (args[0]) {
                case "rank-pages" -> rankPages(args, out);
                default -> usage(out);
            };
        } catch (IOException e) {
            System.err.println("錯誤：" + e.getMessage());
            return 1;
        }
    }

    private int rankPages(String[] args, PrintStream out) throws IOException {
        Path urlFile = Path.of(args.length > 1 ? args[1] : "data/stage1_urls.txt");
        if (!Files.exists(urlFile)) {
            System.err.println("找不到網址檔：" + urlFile);
            return 1;
        }
        Stage1Report report = new Stage1Ranker().run(urlFile);
        Stage1Printer.print(report, out);

        Path json = Path.of("out", "stage1.json");
        Files.createDirectories(json.getParent());
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(json.toFile(), report);
        out.println("已輸出 " + json);
        return 0;
    }

    private int usage(PrintStream out) {
        out.println("用法：java -jar app.jar rank-pages [url 檔，預設 data/stage1_urls.txt]");
        return 1;
    }
}
