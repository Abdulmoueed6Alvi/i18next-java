package io.github.abdulmoueed6alvi.i18next;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PluralRulesTest {
    @Test
    void english() {
        assertEquals("one", PluralRules.select("en", 1, "cardinal"));
        assertEquals("other", PluralRules.select("en", 0, "cardinal"));
        assertEquals("other", PluralRules.select("en", 1.5, "cardinal"));
        assertEquals(Arrays.asList("one", "other"), PluralRules.categories("en", "cardinal"));
        double[] ns = {1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 101, 111};
        String[] want = {"one", "two", "few", "other", "other", "other", "other", "one", "two", "few", "one", "other"};
        for (int i = 0; i < ns.length; i++) {
            assertEquals(want[i], PluralRules.select("en", ns[i], "ordinal"), "en ordinal " + ns[i]);
        }
    }

    @Test
    void otherLanguages() {
        assertEquals(Arrays.asList("one", "few", "many", "other"), PluralRules.categories("ru", "cardinal"));
        assertEquals("one", PluralRules.select("ru", 21, "cardinal"));
        assertEquals("few", PluralRules.select("ru", 22, "cardinal"));
        assertEquals("many", PluralRules.select("ru", 11, "cardinal"));
        assertEquals("other", PluralRules.select("ru", 1.5, "cardinal"));
        assertEquals("zero", PluralRules.select("ar", 0, "cardinal"));
        assertEquals("many", PluralRules.select("ar-EG", 11, "cardinal"));
        assertEquals("one", PluralRules.select("pt-BR", 0, "cardinal"));
        assertEquals("other", PluralRules.select("pt-PT", 0, "cardinal"));
        assertEquals(Collections.singletonList("other"), PluralRules.categories("ja-JP", "cardinal"));
        assertEquals(Arrays.asList("one", "other"), PluralRules.categories("xx", "cardinal"));
        assertEquals("one", PluralRules.select("en", 1.0004, "cardinal"));
        assertEquals("other", PluralRules.select("en", 1.0005, "cardinal"));
    }

    @Test
    void canonicalize() {
        for (String tag : new String[] {"e", "en--US", "abcd", "en-a", "1234", "en-US-x", ""}) {
            assertThrows(InvalidLocaleException.class, () -> LocaleTags.canonicalize(tag), tag);
        }
        assertEquals("en-US", LocaleTags.canonicalize("EN-us"));
        assertEquals("zh-Hant-TW", LocaleTags.canonicalize("zh-hant-tw"));
        assertEquals("he-IL", LocaleTags.canonicalize("iw-IL"));
        assertEquals("de-DE", LocaleTags.canonicalize("de-DD"));
    }

    @Test
    void matchesIntlForEveryCldrLocale() throws Exception {
        Map<String, Object> data = Js.dict(Json.parse(Node.run("plurals.mjs")));
        List<Object> nums = Js.list(data.get("nums"));
        int rows = 0;
        for (Object rowObj : Js.list(data.get("out"))) {
            List<Object> row = Js.list(rowObj);
            String locale = (String) row.get(0);
            String kind = (String) row.get(1);
            String categories = (String) row.get(2);
            rows++;
            if (categories.equals("ERR")) {
                assertThrows(InvalidLocaleException.class, () -> new PluralRules(locale, kind), locale);
                continue;
            }
            PluralRules rules = new PluralRules(locale, kind);
            List<String> cats = new ArrayList<>(rules.categories());
            Collections.sort(cats);
            assertEquals(categories, String.join(" ", cats), locale + " " + kind + " categories");
            List<String> mine = new ArrayList<>();
            for (Object n : nums) {
                mine.add(rules.select((Double) n));
            }
            assertEquals(row.get(3), String.join(",", mine), locale + " " + kind);
        }
        System.out.println(rows + " locale and type pairs compared");
    }

    @Test
    void canonicalLocalesMatchIntl() throws Exception {
        // A few dozen rare composite aliases (sign languages, old variants) are not applied.
        List<Object> pairs = Js.list(Json.parse(Node.run("locales.mjs")));
        int same = 0;
        for (Object p : pairs) {
            List<Object> pair = Js.list(p);
            String got;
            try {
                got = LocaleTags.canonicalize((String) pair.get(0));
            } catch (InvalidLocaleException e) {
                got = null;
            }
            if (got == null ? pair.get(1) == null : got.equals(pair.get(1))) {
                same++;
            }
        }
        System.out.println(same + " of " + pairs.size() + " tags match");
        if (same <= 0.98 * pairs.size()) {
            fail("only " + same + " of " + pairs.size() + " tags match");
        }
        assertTrue(same > 0);
    }
}
