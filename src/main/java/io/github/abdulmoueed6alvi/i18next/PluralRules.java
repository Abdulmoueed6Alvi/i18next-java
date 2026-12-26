package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CLDR plural rules, picked the way Intl.PluralRules picks them in Node.
 *
 * <pre>{@code
 * PluralRules.select("ru", 3, "cardinal");     // "few"
 * PluralRules.select("en", 2, "ordinal");      // "two"
 * PluralRules.categories("ar", "cardinal");   // [zero, one, two, few, many, other]
 * }</pre>
 */
public final class PluralRules {
    /** i18next's suffix order. */
    public static final List<String> ORDER = Collections.unmodifiableList(Arrays.asList("zero", "one", "two", "few", "many", "other"));
    private static final Pattern OR = Pattern.compile("\\s+or\\s+");
    private static final Pattern AND = Pattern.compile("\\s+and\\s+");
    private static final Pattern RELATION = Pattern.compile("([niftvwce])\\s*(?:%\\s*([0-9]+))?\\s*(!=|=)\\s*(.+)", Pattern.DOTALL);
    private static final Pattern EXT_SPLIT = Pattern.compile("(?i)-[a-wyz0-9]-|-x-");
    private static final Map<String, PluralRules> CACHE = new LinkedHashMap<>();

    private static final class Relation {
        final String operand;
        final int mod;
        final boolean negate;
        final long[][] ranges;

        Relation(String operand, int mod, boolean negate, long[][] ranges) {
            this.operand = operand;
            this.mod = mod;
            this.negate = negate;
            this.ranges = ranges;
        }
    }

    private final String type;
    private final String locale;
    private final String ruleKey;
    private final List<String> ruleCategories = new ArrayList<>();
    private final List<List<List<Relation>>> rules = new ArrayList<>();
    private final List<String> categories = new ArrayList<>();

    /**
     * Rules for a locale; type is "cardinal" or "ordinal".
     *
     * @throws InvalidLocaleException for a tag Intl.PluralRules would reject
     */
    public PluralRules(String locale, String type) {
        this.type = "ordinal".equals(type) ? "ordinal" : "cardinal";
        this.locale = LocaleTags.canonicalize(locale);
        LocaleTags.Data d = LocaleTags.data();
        this.ruleKey = findRules(d.overrides.get(this.type), d.rules.get(this.type));
        Map<String, Object> table = d.rules.get(this.type).get(ruleKey);
        for (Map.Entry<String, Object> e : table.entrySet()) {
            if (!e.getKey().equals("other")) {
                ruleCategories.add(e.getKey());
                rules.add(parse((String) e.getValue()));
            }
        }
        for (String c : ORDER) {
            if (table.containsKey(c)) {
                categories.add(c);
            }
        }
    }

    /** Cached rules for a locale. */
    public static PluralRules forLocale(String locale, String type) {
        String t = "ordinal".equals(type) ? "ordinal" : "cardinal";
        String key = locale + "\0" + t;
        synchronized (CACHE) {
            PluralRules r = CACHE.get(key);
            if (r != null) {
                return r;
            }
        }
        PluralRules r = new PluralRules(locale, t);
        synchronized (CACHE) {
            if (CACHE.size() >= 1000) {
                CACHE.clear();
            }
            CACHE.put(key, r);
        }
        return r;
    }

    /** The plural category of number in locale. */
    public static String select(String locale, double number, String type) {
        return forLocale(locale, type).select(number);
    }

    /** The categories of locale in i18next's order. */
    public static List<String> categories(String locale, String type) {
        return forLocale(locale, type).categories();
    }

    /** "cardinal" or "ordinal". */
    public String type() {
        return type;
    }

    /** The canonical locale. */
    public String locale() {
        return locale;
    }

    /** The categories in i18next's order (zero, one, two, few, many, other). */
    public List<String> categories() {
        return Collections.unmodifiableList(categories);
    }

    /** The category of number. */
    public String select(double number) {
        Operands o = Operands.of(number);
        if (o == null) {
            return "other";
        }
        for (int c = 0; c < rules.size(); c++) {
            for (List<Relation> ands : rules.get(c)) {
                boolean all = true;
                for (Relation rel : ands) {
                    if (!test(rel, o)) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    return ruleCategories.get(c);
                }
            }
        }
        return "other";
    }

    private static final class Operands {
        String whole;
        int milli;
        long i;
        long v;
        long f;

