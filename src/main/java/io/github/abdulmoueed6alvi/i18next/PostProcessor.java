package io.github.abdulmoueed6alvi.i18next;

import java.util.List;
import java.util.Map;

/** Changes a translation (the postProcess option); returning null keeps the value. */
@FunctionalInterface
public interface PostProcessor extends I18nextFunction {
    /** The new value. */
    Object process(Object value, List<String> keys, Map<String, Object> options, Translator translator);
}
