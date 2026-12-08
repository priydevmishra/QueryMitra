package com.querymitra.demo;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Counts questions in demo mode. Every visitor gets a few questions per 24 hours, counted
 * both per IP address and per browser (a random id the browser keeps), and all visitors
 * together get a daily total.
 *
 * <p>The counts live in memory, so they start again when the app restarts. That is fine for
 * a demo: the daily total still caps what one day can cost.
 */
@Component
public class DemoLimiter {

    static final Duration WINDOW = Duration.ofHours(24);
    /** Forget finished windows once we track this many visitors, so memory stays small. */
    private static final int CLEANUP_SIZE = 10_000;

    /** A visitor's (or everyone's) count since {@code start}. */
    private record Window(Instant start, int count) {
    }

    /** The answer to "may this visitor ask?", with how many questions they have left after it. */
    public record Decision(boolean allowed, int remaining, String message) {
    }

    private final DemoSettings settings;
    private final Clock clock;
    private final Map<String, Window> windows = new HashMap<>();
    private Window everyone;

    @Autowired
    public DemoLimiter(DemoSettings settings) {
        this(settings, Clock.systemUTC());
    }

    DemoLimiter(DemoSettings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    /** Uses up one question if the visitor (and everyone together) still has some left. */
    public synchronized Decision tryAsk(String ip, String device) {
        Instant now = clock.instant();
        cleanUp(now);
        int limit = settings.questionsPerClient();

        if (used("everyone", now) >= settings.questionsPerDay()) {
            return new Decision(false, remaining(ip, device, now),
                    "The public demo has used all of today's questions. Please try again tomorrow, or run QueryMitra on your own computer.");
        }
        if (used(ipKey(ip), now) >= limit || used(deviceKey(device), now) >= limit) {
            return new Decision(false, 0,
                    "You have used your " + limit + " demo questions for today. Run QueryMitra on your own computer to ask as many as you like.");
        }

        add("everyone", now);
        add(ipKey(ip), now);
        if (device != null) {
            add(deviceKey(device), now);
        }
        return new Decision(true, remaining(ip, device, now), null);
    }

    /** How many questions this visitor has left, without using one. */
    public synchronized int remaining(String ip, String device) {
        return remaining(ip, device, clock.instant());
    }

    private int remaining(String ip, String device, Instant now) {
        int used = Math.max(used(ipKey(ip), now), used(deviceKey(device), now));
        return Math.max(0, settings.questionsPerClient() - used);
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }

    private static String deviceKey(String device) {
        return device == null ? null : "device:" + device;
    }

    private int used(String key, Instant now) {
        if (key == null) {
            return 0;
        }
        Window w = key.equals("everyone") ? everyone : windows.get(key);
        return w == null || expired(w, now) ? 0 : w.count();
    }

    private void add(String key, Instant now) {
        Window w = key.equals("everyone") ? everyone : windows.get(key);
        Window next = w == null || expired(w, now) ? new Window(now, 1) : new Window(w.start(), w.count() + 1);
        if (key.equals("everyone")) {
            everyone = next;
        } else {
            windows.put(key, next);
        }
    }

    private static boolean expired(Window w, Instant now) {
        return !now.isBefore(w.start().plus(WINDOW));
    }

    private void cleanUp(Instant now) {
        if (windows.size() >= CLEANUP_SIZE) {
            windows.values().removeIf(w -> expired(w, now));
        }
    }
}
