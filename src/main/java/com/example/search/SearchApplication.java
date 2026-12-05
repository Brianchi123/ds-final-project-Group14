package com.example.search;

import com.example.search.cli.CliRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SearchApplication {

    public static void main(String[] args) {
        // 指令模式（rank-pages …）不啟動 Spring，直接執行後結束
        if (args.length > 0 && CliRunner.isCliCommand(args[0])) {
            System.exit(new CliRunner().run(args));
        }
        SpringApplication.run(SearchApplication.class, args);
    }
}
