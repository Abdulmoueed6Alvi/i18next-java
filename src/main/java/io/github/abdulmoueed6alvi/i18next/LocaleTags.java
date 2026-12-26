package io.github.abdulmoueed6alvi.i18next;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What i18next gets from Intl.getCanonicalLocales: a check that a language
 * tag is well formed, canonical letter case, and the common language and
 * region aliases.
 */
public final class LocaleTags {
    private static final Pattern LANG = Pattern.compile("(?i)[a-z]{2,3}|[a-z]{5,8}");
    private static final Pattern SCRIPT = Pattern.compile("(?i)[a-z]{4}");
    private static final Pattern REGION = Pattern.compile("(?i)[a-z]{2}|[0-9]{3}");
    private static final Pattern VARIANT = Pattern.compile("(?i)[a-z0-9]{5,8}|[0-9][a-z0-9]{3}");
    private static final Pattern PRIVATE = Pattern.compile("(?i)[a-z0-9]{1,8}");
    private static final Pattern SINGLETON = Pattern.compile("(?i)[0-9a-wy-z]");
    private static final Pattern EXT_PART = Pattern.compile("(?i)[a-z0-9]{2,8}");

    static final class Data {
        final Map<String, String> languageAliases;
        final Map<String, String> regionAliases;
        final Map<String, Map<String, String>> overrides = new HashMap<>();
        final Map<String, Map<String, Map<String, Object>>> rules = new HashMap<>();

        Data(Map<String, Object> parsed) {
            languageAliases = strings(parsed.get("languageAliases"));
            regionAliases = strings(parsed.get("regionAliases"));
            for (String type : new String[] {"cardinal", "ordinal"}) {
                Map<String, Object> t = Js.dict(parsed.get(type));
                overrides.put(type, strings(t.get("overrides")));
                Map<String, Map<String, Object>> r = new HashMap<>();
                for (Map.Entry<String, Object> e : Js.dict(t.get("rules")).entrySet()) {
                    r.put(e.getKey(), Js.dict(e.getValue()));
                }
                rules.put(type, r);
            }
        }

        private static Map<String, String> strings(Object v) {
            Map<String, String> out = new HashMap<>();
            for (Map.Entry<String, Object> e : Js.dict(v).entrySet()) {
                if (e.getValue() instanceof String) {
                    out.put(e.getKey(), (String) e.getValue());
                }
            }
            return out;
        }
    }

    private static volatile Data data;

    private LocaleTags() {
    }

    static Data data() {
        Data d = data;
        if (d == null) {
            synchronized (LocaleTags.class) {
                d = data;
                if (d == null) {
                    try (InputStream in = LocaleTags.class.getResourceAsStream("plurals.json")) {
                        if (in == null) {
                            throw new IllegalStateException("i18next: plurals.json is missing from the jar");
                        }
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        in.transferTo(out);
                        d = new Data(Js.dict(Json.parse(out.toString(StandardCharsets.UTF_8))));
                        data = d;
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            }
        }
        return d;
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /**
     * Intl.getCanonicalLocales(tag)[0].
     *
     * @throws InvalidLocaleException where Intl would throw
     */
    public static String canonicalize(String tag) {
        if (tag == null || tag.isEmpty()) {
            throw new InvalidLocaleException("'" + tag + "'");
        }
        List<String> parts = new ArrayList<>(Utils.split(tag, "-"));
        String language = parts.remove(0);
        if (!LANG.matcher(language).matches()) {
            throw new InvalidLocaleException("'" + tag + "'");
        }
        language = lower(language);
        String script = "";
        String region = "";
        if (!parts.isEmpty() && SCRIPT.matcher(parts.get(0)).matches()) {
            String p = lower(parts.remove(0));
            script = p.substring(0, 1).toUpperCase(Locale.ROOT) + p.substring(1);
        }
        if (!parts.isEmpty() && REGION.matcher(parts.get(0)).matches()) {
            region = parts.remove(0).toUpperCase(Locale.ROOT);
        }
        List<String> variants = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        while (!parts.isEmpty() && VARIANT.matcher(parts.get(0)).matches()) {
            String v = lower(parts.remove(0));
            if (!seen.add(v)) {
                throw new InvalidLocaleException("duplicate variant in '" + tag + "'");
            }
            variants.add(v);
        }
        List<String> extensions = parseExtensions(parts, tag);
        Data d = data();
        String aliasTo = d.languageAliases.get(language);
        if (aliasTo != null && !aliasTo.isEmpty()) {
            List<String> aliasParts = Utils.split(aliasTo, "-");
            language = aliasParts.get(0);
            for (String p : aliasParts.subList(1, aliasParts.size())) {
                if (SCRIPT.matcher(p).matches()) {
                    if (script.isEmpty()) {
                        script = p;
                    }
                } else if (REGION.matcher(p).matches()) {
                    if (region.isEmpty()) {
                        region = p;
                    }
                }
            }
        }
        if (!region.isEmpty()) {
            region = d.regionAliases.getOrDefault(region, region);
        }
        Collections.sort(variants);
        List<String> out = new ArrayList<>();
        for (String p : new String[] {language, script, region}) {
            if (!p.isEmpty()) {
                out.add(p);
            }
        }
        out.addAll(variants);
        out.addAll(extensions);
        return String.join("-", out);
    }

    private static List<String> parseExtensions(List<String> parts, String tag) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        while (!parts.isEmpty()) {
            String singleton = parts.remove(0);
            if (lower(singleton).equals("x")) {
                if (parts.isEmpty()) {
                    throw new InvalidLocaleException("invalid private use in '" + tag + "'");
                }
                for (String p : parts) {
                    if (!PRIVATE.matcher(p).matches()) {
                        throw new InvalidLocaleException("invalid private use in '" + tag + "'");
                    }
                }
                out.add("x");
                out.add(lower(String.join("-", parts)));
                break;
            }
            if (!SINGLETON.matcher(singleton).matches()) {
                throw new InvalidLocaleException("'" + tag + "'");
            }
            singleton = lower(singleton);
            if (!seen.add(singleton)) {
                throw new InvalidLocaleException("duplicate extension in '" + tag + "'");
            }
            List<String> body = new ArrayList<>();
            body.add(singleton);
            while (!parts.isEmpty() && EXT_PART.matcher(parts.get(0)).matches()) {
                body.add(lower(parts.remove(0)));
            }
            if (body.size() == 1) {
                throw new InvalidLocaleException("empty extension in '" + tag + "'");
            }
            out.add(String.join("-", body));
        }
        return out;
    }

    /** Whether canonicalize accepts the tag. */
    public static boolean isValid(String tag) {
        try {
            canonicalize(tag);
            return true;
        } catch (InvalidLocaleException e) {
            return false;
        }
    }
}
