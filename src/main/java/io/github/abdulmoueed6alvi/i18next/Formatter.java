package io.github.abdulmoueed6alvi.i18next;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Runs "{{value, format(options)}}" formats.
 *
 * <p>i18next's built-in formats (number, currency, datetime, relativetime and
 * list) use JavaScript's Intl API, so register the ones you use with
 * {@link #add} or {@link #addCached}.
 */
public final class Formatter {
    private final Logger logger;
    private final String formatSeparator;
    final Map<String, FormatFunction> formats = new HashMap<>();

    Formatter(Logger logger, Map<String, Object> options) {
        this.logger = logger.create("formatter");
        Object sep = Js.get(Js.get(options, "interpolation"), "formatSeparator");
        this.formatSeparator = Js.truthy(sep) ? Js.toJsString(sep) : ",";
    }

    private static String name(String name) {
        return Js.jsTrim(name).toLowerCase(Locale.ROOT);
    }

    /** Registers a format. */
    public void add(String name, FormatFunction fn) {
        formats.put(name(name), fn);
    }

    /** Registers a format made by factory, cached per language and options. */
    public void addCached(String name, FormatFactory factory) {
        Map<String, Function<Object, Object>> cache = new LinkedHashMap<>();
        formats.put(name(name), (value, lng, options) -> {
            Map<String, Object> keyOptions = options;
            Object ikey = Js.get(options, "interpolationkey");
            if (Js.truthy(ikey) && !Js.isUndefined(Js.get(options, Js.toJsString(ikey)))) {
                keyOptions = new LinkedHashMap<>(options);
                keyOptions.put(Js.toJsString(ikey), Js.UNDEFINED);
            }
            String key = Js.toJsString(lng) + Json.stringify(keyOptions);
            Function<Object, Object> fn = cache.get(key);
            if (fn == null) {
                fn = factory.create(Utils.cleanedCode(lng), options);
                if (cache.size() >= 1000) {
                    cache.remove(cache.keySet().iterator().next());
                }
                cache.put(key, fn);
            }
            return fn.apply(value);
        });
    }

    /** Applies the formats in fmt (separated by the format separator) to value. */
    public Object format(Object value, Object fmt, Object lng, Map<String, Object> options) {
        if (!Js.truthy(fmt) || Js.isNullish(value)) {
            return value;
        }
        Object memo = value;
        for (String part : Utils.splitFormats(Js.toJsString(fmt), formatSeparator)) {
            Object[] parsed = parseFormat(part);
            String n = (String) parsed[0];
            FormatFunction fn = formats.get(n);
            if (fn == null) {
                logger.warn("there was no format function for " + n);
                continue;
            }
            try {
                Object valOptions = Js.get(Js.get(options, "formatParams"), Js.toJsString(Js.get(options, "interpolationkey")));
                if (!Js.truthy(valOptions) || !Js.isDict(valOptions)) {
                    valOptions = new LinkedHashMap<String, Object>();
                }
                Object l = Js.or(Js.get(valOptions, "locale"), Js.get(valOptions, "lng"), Js.get(options, "locale"),
                    Js.get(options, "lng"), lng);
                memo = fn.format(memo, l, Js.spread(parsed[1], options, valOptions));
            } catch (RuntimeException e) {
                // A failing format keeps the value, as in i18next.
                logger.warn(String.valueOf(e.getMessage()));
            }
        }
        return memo;
    }

    /** "currency(EUR)" or "number(minimumFractionDigits: 2)" as [name, options]. */
    static Object[] parseFormat(String text) {
        String trimmed = Js.jsTrim(text);
        String n = trimmed.toLowerCase(Locale.ROOT);
        Map<String, Object> options = new LinkedHashMap<>();
        int openAt = trimmed.indexOf('(');
        if (openAt < 0) {
            return new Object[] {n, options};
        }
        n = Js.jsTrim(trimmed.substring(0, openAt).toLowerCase(Locale.ROOT));
        int closeAt = trimmed.lastIndexOf(')');
        String optStr = closeAt > openAt ? trimmed.substring(openAt + 1, closeAt) : trimmed.substring(openAt + 1);
        if (n.equals("currency") && !optStr.contains(":")) {
            options.put("currency", Js.jsTrim(optStr));
        } else if (n.equals("relativetime") && !optStr.contains(":")) {
            options.put("range", Js.jsTrim(optStr));
        } else {
            for (String opt : Utils.split(optStr, ";")) {
                if (opt.isEmpty()) {
                    continue;
                }
                java.util.List<String> pieces = Utils.split(opt, ":");
                String val = Js.jsTrim(String.join(":", pieces.subList(1, pieces.size()))).replaceAll("^'+|'+$", "");
                String k = Js.jsTrim(pieces.get(0));
                if (!Js.truthy(Js.get(options, k))) {
                    options.put(k, val);
                }
                if (val.equals("false")) {
                    options.put(k, false);
                }
                if (val.equals("true")) {
                    options.put(k, true);
                }
                if (Js.toNumber(val) != null && !Js.jsTrim(val).isEmpty()) {
                    Double d = Js.parseFloat(val);
                    options.put(k, d == null ? Double.NaN : d);
                }
            }
        }
        return new Object[] {n, options};
    }
}
