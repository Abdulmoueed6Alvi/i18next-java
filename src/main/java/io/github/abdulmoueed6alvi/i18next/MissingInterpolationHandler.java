package io.github.abdulmoueed6alvi.i18next;

import java.util.List;
import java.util.Map;

/**
 * Called for {{name}} with no value: it gets the text, the match (the whole
 * placeholder and its inside) and the t() options, and returns the text to
 * put in (anything but a string gives "").
 */
@FunctionalInterface
public interface MissingInterpolationHandler extends I18nextFunction {
    /** The replacement text. */
    Object handle(String text, List<String> match, Map<String, Object> options);
}
