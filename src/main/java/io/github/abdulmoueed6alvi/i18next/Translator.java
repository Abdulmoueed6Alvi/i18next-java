package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/** Key lookup with namespaces, fallbacks, plurals, context, objects, interpolation and nesting. */
public final class Translator extends EventEmitter {
    /** How deep $t() nesting may go. */
    public static final int MAX_NESTING_DEPTH = 100;
    private static final List<String> NOT_PARAM_KEYS = Arrays.asList("defaultValue", "ordinal", "context", "replace", "lng",
        "lngs", "fallbackLng", "ns", "keySeparator", "nsSeparator", "returnObjects", "returnDetails", "joinArrays",
        "postProcess", "interpolation");

    final Map<String, Object> options;
    ResourceStore store;
    final LanguageUtils languageUtils;
    final PluralResolver pluralResolver;
    final Interpolator interpolator;
    final Map<String, PostProcessor> postProcessors;
    final Predicate<Object> hasLoaded;
    private final Logger logger;
    Object language;
    private int depth;

    Translator(Map<String, Object> options, ResourceStore store, LanguageUtils languageUtils, PluralResolver pluralResolver,
               Interpolator interpolator, Map<String, PostProcessor> postProcessors, Predicate<Object> hasLoaded, Logger logger) {
        this.options = options;
        this.store = store;
        this.languageUtils = languageUtils;
        this.pluralResolver = pluralResolver;
        this.interpolator = interpolator;
        this.postProcessors = postProcessors;
        this.hasLoaded = hasLoaded;
        this.logger = logger.create("translator");
        if (!Js.own(options, "keySeparator")) {
            options.put("keySeparator", ".");
        }
    }

    static final class Resolved {
        Object res = Js.UNDEFINED;
        Object usedKey = Js.UNDEFINED;
        Object exactUsedKey = Js.UNDEFINED;
        Object usedLng = Js.UNDEFINED;
        Object usedNS = Js.UNDEFINED;
    }

    private Object opt(String key) {
        return Js.get(options, key);
    }

    void changeLanguage(Object lng) {
        if (Js.truthy(lng)) {
            language = lng;
        }
    }

    /** The current language of this translator. */
    public Object getLanguage() {
        return language;
    }

    static boolean shouldHandleAsObject(Object res) {
        return !(res instanceof String || res instanceof Boolean || res instanceof Double);
    }

    static boolean hasDefaultValue(Map<String, Object> o) {
        for (Map.Entry<String, Object> e : o.entrySet()) {
            if (e.getKey().startsWith("defaultValue") && !Js.isUndefined(e.getValue())) {
                return true;
            }
        }
        return false;
    }

    boolean exists(Object key, Map<String, Object> o) {
        Map<String, Object> o2 = Js.spread(o);
        if (Js.isNullish(key)) {
            return false;
        }
        Resolved r = resolve(key, o2);
        if (Js.isUndefined(r.res)) {
            return false;
        }
        return !(Js.isFalse(Js.get(o2, "returnObjects")) && shouldHandleAsObject(r.res));
    }

    private static List<Object> nsList(Object v) {
        if (v instanceof String) {
            List<Object> l = new ArrayList<>();
            l.add(v);
            return l;
        }
        return new ArrayList<>(Js.toList(v));
    }

    private Object[] extractFromKey(String key, Map<String, Object> o) {
        Object nsSeparator = Js.orDefault(Js.get(o, "nsSeparator"), opt("nsSeparator"));
        if (Js.isUndefined(nsSeparator)) {
            nsSeparator = ":";
        }
        Object keySeparator = Js.orDefault(Js.get(o, "keySeparator"), opt("keySeparator"));
        Object namespaces = Js.or(Js.get(o, "ns"), opt("defaultNS"), new ArrayList<>());
        String nsSep = Js.toJsString(nsSeparator);
        boolean wouldCheck = Js.truthy(nsSeparator) && key.contains(nsSep);
        boolean seemsNatural = wouldCheck && !Js.truthy(opt("userDefinedKeySeparator")) && !Js.truthy(Js.get(o, "keySeparator"))
            && !Js.truthy(opt("userDefinedNsSeparator")) && !Js.truthy(Js.get(o, "nsSeparator"))
            && !Utils.looksLikeObjectPath(key, nsSeparator, keySeparator);
        if (wouldCheck && !seemsNatural) {
            if (interpolator.nestingRegexp.matcher(key).find()) {
                return new Object[] {key, nsList(namespaces)};
            }
            List<String> parts = new ArrayList<>(Utils.split(key, nsSep));
            if (!Js.strictEqual(nsSeparator, keySeparator) || Js.containsString(Js.toList(opt("ns")), parts.get(0))) {
                namespaces = parts.remove(0);
            }
            String joiner = ",";
            if (Js.isFalse(keySeparator)) {
                joiner = nsSep;
            } else if (!Js.isUndefined(keySeparator)) {
                joiner = Js.toJsString(keySeparator);
            }
            key = String.join(joiner, parts);
        }
        return new Object[] {key, nsList(namespaces)};
    }

