package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Holds the translations: data[lng][ns] is a nested map of strings. Emits "added" and "removed". */
public final class ResourceStore extends EventEmitter {
    Map<String, Object> data;
    private final Map<String, Object> options;

    ResourceStore(Object data, Map<String, Object> options) {
        this.data = data instanceof Map ? Js.dict(data) : new LinkedHashMap<>();
        this.options = options;
        if (!Js.own(options, "keySeparator")) {
            options.put("keySeparator", ".");
        }
        if (!Js.own(options, "ignoreJSONStructure")) {
            options.put("ignoreJSONStructure", true);
        }
    }

    /** All translations: data[lng][ns]. */
    public Map<String, Object> getData() {
        return data;
    }

    private List<Object> namespaces() {
        Object ns = Js.get(options, "ns");
        return ns instanceof List ? Js.list(ns) : new ArrayList<>();
    }

    void addNamespaces(String ns) {
        List<Object> list = namespaces();
        if (!Js.containsString(list, ns)) {
            List<Object> copy = new ArrayList<>(list);
            copy.add(ns);
            options.put("ns", copy);
        }
    }

    void removeNamespaces(String ns) {
        List<Object> copy = new ArrayList<>(namespaces());
        if (copy.remove(ns)) {
            options.put("ns", copy);
        }
    }

    /**
     * The value at lng / ns / key ({@link Undefined} when there is none). key may be
     * a string ("a.b") or a list of path parts; options may set keySeparator and ignoreJSONStructure.
     */
    public Object getResource(Object lng, Object ns, Object key, Map<String, Object> options) {
        Object keySeparator = Js.orDefault(Js.get(options, "keySeparator"), Js.get(this.options, "keySeparator"));
        Object ignoreJson = Js.orDefault(Js.get(options, "ignoreJSONStructure"), Js.get(this.options, "ignoreJSONStructure"));
        List<String> path = new ArrayList<>(Arrays.asList(Js.toJsString(lng), Js.toJsString(ns)));
        if (Js.truthy(key)) {
            if (key instanceof List) {
                for (Object p : (List<?>) key) {
                    path.add(Js.toJsString(p));
                }
            } else if (key instanceof String) {
                if (Js.truthy(keySeparator)) {
                    path.addAll(Utils.split((String) key, Js.toJsString(keySeparator)));
                } else {
                    path.add((String) key);
                }
            } else {
                path.add(Js.toJsString(key));
            }
        }
        Object result = Utils.getPath(data, path);
        if (!Js.isNullish(result) || !Js.truthy(ignoreJson) || !(key instanceof String)) {
            return result;
        }
        return Utils.deepFind(Js.get(Js.get(data, Js.toJsString(lng)), Js.toJsString(ns)), (String) key, keySeparator);
    }

    /** Sets one value; options may set keySeparator and silent. */
    public void addResource(String lng, String ns, String key, Object value, Map<String, Object> options) {
        Object keySeparator = Js.orDefault(Js.get(options, "keySeparator"), Js.get(this.options, "keySeparator"));
        List<String> path = new ArrayList<>(Arrays.asList(lng, ns));
        if (!key.isEmpty()) {
            if (Js.truthy(keySeparator)) {
                path.addAll(Utils.split(key, Js.toJsString(keySeparator)));
            } else {
                path.add(key);
            }
        }
        addNamespaces(ns);
        Utils.setPath(data, path, Js.normalize(value));
        if (!Js.truthy(Js.get(options, "silent"))) {
            emit("added", lng, ns, key, value);
        }
    }

    /** Sets several flat keys. */
    public void addResources(String lng, String ns, Object resources, Map<String, Object> options) {
        Object res = Js.normalize(resources);
        for (String k : Js.keys(res)) {
            if (k.equals("__proto__") || k.equals("constructor")) {
                continue;
            }
            Map<String, Object> silent = new LinkedHashMap<>();
            silent.put("silent", true);
            addResource(lng, ns, k, Js.get(res, k), silent);
        }
        if (!Js.truthy(Js.get(options, "silent"))) {
            emit("added", lng, ns, res);
        }
    }

    /** Adds a namespace's translations: merged into what is there with deep, replacing values with overwrite. */
    public void addResourceBundle(String lng, String ns, Object resources, boolean deep, boolean overwrite,
                                  Map<String, Object> options) {
        List<String> path = Arrays.asList(lng, ns);
        addNamespaces(ns);
        Object pack = Utils.getPath(data, path);
        if (!Js.truthy(pack) || !Js.isObject(pack)) {
            pack = new LinkedHashMap<String, Object>();
        }
        Object res = Js.normalize(resources);
        if (!Js.truthy(Js.get(options, "skipCopy"))) {
            res = Js.jsonCopy(res);
        }
        if (deep) {
            Utils.deepExtend(pack, res, overwrite);
        } else {
            pack = Js.spread(pack, res);
        }
        Utils.setPath(data, path, pack);
        if (!Js.truthy(Js.get(options, "silent"))) {
            emit("added", lng, ns, res);
        }
    }

    /** Drops a namespace of a language. */
    public void removeResourceBundle(String lng, String ns) {
        if (hasResourceBundle(lng, ns)) {
            Object l = Js.get(data, lng);
            if (l instanceof Map) {
                Js.dict(l).remove(ns);
            }
        }
        removeNamespaces(ns);
        emit("removed", lng, ns);
    }

    /** Whether lng has the namespace. */
    public boolean hasResourceBundle(String lng, String ns) {
        return !Js.isUndefined(getResource(lng, ns, Js.UNDEFINED, null));
    }

    /** A namespace of a language (the default namespace when ns is null). */
    public Object getResourceBundle(String lng, Object ns) {
        if (!Js.truthy(ns)) {
            ns = Js.get(options, "defaultNS");
        }
        return getResource(lng, ns, Js.UNDEFINED, null);
    }

    /** All namespaces of a language. */
    public Object getDataByLanguage(Object lng) {
        return Js.get(data, Js.rstr(lng));
    }

    boolean hasLanguageSomeTranslations(Object lng) {
        if (!Js.truthy(lng)) {
            return false;
        }
        Object d = getDataByLanguage(lng);
        if (!Js.truthy(d)) {
            return false;
        }
        for (String k : Js.keys(d)) {
            Object b = Js.get(d, k);
            if ((b instanceof Map && !((Map<?, ?>) b).isEmpty()) || (b instanceof List && !((List<?>) b).isEmpty())
                || (b instanceof String && !((String) b).isEmpty())) {
                return true;
            }
        }
        return false;
    }
}
