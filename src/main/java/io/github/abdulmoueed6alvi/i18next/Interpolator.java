package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replaces {{variables}} and resolves $t(nested) keys, as i18next's Interpolator does. */
public final class Interpolator {
    private static final String ANY = "[^\\n\\r\\u2028\\u2029]";
    private static final Pattern HAS_BRACES = Pattern.compile("\\{.*\\}", Pattern.DOTALL);
    private static final Pattern NEST_OPT_CHARS = Pattern.compile("[\"'\\\\&<>\\x00-\\x1f]");

    interface FormatCall {
        Object format(Object value, Object format, Object lng, Map<String, Object> options);
    }

    interface NestCall {
        Object translate(String key, Map<String, Object> options);
    }

    private final Map<String, Object> options;
    private final Logger logger;
    FormatCall format;

    EscapeFunction escape;
    Object escapeValue;
    Object useRawValueToEscape;
    String formatSeparator;
    String prefixText;
    String nestingPrefixText;
    String nestingOptionsSeparator;
    int maxReplaces;
    Object alwaysFormat;
    Pattern regexp;
    Pattern regexpUnescape;
    Pattern nestingRegexp;
    String prefixPattern;

    Interpolator(Map<String, Object> options, Logger logger) {
        this.options = options;
        this.logger = logger.create("interpolator");
        init(options);
    }

    private Interpolator(Interpolator o) {
        this.options = o.options;
        this.logger = o.logger;
        this.format = o.format;
        copyFrom(o);
    }

    Interpolator copy() {
        return new Interpolator(this);
    }

    void copyFrom(Interpolator o) {
        escape = o.escape;
        escapeValue = o.escapeValue;
        useRawValueToEscape = o.useRawValueToEscape;
        formatSeparator = o.formatSeparator;
        prefixText = o.prefixText;
        nestingPrefixText = o.nestingPrefixText;
        nestingOptionsSeparator = o.nestingOptionsSeparator;
        maxReplaces = o.maxReplaces;
        alwaysFormat = o.alwaysFormat;
        regexp = o.regexp;
        regexpUnescape = o.regexpUnescape;
        nestingRegexp = o.nestingRegexp;
        prefixPattern = o.prefixPattern;
    }

    void init(Map<String, Object> opts) {
        if (!Js.truthy(Js.get(opts, "interpolation"))) {
            Map<String, Object> io = new LinkedHashMap<>();
            io.put("escapeValue", true);
            opts.put("interpolation", io);
        }
        Object io = Js.get(opts, "interpolation");
        Object esc = Js.get(io, "escape");
        escape = esc instanceof EscapeFunction ? (EscapeFunction) esc : Utils::escapeHtml;
        escapeValue = Js.orDefault(Js.get(io, "escapeValue"), true);
        useRawValueToEscape = Js.orDefault(Js.get(io, "useRawValueToEscape"), false);
        Object prefix = Js.get(io, "prefix");
        Object suffix = Js.get(io, "suffix");
        String prefixRe = Js.truthy(prefix) ? Utils.regexEscape(Js.toJsString(prefix)) : "\\{\\{";
        String suffixRe = Js.truthy(suffix) ? Utils.regexEscape(Js.toJsString(suffix)) : "\\}\\}";
        prefixPattern = Js.truthy(prefix) ? prefixRe : "{{";
        Object fs = Js.get(io, "formatSeparator");
        formatSeparator = Js.truthy(fs) ? Js.toJsString(fs) : ",";
        Object unescapePrefix = Js.get(io, "unescapePrefix");
        Object unescapeSuffix = Js.get(io, "unescapeSuffix");
        String unPre = "-";
        String unSuf = "";
        if (Js.truthy(unescapeSuffix)) {
            unPre = "";
        } else if (Js.truthy(unescapePrefix)) {
            unPre = Utils.regexEscape(Js.toJsString(unescapePrefix));
        }
        if (unPre.isEmpty() && Js.truthy(unescapeSuffix)) {
            unSuf = Utils.regexEscape(Js.toJsString(unescapeSuffix));
        }
        prefixText = Js.truthy(prefix) ? Js.toJsString(prefix) : "{{";
        Object np = Js.get(io, "nestingPrefix");
        nestingPrefixText = Js.truthy(np) ? Js.toJsString(np) : "$t(";
        Object ns = Js.get(io, "nestingSuffix");
        String nestingSuffix = Js.truthy(ns) ? Js.toJsString(ns) : ")";
        Object nos = Js.get(io, "nestingOptionsSeparator");
        nestingOptionsSeparator = Js.truthy(nos) ? Js.toJsString(nos) : ",";
        Object mr = Js.get(io, "maxReplaces");
        maxReplaces = mr instanceof Double && Js.truthy(mr) ? (int) (double) (Double) mr : 1000;
        alwaysFormat = Js.orDefault(Js.get(io, "alwaysFormat"), false);
        regexp = Pattern.compile(prefixRe + "(" + ANY + "+?)" + suffixRe);
        regexpUnescape = Pattern.compile(prefixRe + unPre + "(" + ANY + "+?)" + unSuf + suffixRe);
        nestingRegexp = Pattern.compile(Utils.regexEscape(nestingPrefixText)
            + "((?:[^()\"']|\"[^\"]*\"|'[^']*'|\\((?:[^()\"']|\"[^\"]*\"|'[^']*')*\\))*?)"
            + Utils.regexEscape(nestingSuffix));
    }

