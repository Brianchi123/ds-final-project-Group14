package com.example.search.model;

import com.example.search.core.ScoreConfig;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RegionTest {

    @Test
    void everyCityBelongsToExactlyOneArea() {
        Set<Region> seen = new HashSet<>();
        for (Region g : Region.groups()) {
            for (Region c : g.members()) {
                assertTrue(seen.add(c), c + " 出現在兩個區域");
                assertEquals(g, c.group());
                assertTrue(ScoreConfig.REGION_SYNONYMS.containsKey(c.label()), c + " 沒有同義詞");
            }
        }
        assertEquals(20, seen.size());   // 22 個縣市，新竹市＋新竹縣、嘉義市＋嘉義縣各合併成一個選項
    }

    @Test
    void areasAndQueryTerms() {
        assertEquals(List.of(Region.NORTH, Region.CENTRAL, Region.SOUTH, Region.EAST, Region.ISLANDS), Region.groups());
        assertEquals("台中", Region.CENTRAL.queryTerm());
        assertEquals("彰化", Region.CHANGHUA.queryTerm());
        assertEquals("整個中部", Region.CENTRAL.optionText());
        assertNull(Region.REMOTE.group());
        assertTrue(Region.REMOTE.members().isEmpty());
    }

    @Test
    void fromParamAcceptsNamesAndLabels() {
        assertEquals(Region.CENTRAL, Region.fromParam("central"));
        assertEquals(Region.HUALIEN, Region.fromParam("花蓮"));
        assertEquals(Region.SOUTH, Region.fromParam("南部"));
        assertThrows(IllegalArgumentException.class, () -> Region.fromParam("火星"));
    }
}
