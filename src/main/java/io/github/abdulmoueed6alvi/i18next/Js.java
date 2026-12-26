package io.github.abdulmoueed6alvi.i18next;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** JavaScript value semantics over Java values. */
final class Js {
    static final Undefined UNDEFINED = Undefined.INSTANCE;
    static final String JS_SPACE = "\t\n\u000B\f\r \u00a0\u1680\u2000\u2001\u2002\u2003\u2004\u2005\u2006\u2007"
        + "\u2008\u2009\u200a\u2028\u2029\u202f\u205f\u3000\ufeff";
    private static final Pattern INDEX_KEY = Pattern.compile("0|[1-9][0-9]*");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final Pattern NUMBER_PREFIX = Pattern.compile("^[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final Pattern NUMBER_PREFIX2 = Pattern.compile("^[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)");

    private Js() {
    }

    static boolean isUndefined(Object v) {
        return v instanceof Undefined;
    }

    static boolean isNullish(Object v) {
        return v == null || v instanceof Undefined;
    }

    static boolean isFunction(Object v) {
        return v instanceof I18nextFunction || v instanceof java.util.function.Function
            || v instanceof java.util.function.BiFunction || v instanceof java.util.function.Supplier
            || v instanceof java.util.function.Consumer || v instanceof Runnable;
    }

    static boolean isDict(Object v) {
        return v instanceof Map;
    }

    static boolean isList(Object v) {
        return v instanceof List;
    }

    static boolean isObject(Object v) {
        return v instanceof Map || v instanceof List;
    }

    static boolean isNumber(Object v) {
        return v instanceof Double;
    }

    static boolean isString(Object v) {
        return v instanceof String;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> dict(Object v) {
        return (Map<String, Object>) v;
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object v) {
        return (List<Object>) v;
    }

    /** Java data as this library's values: maps become LinkedHashMaps, collections ArrayLists, numbers Doubles. */
    static Object normalize(Object v) {
        if (v == null || v instanceof String || v instanceof Boolean || v instanceof Double || v instanceof Undefined
            || isFunction(v) || v instanceof Details) {
            return v;
        }
        if (v instanceof Number) {
            if (v instanceof BigDecimal) {
                return ((BigDecimal) v).doubleValue();
            }
            return ((Number) v).doubleValue();
        }
        if (v instanceof CharSequence || v instanceof Character) {
            return v.toString();
        }
        if (v instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                out.put(String.valueOf(e.getKey()), normalize(e.getValue()));
            }
            return out;
        }
        if (v instanceof Iterable) {
            List<Object> out = new ArrayList<>();
            for (Object x : (Iterable<?>) v) {
                out.add(normalize(x));
            }
            return out;
        }
        if (v instanceof Object[]) {
            List<Object> out = new ArrayList<>();
            for (Object x : (Object[]) v) {
                out.add(normalize(x));
            }
            return out;
        }
        if (v instanceof int[]) {
            List<Object> out = new ArrayList<>();
            for (int x : (int[]) v) {
                out.add((double) x);
            }
            return out;
        }
        return v;
    }

    static boolean truthy(Object v) {
        if (v == null || v instanceof Undefined) {
            return false;
        }
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof String) {
            return !((String) v).isEmpty();
        }
        if (v instanceof Double) {
            double d = (Double) v;
            return d != 0 && !Double.isNaN(d);
        }
        return true;
    }

    /** Python's truthiness, where the Python port this follows relied on it. */
    static boolean pyTruthy(Object v) {
        if (v instanceof List) {
            return !((List<?>) v).isEmpty();
        }
        if (v instanceof Map) {
            return !((Map<?, ?>) v).isEmpty();
        }
        return truthy(v);
    }

    /** Ruby-style truthiness: only null, false and undefined are false. */
    static boolean present(Object v) {
        return v != null && !Boolean.FALSE.equals(v) && !(v instanceof Undefined);
    }

    /** JavaScript's ===. */
    static boolean strictEqual(Object a, Object b) {
        if (a instanceof Double && b instanceof Double) {
            return ((Double) a).doubleValue() == ((Double) b).doubleValue();
        }
        if (a instanceof String || a instanceof Boolean) {
            return a.equals(b);
        }
        return a == b;
    }

    static boolean isFalse(Object v) {
        return Boolean.FALSE.equals(v);
    }

