package io.github.abdulmoueed6alvi.i18next;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Runs the same scenarios through i18next 27.2.15 (in Node) and through this
 * library and expects the same answer for every call. I18NEXT_SEEDS picks the
 * random seeds ("1,2,3" by default; ranges like "1-50" work), I18NEXT_CASES
 * the cases per seed (300).
 */
class CompatTest {
    private static final List<String> IGNORED_OPT_KEYS = Arrays.asList("interpolationkey", "lng", "lngs", "ns", "count",
        "context", "replace", "defaultValue", "formatParams", "interpolation", "returnObjects", "joinArrays", "keyPrefix",
        "nsSeparator", "keySeparator", "ordinal");
    private static final Map<String, Object> ERROR = Collections.singletonMap("$error", true);

    @Test
    void handWrittenScenarios() throws Exception {
        int calls = compare(Node.run("compat.mjs", Node.JS_DIR.resolve("scenarios.json").toString()));
        assertTrue(calls > 200, calls + " calls");
    }

    @Test
    void randomScenarios() throws Exception {
        String count = System.getenv().getOrDefault("I18NEXT_CASES", "300");
        String seeds = System.getenv().getOrDefault("I18NEXT_SEEDS", "1,2,3");
        for (String part : seeds.split(",")) {
            String[] bounds = part.trim().split("-", 2);
            int lo = Integer.parseInt(bounds[0]);
            int hi = bounds.length > 1 ? Integer.parseInt(bounds[1]) : lo;
            for (int seed = lo; seed <= hi; seed++) {
                int calls = compare(Node.run("compat.mjs", "--random", Integer.toString(seed), count));
                assertTrue(calls > 1000, "seed " + seed + ": " + calls + " calls");
            }
        }
    }

    private static int compare(String out) {
        List<Object> cases = Js.list(Json.parse(out));
        int calls = 0;
        List<String> bad = new ArrayList<>();
        for (Object c : cases) {
            List<Object> mine = runCase(Js.dict(c));
            List<Object> want = Js.list(Js.get(c, "results"));
            for (int i = 0; i < want.size(); i++) {
                calls++;
                Object got = i < mine.size() ? mine.get(i) : null;
                if (!same(want.get(i), got, false)) {
                    Map<String, Object> init = Js.spread(Js.get(c, "init"));
                    init.remove("resources");
                    bad.add(Js.get(c, "name") + ": " + Json.stringify(Js.get(Js.get(c, "calls"), Integer.toString(i)))
                        + "\ninit: " + Json.stringify(init) + "\ni18next: " + Json.stringify(want.get(i))
                        + "\njava:    " + Json.stringify(got));
                }
            }
        }
        if (!bad.isEmpty()) {
            fail(bad.size() + " of " + calls + " calls differ from i18next; first:\n" + bad.get(0));
        }
        System.out.println(calls + " calls compared");
        return calls;
    }

