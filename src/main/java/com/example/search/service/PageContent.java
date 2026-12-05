package com.example.search.service;

import org.jsoup.nodes.Document;

/**
 * HTMLHandler 讀到的一頁內容（原始文字，尚未正規化）。
 *
 * @param url      要求的網址
 * @param finalUrl 跟隨轉址後的實際網址（Stage 2 解析相對連結用）
 * @param title    &lt;title&gt;
 * @param headText 所有 h1～h3 的文字，以換行分隔
 * @param bodyText 內文（不含 h1～h3、script、style），區塊元素之間以換行分隔
 * @param document Jsoup 文件，Stage 2 擷取子連結用
 */
public record PageContent(String url, String finalUrl, String title, String headText, String bodyText,
                          Document document) {
}