        static Operands of(double number) {
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                return null;
            }
            Operands o = new Operands();
            if (number == 0) {
                o.whole = "0";
                return o;
            }
            Object[] sd = Js.shortestDigits(Math.abs(number));
            String digits = (String) sd[0];
            int point = (Integer) sd[1];
            int k = digits.length();
            String intPart;
            String frac = "";
            if (point >= k) {
                intPart = digits + "0".repeat(point - k);
            } else if (point > 0) {
                intPart = digits.substring(0, point);
                frac = digits.substring(point);
            } else {
                intPart = "0";
                frac = "0".repeat(-point) + digits;
            }
            String padded = frac + "0000";
            int milli = Integer.parseInt(padded.substring(0, 3));
            if (padded.charAt(3) >= '5') {
                milli++;
                if (milli == 1000) {
                    milli = 0;
                    intPart = increment(intPart);
                }
            }
            String whole = intPart.replaceFirst("^0+", "");
            if (whole.isEmpty()) {
                whole = "0";
            }
            String fracText = milli == 0 ? "" : String.format(java.util.Locale.ROOT, "%03d", milli).replaceFirst("0+$", "");
            String iText = whole.length() > 18 ? whole.substring(whole.length() - 18) : whole;
            o.whole = whole;
            o.milli = milli;
            o.i = Long.parseLong(iText);
            o.f = fracText.isEmpty() ? 0 : Long.parseLong(fracText);
            o.v = fracText.length();
            return o;
        }

        long value(String operand) {
            switch (operand) {
                case "i": return i;
                case "v": case "w": return v;
                case "f": case "t": return f;
                default: return 0;
            }
        }
    }

    private static String increment(String digits) {
        char[] b = digits.toCharArray();
        for (int i = b.length - 1; i >= 0; i--) {
            if (b[i] != '9') {
                b[i]++;
                return new String(b);
            }
            b[i] = '0';
        }
        return "1" + new String(b);
    }

    private static long modDigits(String digits, int mod) {
        long r = 0;
        for (int i = 0; i < digits.length(); i++) {
            r = (r * 10 + (digits.charAt(i) - '0')) % mod;
        }
        return r;
    }

    private static boolean inRanges(Relation rel, long value) {
        for (long[] r : rel.ranges) {
            if (r[0] <= value && value <= r[1]) {
                return true;
            }
        }
        return false;
    }

    private static boolean test(Relation rel, Operands o) {
        boolean hit = false;
        if (rel.operand.equals("n")) {
            if (o.milli == 0) {
                if (rel.mod != 0) {
                    hit = inRanges(rel, modDigits(o.whole, rel.mod));
                } else if (o.whole.length() <= 18) {
                    hit = inRanges(rel, Long.parseLong(o.whole));
                }
            }
        } else {
            long value = o.value(rel.operand);
            if (rel.mod != 0) {
                value %= rel.mod;
            }
            hit = inRanges(rel, value);
        }
        return rel.negate != hit;
    }

    private static List<List<Relation>> parse(String expr) {
        List<List<Relation>> ors = new ArrayList<>();
        for (String andPart : OR.split(expr, -1)) {
            List<Relation> ands = new ArrayList<>();
            for (String rel : AND.split(andPart, -1)) {
                Matcher m = RELATION.matcher(rel.trim());
                if (!m.matches()) {
                    throw new IllegalArgumentException("i18next: unsupported plural rule: " + rel);
                }
                List<long[]> ranges = new ArrayList<>();
                for (String item : m.group(4).split(",")) {
                    String[] bounds = item.trim().split("\\.\\.", 2);
                    long lo = Long.parseLong(bounds[0].trim());
                    long hi = bounds.length > 1 ? Long.parseLong(bounds[1].trim()) : lo;
                    ranges.add(new long[] {lo, hi});
                }
                String operand = m.group(1).equals("c") ? "e" : m.group(1);
                int mod = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
                ands.add(new Relation(operand, mod, m.group(3).equals("!="), ranges.toArray(new long[0][])));
            }
            ors.add(ands);
        }
        return ors;
    }

    private String findRules(Map<String, String> overrides, Map<String, Map<String, Object>> table) {
        String base = EXT_SPLIT.split(locale, 2)[0];
        if (overrides.containsKey(base)) {
            return overrides.get(base);
        }
        List<String> parts = Utils.split(base, "-");
        for (int n = parts.size(); n > 0; n--) {
            String candidate = String.join("-", parts.subList(0, n));
            if (overrides.containsKey(candidate)) {
                return overrides.get(candidate);
            }
            if (!candidate.equals("und") && table.containsKey(candidate)) {
                return candidate;
            }
        }
        return "en";
    }
}
