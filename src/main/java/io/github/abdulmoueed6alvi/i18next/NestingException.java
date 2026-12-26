package io.github.abdulmoueed6alvi.i18next;

/** Thrown when $t() nesting goes deeper than {@link Translator#MAX_NESTING_DEPTH} (i18next itself runs out of stack). */
public final class NestingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NestingException(String key) {
        super("i18next: nesting is more than " + Translator.MAX_NESTING_DEPTH + " levels deep at key " + key);
    }
}
