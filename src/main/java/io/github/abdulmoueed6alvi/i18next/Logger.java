package io.github.abdulmoueed6alvi.i18next;

import java.util.HashSet;
import java.util.Set;

/**
 * Writes i18next's log and warning lines when the debug option is on, to the
 * "logger" option (a {@link LogFunction}) or to standard error.
 */
public final class Logger {
    private final LogFunction output;
    private final boolean debug;
    private final String prefix;
    private final Set<String> seen = new HashSet<>();

    Logger(LogFunction output, boolean debug) {
        this(output, debug, "i18next:");
    }

    private Logger(LogFunction output, boolean debug, String prefix) {
        this.output = output;
        this.debug = debug;
        this.prefix = prefix;
    }

    Logger create(String name) {
        return new Logger(output, debug, prefix + ":" + name + ":");
    }

    /** Whether debug output is on. */
    public boolean isDebug() {
        return debug;
    }

    void log(Object... args) {
        forward("info", args, true);
    }

    void warn(Object... args) {
        forward("warning", args, true);
    }

    void error(Object... args) {
        forward("error", args, false);
    }

    void once(String key, String level, Object... args) {
        if (!debug || seen.contains(key) || seen.size() >= 1000) {
            return;
        }
        seen.add(key);
        if (level.equals("warn")) {
            warn(args);
        } else {
            log(args);
        }
    }

    private void forward(String level, Object[] args, boolean debugOnly) {
        if (debugOnly && !debug) {
            return;
        }
        StringBuilder b = new StringBuilder(prefix);
        for (Object a : args) {
            b.append(' ');
            if (a instanceof String) {
                b.append(((String) a).replaceAll("[\\x00-\\x1f\\x7f]", " "));
            } else {
                b.append(Json.stringify(a));
            }
        }
        if (output != null) {
            output.log(level, b.toString());
        } else {
            System.err.println(b);
        }
    }
}
