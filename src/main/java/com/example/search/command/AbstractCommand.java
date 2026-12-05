package com.example.search.command;

import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;

/** Command Pattern：每種操作是一個 Command，由 Facade 依 Signal 分派。 */
public abstract class AbstractCommand {

    public abstract SearchResponse execute(SearchRequest request);
}
