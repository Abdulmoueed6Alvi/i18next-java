package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ports of the helpers at the top of i18next's source (getPath, deepFind, ...). */
final class Utils {
    static final int MAX_JOINED_SEGMENTS = 100;
    private static final String[] LOOKS_LIKE_PATH_CHARS = {" ", ",", "?", "!", ";"};
    private static final Pattern REGEX_SPECIAL = Pattern.compile("[\\-\\[\\]/{}()*+?.\\\\^$|]");
    private static final Pattern SAFE_CODE = Pattern.compile("[A-Za-z0-9_@.-]{1,128}");

    private Utils() {
    }

    static String cleanKey(String key) {
        return key.contains("###") ? key.replace("###", ".") : key;
    }

    /** The object that holds the last part of the path and that part, or null when the path runs into a leaf. */
    private static Object[] lastOfPath(Object root, List<String> path, boolean create) {
        Object cur = root;
        for (int index = 0; index < path.size() - 1; index++) {
            if (!Js.isObject(cur)) {
                return null;
            }
            String k = cleanKey(path.get(index));
            if (create && !Js.truthy(Js.get(cur, k)) && cur instanceof java.util.Map) {
                Js.dict(cur).put(k, new LinkedHashMap<String, Object>());
            }
            Object value = Js.get(cur, k);
            cur = Js.isUndefined(value) ? new LinkedHashMap<String, Object>() : value;
        }
        if (!Js.isObject(cur) || path.isEmpty()) {
            return null;
        }
        return new Object[] {cur, cleanKey(path.get(path.size() - 1))};
    }

    static void setPath(Object obj, List<String> path, Object newValue) {
        Object[] target = lastOfPath(obj, path, true);
        if ((target != null && !(target[0] instanceof List && "length".equals(target[1]))) || path.size() == 1) {
            if (target != null) {
                Js.set(target[0], (String) target[1], newValue);
            }
            return;
        }
        String lastKey = path.get(path.size() - 1);
        List<String> prefix = new ArrayList<>(path.subList(0, path.size() - 1));
        Object[] last = lastOfPath(obj, prefix, true);
        while (last == null && !prefix.isEmpty()) {
            lastKey = prefix.get(prefix.size() - 1) + "." + lastKey;
            prefix.remove(prefix.size() - 1);
            last = lastOfPath(obj, prefix, true);
            if (last != null && !Js.isUndefined(Js.get(last[0], last[1] + "." + lastKey))) {
                last = null;
            }
        }
        if (last != null) {
            Js.set(last[0], last[1] + "." + lastKey, newValue);
        }
    }

    static Object getPath(Object obj, List<String> path) {
        int n = path.size();
        if (n == 0) {
            return Js.UNDEFINED;
        }
        Object cur = obj;
        for (int index = 0; index < n - 1; index++) {
            if (!Js.isObject(cur)) {
                return Js.UNDEFINED;
            }
            Object v = Js.get(cur, cleanKey(path.get(index)));
            cur = Js.isUndefined(v) ? new LinkedHashMap<String, Object>() : v;
        }
        if (!Js.isObject(cur)) {
            return Js.UNDEFINED;
        }
        return Js.get(cur, cleanKey(path.get(n - 1)));
    }

    static Object getPathWithDefaults(Object data, Object defaultData, String key) {
        List<String> path = Arrays.asList(key.split("\\.", -1));
        Object v = getPath(data, path);
        return Js.isUndefined(v) ? getPath(defaultData, path) : v;
    }

    static List<String> split(String text, String sep) {
        List<String> out = new ArrayList<>();
        if (sep.isEmpty()) {
            text.codePoints().forEach(cp -> out.add(new String(Character.toChars(cp))));
            return out;
        }
        int start = 0;
        while (true) {
            int at = text.indexOf(sep, start);
            if (at < 0) {
                out.add(text.substring(start));
                return out;
            }
            out.add(text.substring(start, at));
            start = at + sep.length();
        }
    }

    static void deepExtend(Object target, Object source, boolean overwrite) {
        for (String prop : Js.keys(source)) {
            if (prop.equals("__proto__") || prop.equals("constructor")) {
                continue;
            }
            Object sourceValue = Js.get(source, prop);
            if (Js.own(target, prop)) {
                Object targetValue = Js.get(target, prop);
                if (!Js.isObject(targetValue) || !Js.isObject(sourceValue)) {
                    if (overwrite) {
                        Js.set(target, prop, sourceValue);
                    }
                } else {
                    deepExtend(targetValue, sourceValue, overwrite);
                }
            } else {
                Js.set(target, prop, sourceValue);
            }
        }
    }

