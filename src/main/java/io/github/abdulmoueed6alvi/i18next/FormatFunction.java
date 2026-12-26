package io.github.abdulmoueed6alvi.i18next;

import java.util.Map;

/**
 * Formats a value for "{{value, name}}": it gets the value, the language and
 * the options (the format's own options, the t() options and any
 * formatParams for the value) and returns the formatted value.
 */
@FunctionalInterface
public interface FormatFunction extends I18nextFunction {
    /** The formatted value. */
    Object format(Object value, Object lng, Map<String, Object> options);
}
