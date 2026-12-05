package com.example.search.command;

import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.service.HTMLHandler;
import com.example.search.service.TavilySearchService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;

/**
 * Facade（Singleton）：Presentation Layer 只透過 {@link #distribute(Signal, SearchRequest)} 呼叫 Business Logic。
 * 用 Spring 的 {@code @Service} 實作 Singleton（整個應用程式只有一個實例）。
 */
@Service
public class Facade {

    private final Map<Signal, AbstractCommand> commands = new EnumMap<>(Signal.class);

    @Autowired
    public Facade(TavilySearchService tavily) {
        this(new SearchCommand(tavily, new HTMLHandler()), new RelatedCommand(tavily, new HTMLHandler()));
    }

    /** 測試用：直接指定 Command。 */
    public Facade(SearchCommand search, RelatedCommand related) {
        commands.put(Signal.SEARCH, search);
        commands.put(Signal.RELATED, related);
    }

    public SearchResponse distribute(Signal signal, SearchRequest request) {
        AbstractCommand cmd = commands.get(signal);
        if (cmd == null) throw new IllegalArgumentException("不支援的操作：" + signal);
        return cmd.execute(request);
    }
}