    private static Object lastOf(List<Object> list) {
        return list.isEmpty() ? Js.UNDEFINED : list.get(list.size() - 1);
    }

    Object translate(Object keysIn, Map<String, Object> o, List<String> lastKey) {
        Map<String, Object> opt = Js.spread(o);
        if (Js.isNullish(keysIn)) {
            return "";
        }
        List<String> keys = new ArrayList<>();
        if (keysIn instanceof List) {
            for (Object k : (List<?>) keysIn) {
                keys.add(Js.toJsString(k));
            }
        } else {
            keys.add(Js.toJsString(keysIn));
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException("i18next: t() needs a key");
        }
        Object returnDetails = Js.orDefault(Js.get(opt, "returnDetails"), opt("returnDetails"));
        Object keySeparator = Js.orDefault(Js.get(opt, "keySeparator"), opt("keySeparator"));
        Object[] ex = extractFromKey(keys.get(keys.size() - 1), opt);
        String key = (String) ex[0];
        @SuppressWarnings("unchecked")
        List<Object> namespaces = (List<Object>) ex[1];
        Object namespace = lastOf(namespaces);
        Object nsSeparator = Js.orDefault(Js.get(opt, "nsSeparator"), opt("nsSeparator"));
        if (Js.isUndefined(nsSeparator)) {
            nsSeparator = ":";
        }
        Object lng = Js.or(Js.get(opt, "lng"), language);
        Object appendNsCimode = Js.or(Js.get(opt, "appendNamespaceToCIMode"), opt("appendNamespaceToCIMode"));
        if (lng instanceof String && ((String) lng).toLowerCase(Locale.ROOT).equals("cimode")) {
            Object res = Js.truthy(appendNsCimode) ? Js.toJsString(namespace) + Js.toJsString(nsSeparator) + key : key;
            if (Js.truthy(returnDetails)) {
                return new Details(res, key, key, lng, namespace, usedParams(opt));
            }
            return res;
        }

        Resolved r = resolve(new ArrayList<Object>(keys), opt);
        Object res = r.res;
        Object resUsedKey = Js.or(r.usedKey, key);
        Object resExactUsedKey = Js.or(r.exactUsedKey, key);
        Object joinArrays = Js.orDefault(Js.get(opt, "joinArrays"), opt("joinArrays"));
        Object count = Js.get(opt, "count");
        boolean needsPlural = !Js.isUndefined(count) && !(count instanceof String);
        boolean hasDefault = hasDefaultValue(opt);
        boolean ordinal = Js.truthy(Js.get(opt, "ordinal"));
        String defaultSuffix = needsPlural ? pluralResolver.getSuffix(lng, count, opt) : "";
        String ordinalFallbackSuffix = "";
        if (ordinal && needsPlural) {
            Map<String, Object> noOrdinal = new LinkedHashMap<>();
            noOrdinal.put("ordinal", false);
            ordinalFallbackSuffix = pluralResolver.getSuffix(lng, count, noOrdinal);
        }
        boolean needsZero = needsPlural && !ordinal && count instanceof Double && (Double) count == 0;
        String sep = Js.toJsString(opt("pluralSeparator"));
        Object otherDefault = Js.UNDEFINED;
        if (needsPlural) {
            otherDefault = Js.get(opt, "defaultValue" + (ordinal ? sep + "ordinal" + sep : sep) + "other");
        }
        otherDefault = Js.nullish(Js.get(opt, "defaultValue"), otherDefault);
        Object countDefault = Js.nullish(Js.get(opt, "defaultValue" + defaultSuffix),
            Js.nullish(Js.get(opt, "defaultValue" + ordinalFallbackSuffix), otherDefault));
        Object zeroDefault = needsZero ? Js.get(opt, "defaultValue" + sep + "zero") : Js.UNDEFINED;
        Object defaultValue = Js.nullish(zeroDefault, countDefault);

        Object resForObj = res;
        if (!Js.truthy(res) && hasDefault) {
            resForObj = defaultValue;
        }
        boolean joinIsString = joinArrays instanceof String;
        boolean objectHit = Js.truthy(resForObj) && Js.isObject(resForObj) && !(joinIsString && Js.isList(resForObj));
        boolean objectNotReturned = objectHit && !Js.truthy(Js.get(opt, "returnObjects")) && !Js.truthy(opt("returnObjects"));
        Object roh = opt("returnedObjectHandler");
        if (objectNotReturned && roh instanceof ReturnedObjectHandler) {
            Map<String, Object> hopt = Js.spread(opt);
            hopt.put("ns", namespaces);
            Object out = ((ReturnedObjectHandler) roh).handle(resUsedKey, resForObj, hopt);
            return Js.truthy(returnDetails) ? details(r, out, opt) : out;
        }
        if (objectNotReturned) {
            logger.warn("accessing an object - but returnObjects options is not enabled!");
        }

        if (objectHit && !objectNotReturned) {
            if (Js.truthy(keySeparator)) {
                boolean isArray = resForObj instanceof List;
                Object newKey = isArray ? resExactUsedKey : resUsedKey;
                Object copy = isArray ? new ArrayList<Object>() : new LinkedHashMap<String, Object>();
                for (String m : Js.keys(resForObj)) {
                    String deepKey = Js.toJsString(newKey) + Js.toJsString(keySeparator) + m;
                    Map<String, Object> sub = Js.spread(opt);
                    if (hasDefault && !Js.truthy(res)) {
                        sub.put("defaultValue", shouldHandleAsObject(defaultValue) ? Js.get(defaultValue, m) : Js.UNDEFINED);
                    }
                    sub.put("joinArrays", false);
                    sub.put("ns", namespaces);
                    Object value = translate(deepKey, sub, null);
                    if (Js.strictEqual(value, deepKey)) {
                        value = Js.get(resForObj, m);
                    }
                    Js.set(copy, m, value);
                }
                res = copy;
            }
        } else if (res instanceof List && joinIsString) {
            List<String> parts = new ArrayList<>();
            for (Object v : (List<?>) res) {
                parts.add(Js.makeString(v));
            }
            String joined = String.join((String) joinArrays, parts);
            res = joined;
            if (!joined.isEmpty()) {
                res = extendTranslation(joined, keys, opt, r, lastKey);
            }
        } else {
            boolean usedDefault = false;
            boolean usedKey = false;
            if (objectNotReturned) {
                res = Js.UNDEFINED;
            }
            if (!isValidLookup(res) && hasDefault && !(objectNotReturned && shouldHandleAsObject(defaultValue))) {
                usedDefault = true;
                res = defaultValue;
            }
            if (!isValidLookup(res) && !(usedDefault && "".equals(res))) {
                usedKey = true;
                res = key;
            }
            boolean noValueFallback = Js.truthy(Js.get(opt, "missingKeyNoValueFallbackToKey"))
                || Js.truthy(opt("missingKeyNoValueFallbackToKey"));
            Object resForMissing = noValueFallback && usedKey ? Js.UNDEFINED : res;
            boolean updateMissing = hasDefault && !Js.strictEqual(defaultValue, res) && Js.truthy(opt("updateMissing"));
            if (!objectNotReturned && (usedKey || usedDefault || updateMissing)) {
                String shown = needsPlural && !updateMissing ? key + pluralResolver.getSuffix(lng, count, opt) : key;
                logger.log(updateMissing ? "updateKey" : "missingKey", lng, namespace, shown, updateMissing ? defaultValue : res);
                handleMissing(opt, namespace, key, res, resForMissing, defaultValue, countDefault, otherDefault,
                    defaultSuffix, needsPlural, needsZero, hasDefault, updateMissing);
            }
            res = extendTranslation(res, keys, opt, r, lastKey);
            if (usedKey && key.equals(res) && Js.truthy(opt("appendNamespaceToMissingKey"))) {
                res = Js.toJsString(namespace) + Js.toJsString(nsSeparator) + key;
            }
            Object pmh = opt("parseMissingKeyHandler");
            if ((usedKey || usedDefault) && pmh instanceof ParseMissingKeyHandler) {
                String shownKey = Js.truthy(opt("appendNamespaceToMissingKey"))
                    ? Js.toJsString(namespace) + Js.toJsString(nsSeparator) + key : key;
                res = ((ParseMissingKeyHandler) pmh).handle(shownKey, usedDefault ? res : Js.UNDEFINED, opt);
            }
        }
        if (Js.truthy(returnDetails)) {
            return details(r, res, opt);
        }
        return res;
    }

