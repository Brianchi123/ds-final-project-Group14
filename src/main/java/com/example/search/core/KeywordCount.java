package com.example.search.core;

/** 某關鍵字在一個頁面中，於 title、h1～h3、內文三個位置各出現幾次（§6.3）。 */
public class KeywordCount {
    private int title;
    private int head;
    private int body;

    public KeywordCount() {
    }

    public KeywordCount(int title, int head, int body) {
        this.title = title;
        this.head = head;
        this.body = body;
    }

    public void addTitle(int n) { title += n; }
    public void addHead(int n) { head += n; }
    public void addBody(int n) { body += n; }

    public int getTitle() { return title; }
    public int getHead() { return head; }
    public int getBody() { return body; }

    public boolean isZero() {
        return title == 0 && head == 0 && body == 0;
    }

    /** w · (3·title + 2·min(head, HEAD_CAP) + min(body, BODY_CAP)) */
    public double score(double weight) {
        return weight * (ScoreConfig.TITLE_FACTOR * title
                + ScoreConfig.HEAD_FACTOR * Math.min(head, ScoreConfig.HEAD_CAP)
                + Math.min(body, ScoreConfig.BODY_CAP));
    }
}
