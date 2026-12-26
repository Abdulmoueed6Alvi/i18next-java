package io.github.abdulmoueed6alvi.i18next;

/**
 * A fallbackLng function: it gets the language code ({@link Undefined} when
 * there is none) and returns a code, a list of codes or a map of them.
 */
@FunctionalInterface
public interface FallbackFunction extends I18nextFunction {
    /** The fallbacks for code. */
    Object fallbacks(Object code);
}