    private void handleMissing(Map<String, Object> opt, Object namespace, String key, Object res, Object resForMissing,
                               Object defaultValue, Object countDefault, Object otherDefault, String defaultSuffix,
                               boolean needsPlural, boolean needsZero, boolean hasDefault, boolean updateMissing) {
        if (!Js.truthy(opt("saveMissing"))) {
            return;
        }
        String sep = Js.toJsString(opt("pluralSeparator"));
        Object current = Js.or(Js.get(opt, "lng"), language);
        List<Object> fallbackLngs = Js.seq(languageUtils.getFallbackCodes(opt("fallbackLng"), current));
        Object saveTo = opt("saveMissingTo");
        List<Object> lngs;
        if ("fallback".equals(saveTo) && !fallbackLngs.isEmpty() && Js.truthy(fallbackLngs.get(0))) {
            lngs = fallbackLngs;
        } else if ("all".equals(saveTo)) {
            lngs = languageUtils.toResolveHierarchy(current, Js.UNDEFINED);
        } else {
            lngs = new ArrayList<>();
            lngs.add(current);
        }
        if (Js.truthy(opt("saveMissingPlurals")) && needsPlural) {
            for (Object language : lngs) {
                List<String> suffixes = new ArrayList<>(pluralResolver.getSuffixes(language, opt));
                Object zeroDefault = Js.get(opt, "defaultValue" + sep + "zero");
                if (needsZero && !Js.isNullish(zeroDefault) && !suffixes.contains(sep + "zero")) {
                    suffixes.add(sep + "zero");
                }
                for (String suffix : suffixes) {
                    Object alt = suffix.equals(defaultSuffix) ? countDefault : otherDefault;
                    send(new ArrayList<>(Collections.singletonList(language)), key + suffix,
                        Js.nullish(Js.nullish(Js.get(opt, "defaultValue" + suffix), alt), defaultValue),
                        hasDefault, res, resForMissing, namespace, updateMissing, opt);
                }
            }
        } else {
            send(lngs, key, defaultValue, hasDefault, res, resForMissing, namespace, updateMissing, opt);
        }
    }

