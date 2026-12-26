package io.github.abdulmoueed6alvi.i18next;

import java.util.Map;

/** What t() gives for a missing key; defaultValue is {@link Undefined} unless a default value was used. */
@FunctionalInterface
public interface ParseMissingKeyHandler extends I18nextFunction {
    /** The result for the missing key. */
    Object handle(String key, Object defaultValue, Map<String, Object> options);
}