    static I18next build(Map<String, Object> init, List<Object> log) {
        Map<String, Object> opts = Js.spread(init);
        if ("$record".equals(opts.get("missingKeyHandler"))) {
            opts.put("missingKeyHandler", (MissingKeyHandler) (lngs, ns, key, fallback, update, o) -> {
                List<Object> l = new ArrayList<>();
                for (Object x : lngs) {
                    l.add(Js.isUndefined(x) ? null : x);
                }
                log.add(new ArrayList<>(Arrays.asList(l, ns, key, Js.isUndefined(fallback) ? null : fallback, update)));
            });
        }
        if ("$parse".equals(opts.get("parseMissingKeyHandler"))) {
            opts.put("parseMissingKeyHandler", (ParseMissingKeyHandler) (key, dv, o) -> "PARSED:" + key + ":" + Js.toJsString(dv));
        }
        if ("$mih".equals(opts.get("missingInterpolationHandler"))) {
            opts.put("missingInterpolationHandler", (MissingInterpolationHandler) (t, m, o) -> "MISSING(" + m.get(1) + ")");
        }
        if ("$roh".equals(opts.get("returnedObjectHandler"))) {
            opts.put("returnedObjectHandler", (ReturnedObjectHandler) (key, value, o) ->
                "OBJECT:" + Js.toJsString(key) + ":" + Js.keys(value).size());
        }
        Object io = opts.get("interpolation");
        if (io instanceof Map && "$upper".equals(Js.get(io, "escape"))) {
            Map<String, Object> copy = Js.spread(io);
            copy.put("escape", (EscapeFunction) v -> Js.toJsString(v).toUpperCase(Locale.ROOT));
            opts.put("interpolation", copy);
        }
        I18next inst = new I18next(opts);
        inst.addPostProcessor("reverse", (v, keys, o, t) -> {
            if (!(v instanceof String)) {
                return v;
            }
            int[] cps = ((String) v).codePoints().toArray();
            StringBuilder b = new StringBuilder();
            for (int i = cps.length - 1; i >= 0; i--) {
                b.appendCodePoint(cps[i]);
            }
            return b.toString();
        });
        inst.addPostProcessor("bracket", (v, keys, o, t) -> "[" + Js.toJsString(v) + "]");
        inst.addFormatter("uppercase", (v, l, o) -> Js.toJsString(v).toUpperCase(Locale.ROOT));
        inst.addFormatter("wrap", (v, l, o) -> Js.toJsString(Js.nullish(Js.get(o, "left"), "(")) + Js.toJsString(v)
            + Js.toJsString(Js.nullish(Js.get(o, "right"), ")")));
        inst.addFormatter("lng", (v, l, o) -> Js.toJsString(v) + "@" + Js.toJsString(l));
        inst.addFormatter("fixed", (v, l, o) -> toFixed(jsNumber(v), (int) jsNumber(Js.nullish(Js.get(o, "digits"), 2.0))));
        inst.addFormatter("opt", (v, l, o) -> {
            List<String> keys = new ArrayList<>();
            for (String k : o.keySet()) {
                Object x = o.get(k);
                if (x == null || Js.isObject(x) || IGNORED_OPT_KEYS.contains(k)) {
                    continue;
                }
                keys.add(k);
            }
            Collections.sort(keys);
            List<String> parts = new ArrayList<>();
            for (String k : keys) {
                Object x = o.get(k);
                parts.add("[" + Json.stringify(k) + "," + (x instanceof Undefined ? "null" : Json.stringify(x)) + "]");
            }
            return Js.toJsString(v) + "|[" + String.join(",", parts) + "]";
        });
        return inst;
    }

    static double jsNumber(Object v) {
        if (v instanceof Double) {
            return (Double) v;
        }
        if (v instanceof Boolean) {
            return (Boolean) v ? 1 : 0;
        }
        if (v == null) {
            return 0;
        }
        if (v instanceof String) {
            Double d = Js.toNumber((String) v);
            if (d != null) {
                return d;
            }
        }
        return Double.NaN;
    }

    /** Number.prototype.toFixed. */
    static String toFixed(double x, int digits) {
        if (Double.isNaN(x)) {
            return "NaN";
        }
        if (Math.abs(x) >= 1e21 || Double.isInfinite(x)) {
            return Js.numberToString(x);
        }
        BigDecimal r = new BigDecimal(Math.abs(x)).setScale(digits, RoundingMode.HALF_UP);
        String s = r.toPlainString();
        return x < 0 ? "-" + s : s;
    }

    static List<Object> runCase(Map<String, Object> c) {
        List<Object> log = new ArrayList<>();
        I18next inst = build(Js.dict(c.get("init")), log);
        List<Object> results = new ArrayList<>();
        for (Object call : Js.list(c.get("calls"))) {
            results.add(runCall(inst, log, Js.list(call)));
        }
        return results;
    }

    private static Object arg(List<Object> args, int i) {
        return i < args.size() ? args.get(i) : Js.UNDEFINED;
    }

    private static String str(Object v) {
        if (!(v instanceof String)) {
            throw new IllegalArgumentException("not a string");
        }
        return (String) v;
    }