    /** obj[key] for a Map or a List; undefined when absent. */
    static Object get(Object obj, String key) {
        if (obj instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) obj;
            Object v = m.get(key);
            if (v != null || m.containsKey(key)) {
                return v;
            }
        } else if (obj instanceof List) {
            List<?> l = (List<?>) obj;
            if ("length".equals(key)) {
                return (double) l.size();
            }
            if (INDEX_KEY.matcher(key).matches() && key.length() < 10) {
                int i = Integer.parseInt(key);
                if (i < l.size()) {
                    return l.get(i);
                }
            }
        }
        return UNDEFINED;
    }

    static boolean own(Object obj, String key) {
        return !isUndefined(get(obj, key));
    }

    /** hasOwnProperty: true also for a key set to undefined. */
    static boolean hasKey(Object obj, String key) {
        if (obj instanceof Map) {
            return ((Map<?, ?>) obj).containsKey(key);
        }
        return own(obj, key);
    }

    /** obj[key] = value (a list grows as needed). */
    static void set(Object obj, String key, Object value) {
        if (obj instanceof Map) {
            dict(obj).put(key, value);
        } else if (obj instanceof List && INDEX_KEY.matcher(key).matches() && key.length() < 10) {
            List<Object> l = list(obj);
            int i = Integer.parseInt(key);
            while (l.size() <= i) {
                l.add(UNDEFINED);
            }
            l.set(i, value);
        }
    }

    static List<String> keys(Object obj) {
        List<String> out = new ArrayList<>();
        if (obj instanceof Map) {
            for (Object k : ((Map<?, ?>) obj).keySet()) {
                out.add(String.valueOf(k));
            }
        } else if (obj instanceof List) {
            for (int i = 0; i < ((List<?>) obj).size(); i++) {
                out.add(Integer.toString(i));
            }
        }
        return out;
    }

    /** String(value), with null and undefined as "". */
    static String makeString(Object v) {
        return isNullish(v) ? "" : toJsString(v);
    }

    /** String(value). */
    static String toJsString(Object v) {
        if (v instanceof String) {
            return (String) v;
        }
        if (v == null) {
            return "null";
        }
        if (v instanceof Undefined) {
            return "undefined";
        }
        if (v instanceof Boolean) {
            return v.toString();
        }
        if (v instanceof Double) {
            return numberToString((Double) v);
        }
        if (v instanceof List) {
            StringBuilder b = new StringBuilder();
            boolean first = true;
            for (Object x : (List<?>) v) {
                if (!first) {
                    b.append(',');
                }
                first = false;
                if (!isNullish(x)) {
                    b.append(toJsString(x));
                }
            }
            return b.toString();
        }
        if (v instanceof Map || v instanceof Details) {
            return "[object Object]";
        }
        Object n = normalize(v);
        if (n instanceof Double || n instanceof List || n instanceof String) {
            return toJsString(n);
        }
        return isFunction(v) ? "function () { [native code] }" : "[object Object]";
    }

    /** Text for building keys: null and undefined give "". */
    static String rstr(Object v) {
        return isNullish(v) ? "" : toJsString(v);
    }

    /** The shortest round-trip digits of a positive finite double and the point position (value = 0.digits * 10^point). */
    static Object[] shortestDigits(double d) {
        BigDecimal exact = new BigDecimal(d);
        for (int p = 1; p <= 17; p++) {
            BigDecimal r = exact.round(new MathContext(p, RoundingMode.HALF_EVEN));
            if (r.doubleValue() == d) {
                BigInteger unscaled = r.unscaledValue();
                String digits = unscaled.toString();
                int point = digits.length() - r.scale();
                String trimmed = digits.replaceAll("0+$", "");
                if (trimmed.isEmpty()) {
                    return new Object[] {"0", 1};
                }
                return new Object[] {trimmed, point};
            }
        }
        throw new IllegalStateException("no digits for " + d);
    }

    /** Number.prototype.toString(). */
    static String numberToString(double f) {
        if (Double.isNaN(f)) {
            return "NaN";
        }
        if (Double.isInfinite(f)) {
            return f > 0 ? "Infinity" : "-Infinity";
        }
        if (f == 0) {
            return "0";
        }
        Object[] sd = shortestDigits(Math.abs(f));
        String digits = (String) sd[0];
        int point = (Integer) sd[1];
        int k = digits.length();
        String body;
        if (k <= point && point <= 21) {
            body = digits + "0".repeat(point - k);
        } else if (0 < point && point <= 21) {
            body = digits.substring(0, point) + "." + digits.substring(point);
        } else if (-6 < point && point <= 0) {
            body = "0." + "0".repeat(-point) + digits;
        } else {
            int e = point - 1;
            String mantissa = k > 1 ? digits.charAt(0) + "." + digits.substring(1) : digits;
            body = mantissa + "e" + (e < 0 ? "-" : "+") + Math.abs(e);
        }
        return f < 0 ? "-" + body : body;
    }

    static String jsTrim(String s) {
        int a = 0;
        int b = s.length();
        while (a < b && JS_SPACE.indexOf(s.charAt(a)) >= 0) {
            a++;
        }
        while (b > a && JS_SPACE.indexOf(s.charAt(b - 1)) >= 0) {
            b--;
        }
        return s.substring(a, b);
    }

    /** Number(string); null when the result would be NaN. */
    static Double toNumber(String text) {
        String s = jsTrim(text);
        if (s.isEmpty()) {
            return 0.0;
        }
        if (s.equals("Infinity") || s.equals("+Infinity")) {
            return Double.POSITIVE_INFINITY;
        }
        if (s.equals("-Infinity")) {
            return Double.NEGATIVE_INFINITY;
        }
        if (s.length() > 2 && s.charAt(0) == '0') {
            int base = 0;
            switch (s.charAt(1)) {
                case 'x': case 'X': base = 16; break;
                case 'o': case 'O': base = 8; break;
                case 'b': case 'B': base = 2; break;
                default: break;
            }
            if (base != 0) {
                try {
                    return new BigInteger(s.substring(2), base).doubleValue();
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        if (NUMBER.matcher(s).matches()) {
            return Double.parseDouble(s);
        }
        return null;
    }

    /** parseFloat(string); null for NaN. */
    static Double parseFloat(String text) {
        int a = 0;
        while (a < text.length() && JS_SPACE.indexOf(text.charAt(a)) >= 0) {
            a++;
        }
        String s = text.substring(a);
        if (s.startsWith("Infinity") || s.startsWith("+Infinity")) {
            return Double.POSITIVE_INFINITY;
        }
        if (s.startsWith("-Infinity")) {
            return Double.NEGATIVE_INFINITY;
        }
        java.util.regex.Matcher m = NUMBER_PREFIX.matcher(s);
        String found = m.find() ? m.group() : "";
        if (found.isEmpty()) {
            m = NUMBER_PREFIX2.matcher(s);
            found = m.find() ? m.group() : "";
        }
        if (found.isEmpty()) {
            return null;
        }
        return Double.parseDouble(found);
    }

    /** Ruby's Array(value). */
    static List<Object> toList(Object v) {
        if (isNullish(v)) {
            return new ArrayList<>();
        }
        if (v instanceof List) {
            return list(v);
        }
        List<Object> out = new ArrayList<>();
        out.add(v);
        return out;
    }

    /** Iterates a value as the Python port did: a string gives its characters. */
    static List<Object> seq(Object v) {
        if (v instanceof String) {
            List<Object> out = new ArrayList<>();
            ((String) v).codePoints().forEach(cp -> out.add(new String(Character.toChars(cp))));
            return out;
        }
        if (v instanceof List) {
            return list(v);
        }
        return new ArrayList<>();
    }

    static boolean containsString(Collection<?> list, String s) {
        for (Object x : list) {
            if (s.equals(x)) {
                return true;
            }
        }
        return false;
    }

    static String toJson(Object v) {
        return Json.stringify(v);
    }

    /** JavaScript's "a !== undefined ? a : b". */
    static Object orDefault(Object a, Object b) {
        return isUndefined(a) ? b : a;
    }

    /** JavaScript's "a ?? b". */
    static Object nullish(Object a, Object b) {
        return isNullish(a) ? b : a;
    }

    /** JavaScript's "a || b || ...". */
    static Object or(Object... values) {
        for (int i = 0; i < values.length - 1; i++) {
            if (truthy(values[i])) {
                return values[i];
            }
        }
        return values[values.length - 1];
    }

    /** {...a, ...b, ...}: a new map with the keys of each object in turn. */
    static Map<String, Object> spread(Object... parts) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Object p : parts) {
            if (p instanceof Map) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) p).entrySet()) {
                    out.put(String.valueOf(e.getKey()), e.getValue());
                }
            } else if (p instanceof List) {
                Iterator<?> it = ((List<?>) p).iterator();
                for (int i = 0; it.hasNext(); i++) {
                    out.put(Integer.toString(i), it.next());
                }
            }
        }
        return out;
    }

    /** JSON.parse(JSON.stringify(v)). */
    static Object jsonCopy(Object v) {
        if (v instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                Object x = e.getValue();
                if (x instanceof Undefined || isFunction(x)) {
                    continue;
                }
                out.put(String.valueOf(e.getKey()), jsonCopy(x));
            }
            return out;
        }
        if (v instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object x : (List<?>) v) {
                out.add(x instanceof Undefined || isFunction(x) ? null : jsonCopy(x));
            }
            return out;
        }
        if (v instanceof Double && (((Double) v).isNaN() || ((Double) v).isInfinite())) {
            return null;
        }
        if (v instanceof Undefined || isFunction(v)) {
            return null;
        }
        return v;
    }
}
