package io.github.abdulmoueed6alvi.i18next;

/** Thrown for a language tag that Intl would reject. */
public final class InvalidLocaleException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    InvalidLocaleException(String message) {
        super("i18next: invalid language tag: " + message);
    }
}