    static Object runCall(I18next inst, List<Object> log, List<Object> call) {
        try {
            String method = (String) call.get(0);
            List<Object> args = call.subList(1, call.size());
            Object r;
            switch (method) {
                case "t":
                    r = inst.translate(arg(args, 0), args.subList(Math.min(1, args.size()), args.size()).toArray());
                    break;
                case "exists":
                    r = args.size() > 1 && args.get(1) instanceof Map ? inst.exists(arg(args, 0), Js.dict(args.get(1)))
                        : inst.exists(arg(args, 0));
                    break;
                case "changeLanguage":
                    inst.changeLanguage(arg(args, 0));
                    r = null;
                    break;
                case "fixedT": {
                    List<Object> fa = Js.list(args.get(0));
                    I18next.FixedT f = inst.getFixedT(arg(fa, 0), arg(fa, 1), arg(fa, 2));
                    r = f.translate(arg(args, 1), args.subList(Math.min(2, args.size()), args.size()).toArray());
                    break;
                }
                case "dir":
                    r = inst.dir(arg(args, 0) instanceof String ? (String) arg(args, 0) : null);
                    break;
                case "state": {
                    Map<String, Object> o = new LinkedHashMap<>();
                    o.put("language", Js.nullish(inst.getLanguage(), null));
                    o.put("languages", inst.getLanguages());
                    o.put("resolvedLanguage", Js.nullish(inst.getResolvedLanguage(), null));
                    r = o;
                    break;
                }
                case "missing":
                    r = new ArrayList<>(log);
                    log.clear();
                    break;
                case "getResource":
                    r = inst.getStore().getResource(arg(args, 0), arg(args, 1), arg(args, 2),
                        arg(args, 3) instanceof Map ? Js.dict(arg(args, 3)) : null);
                    break;
                case "addResourceBundle":
                    inst.getStore().addResourceBundle(str(arg(args, 0)), str(arg(args, 1)), arg(args, 2),
                        Js.truthy(arg(args, 3)), Js.truthy(arg(args, 4)), Collections.singletonMap("silent", false));
                    r = null;
                    break;
                case "addResource": {
                    Map<String, Object> o = arg(args, 4) instanceof Map ? Js.dict(arg(args, 4))
                        : Collections.singletonMap("silent", false);
                    inst.getStore().addResource(str(arg(args, 0)), str(arg(args, 1)), str(arg(args, 2)), arg(args, 3), o);
                    r = null;
                    break;
                }
                case "store":
                    r = inst.getStore().getData();
                    break;
                default:
                    throw new IllegalArgumentException("unknown call " + method);
            }
            return clean(r);
        } catch (RuntimeException e) {
            if (System.getenv("COMPAT_DEBUG") != null) {
                e.printStackTrace();
            }
            return ERROR;
        }
    }

    static Object clean(Object v) {
        if (v instanceof Undefined || Js.isFunction(v)) {
            return Collections.singletonMap("$undefined", true);
        }
        if (v instanceof Details) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : ((Details) v).toMap().entrySet()) {
                out.put(e.getKey(), clean(e.getValue()));
            }
            return out;
        }
        if (v instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                out.put(String.valueOf(e.getKey()), clean(e.getValue()));
            }
            return out;
        }
        if (v instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object x : (List<?>) v) {
                out.add(clean(x));
            }
            return out;
        }
        return v;
    }

    private static boolean isUndefMarker(Object v) {
        return v == null || (v instanceof Map && ((Map<?, ?>) v).size() == 1 && Boolean.TRUE.equals(((Map<?, ?>) v).get("$undefined")));
    }

    /** Compares like JSON; inside objects undefined and null match. */
    static boolean same(Object a, Object b, boolean nested) {
        if (nested && isUndefMarker(a) && isUndefMarker(b)) {
            return true;
        }
        if (a instanceof Map) {
            if (!(b instanceof Map) || ((Map<?, ?>) a).size() != ((Map<?, ?>) b).size()) {
                return false;
            }
            for (Map.Entry<?, ?> e : ((Map<?, ?>) a).entrySet()) {
                if (!((Map<?, ?>) b).containsKey(e.getKey()) || !same(e.getValue(), ((Map<?, ?>) b).get(e.getKey()), true)) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof List) {
            if (!(b instanceof List) || ((List<?>) a).size() != ((List<?>) b).size()) {
                return false;
            }
            for (int i = 0; i < ((List<?>) a).size(); i++) {
                if (!same(((List<?>) a).get(i), ((List<?>) b).get(i), true)) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof Double) {
            return b instanceof Double && (((Double) a).doubleValue() == (Double) b || (((Double) a).isNaN() && ((Double) b).isNaN()));
        }
        return a == null ? b == null : a.equals(b);
    }
}
