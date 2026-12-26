package io.github.abdulmoueed6alvi.i18next;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class I18nextTest {
    private static I18next newInstance(Map<String, Object> extra) {
        Map<String, Object> opts = new HashMap<>();
        opts.put("lng", "en");
        opts.put("fallbackLng", "en");
        opts.put("resources", Map.of(
            "en", Map.of("translation", Map.of(
                "hello", "Hello {{name}}!",
                "deep", Map.of("inner", "Inner", "list", List.of("a", "b")),
                "loop", "$t(loop2)",
                "loop2", "$t(loop, {\"context\": \"x\"})")),
            "de", Map.of("translation", Map.of("hello", "Hallo {{name}}!"))));
        opts.putAll(extra);
        return new I18next(opts);
    }

    @Test
    void basics() {
        I18next i = newInstance(Map.of());
        assertEquals("Hello Ada!", i.t("hello", Map.of("name", "Ada")));
        assertEquals("missing.key", i.t("missing.key"));
        assertEquals("Default 1", i.t("missing", "Default {{x}}", Map.of("x", 1)));
        assertEquals("Hello Bo!", i.t(List.of("nope", "hello"), Map.of("name", "Bo")));
        assertTrue(i.exists("deep.inner"));
        assertFalse(i.exists("deep.nope"));
    }

    @Test
    void returnObjectsAndDetails() {
        I18next i = newInstance(Map.of());
        Object obj = i.translate("deep", Map.of("returnObjects", true));
        assertEquals(Map.of("inner", "Inner", "list", List.of("a", "b")), obj);
        Details d = (Details) i.translate("hello", Map.of("name", "Ada", "returnDetails", true));
        assertEquals("Hello Ada!", d.res);
        assertEquals("en", d.usedLng);
        assertEquals("translation", d.usedNS);
        assertTrue(d.toString().contains("\"usedParams\":{\"name\":\"Ada\"}"), d.toString());
    }

    @Test
    void changeLanguageAndEvents() {
        I18next i = newInstance(Map.of());
        List<Object> changed = new ArrayList<>();
        i.on("languageChanged", args -> changed.add(args[0]));
        i.changeLanguage("de-AT");
        assertEquals("de-AT", i.getLanguage());
        assertEquals("de", i.getResolvedLanguage());
        assertEquals("Hallo Jo!", i.t("hello", Map.of("name", "Jo")));
        assertEquals(List.of("de-AT"), changed);
        int[] once = {0};
        i.once("added", args -> once[0]++);
        i.addResource("de", "translation", "bye", "Tschüss");
        i.addResource("de", "translation", "bye2", "Tschüss");
        assertEquals(1, once[0]);
        assertEquals("Tschüss", i.t("bye"));
    }

    @Test
    void bundlesAndClones() {
        I18next i = newInstance(Map.of());
        i.addResourceBundle("en", "common", Map.of("ok", "OK", "nested", Map.of("a", "A")), true, true);
        assertEquals("A", i.t("common:nested.a"));
        I18next shared = i.cloneInstance(Map.of("lng", "de"));
        i.addResource("de", "translation", "late", "Spät");
        assertEquals("Spät", shared.t("late"));
        assertEquals("de", shared.getLanguage());
        assertEquals("en", i.getLanguage());
        I18next forked = i.cloneInstance(Map.of("forkResourceStore", true));
        i.addResource("en", "translation", "later", "Later");
        assertEquals("later", forked.t("later"));
        i.removeResourceBundle("en", "common");
        assertFalse(i.hasResourceBundle("en", "common"));
    }

    @Test
    void loadDirectory() throws Exception {
        I18next i = new I18next(Map.of("lng", "ur", "fallbackLng", "en"));
        i.loadDirectory(Path.of("examples", "locales"), null);
        assertEquals("آپ کی ٹوکری میں 1 چیز ہے", i.t("cart.items", Map.of("count", 1)));
        assertEquals("Thanks for shopping with Example Store", i.t("footer"));
        assertEquals("rtl", i.dir());
        assertEquals("ltr", i.dir("en"));
        assertThrows(java.io.IOException.class, () -> I18next.readDirectory(Path.of("does-not-exist"), null));
    }

    @Test
    void nestingLoopThrows() {
        I18next i = newInstance(Map.of());
        assertThrows(NestingException.class, () -> i.t("loop", Map.of("context", "x")));
    }

    @Test
    void javaValuesAreAccepted() {
        I18next i = new I18next(Map.of("lng", "en", "resources", Map.of(
            "en", Map.of("translation", Map.of("n", "{{count}} of {{total}}", "list", "{{items}}")))));
        assertEquals("3 of 7", i.t("n", Map.of("count", 3L, "total", (short) 7)));
        assertEquals("a,b", i.t("list", Map.of("items", List.of("a", "b"))));
        assertEquals("1.5 of 2", i.t("n", Map.of("count", 1.5, "total", 2)));
        assertEquals("0.1 of 100", i.t("n", Map.of("count", new java.math.BigDecimal("0.1"), "total", 1e2)));
    }

    @Test
    void postProcessorAndHandlers() {
        List<String> missing = new ArrayList<>();
        I18next i = newInstance(Map.of("saveMissing", true,
            "missingKeyHandler", (MissingKeyHandler) (lngs, ns, key, fb, update, o) -> missing.add(key)));
        i.addPostProcessor("shout", (v, keys, o, t) -> String.valueOf(v).toUpperCase(Locale.ROOT) + "!");
        assertEquals("HELLO X!!", i.t("hello", Map.of("name", "x", "postProcess", "shout")));
        i.t("nope");
        assertEquals(List.of("nope"), missing);
    }

    @Test
    void numbersPrintLikeJavaScript() {
        assertEquals("0.1", Js.numberToString(0.1));
        assertEquals("1e+21", Js.numberToString(1e21));
        assertEquals("123456789012345680000", Js.numberToString(123456789012345678901.0));
        assertEquals("1.5e-7", Js.numberToString(1.5e-7));
        assertEquals("0.000001", Js.numberToString(1e-6));
        assertEquals("-2", Js.numberToString(-2.0));
        assertEquals("2e+23", Js.numberToString(2e23));
    }

    @Test
    void jsonKeepsOrderAndRoundTrips() {
        Object v = Json.parse("{\"b\":1,\"a\":[true,null,\"x\\u00e9\"],\"c\":{\"z\":-0.5e1}}");
        assertEquals("{\"b\":1,\"a\":[true,null,\"xé\"],\"c\":{\"z\":-5}}", Json.stringify(v));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":}"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("[1,]"));
    }
}
