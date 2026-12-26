package io.github.abdulmoueed6alvi.i18next;

/** An event listener; a "*" listener gets the event name as its first argument. */
@FunctionalInterface
public interface Listener extends I18nextFunction {
    /** Called with the event's arguments. */
    void handle(Object... args);
}
