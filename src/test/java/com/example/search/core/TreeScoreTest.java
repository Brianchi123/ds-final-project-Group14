package com.example.search.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** spec §6.7、§10.1：treeScore 用子頁面平均，post-order 計算。 */
class TreeScoreTest {

    /** 建一個已讀到內容的節點；nodeScore 由內文的「時薪」次數決定（每次 2 分）。 */
    private static Node page(String url, int depth, int hourlyCount) {
        Node n = new Node(url, depth);
        n.setContent("", "", "時薪 ".repeat(hourlyCount));
        return n;
    }

    @Test
    void proposalExampleA() {
        Node a = new Node("https://careers.example.com/summer-intern", 0);
        a.setContent("暑期實習計畫", "", "不限科系。實習津貼。實習期間。");
        // 9 + 3 + 2 + 2 = 16，官網加分 20
        assertEquals(36.0, a.calculateTreeScore(), 1e-9);
    }

    @Test
    void proposalExampleB() {
        Node b = new Node("https://www.104.com.tw/job/abc", 0);
        b.setContent("行銷實習", "", "工作內容：社群經營。需 2 年以上相關工作經驗。");
        // 9 + 2 − 5 = 6，平台加分 10
        assertEquals(16.0, b.calculateTreeScore(), 1e-9);
    }

    @Test
    void proposalExampleC() {
        Node c = new Node("https://blog.example.com/my-story", 0);
        c.setContent("行銷心得分享", "", "實習 ".repeat(8) + "心得 ".repeat(5));
        // 24 − 6 − 10 = 8
        assertEquals(8.0, c.calculateTreeScore(), 1e-9);
    }

    @Test
    void oneChildAndFiveChildrenContributeTheSame() {
        Node one = page("https://a.com", 0, 0);
        one.addChild(page("https://a.com/1", 1, 6));          // 12 分
        Node five = page("https://b.com", 0, 0);
        for (int i = 0; i < 5; i++) five.addChild(page("https://b.com/" + i, 1, 6));

        assertEquals(6.0, one.calculateTreeScore(), 1e-9);
        assertEquals(6.0, five.calculateTreeScore(), 1e-9);
    }

    @Test
    void failedChildrenAreNotAveraged() {
        Node root = page("https://a.com", 0, 0);
        root.addChild(page("https://a.com/ok", 1, 6));        // 12 分
        Node failed = new Node("https://a.com/404", 1);
        failed.markFailed("HTTP 404");
        root.addChild(failed);
        assertEquals(6.0, root.calculateTreeScore(), 1e-9, "失敗的子頁面不能把平均拉低");
        assertEquals(0.0, failed.getTreeScore());
    }

    @Test
    void postOrderTwoLevels() {
        // root 10 分；d1：x（4 分，底下 d2 8 分與 4 分）、y（2 分）
        Node root = page("https://a.com", 0, 5);
        Node x = page("https://a.com/x", 1, 2);
        x.addChild(page("https://a.com/x/1", 2, 4));
        x.addChild(page("https://a.com/x/2", 2, 2));
        Node y = page("https://a.com/y", 1, 1);
        root.addChild(x);
        root.addChild(y);
        // x = 4 + 0.5 × (8 + 4) / 2 = 7；y = 2；root = 10 + 0.5 × (7 + 2) / 2 = 12.25
        assertEquals(12.25, root.calculateTreeScore(), 1e-9);
        assertEquals(7.0, x.getTreeScore(), 1e-9);
    }

    @Test
    void failedRootScoresZeroWithoutBonus() {
        Node root = new Node("https://careers.example.com", 0);
        root.markFailed("HTTP 403");
        assertEquals(0.0, root.calculateTreeScore());
    }

    @Test
    void treeToListIsPreOrder() {
        Tree t = new Tree("https://a.com");
        Node r = t.getRoot();
        r.setContent("", "", "");
        Node x = page("https://a.com/x", 1, 0);
        x.addChild(page("https://a.com/x/1", 2, 0));
        r.addChild(x);
        r.addChild(page("https://a.com/y", 1, 0));
        assertEquals(java.util.List.of("https://a.com", "https://a.com/x", "https://a.com/x/1", "https://a.com/y"),
                t.toList().stream().map(Node::getUrl).toList());
    }
}