    private Object deepFindWithDefaults(Object data, Object defaultData, String key) {
        Object path = Utils.getPathWithDefaults(data, defaultData, key);
        if (Js.isNullish(path) && Js.truthy(Js.get(options, "ignoreJSONStructure"))) {
            Object sep = Js.orDefault(Js.get(options, "keySeparator"), ".");
            path = Utils.deepFind(data, key, sep);
            if (Js.isUndefined(path)) {
                path = Utils.deepFind(defaultData, key, sep);
            }
        }
        return path;
    }

    private Object callFormat(Object value, Object fmt, Object lng, Map<String, Object> opts) {
        return format == null ? value : format.format(value, fmt, lng, opts);
    }

    /** Replaces the {{variables}} in text with values from data. */
    public Object interpolate(Object text, Object data, Object lng, Map<String, Object> opts) {
        return interpolate(text, data, lng, opts, null);
    }

    private Object interpolate(Object text, Object data, Object lng, Map<String, Object> opts, EscapeFunction esc) {
        final Object original = text;
        Object dd = Js.get(Js.get(options, "interpolation"), "defaultVariables");
        final Object defaultData = Js.truthy(dd) ? dd : new LinkedHashMap<String, Object>();
        Object mh = Js.get(opts, "missingInterpolationHandler");
        if (!(mh instanceof MissingInterpolationHandler)) {
            mh = Js.get(options, "missingInterpolationHandler");
        }
        MissingInterpolationHandler missingHandler = mh instanceof MissingInterpolationHandler ? (MissingInterpolationHandler) mh : null;
        Object skipOnVariables = Js.orDefault(Js.get(Js.get(opts, "interpolation"), "skipOnVariables"),
            Js.get(Js.get(options, "interpolation"), "skipOnVariables"));
        if (text instanceof String && !((String) text).contains(prefixText)) {
            return text;
        }
        if (esc == null) {
            esc = v -> Js.truthy(escapeValue) ? escape.escape(v) : v;
            if (text instanceof String && ((String) text).contains(nestingPrefixText)) {
                String str = (String) text;
                Pattern optionsRegexp = Pattern.compile(Utils.regexEscape(nestingOptionsSeparator) + "[ ]*\\{");
                StringBuilder out = new StringBuilder();
                int lastEnd = 0;
                Matcher m = nestingRegexp.matcher(str);
                while (m.find()) {
                    int inner = m.start() + nestingPrefixText.length();
                    String group = m.group(1);
                    int start = -1;
                    Matcher om = optionsRegexp.matcher(group);
                    if (om.find()) {
                        start = inner + om.end() - 1;
                    }
                    int end = inner + group.lastIndexOf('}') + 1;
                    if (start != -1 && end > start && !str.startsWith(prefixText, start)) {
                        out.append(Js.makeString(interpolate(str.substring(lastEnd, start), data, lng, opts, esc)));
                        out.append(str, start, end);
                        lastEnd = end;
                    }
                }
                if (lastEnd > 0) {
                    return out + Js.makeString(interpolate(str.substring(lastEnd), data, lng, opts, esc));
                }
            }
        }
        if (!(text instanceof String)) {
            return text;
        }
        String str = (String) text;
        Pattern[] regs = {regexpUnescape, regexp};
        EscapeFunction[] safes = {v -> v, esc};
        List<int[]> unescaped = new ArrayList<>();
        int shift = 0;
        for (int t = 0; t < 2; t++) {
            int replaces = 0;
            int lastIndex = 0;
            while (lastIndex <= str.length()) {
                Matcher m = regs[t].matcher(str);
                if (!m.find(lastIndex)) {
                    break;
                }
                int matchIndex = m.start();
                int matchEnd = m.end();
                String whole = m.group();
                int at = matchIndex - shift;
                int written = -1;
                for (int[] w : unescaped) {
                    if (at >= w[0] && at < w[1]) {
                        written = w[1];
                        break;
                    }
                }
                if (written >= 0) {
                    lastIndex = written + shift;
                    continue;
                }
                String group = m.group(1);
                String matchedVar = Js.jsTrim(group);
                Object value = handleFormat(matchedVar, data, defaultData, lng, opts);
                lastIndex = matchEnd;
                if (Js.isUndefined(value)) {
                    if (missingHandler != null) {
                        Object temp = missingHandler.handle(str, Arrays.asList(whole, group), opts);
                        value = temp instanceof String ? temp : "";
                    } else if (opts != null && Js.hasKey(opts, Js.jsTrim(Utils.split(matchedVar, formatSeparator).get(0)))) {
                        value = "";
                    } else if (Js.truthy(skipOnVariables)) {
                        logger.once(Js.makeString(original) + "\0" + whole, "warn",
                            "missed to pass in variable " + matchedVar + " for interpolating " + Js.makeString(original));
                        continue;
                    } else {
                        logger.warn("missed to pass in variable " + matchedVar + " for interpolating " + str);
                        value = "";
                    }
                } else if (!(value instanceof String) && !Js.truthy(useRawValueToEscape)) {
                    value = Js.makeString(value);
                }
                String safeValue = Js.makeString(safes[t].escape(value));
                str = str.substring(0, matchIndex) + safeValue + str.substring(matchEnd);
                if (Js.truthy(skipOnVariables)) {
                    if (t == 0) {
                        unescaped.add(new int[] {matchIndex, matchIndex + safeValue.length()});
                    } else {
                        shift += safeValue.length() - whole.length();
                    }
                    lastIndex = matchEnd + safeValue.length() - whole.length();
                } else {
                    lastIndex = 0;
                }
                replaces++;
                if (replaces >= maxReplaces) {
                    break;
                }
            }
        }
        return str;
    }