    private void send(List<Object> l, String k, Object specificDefault, boolean hasDefault, Object res, Object resForMissing,
                      Object namespace, boolean updateMissing, Map<String, Object> opt) {
        Object defaultForMissing = hasDefault && !Js.strictEqual(specificDefault, res) ? specificDefault : resForMissing;
        Object handler = opt("missingKeyHandler");
        if (handler instanceof MissingKeyHandler) {
            ((MissingKeyHandler) handler).handle(l, namespace, k, defaultForMissing, updateMissing, opt);
        } else if (hasLoaded != null && hasLoaded.test(namespace) && !k.isEmpty() && !l.isEmpty() && Js.truthy(l.get(0))
            && l.get(0) instanceof String && namespace instanceof String) {
            store.addResource((String) l.get(0), (String) namespace, k, defaultForMissing, null);
        }
        emit("missingKey", l, namespace, k, res);
    }

    private Object extendTranslation(Object res, List<String> keys, Map<String, Object> opt, Resolved r, List<String> lastKey) {
        if (!Js.truthy(Js.get(opt, "skipInterpolation"))) {
            res = interpolateAndNest(res, keys, opt, r, lastKey);
        }
        return postProcess(res, keys, opt, r);
    }

    private Object interpolateAndNest(Object res, List<String> keys, Map<String, Object> opt, Resolved r, List<String> lastKey) {
        Interpolator ip = interpolator;
        Interpolator previous = null;
        if (Js.truthy(Js.get(opt, "interpolation"))) {
            previous = ip.copy();
            Map<String, Object> merged = Js.spread(opt);
            merged.put("interpolation", Js.spread(opt("interpolation"), Js.get(opt, "interpolation")));
            ip.init(merged);
        }
        try {
            boolean skipOnVariables = res instanceof String && Js.truthy(Js.orDefault(
                Js.get(Js.get(opt, "interpolation"), "skipOnVariables"), Js.get(opt("interpolation"), "skipOnVariables")));
            int nestBefore = 0;
            if (skipOnVariables && ((String) res).contains(ip.nestingPrefixText)) {
                nestBefore = Utils.countMatches(ip.nestingRegexp, (String) res);
            }
            Object data = opt;
            Object replace = Js.get(opt, "replace");
            if (Js.truthy(replace) && !(replace instanceof String)) {
                data = replace;
            }
            Object defaults = Js.get(opt("interpolation"), "defaultVariables");
            if (Js.truthy(defaults)) {
                data = Js.spread(defaults, data);
            }
            res = ip.interpolate(res, data, Js.or(Js.get(opt, "lng"), language, r.usedLng), opt);
            if (skipOnVariables) {
                int after = 0;
                if (res instanceof String && ((String) res).contains(ip.nestingPrefixText)) {
                    after = Utils.countMatches(ip.nestingRegexp, (String) res);
                }
                if (nestBefore < after) {
                    opt.put("nest", false);
                }
            }
            if (!Js.truthy(Js.get(opt, "lng")) && Js.truthy(r.res)) {
                opt.put("lng", Js.or(language, r.usedLng));
            }
            if (!Js.isFalse(Js.get(opt, "nest"))) {
                res = ip.nest(res, (k, o) -> {
                    if (lastKey != null && !lastKey.isEmpty() && lastKey.get(0).equals(k) && !Js.truthy(Js.get(opt, "context"))) {
                        logger.warn("It seems you are nesting recursively key: " + k + " in key: " + keys.get(0));
                        return null;
                    }
                    if (depth + 1 > MAX_NESTING_DEPTH) {
                        throw new NestingException(k);
                    }
                    depth++;
                    try {
                        return translate(k, o, keys);
                    } finally {
                        depth--;
                    }
                }, opt);
            }
            return res;
        } finally {
            if (previous != null) {
                ip.copyFrom(previous);
            }
        }
    }

