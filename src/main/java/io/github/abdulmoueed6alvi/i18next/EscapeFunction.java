package io.github.abdulmoueed6alvi.i18next;

/** Escapes an interpolated value (the interpolation.escape option). */
@FunctionalInterface
public interface EscapeFunction extends I18nextFunction {
    /** The escaped value. */
    Object escape(Object value);
}