    private Object handleFormat(String key, Object data, Object defaultData, Object lng, Map<String, Object> opts) {
        if (!key.contains(formatSeparator)) {
            Object path = deepFindWithDefaults(data, defaultData, key);
            if (Js.truthy(alwaysFormat)) {
                Map<String, Object> merged = Js.spread(opts, data);
                merged.put("interpolationkey", key);
                return callFormat(path, Js.UNDEFINED, lng, merged);
            }
            return path;
        }
        List<String> p = Utils.split(key, formatSeparator);
        String k = Js.jsTrim(p.get(0));
        String f = Js.jsTrim(String.join(formatSeparator, p.subList(1, p.size())));
        Map<String, Object> merged = Js.spread(opts, data);
        merged.put("interpolationkey", k);
        return callFormat(deepFindWithDefaults(data, defaultData, k), f, lng, merged);
    }

    static String escapeNestingOptionsValue(Object v) {
        Matcher m = NEST_OPT_CHARS.matcher(Js.makeString(v));
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(b, Matcher.quoteReplacement(String.format(Locale.ROOT, "\\u%04x", (int) m.group().charAt(0))));
        }
        m.appendTail(b);
        return b.toString();
    }

    /** Resolves $t(key) in text; like i18next, a replace object in options is changed in place. */
    Object nest(Object text, NestCall fc, Map<String, Object> opts) {
        if (!(text instanceof String) || !((String) text).contains(nestingPrefixText)) {
            return text;
        }
        String str = (String) text;
        StringBuilder out = new StringBuilder();
        int lastEnd = 0;
        Matcher m = nestingRegexp.matcher(str);
        while (m.find()) {
            String inner = m.group(1);
            Map<String, Object> cloned;
            Object r = Js.get(opts, "replace");
            if (Js.truthy(r) && !(r instanceof String)) {
                if (r instanceof Map) {
                    // i18next changes the replace object itself here, so the change shows
                    // wherever that object is used later in this call (usedParams too).
                    cloned = Js.dict(r);
                    cloned.put("applyPostProcessor", false);
                    cloned.remove("defaultValue");
                } else if (r instanceof List) {
                    cloned = Js.spread(r);
                    cloned.put("applyPostProcessor", false);
                } else {
                    cloned = new LinkedHashMap<>();
                }
            } else {
                cloned = Js.spread(opts);
                cloned.put("applyPostProcessor", false);
                cloned.remove("defaultValue");
            }
            List<String> formatters = new ArrayList<>();
            int keyEnd = HAS_BRACES.matcher(inner).find() ? inner.lastIndexOf('}') + 1 : inner.indexOf(formatSeparator);
            if (keyEnd != -1) {
                for (String f : Utils.splitFormats(inner.substring(keyEnd), formatSeparator)) {
                    String t = Js.jsTrim(f);
                    if (!t.isEmpty()) {
                        formatters.add(t);
                    }
                }
                inner = inner.substring(0, keyEnd);
            }
            Object[] ho = handleHasOptions(Js.jsTrim(inner), cloned, opts);
            Object value = fc.translate((String) ho[0], Js.dict(ho[1]));
            if (Js.truthy(value) && m.group().equals(str) && !(value instanceof String)) {
                return value;
            }
            String s = value instanceof String ? (String) value : Js.makeString(value);
            if (s.isEmpty()) {
                logger.warn("missed to resolve " + inner + " for nesting " + str);
            }
            Object result = s;
            if (!formatters.isEmpty()) {
                Map<String, Object> fmtOptions = Js.spread(opts);
                fmtOptions.put("interpolationkey", Js.jsTrim(inner));
                result = Js.jsTrim(s);
                for (String f : formatters) {
                    result = callFormat(result, f, Js.get(opts, "lng"), fmtOptions);
                }
            }
            out.append(str, lastEnd, m.start());
            out.append(Js.makeString(result));
            lastEnd = m.end();
        }
        return lastEnd > 0 ? out + str.substring(lastEnd) : str;
    }

    private Object[] handleHasOptions(String key, Map<String, Object> inherited, Map<String, Object> opts) {
        String sep = nestingOptionsSeparator;
        if (!key.contains(sep)) {
            return new Object[] {key, inherited};
        }
        String[] pieces = Pattern.compile(Utils.regexEscape(sep) + "[ ]*\\{").split(key, -1);
        String template = "{" + (pieces.length > 1 ? pieces[1] : "undefined");
        String k = pieces[0];
        String[] optionsString = {""};
        Map<String, Object> parsed;
        try {
            parsed = parseOptions(template, inherited, opts, v -> escapeNestingOptionsValue(v), optionsString);
            if (Js.truthy(escapeValue)) {
                List<String> verbatim = new ArrayList<>();
                for (String pk : parsed.keySet()) {
                    if (pk.startsWith("defaultValue") || pk.equals("joinArrays")) {
                        verbatim.add(pk);
                    }
                }
                if (!verbatim.isEmpty()) {
                    Map<String, Object> escaped = parseOptions(template, inherited, opts,
                        v -> escapeNestingOptionsValue(escape.escape(v)), optionsString);
                    for (String pk : verbatim) {
                        parsed.put(pk, Js.get(escaped, pk));
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            logger.warn("failed parsing options string in nesting for key " + k, e.getMessage());
            return new Object[] {k + sep + optionsString[0], inherited};
        }
        Map<String, Object> cloned = Js.spread(inherited, parsed);
        Object dv = cloned.get("defaultValue");
        if (dv instanceof String && ((String) dv).contains(prefixPattern)) {
            cloned.remove("defaultValue");
        }
        return new Object[] {k, cloned};
    }

    private Map<String, Object> parseOptions(String template, Map<String, Object> inherited, Map<String, Object> opts,
                                             EscapeFunction esc, String[] optionsString) {
        String s = Js.makeString(interpolate(template, inherited, Js.get(opts, "lng"), opts, esc));
        int singles = count(s, '\'');
        int doubles = count(s, '"');
        if ((singles % 2 == 0 && doubles == 0) || doubles % 2 != 0) {
            s = s.replace('\'', '"');
        }
        optionsString[0] = s;
        Object v = Json.parse(s);
        if (!(v instanceof Map)) {
            throw new IllegalArgumentException("not an object");
        }
        return Js.dict(v);
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }
}
