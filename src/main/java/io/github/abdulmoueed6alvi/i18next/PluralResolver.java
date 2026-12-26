package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Picks the plural suffix (_one, _few, _ordinal_two, ...) for a language and count. */
public final class PluralResolver {
    private final LanguageUtils languageUtils;
    private final Object prepend;
    private Map<String, PluralRules> cache = new HashMap<>(); // a null value is the dummy rule

    PluralResolver(LanguageUtils languageUtils, Object prepend, Logger logger) {
        this.languageUtils = languageUtils;
        this.prepend = prepend;
    }

    /** Empties the rule cache. */
    public void clearCache() {
        cache = new HashMap<>();
    }

    private static boolean ordinal(Map<String, Object> options) {
        return Js.truthy(Js.get(options, "ordinal"));
    }

    private PluralRules rule(Object code, boolean ordinal) {
        // Intl.PluralRules(undefined) uses the default locale (en in Node).
        String text = Js.isNullish(code) ? "en" : Js.toJsString(code);
        String cleaned = Js.rstr(Utils.cleanedCode(text.equals("dev") ? "en" : text));
        String kind = ordinal ? "ordinal" : "cardinal";
        String key = cleaned + "\0" + kind;
        if (cache.containsKey(key)) {
            return cache.get(key);
        }
        PluralRules found;
        try {
            found = PluralRules.forLocale(cleaned, kind);
        } catch (InvalidLocaleException e) {
            if (!text.contains("-") && !text.contains("_")) {
                return null;
            }
            return rule(languageUtils.getLanguagePartFromCode(text), ordinal);
        }
        if (cache.size() >= 1000) {
            cache = new HashMap<>();
        }
        cache.put(key, found);
        return found;
    }

    private static List<String> categoriesOf(PluralRules r) {
        return r == null ? Arrays.asList("one", "other") : r.categories();
    }

    /** ToNumber(count), as Intl.PluralRules.select applies it. */
    static double countNumber(Object count) {
        if (count instanceof Double) {
            return (Double) count;
        }
        if (count instanceof Boolean) {
            return (Boolean) count ? 1 : 0;
        }
        if (count == null) {
            return 0;
        }
        if (count instanceof String || count instanceof List) {
            Double d = Js.toNumber(Js.toJsString(count));
            if (d != null) {
                return d;
            }
        }
        return Double.NaN;
    }

    private String prefix(boolean ordinal) {
        String pre = Js.isUndefined(prepend) ? "undefined" : Js.rstr(prepend);
        return ordinal ? pre + "ordinal" + pre : pre;
    }

    /** Whether the language has more than one plural form. */
    public boolean needsPlural(Object code, Map<String, Object> options) {
        return categoriesOf(rule(code, ordinal(options))).size() > 1;
    }

    /** The plural suffixes of a language in i18next's order. */
    public List<String> getSuffixes(Object code, Map<String, Object> options) {
        boolean ord = ordinal(options);
        String pre = prefix(ord);
        List<String> out = new ArrayList<>();
        for (String c : categoriesOf(rule(code, ord))) {
            out.add(pre + c);
        }
        return out;
    }

    /** The key with each plural suffix. */
    public List<String> getPluralFormsOfKey(Object code, String key, Map<String, Object> options) {
        List<String> out = new ArrayList<>();
        for (String s : getSuffixes(code, options)) {
            out.add(key + s);
        }
        return out;
    }

    /** The suffix for count ("_one", "_ordinal_two", ...). */
    public String getSuffix(Object code, Object count, Map<String, Object> options) {
        boolean ord = ordinal(options);
        PluralRules r = rule(code, ord);
        String cat;
        if (r == null) {
            cat = count instanceof Double && (Double) count == 1 ? "one" : "other";
        } else {
            cat = r.select(countNumber(count));
        }
        return prefix(ord) + cat;
    }
}
