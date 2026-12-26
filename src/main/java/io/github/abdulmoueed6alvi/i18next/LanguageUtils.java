package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Formats language codes and works out the lookup order ("de-AT" -> "de" -> fallbacks). */
public final class LanguageUtils {
    private final Map<String, Object> options;
    private final Logger logger;
    private Map<String, Object> formatted = new HashMap<>();
    private Map<String, List<Object>> hierarchyCache = new HashMap<>();
    private Object cachedFallback = Js.UNDEFINED;

    LanguageUtils(Map<String, Object> options, Logger logger) {
        this.options = options;
        this.logger = logger.create("languageUtils");
    }

    private Object opt(String key) {
        return Js.get(options, key);
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /** Empties the caches. */
    public void clearCache() {
        formatted = new HashMap<>();
        hierarchyCache = new HashMap<>();
    }

    /** "zh-Hant" for "zh-Hant-TW", null when there is none. */
    public Object getScriptPartFromCode(Object code) {
        code = Utils.cleanedCode(code);
        if (!(code instanceof String) || !((String) code).contains("-")) {
            return null;
        }
        List<String> p = new ArrayList<>(Utils.split((String) code, "-"));
        if (p.size() == 2) {
            return null;
        }
        p.remove(p.size() - 1);
        if (lower(p.get(p.size() - 1)).equals("x")) {
            return null;
        }
        return formatLanguageCode(String.join("-", p));
    }

    /** "de" for "de-AT". */
    public Object getLanguagePartFromCode(Object code) {
        code = Utils.cleanedCode(code);
        if (!(code instanceof String) || ((String) code).isEmpty()) {
            return code;
        }
        String s = (String) code;
        if (!s.contains("-")) {
            return formatLanguageCode(s);
        }
        return formatLanguageCode(Utils.split(s, "-").get(0));
    }

    /** The code in canonical form ("en-us" -> "en-US"). */
    public Object formatLanguageCode(Object code) {
        if (!(code instanceof String)) {
            return code;
        }
        String s = (String) code;
        if (formatted.containsKey(s)) {
            return formatted.get(s);
        }
        String f = formatUncached(s);
        if (formatted.size() >= 1000) {
            formatted = new HashMap<>();
        }
        formatted.put(s, f);
        return f;
    }

    private String formatUncached(String code) {
        boolean hasSubtags = code.contains("-");
        if (hasSubtags || !Js.isFalse(opt("cleanCode"))) {
            String canonical = null;
            try {
                canonical = LocaleTags.canonicalize(code);
            } catch (InvalidLocaleException e) {
                canonical = null;
            }
            if (canonical != null && !canonical.isEmpty() && (hasSubtags || lower(canonical).equals(lower(code)))) {
                return Js.truthy(opt("lowerCaseLng")) ? lower(canonical) : canonical;
            }
            if (canonical != null && !canonical.isEmpty()) {
                return lower(code);
            }
        }
        if (Js.truthy(opt("lowerCaseLng")) || (Js.truthy(opt("cleanCode")) && !hasSubtags)) {
            return lower(code);
        }
        return code;
    }

    boolean isSupportedCode(Object code) {
        if ("languageOnly".equals(opt("load")) || Js.truthy(opt("nonExplicitSupportedLngs"))) {
            code = getLanguagePartFromCode(code);
        }
        Object lst = opt("supportedLngs");
        if (!Js.truthy(lst)) {
            return true;
        }
        if (lst instanceof String) {
            return code instanceof String && ((String) lst).contains((String) code);
        }
        if (lst instanceof List) {
            List<Object> l = Js.list(lst);
            if (l.isEmpty()) {
                return true;
            }
            Object f = formatLanguageCode(code);
            for (Object s : l) {
                if (Js.strictEqual(formatLanguageCode(s), f)) {
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    /** The first supported code, or the first fallback. */
    public Object getBestMatchFromCodes(Object codes) {
        if (!Js.present(codes)) {
            return null;
        }
        List<Object> list = Js.toList(codes);
        Object found = Js.UNDEFINED;
        Object supported = opt("supportedLngs");
        for (Object code : list) {
            if (Js.truthy(found)) {
                break;
            }
            Object cleaned = formatLanguageCode(code);
            if (!Js.truthy(supported) || isSupportedCode(cleaned)) {
                found = cleaned;
            }
        }
        if (!Js.truthy(found) && Js.truthy(supported)) {
            for (Object code : list) {
                if (Js.truthy(found)) {
                    break;
                }
                Object scOnly = getScriptPartFromCode(code);
                if (isSupportedCode(scOnly)) {
                    found = scOnly;
                    continue;
                }
                Object lngOnly = getLanguagePartFromCode(code);
                if (isSupportedCode(lngOnly)) {
                    found = lngOnly;
                    continue;
                }
                String lngText = Js.rstr(lngOnly);
                found = Js.UNDEFINED;
                for (Object x : Js.toList(supported)) {
                    String s = Js.rstr(formatLanguageCode(x));
                    if (Js.strictEqual(s, lngOnly)) {
                        found = s;
                        break;
                    }
                    if (!s.contains("-") && !lngText.contains("-")) {
                        continue;
                    }
                    if (s.contains("-") && !lngText.contains("-") && s.substring(0, s.indexOf('-')).equals(lngText)) {
                        found = s;
                        break;
                    }
                }
            }
        }
        if (!Js.truthy(found)) {
            List<Object> fb = Js.seq(getFallbackCodes(opt("fallbackLng"), Js.UNDEFINED));
            return fb.isEmpty() ? Js.UNDEFINED : fb.get(0);
        }
        return found;
    }

    /**
     * The fallback codes for code. Like i18next, with no code and a
     * {"default": "en"} map this is the string itself.
     */
    public Object getFallbackCodes(Object fallbacks, Object code) {
        if (!Js.truthy(fallbacks)) {
            return new ArrayList<>();
        }
        if (fallbacks instanceof FallbackFunction) {
            fallbacks = Js.normalize(((FallbackFunction) fallbacks).fallbacks(code));
        }
        if (fallbacks instanceof String) {
            List<Object> l = new ArrayList<>();
            l.add(fallbacks);
            fallbacks = l;
        }
        if (fallbacks instanceof List) {
            return fallbacks;
        }
        if (!(fallbacks instanceof Map)) {
            return new ArrayList<>();
        }
        Object table = fallbacks;
        if (!Js.truthy(code)) {
            Object d = Js.get(table, "default");
            return Js.truthy(d) ? d : new ArrayList<>();
        }
        Object found = own(table, code);
        if (!Js.truthy(found)) {
            found = own(table, getScriptPartFromCode(code));
        }
        if (!Js.truthy(found)) {
            found = own(table, formatLanguageCode(code));
        }
        if (!Js.truthy(found)) {
            found = own(table, getLanguagePartFromCode(code));
        }
        if (!Js.truthy(found)) {
            found = own(table, "default");
        }
        return Js.truthy(found) ? found : new ArrayList<>();
    }

    private static Object own(Object table, Object key) {
        return key instanceof String ? Js.get(table, (String) key) : Js.UNDEFINED;
    }

    /** The codes to look a key up in, in order. */
    public List<Object> toResolveHierarchy(Object code, Object fallbackCode) {
        Object fallback = opt("fallbackLng");
        Object fallbackKey = fallback;
        if (fallback instanceof List) {
            List<String> parts = new ArrayList<>();
            for (Object x : (List<?>) fallback) {
                parts.add(Js.rstr(x));
            }
            fallbackKey = String.join("|", parts);
        }
        if (!sameFallbackKey(fallbackKey)) {
            hierarchyCache = new HashMap<>();
            cachedFallback = fallbackKey;
        }
        boolean codeIsString = code instanceof String;
        boolean fcIsString = fallbackCode instanceof String;
        boolean cacheable = codeIsString && (Js.isUndefined(fallbackCode) || Js.isFalse(fallbackCode) || fcIsString)
            && !(Js.isUndefined(fallbackCode) && Js.isFunction(fallback));
        String cacheKey = null;
        if (cacheable) {
            String fk = "undefined";
            if (Js.isFalse(fallbackCode)) {
                fk = "boolean:false";
            } else if (fcIsString) {
                fk = "string:" + fallbackCode;
            }
            cacheKey = ((String) code).length() + ":" + code + "|" + fk;
            List<Object> cached = hierarchyCache.get(cacheKey);
            if (cached != null) {
                return new ArrayList<>(cached);
            }
        }
        Object source = Js.isFalse(fallbackCode) ? new ArrayList<>() : fallbackCode;
        if (!Js.truthy(source)) {
            source = Js.or(fallback, new ArrayList<>());
        }
        List<Object> fallbacks = Js.seq(getFallbackCodes(source, code));
        List<Object> codes = new ArrayList<>();
        Object load = opt("load");
        if (codeIsString && (((String) code).contains("-") || ((String) code).contains("_"))) {
            if (!"languageOnly".equals(load)) {
                add(codes, formatLanguageCode(code));
            }
            if (!"languageOnly".equals(load) && !"currentOnly".equals(load)) {
                add(codes, getScriptPartFromCode(code));
            }
            if (!"currentOnly".equals(load)) {
                add(codes, getLanguagePartFromCode(code));
            }
        } else if (codeIsString) {
            add(codes, formatLanguageCode(code));
        }
        for (Object fc : fallbacks) {
            Object f = formatLanguageCode(fc);
            boolean dup = false;
            for (Object c : codes) {
                if (Js.strictEqual(c, f)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                add(codes, f);
            }
        }
        if (cacheKey != null) {
            if (hierarchyCache.size() >= 1000) {
                hierarchyCache = new HashMap<>();
            }
            hierarchyCache.put(cacheKey, codes);
            return new ArrayList<>(codes);
        }
        return codes;
    }

    private void add(List<Object> codes, Object c) {
        if (!Js.truthy(c)) {
            return;
        }
        if (isSupportedCode(c)) {
            codes.add(c);
        } else {
            logger.warn("rejecting language code not found in supportedLngs: " + Js.rstr(c));
        }
    }

    private boolean sameFallbackKey(Object k) {
        if (k instanceof Map || k instanceof List || Js.isFunction(k)) {
            return k == cachedFallback;
        }
        return Js.strictEqual(k, cachedFallback) || (k == null && cachedFallback == null);
    }
}
