package com.example.search.core;

/**
 * 一個計分用的關鍵字（§6.2）。
 *
 * @param term   關鍵字本身（已正規化：NFKC、英文小寫）
 * @param weight 權重 w
 * @param group  組別（核心詞、條件詞、資訊詞、干擾詞）
 */
public record Keyword(String term, double weight, String group) {

    /** 含任何中日韓統一表意文字就視為中文關鍵字（用子字串比對），否則是英文（用字邊界比對）。 */
    public boolean isChinese() {
        return term.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN);
    }
}
