package io.github.abdulmoueed6alvi.i18next;

import java.util.LinkedHashMap;
import java.util.Map;

/** What t() returns with the returnDetails option. */
public final class Details {
    /** The translation. */
    public Object res;
    /** The key that was looked up, without namespace. */
    public Object usedKey;
    /** The exact key that was found (with plural or context suffix). */
    public Object exactUsedKey;
    /** The language it was found in. */
    public Object usedLng;
    /** The namespace it was found in. */
    public Object usedNS;
    /** The interpolation values that were used: the replace object itself when that is all there is, as in i18next. */
    public Object usedParams;

    Details(Object res, Object usedKey, Object exactUsedKey, Object usedLng, Object usedNS, Object usedParams) {
        this.res = res;
        this.usedKey = usedKey;
        this.exactUsedKey = exactUsedKey;
        this.usedLng = usedLng;
        this.usedNS = usedNS;
        this.usedParams = usedParams;
    }

    /** The fields under i18next's names. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("res", res);
        m.put("usedKey", usedKey);
        m.put("exactUsedKey", exactUsedKey);
        m.put("usedLng", usedLng);
        m.put("usedNS", usedNS);
        m.put("usedParams", usedParams);
        return m;
    }

    @Override
    public String toString() {
        return Json.stringify(toMap());
    }
}
