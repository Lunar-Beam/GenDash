// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
/** The drive mode the car last reported in one foreground session. It announces changes only, so silence is not a change. */
final class DriveModeLink {
    // No longer used, but radio backups made by older versions contain them.
    static final String BADGE = "driveModeBadge", AUTO = "driveModeTheme";

    enum Mode {
        // Codes from the G70 radio's own list. Its cluster calls code 0 Comfort.
        NORMAL(0, "Comfort"), SPORT(1, "Sport"), ECO(2, "Eco"), SPORT_PLUS(3, "Sport+"), CUSTOM(4, "Custom"),
        SMART(5, "Smart"), SNOW(7, "Snow");

        final int code;
        final String title;
        Mode(int code, String title) { this.code = code; this.title = title; }

        static Mode decode(int raw) {
            for (Mode mode : values()) if (mode.code == raw) return mode;
            return null;
        }

        static Mode restore(String name) {
            for (Mode mode : values()) if (mode.name().equals(name)) return mode;
            return null;
        }
    }

    private final long enabledNs;
    private long newestNs, receiptNs = -1;
    private Mode mode;

    DriveModeLink(long enabledNs) { this.enabledNs = newestNs = enabledNs; }

    // A radio can be registering before it has a profile. Give it one more chance with a live engine feed.
    private enum Retry { AVAILABLE, QUEUED, DISPATCHED }
    private Retry retry = Retry.AVAILABLE;
    synchronized boolean reserveRetry(long now, long rpmNs) {
        if (retry != Retry.AVAILABLE || rpmNs < enabledNs || now - enabledNs / 1_000_000L < 500 || !needsRead()) return false;
        retry = Retry.QUEUED;
        return true;
    }

    // A queued task prevents duplicate posts. Only starting a reader spends the retry.
    synchronized void finishRetry(boolean dispatched) {
        if (retry == Retry.QUEUED) retry = dispatched ? Retry.DISPATCHED : Retry.AVAILABLE;
    }

    synchronized boolean needsRead() { return receiptNs < enabledNs; }

    // A startup read is display-only. Never advance the ordering fence for real callbacks:
    // an event received just before the read can still be waiting on the session lock.
    synchronized void snapshot(int raw, long startedNs, long now) {
        long started = startedNs / 1_000_000L;
        if (startedNs < enabledNs || receiptNs >= enabledNs || now < started || now - started >= 500) return;
        Mode next = Mode.decode(raw);
        if (next == null) return;
        mode = next;
        receiptNs = startedNs;
    }

    synchronized void report(int raw, long ns) {
        if (ns < 0 || ns <= newestNs) return;
        newestNs = ns;
        // A placeholder orders callbacks but is not a mode change.
        Mode next = Mode.decode(raw);
        if (next == null) return;
        receiptNs = ns;
        mode = next;
    }

    synchronized Mode current() { return mode; }
}
