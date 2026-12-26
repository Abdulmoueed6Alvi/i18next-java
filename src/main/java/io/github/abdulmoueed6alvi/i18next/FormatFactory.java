package io.github.abdulmoueed6alvi.i18next;

import java.util.Map;
import java.util.function.Function;

/** Makes a function that formats one value; addCachedFormatter caches it per language and options. */
@FunctionalInterface
public interface FormatFactory extends I18nextFunction {
    /** A formatter for this language and these options. */
    Function<Object, Object> create(Object lng, Map<String, Object> options);
}