    static String regexEscape(String text) {
        return REGEX_SPECIAL.matcher(text).replaceAll("\\\\$0");
    }

    /** i18next's default escape for interpolated values. */
    static Object escapeHtml(Object v) {
        if (!(v instanceof String)) {
            return v;
        }
        String s = (String) v;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&#39;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    static boolean looksLikeObjectPath(String key, Object nsSeparator, Object keySeparator) {
        String nsSep = nsSeparator instanceof String ? (String) nsSeparator : "";
        String keySep = keySeparator instanceof String ? (String) keySeparator : "";
        List<String> possible = new ArrayList<>();
        for (String c : LOOKS_LIKE_PATH_CHARS) {
            if (!nsSep.contains(c) && !keySep.contains(c)) {
                possible.add(c);
            }
        }
        if (possible.isEmpty()) {
            return true;
        }
        boolean matched = !containsAny(key, possible);
        if (!matched) {
            int ki = keySep.isEmpty() ? 0 : key.indexOf(keySep);
            if (ki > 0 && !containsAny(key.substring(0, ki), possible)) {
                matched = true;
            }
        }
        return matched;
    }

    private static boolean containsAny(String s, List<String> chars) {
        for (String c : chars) {
            if (s.contains(c)) {
                return true;
            }
        }
        return false;
    }

    static Object deepFind(Object obj, String path, Object keySeparator) {
        if (!Js.truthy(obj)) {
            return Js.UNDEFINED;
        }
        Object direct = Js.get(obj, path);
        if (Js.truthy(direct)) {
            return direct;
        }
        if (!(keySeparator instanceof String) || ((String) keySeparator).isEmpty()) {
            return Js.get(obj, path);
        }
        String sep = (String) keySeparator;
        List<String> tokens = split(path, sep);
        int count = tokens.size();
        if (count > MAX_JOINED_SEGMENTS) {
            return Js.get(obj, path);
        }
        Object current = obj;
        int i = 0;
        while (i < count) {
            if (!Js.isObject(current)) {
                return Js.UNDEFINED;
            }
            Object next = Js.UNDEFINED;
            StringBuilder nextPath = new StringBuilder();
            int j = i;
            while (j < count) {
                if (j != i) {
                    nextPath.append(sep);
                }
                nextPath.append(tokens.get(j));
                next = Js.get(current, nextPath.toString());
                if (!Js.isUndefined(next)) {
                    if ((next instanceof String || next instanceof Double || next instanceof Boolean) && j < count - 1) {
                        j++;
                        continue;
                    }
                    i += j - i + 1;
                    break;
                }
                j++;
            }
            current = next;
            if (j >= count && Js.isUndefined(next)) {
                break;
            }
        }
        return current;
    }

    static Object cleanedCode(Object code) {
        return code instanceof String ? ((String) code).replace('_', '-') : code;
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }

    static boolean hasUnclosedParen(String text) {
        int depth = 0;
        boolean quoted = false;
        char prev = 0;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '\'') {
                    int j = i + 1;
                    while (j < n && isSpace(text.charAt(j))) {
                        j++;
                    }
                    if (j < n && (text.charAt(j) == ')' || text.charAt(j) == ';')) {
                        quoted = false;
                        prev = c;
                    }
                }
            } else if (c == '\'' && (prev == '(' || prev == ':' || prev == ';')) {
                quoted = true;
            } else {
                if (c == '(') {
                    depth++;
                } else if (c == ')' && depth > 0) {
                    depth--;
                }
                if (!isSpace(c)) {
                    prev = c;
                }
            }
        }
        return depth > 0;
    }

    static List<String> splitFormats(String text, String separator) {
        List<String> raw = split(text, separator);
        List<String> formats = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            String f = raw.get(i);
            while (hasUnclosedParen(f) && i + 1 < raw.size()) {
                i++;
                f = f + separator + raw.get(i);
            }
            formats.add(f);
        }
        return formats;
    }

    static boolean isSafeLanguageCode(Object code) {
        if (!(code instanceof String)) {
            return false;
        }
        String s = (String) code;
        return SAFE_CODE.matcher(s).matches() && !s.contains("..") && !s.equals("__proto__")
            && !s.equals("constructor") && !s.equals("prototype");
    }

    static int countMatches(Pattern p, String s) {
        Matcher m = p.matcher(s);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }
}