    private Object postProcess(Object res, List<String> keys, Map<String, Object> opt, Resolved r) {
        Object names = Js.or(Js.get(opt, "postProcess"), opt("postProcess"));
        if (names instanceof String) {
            List<Object> l = new ArrayList<>();
            l.add(names);
            names = l;
        }
        if (Js.isNullish(res) || !(names instanceof List) || ((List<?>) names).isEmpty()
            || Js.isFalse(Js.get(opt, "applyPostProcessor"))) {
            return res;
        }
        Map<String, Object> ppOptions = opt;
        if (Js.truthy(opt("postProcessPassResolved"))) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("res", r.res);
            info.put("usedKey", r.usedKey);
            info.put("exactUsedKey", r.exactUsedKey);
            info.put("usedLng", r.usedLng);
            info.put("usedNS", r.usedNS);
            info.put("usedParams", usedParams(opt));
            Map<String, Object> head = new LinkedHashMap<>();
            head.put("i18nResolved", info);
            ppOptions = Js.spread(head, opt);
        }
        for (Object n : (List<?>) names) {
            String name = Js.toJsString(n);
            PostProcessor processor = postProcessors.get(name);
            if (processor == null) {
                logger.once("postProcess:" + name, "warn", "postProcess: '" + name
                    + "' is not registered on this i18next instance; call use() with it on this instance");
                continue;
            }
            Object out = processor.process(res, keys, ppOptions, this);
            if (!Js.isNullish(out)) {
                res = out;
            }
        }
        return res;
    }

    Resolved resolve(Object keysIn, Map<String, Object> opt) {
        Object found = Js.UNDEFINED;
        Resolved r = new Resolved();
        String sep = Js.toJsString(opt("pluralSeparator"));
        String contextSep = Js.truthy(opt("contextSeparator")) ? Js.toJsString(opt("contextSeparator")) : "_";
        boolean ordinal = Js.truthy(Js.get(opt, "ordinal"));
        List<Object> keys;
        if (keysIn instanceof String) {
            keys = new ArrayList<>();
            keys.add(keysIn);
        } else {
            keys = Js.seq(keysIn);
        }
        for (Object k : keys) {
            if (isValidLookup(found)) {
                break;
            }
            Object[] ex = extractFromKey(Js.rstr(k), opt);
            String key = (String) ex[0];
            @SuppressWarnings("unchecked")
            List<Object> namespaces = (List<Object>) ex[1];
            r.usedKey = key;
            Object fb = opt("fallbackNS");
            if (Js.truthy(fb)) {
                namespaces = new ArrayList<>(namespaces);
                namespaces.addAll(Js.toList(fb));
            }
            Object count = Js.get(opt, "count");
            boolean needsPlural = !Js.isUndefined(count) && !(count instanceof String);
            boolean needsZero = needsPlural && !ordinal && count instanceof Double && (Double) count == 0;
            Object context = Js.get(opt, "context");
            boolean needsContext = !Js.isUndefined(context) && (context instanceof String || context instanceof Double)
                && !"".equals(context);
            String contextText = Js.makeString(context);
            Object lngs = Js.get(opt, "lngs");
            List<Object> codes = Js.truthy(lngs) ? Js.seq(lngs)
                : languageUtils.toResolveHierarchy(Js.or(Js.get(opt, "lng"), language), Js.get(opt, "fallbackLng"));
            for (Object ns : namespaces) {
                if (isValidLookup(found)) {
                    break;
                }
                r.usedNS = ns;
                for (Object code : codes) {
                    if (isValidLookup(found)) {
                        break;
                    }
                    r.usedLng = code;
                    List<String> finalKeys = new ArrayList<>();
                    finalKeys.add(key);
                    String pluralSuffix = needsPlural ? pluralResolver.getSuffix(code, count, opt) : "";
                    String zeroSuffix = sep + "zero";
                    String ordinalPrefix = sep + "ordinal" + sep;
                    if (needsPlural) {
                        if (ordinal && pluralSuffix.startsWith(ordinalPrefix)) {
                            finalKeys.add(key + sep + pluralSuffix.substring(ordinalPrefix.length()));
                        }
                        finalKeys.add(key + pluralSuffix);
                        if (needsZero) {
                            finalKeys.add(key + zeroSuffix);
                        }
                    }
                    if (needsContext) {
                        String contextKey = key + contextSep + contextText;
                        finalKeys.add(contextKey);
                        if (needsPlural) {
                            if (ordinal && pluralSuffix.startsWith(ordinalPrefix)) {
                                finalKeys.add(contextKey + sep + pluralSuffix.substring(ordinalPrefix.length()));
                            }
                            finalKeys.add(contextKey + pluralSuffix);
                            if (needsZero) {
                                finalKeys.add(contextKey + zeroSuffix);
                            }
                        }
                    }
                    if (needsPlural) {
                        String otherSuffix = (ordinal ? ordinalPrefix : sep) + "other";
                        if (!pluralSuffix.equals(otherSuffix)) {
                            if (needsContext) {
                                finalKeys.add(0, key + contextSep + contextText + otherSuffix);
                            }
                            finalKeys.add(0, key + otherSuffix);
                        }
                    }
                    while (!finalKeys.isEmpty()) {
                        String possible = finalKeys.remove(finalKeys.size() - 1);
                        if (possible.isEmpty()) {
                            break;
                        }
                        if (isValidLookup(found)) {
                            continue;
                        }
                        r.exactUsedKey = possible;
                        found = store.getResource(code, ns, possible, opt);
                    }
                }
            }
        }
        r.res = found;
        return r;
    }

    boolean isValidLookup(Object res) {
        return !Js.isUndefined(res) && !(!Js.truthy(opt("returnNull")) && res == null)
            && !(!Js.truthy(opt("returnEmptyString")) && "".equals(res));
    }

    Object usedParams(Map<String, Object> o) {
        Object replace = Js.get(o, "replace");
        boolean useReplace = Js.truthy(replace) && !(replace instanceof String);
        Object data = o;
        if (useReplace) {
            data = replace;
            Object count = Js.get(o, "count");
            if (!Js.isUndefined(count)) {
                Map<String, Object> s = Js.spread(data);
                s.put("count", count);
                data = s;
            }
        }
        Object defaults = Js.get(opt("interpolation"), "defaultVariables");
        if (Js.truthy(defaults)) {
            data = Js.spread(defaults, data);
        }
        if (!useReplace) {
            Map<String, Object> s = Js.spread(data);
            for (String k : NOT_PARAM_KEYS) {
                s.remove(k);
            }
            data = s;
        }
        return data;
    }

    private Details details(Resolved r, Object res, Map<String, Object> opt) {
        return new Details(res, r.usedKey, r.exactUsedKey, r.usedLng, r.usedNS, usedParams(opt));
    }
}
