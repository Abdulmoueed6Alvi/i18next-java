package io.github.abdulmoueed6alvi.i18next;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An i18next instance: the same JSON files, keys, namespaces, fallbacks, CLDR
 * plurals, context, interpolation, nesting and formats as i18next 27.2.15.
 *
 * <pre>{@code
 * I18next i18n = new I18next(Map.of(
 *     "lng", "de",
 *     "fallbackLng", "en",
 *     "resources", Map.of(
 *         "en", Map.of("translation", Map.of("hello", "Hello {{name}}!")),
 *         "de", Map.of("translation", Map.of("hello", "Hallo {{name}}!")))));
 * i18n.t("hello", Map.of("name", "Ada")); // "Hallo Ada!"
 * }</pre>
 *
 * <p>An instance is not safe for use by several threads while it changes
 * (changeLanguage, addResource, ...). {@code t} itself only reads, but it keeps
 * caches, so give each thread its own instance ({@link #cloneInstance} shares the
 * translations) or guard it with a lock.
 */
public final class I18next extends EventEmitter {
    /** The i18next version whose behaviour this library follows. */
    public static final String I18NEXT_VERSION = "27.2.15";

    private static final List<String> RTL = Arrays.asList("ar", "shu", "sqr", "ssh", "xaa", "yhd", "yud", "aao", "abh", "abv",
        "acm", "acq", "acw", "acx", "acy", "adf", "ads", "aeb", "aec", "afb", "ajp", "apc", "apd", "arb", "arq", "ars", "ary",
        "arz", "auz", "avl", "ayh", "ayl", "ayn", "ayp", "bbz", "pga", "he", "iw", "ps", "pbt", "pbu", "pst", "prp", "prd", "ug",
        "ur", "ydd", "yds", "yih", "ji", "yi", "hbo", "men", "xmn", "fa", "jpr", "peo", "pes", "prs", "dv", "sam", "ckb");

    private Map<String, Object> options;
    private Map<String, Object> userOptions;
    private final Map<String, PostProcessor> postProcessors = new LinkedHashMap<>();
    private final Set<String> configuredLngs = new HashSet<>();
    private Object language;
    private List<Object> languages;
    private Object resolvedLanguage;
    private boolean initialized;
    private Logger logger;
    private ResourceStore store;
    private Formatter formatter;
    private Translator translator;
    private LanguageUtils languageUtils;
    private PluralResolver pluralResolver;
    private Interpolator interpolator;

    /** An instance with no options (call {@link #init} to set them). */
    public I18next() {
        this(new LinkedHashMap<>());
    }

    /** An instance initialised with options (see i18next's documentation for the names). */
    public I18next(Map<String, ?> options) {
        Map<String, Object> o = toOptions(options);
        userOptions = transformOptions(Js.spread(o));
        this.options = withDefaults(userOptions);
        init(o);
    }

    /** i18next.createInstance(options). */
    public static I18next createInstance(Map<String, ?> options) {
        return new I18next(options);
    }

    private static Map<String, Object> toOptions(Object v) {
        Object n = Js.normalize(v);
        return n instanceof Map ? Js.dict(n) : new LinkedHashMap<>();
    }

    private static Map<String, Object> defaults() {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("debug", false);
        o.put("ns", new ArrayList<>(List.of("translation")));
        o.put("defaultNS", new ArrayList<>(List.of("translation")));
        o.put("fallbackLng", false);
        o.put("fallbackNS", false);
        o.put("supportedLngs", false);
        o.put("nonExplicitSupportedLngs", false);
        o.put("load", "all");
        o.put("preload", false);
        o.put("keySeparator", ".");
        o.put("nsSeparator", ":");
        o.put("pluralSeparator", "_");
        o.put("contextSeparator", "_");
        o.put("partialBundledLanguages", false);
        o.put("saveMissing", false);
        o.put("updateMissing", false);
        o.put("saveMissingTo", "fallback");
        o.put("saveMissingPlurals", true);
        o.put("missingKeyHandler", false);
        o.put("missingInterpolationHandler", false);
        o.put("postProcess", false);
        o.put("postProcessPassResolved", false);
        o.put("returnNull", false);
        o.put("returnEmptyString", false);
        o.put("returnObjects", false);
        o.put("joinArrays", false);
        o.put("returnedObjectHandler", false);
        o.put("parseMissingKeyHandler", false);
        o.put("appendNamespaceToMissingKey", false);
        o.put("appendNamespaceToCIMode", false);
        o.put("interpolation", defaultInterpolation());
        return o;
    }

    private static Map<String, Object> defaultInterpolation() {
        Map<String, Object> io = new LinkedHashMap<>();
        io.put("escapeValue", true);
        io.put("prefix", "{{");
        io.put("suffix", "}}");
        io.put("formatSeparator", ",");
        io.put("unescapePrefix", "-");
        io.put("nestingPrefix", "$t(");
        io.put("nestingSuffix", ")");
        io.put("nestingOptionsSeparator", ",");
        io.put("maxReplaces", 1000.0);
        io.put("skipOnVariables", true);
        return io;
    }

    private static Map<String, Object> transformOptions(Map<String, Object> o) {
        for (String k : new String[] {"ns", "fallbackLng", "fallbackNS"}) {
            Object v = Js.get(o, k);
            if (v instanceof String) {
                o.put(k, new ArrayList<>(List.of(v)));
            }
        }
        Object s = Js.get(o, "supportedLngs");
        if (s instanceof List && !Js.containsString(Js.list(s), "cimode")) {
            List<Object> l = new ArrayList<>(Js.list(s));
            l.add("cimode");
            o.put("supportedLngs", l);
        } else if (s instanceof String && !((String) s).isEmpty() && !((String) s).contains("cimode")) {
            o.put("supportedLngs", s + "cimode");
        }
        return o;
    }

    private static Map<String, Object> withDefaults(Map<String, Object> o) {
        Map<String, Object> merged = Js.spread(defaults(), o);
        merged.put("interpolation", Js.spread(defaultInterpolation(), Js.get(o, "interpolation")));
        return merged;
    }

    /** Sets (more) options and rebuilds the instance, as i18next.init does. */
    public I18next init(Map<String, ?> newOptions) {
        Map<String, Object> opts = Js.spread(toOptions(newOptions));
        Object ns = Js.get(opts, "ns");
        if (Js.isNullish(Js.get(opts, "defaultNS")) && Js.truthy(ns)) {
            if (ns instanceof String) {
                opts.put("defaultNS", ns);
            } else if (ns instanceof List && !Js.containsString(Js.list(ns), "translation")) {
                opts.put("defaultNS", Js.list(ns).isEmpty() ? Js.UNDEFINED : Js.list(ns).get(0));
            }
        }
        transformOptions(opts);
        Map<String, Object> merged = Js.spread(userOptions, opts);
        options = withDefaults(Js.spread(options, opts));
        if (!Js.isUndefined(Js.get(merged, "keySeparator"))) {
            options.put("userDefinedKeySeparator", Js.get(merged, "keySeparator"));
        }
        if (!Js.isUndefined(Js.get(merged, "nsSeparator"))) {
            options.put("userDefinedNsSeparator", Js.get(merged, "nsSeparator"));
        }
        configuredLngs.addAll(configuredCodes(merged));
        userOptions = merged;

        Object out = Js.get(options, "logger");
        logger = new Logger(out instanceof LogFunction ? (LogFunction) out : null, Js.truthy(Js.get(options, "debug")));
        languageUtils = new LanguageUtils(options, logger);
        store = new ResourceStore(Js.get(options, "resources"), options);
        formatter = new Formatter(logger, options);
        pluralResolver = new PluralResolver(languageUtils, Js.get(options, "pluralSeparator"), logger);
        interpolator = new Interpolator(options, logger);
        interpolator.format = formatter::format;
        translator = new Translator(options, store, languageUtils, pluralResolver, interpolator, postProcessors,
            this::hasLoadedNamespace, logger);
        translator.on("*", args -> emit((String) args[0], Arrays.copyOfRange(args, 1, args.length)));
        store.on("*", args -> emit((String) args[0], Arrays.copyOfRange(args, 1, args.length)));

        if (Js.truthy(Js.get(options, "fallbackLng")) && !Js.truthy(Js.get(options, "lng"))) {
            List<Object> codes = Js.seq(languageUtils.getFallbackCodes(Js.get(options, "fallbackLng"), Js.UNDEFINED));
            if (!codes.isEmpty() && !"dev".equals(codes.get(0))) {
                options.put("lng", codes.get(0));
            }
        }
        if (!Js.truthy(Js.get(options, "lng"))) {
            logger.warn("init: no languageDetector is used and no lng is defined");
        }
        initialized = true;
        changeLanguage(Js.get(options, "lng"));
        emit("initialized", options);
        return this;
    }

    private static List<String> configuredCodes(Map<String, Object> o) {
        List<Object> codes = new ArrayList<>();
        for (String k : new String[] {"supportedLngs", "preload"}) {
            Object v = Js.get(o, k);
            if (Js.truthy(v)) {
                codes.addAll(Js.toList(v));
            }
        }
        codes.addAll(Js.keys(Js.get(o, "resources")));
        Object fb = Js.get(o, "fallbackLng");
        if (fb instanceof String || fb instanceof List) {
            codes.addAll(Js.toList(fb));
        } else if (fb instanceof Map) {
            for (String k : Js.keys(fb)) {
                if (!k.equals("default")) {
                    codes.add(k);
                }
                codes.addAll(Js.toList(Js.get(fb, k)));
            }
        }
        return codes.stream().map(Js::toJsString).collect(Collectors.toList());
    }

    /** t()'s extra arguments as options: (options), (defaultValue), (defaultValue, options). */
    static Map<String, Object> overloadOptions(Object[] args) {
        if (args == null || args.length == 0) {
            return new LinkedHashMap<>();
        }
        Object first = Js.normalize(args[0]);
        if (first == null) {
            return new LinkedHashMap<>();
        }
        if (first instanceof Map) {
            return Js.dict(first);
        }
        Map<String, Object> ret = new LinkedHashMap<>();
        if (first instanceof String) {
            ret.put("defaultValue", first);
        }
        Object a2 = args.length > 1 ? Js.normalize(args[1]) : Js.UNDEFINED;
        Object a3 = args.length > 2 ? Js.normalize(args[2]) : Js.UNDEFINED;
        if (a2 instanceof String) {
            ret.put("tDescription", a2);
        }
        if (Js.isObject(a2) || Js.isObject(a3)) {
            Object extra = Js.or(a3, a2);
            for (String k : Js.keys(extra)) {
                ret.put(k, Js.get(extra, k));
            }
        }
        return ret;
    }

    /**
     * Translates keys (a key, or a list of keys of which the first that exists is
     * used) and returns what i18next returns: usually a String, a Map or List with
     * returnObjects, a {@link Details} with returnDetails. args is the options (a
     * map with count, context, lng, ns, defaultValue, ... and the interpolation
     * values), or a default value string, optionally followed by options.
     */
    public Object translate(Object keys, Object... args) {
        return translator.translate(Js.normalize(keys), overloadOptions(args), null);
    }

    /** {@link #translate} as a String. */
    public String t(Object keys, Object... args) {
        return Js.makeString(translate(keys, args));
    }

    /** Whether a key has a translation. */
    public boolean exists(Object key) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("interpolation", new LinkedHashMap<String, Object>());
        return translator.exists(Js.normalize(key), o);
    }

    /** Whether a key has a translation with these options (lng, ns, ...). */
    public boolean exists(Object key, Map<String, ?> options) {
        return translator.exists(Js.normalize(key), toOptions(options));
    }

    /** Switches the language (a code, or a list of codes of which the best supported one is used). */
    public I18next changeLanguage(Object lng) {
        lng = Js.normalize(lng);
        Object lngs = lng;
        Object supported = Js.get(options, "supportedLngs");
        if (Js.truthy(lngs) && !Js.truthy(supported)) {
            List<Object> lst = Js.toList(lngs);
            List<Object> kept = new ArrayList<>();
            for (Object c : lst) {
                if (!refusedCode(c)) {
                    kept.add(c);
                }
            }
            if (kept.size() < lst.size()) {
                lngs = kept;
            }
        }
        Object first = Js.UNDEFINED;
        if (lngs instanceof String) {
            first = lngs;
        } else if (lngs instanceof List && !Js.list(lngs).isEmpty()) {
            first = Js.list(lngs).get(0);
        }
        Object l;
        if (store.hasLanguageSomeTranslations(first)) {
            l = first;
        } else if (lngs instanceof String) {
            l = languageUtils.getBestMatchFromCodes(new ArrayList<>(List.of(lngs)));
        } else {
            l = languageUtils.getBestMatchFromCodes(lngs);
        }
        if (Js.truthy(supported) && refusedCode(l)) {
            l = languageUtils.getBestMatchFromCodes(new ArrayList<>());
        }
        if (Js.truthy(l)) {
            language = l;
            languages = languageUtils.toResolveHierarchy(l, Js.UNDEFINED);
            resolvedLanguage = null;
            setResolvedLanguage(l);
            translator.changeLanguage(l);
            emit("languageChanged", l);
            logger.log("languageChanged", l);
        }
        return this;
    }

    private boolean refusedCode(Object code) {
        if (!(code instanceof String) || Utils.isSafeLanguageCode(code) || configuredLngs.contains(code)) {
            return false;
        }
        String s = (String) code;
        String shortText = s.codePointCount(0, s.length()) > 64 ? s.substring(0, s.offsetByCodePoints(0, 64)) : s;
        logger.once("lng:" + s, "warn", "refused the language code '" + shortText + "'");
        return true;
    }

    private void setResolvedLanguage(Object l) {
        if (!Js.truthy(l) || languages == null || "cimode".equals(l) || "dev".equals(l)) {
            return;
        }
        for (Object x : languages) {
            if ("cimode".equals(x) || "dev".equals(x)) {
                continue;
            }
            if (store.hasLanguageSomeTranslations(x)) {
                resolvedLanguage = x;
                break;
            }
        }
        if (!Js.truthy(resolvedLanguage)) {
            for (Object x : languages) {
                if (Js.strictEqual(x, l)) {
                    return;
                }
            }
            if (store.hasLanguageSomeTranslations(l)) {
                resolvedLanguage = l;
                languages.add(0, l);
            }
        }
    }

    /** A translate function bound to lng (a code or a list of codes), ns and keyPrefix; null leaves one open. */
    public FixedT getFixedT(Object lng, Object ns, Object keyPrefix) {
        return new FixedT(this, lng, ns, keyPrefix);
    }

    /** A translate function bound to a language. */
    public FixedT getFixedT(Object lng) {
        return new FixedT(this, lng, null, null);
    }

    /** What {@link I18next#getFixedT} returns: call {@link #t} or {@link #translate} like the instance's. */
    public static final class FixedT {
        private final I18next i18n;
        private final Object lng;
        private final Object lngs;
        private final Object ns;
        private final Object keyPrefix;

        FixedT(I18next i18n, Object lng, Object ns, Object keyPrefix) {
            this.i18n = i18n;
            if (lng instanceof String) {
                this.lng = lng;
                this.lngs = Js.UNDEFINED;
            } else {
                this.lng = Js.UNDEFINED;
                this.lngs = Js.normalize(lng);
            }
            this.ns = Js.normalize(ns);
            this.keyPrefix = Js.normalize(keyPrefix);
        }

        /** Translates with the bound language, namespace and key prefix. */
        public Object translate(Object key, Object... args) {
            Map<String, Object> o;
            if (args.length > 0 && Js.normalize(args[0]) instanceof Map) {
                o = Js.spread(Js.normalize(args[0]));
            } else if (args.length > 0 && args[0] == null) {
                o = new LinkedHashMap<>();
            } else {
                o = Js.spread(overloadOptions(args));
            }
            o.put("lng", Js.or(Js.get(o, "lng"), lng));
            o.put("lngs", Js.or(Js.get(o, "lngs"), lngs));
            o.put("ns", Js.or(Js.get(o, "ns"), ns));
            if (!"".equals(Js.get(o, "keyPrefix"))) {
                o.put("keyPrefix", Js.or(Js.get(o, "keyPrefix"), keyPrefix));
            }
            String keySeparator = Js.toJsString(Js.or(Js.get(i18n.options, "keySeparator"), "."));
            Object prefix = Js.get(o, "keyPrefix");
            Object k = Js.normalize(key);
            Object resultKey = k;
            if (k instanceof List && Js.truthy(prefix)) {
                List<Object> out = new ArrayList<>();
                for (Object x : (List<?>) k) {
                    out.add(Js.toJsString(prefix) + keySeparator + Js.toJsString(x));
                }
                resultKey = out;
            } else if (Js.truthy(prefix)) {
                resultKey = Js.toJsString(prefix) + keySeparator + Js.toJsString(k);
            }
            return i18n.translator.translate(resultKey, o, null);
        }

        /** {@link #translate} as a String. */
        public String t(Object key, Object... args) {
            return Js.makeString(translate(key, args));
        }
    }

    // --- resources ---

    private static Map<String, Object> silent(boolean s) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("silent", s);
        return o;
    }

    /** Sets one translation (key may be "a.b.c"). */
    public I18next addResource(String lng, String ns, String key, Object value) {
        store.addResource(lng, ns, key, value, silent(false));
        return this;
    }

    /** Sets several flat keys of a namespace. */
    public I18next addResources(String lng, String ns, Map<String, ?> resources) {
        store.addResources(lng, ns, resources, silent(false));
        return this;
    }

    /** Adds a namespace's translations; deep merges them into what is there, overwrite replaces existing values. */
    public I18next addResourceBundle(String lng, String ns, Object resources, boolean deep, boolean overwrite) {
        store.addResourceBundle(lng, ns, resources, deep, overwrite, silent(false));
        return this;
    }

    /** Drops a namespace of a language. */
    public I18next removeResourceBundle(String lng, String ns) {
        store.removeResourceBundle(lng, ns);
        return this;
    }

    /** The value at lng / ns / key, or {@link Undefined}. */
    public Object getResource(String lng, String ns, String key) {
        return store.getResource(lng, ns, key, null);
    }

    /** Whether lng has the namespace. */
    public boolean hasResourceBundle(String lng, String ns) {
        return store.hasResourceBundle(lng, ns);
    }

    /** A namespace of a language (null for the default namespace). */
    public Object getResourceBundle(String lng, String ns) {
        return store.getResourceBundle(lng, ns == null ? Js.UNDEFINED : ns);
    }

    /** All namespaces of a language. */
    public Object getDataByLanguage(String lng) {
        return store.getDataByLanguage(lng);
    }

    /**
     * Reads translation files laid out as dir/&lt;lng&gt;/&lt;ns&gt;.json (pattern
     * "{{lng}}/{{ns}}.json", or null) into a resources map. The pattern can also be
     * "{{lng}}.json" (one namespace, "translation") or "{{ns}}/{{lng}}.json".
     */
    public static Map<String, Object> readDirectory(Path directory, String pattern) throws IOException {
        if (pattern == null || pattern.isEmpty()) {
            pattern = "{{lng}}/{{ns}}.json";
        }
        String quoted = Pattern.quote(pattern)
            .replace("{{lng}}", "\\E(?<lng>[^/]+)\\Q")
            .replace("{{ns}}", "\\E(?<ns>[^/]+)\\Q");
        Pattern re = Pattern.compile(quoted);
        List<String> files;
        try (Stream<Path> walk = Files.walk(directory)) {
            files = walk.filter(Files::isRegularFile)
                .map(p -> directory.relativize(p).toString().replace('\\', '/'))
                .sorted()
                .collect(Collectors.toList());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean hasNs = pattern.contains("{{ns}}");
        for (String rel : files) {
            Matcher m = re.matcher(rel);
            if (!m.matches()) {
                continue;
            }
            String lng = m.group("lng");
            String ns = hasNs && !m.group("ns").isEmpty() ? m.group("ns") : "translation";
            Object parsed = Json.parse(new String(Files.readAllBytes(directory.resolve(rel)), StandardCharsets.UTF_8));
            Object lngMap = out.computeIfAbsent(lng, k -> new LinkedHashMap<String, Object>());
            Js.dict(lngMap).put(ns, parsed);
        }
        return out;
    }

    /** Adds the bundles of {@link #readDirectory}. */
    public I18next loadDirectory(Path directory, String pattern) throws IOException {
        Map<String, Object> res = readDirectory(directory, pattern);
        for (Map.Entry<String, Object> e : res.entrySet()) {
            for (Map.Entry<String, Object> n : Js.dict(e.getValue()).entrySet()) {
                addResourceBundle(e.getKey(), n.getKey(), n.getValue(), true, true);
            }
        }
        if (!Js.truthy(resolvedLanguage) && Js.truthy(language)) {
            changeLanguage(language);
        }
        return this;
    }

    /** Adds namespaces to the ns option. */
    public I18next loadNamespaces(String... ns) {
        for (String n : ns) {
            store.addNamespaces(n);
        }
        return this;
    }

    /** Changes the default namespace. */
    public I18next setDefaultNamespace(Object ns) {
        options.put("defaultNS", Js.normalize(ns));
        return this;
    }

    /** True once the instance has a language (translations here are added directly, so they are always loaded). */
    public boolean hasLoadedNamespace(Object ns) {
        return initialized && languages != null && !languages.isEmpty();
    }

    /** "rtl" or "ltr" for a language (the current one when lng is null). */
    public String dir(String lng) {
        Object l = lng;
        if (lng == null || lng.isEmpty()) {
            l = resolvedLanguage;
            if (!Js.truthy(l)) {
                l = languages != null && !languages.isEmpty() ? languages.get(0) : language;
            }
        }
        if (!(l instanceof String) || ((String) l).isEmpty()) {
            return "ltr";
        }
        String down = ((String) l).toLowerCase(Locale.ROOT);
        if (down.indexOf("-latn") > 1) {
            return "ltr";
        }
        String part = Js.rstr(languageUtils.getLanguagePartFromCode(l)).toLowerCase(Locale.ROOT);
        return RTL.contains(part) || down.indexOf("-arab") > 1 ? "rtl" : "ltr";
    }

    /** The current language's direction. */
    public String dir() {
        return dir(null);
    }

    // --- formats and post-processors ---

    /** Registers a format for "{{value, name}}". */
    public I18next addFormatter(String name, FormatFunction fn) {
        formatter.add(name, fn);
        return this;
    }

    /** Registers a format made by factory, cached per language and options. */
    public I18next addCachedFormatter(String name, FormatFactory factory) {
        formatter.addCached(name, factory);
        return this;
    }

    /** Registers a post-processor used with the postProcess option. */
    public I18next addPostProcessor(String name, PostProcessor fn) {
        postProcessors.put(name, fn);
        return this;
    }

    /**
     * A new instance with these options and the same translations
     * ("forkResourceStore": true copies them instead of sharing them).
     */
    public I18next cloneInstance(Map<String, ?> newOptions) {
        Map<String, Object> opts = Js.spread(toOptions(newOptions));
        boolean fork = Js.truthy(Js.get(opts, "forkResourceStore"));
        opts.remove("forkResourceStore");
        Map<String, Object> base = Js.spread(userOptions);
        base.remove("resources");
        Map<String, Object> merged = Js.spread(base, opts);
        merged.put("resources", new LinkedHashMap<String, Object>());
        I18next c = new I18next(merged);
        if (fork) {
            c.store.data = Js.dict(Js.jsonCopy(store.data));
        } else {
            c.store = store;
            c.translator.store = store;
        }
        c.postProcessors.putAll(postProcessors);
        c.formatter.formats.putAll(formatter.formats);
        Object lng = Js.get(opts, "lng");
        c.changeLanguage(Js.truthy(lng) ? lng : language);
        return c;
    }

    // --- state ---

    /** The merged options, as i18next keeps them. */
    public Map<String, Object> getOptions() {
        return options;
    }

    /** The current language. */
    public Object getLanguage() {
        return language;
    }

    /** The languages a lookup goes through, in order. */
    public List<Object> getLanguages() {
        return languages;
    }

    /** The first of the languages that has translations. */
    public Object getResolvedLanguage() {
        return resolvedLanguage;
    }

    /** Whether init has run. */
    public boolean isInitialized() {
        return initialized;
    }

    /** The translations. */
    public ResourceStore getStore() {
        return store;
    }

    /** The format registry. */
    public Formatter getFormatter() {
        return formatter;
    }

    /** The translator. */
    public Translator getTranslator() {
        return translator;
    }

    /** Language code helpers. */
    public LanguageUtils getLanguageUtils() {
        return languageUtils;
    }

    /** Plural suffix helpers. */
    public PluralResolver getPluralResolver() {
        return pluralResolver;
    }
}
