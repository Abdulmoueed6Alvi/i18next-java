package io.github.abdulmoueed6alvi.i18next;

import java.util.Map;

/** Called when a key holds an object and returnObjects is off; what it returns is the result. */
@FunctionalInterface
public interface ReturnedObjectHandler extends I18nextFunction {
    /** The result. */
    Object handle(Object key, Object value, Map<String, Object> options);
}
