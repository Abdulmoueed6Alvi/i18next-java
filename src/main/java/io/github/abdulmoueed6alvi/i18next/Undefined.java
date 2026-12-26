package io.github.abdulmoueed6alvi.i18next;

/**
 * JavaScript's {@code undefined}: a value that is missing, as opposed to {@code null}.
 * It shows up in {@link Details} and in values read from the store.
 */
public final class Undefined {
    /** The one instance. */
    public static final Undefined INSTANCE = new Undefined();

    private Undefined() {
    }

    @Override
    public String toString() {
        return "undefined";
    }
}
