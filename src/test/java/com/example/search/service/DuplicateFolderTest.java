package com.example.search.service;

import com.example.search.core.Tree;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DuplicateFolderTest {

    private static final String BODY = "NVIDIA Taiwan 2026 Student Internship open positions and application "
            + "deadline. Students in EE, CS and related fields are welcome to apply via the career site.";

    private static Tree tree(String url, String title, String body) {
        Tree t = new Tree(url);
        t.getRoot().setContent(title, "", body);
        return t;
    }

    @Test
    void sameTitleAndBodyAreFolded() {
        Tree a = tree("https://www.nycu.edu.tw/news/1", "News-NVIDIA Taiwan 2026 Student Internship | NYCU", BODY);
        Tree b = tree("https://osa.nycu.edu.tw/news/1", "News-NVIDIA Taiwan 2026 Student Internship", BODY + " 學務處");
        Tree c = tree("https://other.com", "行銷實習生招募公告（暑期）", "完全不同的內容");
        List<DuplicateFolder.Group> g = DuplicateFolder.fold(List.of(a, c, b));
        assertEquals(2, g.size());
        assertSame(a, g.get(0).kept());                 // 排名最前面的保留
        assertEquals(List.of(b), g.get(0).reposts());
        assertSame(c, g.get(1).kept());
    }

    @Test
    void sameTitleButDifferentBodyIsKept() {
        // 系所網站：不同頁面的標題都是系名
        Tree a = tree("https://nmc.edu.tw/a", "實習徵才 | 新媒體暨傳播管理學系", "徵才公告：某公司新媒體實習生");
        Tree b = tree("https://nmc.edu.tw/b", "課程介紹 | 新媒體暨傳播管理學系", "大一必修課程：傳播理論、影像製作");
        assertEquals(2, DuplicateFolder.fold(List.of(a, b)).size());
    }

    @Test
    void shortTitlesAreNeverFolded() {
        Tree a = tree("https://www.instagram.com/p/1", "Instagram", "");
        Tree b = tree("https://www.instagram.com/p/2", "Instagram", "");
        assertEquals(2, DuplicateFolder.fold(List.of(a, b)).size());
        assertNull(DuplicateFolder.titleKey("實習資訊"));
        assertEquals("newsnvidiataiwan2026studentinternship",
                DuplicateFolder.titleKey("News-NVIDIA Taiwan 2026 Student Internship | NYCU"));
    }
}
