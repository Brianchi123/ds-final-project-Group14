package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class QueryRelevanceTest {

    private static Tree tree(String title, String head, String body) {
        Tree t = new Tree("https://example.com");
        t.getRoot().setContent(title, head, body);
        return t;
    }

    @Test
    void termsIncludeDictionaryTranslation() {
        assertEquals(Set.of("行銷", "marketing"), QueryRelevance.terms(" 行銷 "));
        assertEquals(Set.of("Marketing", "行銷"), QueryRelevance.terms("Marketing"));
        assertEquals(Set.of("咖啡師"), QueryRelevance.terms("咖啡師"));
    }

    @Test
    void postingLineMeansQueryAndInternOnTheSameLine() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals(3, q.level(tree("行銷實習生", "", ""), ""));
        assertEquals(3, q.level(tree("職缺", "Marketing Intern", ""), ""));                 // 翻譯、不分大小寫
        assertEquals(3, q.level(tree("2027 實習職缺總表", "", "財務實習\n【明基】電商與數位行銷實習生"), ""));
        // 提到行銷，但沒有和實習詞同一行
        assertEquals(1, q.level(tree("2027 實習職缺總表", "", "行銷、財務、工程"), ""));
        assertEquals(1, q.level(tree("實習職缺", "", ""), "數位行銷"));                    // Tavily 摘要
        assertEquals(0, q.level(tree("實習職缺", "", "財務、工程"), ""));
    }

    @Test
    void longSentenceIsNotAPostingLine() {
        // 心得文的長句子：同一行有 PM 和 intern，但超過 POSTING_LINE_MAX_CHARS
        QueryRelevance q = new QueryRelevance("PM");
        String essay = "我在大三暑假拿到第一份 PM intern offer，以下分享整個面試準備的過程與心得，希望對大家有幫助";
        assertTrue(essay.length() > ScoreConfig.POSTING_LINE_MAX_CHARS);
        assertEquals(1, q.level(tree("面試經驗分享", "", essay), ""));
        assertEquals(3, q.level(tree("職缺列表", "", "SurveyCake PM Intern（暑期）"), ""));

        // 網頁讀不到時用 Tavily 摘要：摘要沒有分行，不套用長度限制
        Tree fb = new Tree("https://www.dcard.tw/f/intern/p/1");
        fb.getRoot().setFallbackContent("已經陸續有公司釋出實習消息了", essay, "HTTP 403", "Tavily content");
        assertEquals(3, q.level(fb, ""));
    }

    @Test
    void relevanceTermsOverrideTranslation() {
        // 行政：不用 administration（會比對到 Tourism Administration）
        assertEquals(Set.of("行政", "administrative", "admin"), QueryRelevance.terms("行政"));
        QueryRelevance admin = new QueryRelevance("行政");
        assertEquals(0, admin.level(tree("Tourism Administration internship", "", ""), ""));
        assertEquals(3, admin.level(tree("Admin Intern", "", ""), ""));
        // PM：產品經理、Product Management 也算
        assertEquals(3, new QueryRelevance("PM").level(tree("Product Management Intern", "", ""), ""));
        assertEquals(3, new QueryRelevance("pm").level(tree("產品經理實習生", "", ""), ""));
        // 資料分析：數據分析也算
        assertEquals(3, new QueryRelevance("資料分析").level(tree("數據分析實習生", "", ""), ""));
    }

    @Test
    void siteNameInTitleDoesNotCount() {
        // 逢甲行銷系的「企業實習」頁：行銷只在網站名稱那一段
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals(1, q.level(tree("企業實習 | 逢甲大學-行銷學系", "", "行銷系招生總覽\n企業實習"), ""));
        assertEquals(3, q.level(tree("行銷實習生 - 某某公司", "", ""), ""));
    }

    @Test
    void englishUsesWordBoundary() {
        QueryRelevance q = new QueryRelevance("PM");
        assertEquals(0, q.level(tree("Internship", "", "Starts at 3pm, apply now"), ""));
        assertEquals(3, q.level(tree("PM Intern", "", ""), ""));
        // internal 不是 intern
        assertEquals(1, q.level(tree("PM internal tools", "", ""), ""));
    }

    @Test
    void postingOnlyInChildIsLevel2() {
        Tree t = tree("實習計畫", "", "介紹");
        Node c = new Node("https://example.com/jobs", 1);
        c.setContent("職缺", "行銷企劃實習生", "");
        t.getRoot().addChild(c);
        assertEquals(2, new QueryRelevance("行銷").apply(t, ""));
        assertEquals(2, t.getQueryLevel());
    }

    @Test
    void unverifiedRootGetsExtraFactor() {
        Tree t = new Tree("https://www.1111.com.tw/search/job?ks=行銷");
        t.getRoot().setFallbackContent("「行銷｜學生實習」職缺", "行銷實習生 招募中", "內容過少", "Tavily content");
        t.calculateScore();
        new QueryRelevance("行銷").apply(t, "");
        assertTrue(t.isUnverified());
        assertEquals(3, t.getQueryLevel());
        assertEquals(ScoreConfig.queryFactor(3) * ScoreConfig.UNVERIFIED_FACTOR, t.getRankFactor(), 1e-9);
    }

    @Test
    void tags() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals("有「行銷」實習", q.tag(3, false));
        assertEquals("子頁有「行銷」實習", q.tag(2, false));
        assertEquals("提到「行銷」", q.tag(1, false));
        assertEquals("未提到「行銷」", q.tag(0, false));
        assertEquals("有「行銷」實習（網頁讀不到，依搜尋摘要）", q.tag(3, true));
    }

    @Test
    void essayTitleIsCappedAtMention() {
        // 2026-12-17 快取資料：PM 前幾名是面試分享、Reddit 的標題
        QueryRelevance q = new QueryRelevance("PM");
        Tree essay = tree("PM Intern 面試經驗分享：我的 6 個 Takeaway｜面試經驗分享 - 1111職點", "", "");
        assertEquals(1, q.apply(essay, ""));
        assertEquals("心得文", essay.getCapNote());
        assertEquals(1, q.level(tree("給 PM 實習生的建議 : r/ProductManagement", "", ""), ""));
        assertEquals("提到「PM」（心得文）", q.tag(1, "心得文", false));
        assertEquals("提到「PM」（心得文；網頁讀不到，依搜尋摘要）", q.tag(1, "心得文", true));

        // 本來就只是提到或沒提到的心得文，不加註
        Tree mention = tree("我的實習心得", "", "PM 工作很忙");
        assertEquals(1, q.apply(mention, ""));
        assertNull(mention.getCapNote());
    }

    @Test
    void recruitWordsMeanItIsNotAnEssay() {
        assertTrue(QueryRelevance.isEssay("可以點搵行政助理實習？工作做咩？ | Indeed.com 香港"));
        assertFalse(QueryRelevance.isEssay("數據分析實習生招募：揭開畢業生流向的神秘面紗！你準備好了嗎？"));
        assertFalse(QueryRelevance.isEssay("行銷實習生（歡迎無經驗）"));
        assertFalse(QueryRelevance.isEssay("SurveyCake Product Management Intern 產品管理實習生招募中！"));
        assertEquals(3, new QueryRelevance("資料分析").level(
                tree("數據分析實習生招募：你準備好了嗎？", "", ""), ""));
    }

    @Test
    void articleUrlsAreCappedAtMention() {
        // 2026-12-17「PM＋台北」：標題沒有心得詞，但網址是部落格、專欄或文章平台
        assertTrue(QueryRelevance.isArticleUrl("https://college.104.com.tw/blog/story/m-journey-zero-to-one"));
        assertTrue(QueryRelevance.isArticleUrl("https://www.yourator.co/articles/671"));
        assertTrue(QueryRelevance.isArticleUrl("https://medium.com/appxtech/pm-intern-6c78b5cbe089"));
        assertTrue(QueryRelevance.isArticleUrl("https://onedegree.medium.com/pm"));
        assertTrue(QueryRelevance.isArticleUrl("https://www.cake.me/resources/job-searching-guide/4-ways"));
        assertTrue(QueryRelevance.isArticleUrl("https://www.cake.me/resources?q=台新銀行"));
        assertTrue(QueryRelevance.isArticleUrl("https://hennge.com/tw/blog/bill-inside-sales-internship.html"));
        // 職缺頁、Dcard 實習板、Facebook 社團貼文不算；路徑段要整段相同
        assertFalse(QueryRelevance.isArticleUrl("https://www.yourator.co/companies/STO/jobs/9881"));
        assertFalse(QueryRelevance.isArticleUrl("https://www.dcard.tw/f/intern/p/240470599"));
        assertFalse(QueryRelevance.isArticleUrl("https://www.facebook.com/groups/internlens/posts/2396100504180462"));
        assertFalse(QueryRelevance.isArticleUrl("https://example.com/blogger/intern"));
        assertFalse(QueryRelevance.isArticleUrl("https://medium.company.com/jobs"));
        assertFalse(QueryRelevance.isArticleUrl("https://blog.example.com"));
        assertFalse(QueryRelevance.isArticleUrl(null));

        QueryRelevance q = new QueryRelevance("PM");
        Tree story = new Tree("https://college.104.com.tw/blog/story/m-journey-zero-to-one");
        story.getRoot().setContent("走進產品核心：從零到一的 PM 實習", "", "");
        assertEquals(1, q.apply(story, ""));
        assertEquals("文章", story.getCapNote());

        // 讀不到的 Medium：標題只有「Medium」，摘要有職缺行
        Tree medium = new Tree("https://medium.com/appxtech/pm-intern-6c78b5cbe089");
        medium.getRoot().setFallbackContent("Medium", "PM intern 我的跨領域實習", "HTTP 403", "Tavily content");
        assertEquals(1, q.level(medium, ""));

        // 標題有招募詞的部落格文章仍是職缺
        Tree recruit = new Tree("https://www.example.com/blog/2026-pm-intern");
        recruit.getRoot().setContent("2026 PM 實習生招募", "", "");
        assertEquals(3, q.apply(recruit, ""));
        assertNull(recruit.getCapNote());
    }

    @Test
    void departmentProgramPagesAreCappedAtMention() {
        QueryRelevance q = new QueryRelevance("會計");
        // 東海常見問題頁：沒有招募詞
        Tree faq = new Tree("https://acc.thu.edu.tw/redirect.php?ID=FAQ3");
        faq.getRoot().setContent("東海大學 會計學系 - 義工及實習", "義工及實習", "為協助同學提早熟悉職場，本系推動會計實習課程");
        assertEquals(1, q.apply(faq, ""));
        assertEquals("實習制度說明", faq.getCapNote());
        // 銘傳：只有導覽列的「徵才」
        Tree mcu = new Tree("https://acc.mcu.edu.tw/internship");
        mcu.getRoot().setContent("實習 | 銘傳大學會計系", "盤點實習", "首頁 徵才 會計師事務所盤點實習 國稅局報稅服務隊");
        assertEquals(1, q.apply(mcu, ""));
        // 輔仁：徵才／實習訊息版，內文有多種招募詞
        Tree fju = new Tree("https://www.management.fju.edu.tw/subweb/acct/subedit.php?EID=238");
        fju.getRoot().setContent("輔仁大學會計學系", "徵才／實習訊息", "【法藍瓷】實習生 招募中 會計實習 職缺");
        assertEquals(3, q.apply(fju, ""));
        // 標題有招募詞的系所轉知公告
        Tree ann = new Tree("https://account.usc.edu.tw/p/406");
        ann.getRoot().setContent("資誠審計服務中心會計實習生招募 - 會計學系", "", "");
        assertEquals(3, q.apply(ann, ""));
        // 系辦轉貼的單則公告
        Tree post = new Tree("https://pc.wp.shu.edu.tw?p=1616");
        post.getRoot().setContent("【實習機會】宇航整合行銷有限公司校外實習 – 公共關係暨廣告學系", "", "校外實習 行銷");
        assertEquals(3, new QueryRelevance("行銷").apply(post, ""));
        // 「系統」不是系所
        assertFalse(QueryRelevance.isDepartmentProgramPage("台灣大學資訊系統實習", ""));
    }

    @Test
    void halfWidthCharactersCountAsHalf() {
        // 69 個字元的英文職缺標題：半形算半字後 34.5 字，算職缺行
        String pg = "(Taiwan) Campus Recruiting -2027 P&G Internship Program -Sales Intern";
        assertEquals(34.5, QueryRelevance.width(pg));
        assertEquals(3, new QueryRelevance("業務").level(tree(pg, "", ""), ""));
        assertEquals(4.0, QueryRelevance.width("行銷實習"));
        // 中文心得長句照樣排除
        String essay = "我在大三暑假拿到第一份 PM intern offer，以下分享整個面試準備的過程與心得，希望對大家有幫助";
        assertTrue(QueryRelevance.width(essay) > ScoreConfig.POSTING_LINE_MAX_CHARS);
        // 很長的英文句子（超過 80 個字元）照樣排除
        String en = "During my summer as a marketing intern I learned a lot about how product launches really work in practice";
        assertEquals(1, new QueryRelevance("行銷").level(tree("Blog", "", en), ""));
    }

    @Test
    void paidProgramHostsAreCappedAtMention() {
        // 2026-12-23「設計」第 1 名：付費海外實習仲介的方案介紹頁
        QueryRelevance q = new QueryRelevance("設計");
        Tree agency = new Tree("https://www.internsinasia.com/industry-destination/engineering-internship-in-taiwan");
        agency.getRoot().setContent("Engineering Internship in Taiwan", "", "Graphic Design 設計實習");
        assertEquals(1, q.apply(agency, ""));
        assertEquals("付費實習方案", agency.getCapNote());
        assertTrue(QueryRelevance.hostIn("https://www.goabroad.com/providers/atlas-internship", List.of("goabroad.com")));
        assertFalse(QueryRelevance.hostIn("https://notgoabroad.com/x", List.of("goabroad.com")));
    }

    @Test
    void newEssayTitleWords() {
        assertTrue(QueryRelevance.isEssay("今年暑假，我來到台灣設計研究院 (TDRI) 展開了為期兩個月的實習之旅！"));
        // 招募詞在長貼文的後段是內容，不算招募公告
        assertTrue(QueryRelevance.isEssay("班森的碩班生活 on Instagram: \"今年暑假，我來到台灣設計研究院 (TDRI) 展開了為期兩個月的實習之旅！"
                + " 在這篇貼文中，將會跟大家分享： ✔️ TDRI 的使命、組織架構以及實習生招募流程\""));
        assertTrue(QueryRelevance.isEssay("新手業務開發的實習日記"));
        assertTrue(QueryRelevance.isEssay("會計師事務所實習周記"));
        assertTrue(QueryRelevance.isEssay("【實習神隊友】開箱產品測試實習生的一天！"));
        assertTrue(QueryRelevance.isEssay("專訪 Y 社 SEO & BD 實習生 Chloe"));
        // 網站名稱的「徵才」「專欄」不算：只看頁面名稱
        assertTrue(QueryRelevance.isEssay(
                "進企業實習重要嗎？Yourator 實習生怎麼說？專訪 Y 社 SEO & BD 實習生 Chloe｜Yourator 職涯平台專欄｜找工作、求職、徵才"));
        assertFalse(QueryRelevance.isEssay("行銷實習生 - 某某公司｜Yourator 職涯平台專欄"));
        // 「成長」不算：成長行銷是職稱
        assertFalse(QueryRelevance.isEssay("成長行銷實習生 Growth Marketing Intern"));
    }

    @Test
    void newFieldSynonymsCountAsTheQuery() {
        assertEquals(3, new QueryRelevance("人資").level(tree("People Team Intern 人力資源實習生", "", ""), ""));
        assertEquals(3, new QueryRelevance("人資").level(tree("HR Intern", "", ""), ""));
        assertEquals(3, new QueryRelevance("法務").level(tree("Trainee Lawyer Intern", "", ""), ""));
        assertEquals(3, new QueryRelevance("會計").level(tree("審計服務實習生", "", ""), ""));
        assertEquals(3, new QueryRelevance("業務").level(tree("Sales Intern", "", ""), ""));
        // hr 用字邊界：threshold 不算
        assertEquals(0, new QueryRelevance("人資").level(tree("Threshold intern", "", ""), ""));
    }

    @Test
    void hardwareAndChipDesignIsNotTheDesignField() {
        QueryRelevance q = new QueryRelevance("設計");
        assertEquals(0, q.level(tree("System Design Intern, LDE - NVIDIA Internship in Taipei", "", ""), ""));
        assertEquals(0, q.level(tree("ASIC Physical Design Intern - 2027", "", "IC 設計實習生"), ""));
        assertEquals(0, new QueryRelevance("design").level(tree("Design Verification Intern", "", ""), ""));
        // 真的設計實習、同一頁另有設計實習時照樣算
        assertEquals(3, q.level(tree("Graphic Design Intern（平面設計實習生）", "", ""), ""));
        assertEquals(3, q.level(tree("職缺列表", "", "程式設計實習生\n視覺設計實習生"), ""));
        // 查詢本身是 IC 設計時不排除
        assertEquals(3, new QueryRelevance("IC設計").level(tree("IC設計實習生", "", ""), ""));
    }

    @Test
    void excludedTermsDoNotCountAsTheQuery() {
        // 「行政院」不是行政工作：長詞優先比對掉
        QueryRelevance q = new QueryRelevance("行政");
        assertEquals(0, q.level(tree("【111年實習】行政院環境保護署", "", ""), ""));
        assertEquals(3, q.level(tree("行政院實習公告", "", "行政助理實習生"), ""));
        assertEquals(1, q.level(tree("實習公告", "", "行政院、行政助理"), ""));
    }

    @Test
    void multiWordQueryNeedsEveryWord() {
        QueryRelevance q = new QueryRelevance("nvidia 行銷");
        assertEquals(List.of("nvidia", "行銷"), QueryRelevance.words("nvidia  行銷"));
        assertEquals(3, q.level(tree("資策會誠徵社群行銷助理實習生(NVIDIA專案)", "", ""), ""));
        assertEquals(3, q.level(tree("NVIDIA 實習", "", "行銷實習生"), ""));     // 兩個詞各有職缺行
        assertEquals(1, q.level(tree("NVIDIA 2026 學生實習", "", "行銷部門"), ""));  // 行銷只有提到
        assertEquals(0, q.level(tree("行銷實習生", "", ""), ""));                    // 沒有 nvidia
        assertEquals("有「nvidia 行銷」實習", q.tag(3, false));
        // 字典裡的領域整串比對，不切開
        assertEquals(List.of("software engineering"), QueryRelevance.words("software engineering"));
    }

    @Test
    void companyNamesMatchBothLanguages() {
        assertEquals(Set.of("輝達", "nvidia"), QueryRelevance.terms("輝達"));
        assertEquals(Set.of("NVIDIA", "輝達"), QueryRelevance.terms("NVIDIA"));
        assertEquals(3, new QueryRelevance("輝達").level(tree("NVIDIA Taiwan 2026 Student Internship", "", ""), ""));
        assertEquals(Set.of("台積電", "tsmc", "軟體工程", "software engineering", "software engineer", "軟體開發",
                "software development"), QueryRelevance.terms("台積電 軟體工程"));
        // 職缺寫 Software Engineer，不是 software engineering
        assertEquals(3, new QueryRelevance("台積電 軟體工程").level(
                tree("TSMC IT Internship", "", "Software Engineer Intern"), ""));
    }

    @Test
    void similarJobsPageIsCappedAtMention() {
        // 104：標題裡的職缺只是比對基準，頁面列的是別的職缺
        QueryRelevance q = new QueryRelevance("PM");
        Tree similar = new Tree("https://www.104.com.tw/job/similar/93fwv");
        similar.getRoot().setFallbackContent("與「【商務PM】實習生」相似的工作",
                "與數據雲科技股份有限公司「【商務PM】實習生」相似的工作。資安實習生【東元電機】", "HTTP 403", "Tavily content");
        assertEquals(1, q.apply(similar, ""));
        assertEquals("相似工作推薦", similar.getCapNote());
        assertEquals("提到「PM」（相似工作推薦；網頁讀不到，依搜尋摘要）", q.tag(1, similar.getCapNote(), true));
        assertEquals(3, q.level(tree("【商務PM】實習生", "", ""), ""));
    }

    @Test
    void schoolProgramPageIsCappedAtMention() {
        QueryRelevance q = new QueryRelevance("設計");
        Tree school = tree("中國科技大學視覺傳達設計系暨碩士班｜實習專區", "", "設計實習 實習生 成果展");
        assertEquals(1, q.apply(school, ""));
        assertEquals("實習制度說明", school.getCapNote());
        // 有招募詞的不受影響
        assertEquals(3, q.level(tree("學生實習辦法（114年下學期設計實習生招募）", "", ""), ""));
    }

    @Test
    void skillQueryCountsPostingLineWithSkillAnywhere() {
        // 技能寫在條件欄、不在職稱（2026-12-17 Yourator 中租職缺）
        Tree job = tree("【學生實習】資訊處AI助理工程師-實習生 - 中租控股｜Yourator", "",
                "工作內容\n協助 AI 專案開發\n條件要求\n熟悉 Python 或 Java 程式語言，每週排班至少 3 天");
        assertEquals(3, new QueryRelevance("Python").level(job, ""));
        assertEquals(3, new QueryRelevance("java").level(job, ""));
        // 一般領域仍要同一行
        assertEquals(1, new QueryRelevance("行銷").level(tree("工程實習生", "", "與行銷部門合作"), ""));
        // 沒有實習職缺行時只算提到
        assertEquals(1, new QueryRelevance("Python").level(tree("Python 教學", "", "Python 基礎語法課程"), ""));
        // JavaScript 不算 Java
        assertEquals(0, new QueryRelevance("Java").level(tree("前端實習生", "", "熟悉 JavaScript"), ""));
    }

    @Test
    void salaryPageIsOnlyAMention() {
        assertEquals("薪資情報", QueryRelevance.capNote("裕隆集團_裕隆汽車製造股份有限公司 人資實習生 薪水情報 | 比薪水",
                "https://salary.tw/salary/1", ""));
        // 文章或公告提到薪水不算薪資情報頁
        assertNull(QueryRelevance.capNote("暑期實習有薪水！某公司實習生招募", "https://a.com/1", ""));
    }

    @Test
    void departmentBoardIsNotASinglePosting() {
        com.example.search.core.Node board = new com.example.search.core.Node("https://a.edu.tw/1", 0);
        board.setContent("輔仁大學會計學系", "", "招募會計實習生 徵才說明會 報名至115年6月24日止");
        assertTrue(QueryRelevance.isDepartmentBoard(board));
        com.example.search.core.Node post = new com.example.search.core.Node("https://a.edu.tw/2", 0);
        post.setContent("【實習】某公司實習生招募 - 會計學系", "", "招募 徵才 報名至115年6月24日止");
        assertFalse(QueryRelevance.isDepartmentBoard(post));
    }
}
