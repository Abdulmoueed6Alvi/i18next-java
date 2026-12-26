package io.github.abdulmoueed6alvi.i18next;

import java.util.List;
import java.util.Map;

/** Called with saveMissing for each missing key. */
@FunctionalInterface
public interface MissingKeyHandler extends I18nextFunction {
    /** Records the missing key. */
    void handle(List<Object> lngs, Object ns, String key, Object fallbackValue, boolean updateMissing, Map<String, Object> options);
}
