package io.github.abdulmoueed6alvi.i18next;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** on / off / once / emit, like i18next's EventEmitter. */
public class EventEmitter {
    private final Map<String, List<Listener>> observers = new HashMap<>();

    /** Calls listener for each space-separated event. */
    public EventEmitter on(String events, Listener listener) {
        for (String ev : events.split(" ")) {
            if (!ev.isEmpty()) {
                observers.computeIfAbsent(ev, k -> new ArrayList<>()).add(listener);
            }
        }
        return this;
    }

    /** Removes all listeners of an event (listener null) or one listener. */
    public void off(String event, Listener listener) {
        if (listener == null) {
            observers.remove(event);
            return;
        }
        List<Listener> list = observers.get(event);
        if (list != null) {
            list.removeIf(l -> l == listener || (l instanceof Once && ((Once) l).listener == listener));
        }
    }

    /** Calls listener the first time the event happens. */
    public EventEmitter once(String event, Listener listener) {
        return on(event, new Once(event, listener));
    }

    /** Calls the listeners of an event, then the "*" listeners with the event name first. */
    public void emit(String event, Object... args) {
        List<Listener> list = observers.get(event);
        if (list != null) {
            for (Listener l : new ArrayList<>(list)) {
                l.handle(args);
            }
        }
        List<Listener> all = observers.get("*");
        if (all != null) {
            Object[] withName = new Object[args.length + 1];
            withName[0] = event;
            System.arraycopy(args, 0, withName, 1, args.length);
            for (Listener l : new ArrayList<>(all)) {
                l.handle(withName);
            }
        }
    }

    private final class Once implements Listener {
        final String event;
        final Listener listener;

        Once(String event, Listener listener) {
            this.event = event;
            this.listener = listener;
        }

        @Override
        public void handle(Object... args) {
            off(event, this);
            listener.handle(args);
        }
    }
}
