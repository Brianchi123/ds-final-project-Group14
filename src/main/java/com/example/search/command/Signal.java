package com.example.search.command;

/** Facade.distribute 的訊號：要執行哪一個 Command。 */
public enum Signal {
    /** 一般搜尋（Stage 3），可以勾選自動延伸一輪（Stage 4）。 */
    SEARCH,
    /** 點選相關詞重新搜尋（Stage 4）：以「原始輸入 + 相關詞」查詢，偏好條件不變。 */
    RELATED
}
