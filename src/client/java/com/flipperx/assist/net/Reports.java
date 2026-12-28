package com.flipperx.assist.net;

import java.util.HashMap;
import java.util.Map;

public final class Reports {
    public static final int MAX_IN_FLIGHT = 16;
    private static final int CONTEXTS_KEPT = 2 * MAX_IN_FLIGHT;
    private boolean numbered;
    private boolean waiting;
    private long sent;
    private long answered;
    private long waitingSince;
    private final Map<Long, Integer> contexts = new HashMap<>();

    public void reset() {
        numbered = false;
        waiting = false;
        sent = 0;
        answered = 0;
        waitingSince = 0;
        contexts.clear();
    }

    public void numbered(boolean on) {
        numbered = on;
    }

    public boolean numbered() {
        return numbered;
    }

    public boolean waiting() {
        return waiting;
    }

    public void stopWaiting() {
        waiting = false;
    }

    public boolean holds(boolean changed, boolean reshaped) {
        if (!waiting) return false;
        return !changed || !reshaped || !numbered || sent - answered >= MAX_IN_FLIGHT;
    }

    public long next() {
        return sent + 1;
    }

    public long silentMs(long now) {
        return waitingSince == 0 ? 0 : Math.max(0, now - waitingSince);
    }

    public void heard(long seq, long now) {
        if (waitingSince != 0) waitingSince = seq >= 0 && seq < sent ? now : 0;
    }

    public void sent(long seq, int context, long now) {
        waiting = true;
        if (waitingSince == 0) waitingSince = now;
        if (!numbered) return;
        sent = seq;
        contexts.put(seq, context);
        contexts.keySet().removeIf(k -> k < seq - CONTEXTS_KEPT);
    }

    public boolean stale(long seq) {
        return seq >= 0 && seq < sent;
    }

    public void answer(long seq) {
        answered = seq >= 0 ? seq : sent;
        waiting = false;
    }

    public int context(long seq, int fallback) {
        return seq >= 0 ? contexts.getOrDefault(seq, fallback) : fallback;
    }
}
