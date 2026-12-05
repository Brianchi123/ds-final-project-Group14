package com.example.search.command;

import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.service.HTMLHandler;
import com.example.search.service.TavilySearchService;

/**
 * §4.4 手動反覆搜尋：使用者點選相關詞後，以「原始輸入 + 相關詞」重新跑 Stage 3，偏好條件不變。
 * 查詢相關度（§6.11）仍以原始輸入為準，所以和原本的領域無關的結果一樣會排在後面。
 */
public class RelatedCommand extends SearchCommand {

    public RelatedCommand(TavilySearchService tavily, HTMLHandler handler) {
        super(tavily, handler);
    }

    public RelatedCommand(TavilySearchService tavily, HTMLHandler handler, long deadlineMs) {
        super(tavily, handler, deadlineMs);
    }

    @Override
    public SearchResponse execute(SearchRequest request) {
        if (request.relatedTerm() == null) throw new IllegalArgumentException("請選擇相關詞");
        return super.execute(request);
    }
}
