package io.github.abdulmoueed6alvi.i18next;

/** Gets i18next's log lines (the "logger" option); level is "info", "warning" or "error". */
@FunctionalInterface
public interface LogFunction extends I18nextFunction {
    /** Called for each log line. */
    void log(String level, String message);
}
