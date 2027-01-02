// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;

/**
 * Boost, G-force, gear and gearbox oil temperature from the car's own messages, checked against a recording from a 2022+ G70.
 * Other cars number their messages differently. See docs/car-messages.md.
 */
final class CarValues {
    private static final Metric[] METRICS = {Metric.BOOST, Metric.G_LATERAL, Metric.G_LONGITUDINAL, Metric.GEARBOX_TEMP};
    private static final int ENGINE = 0x20, AIR = 0x22, TURBO = 0x26, STABILITY = 0x30, LEVER = 0x5e, GEARBOX = 0x5f;
    private static final int BUNDLE = 264, HEADER = 11, MESSAGE = 8;
    private static final int DRIVE = 5, MANUAL = 12;
    private static final long MAX_AGE_MS = 1000;
    private static final double G = 9.80665;

    private final byte[] pending = new byte[BUNDLE];
    private int filled;
    private final byte[][] latest = new byte[GEARBOX + 1][MESSAGE];
    private final long[] seenAt = new long[GEARBOX + 1];

    /** Bundles can arrive split or joined. */
    synchronized void accept(byte[] data, int length, long now) {
        for (int i = 0; i < length; i++) {
            pending[filled++] = data[i];
            if (filled < BUNDLE) continue;
            if (valid()) {
                read(now);
                filled = 0;
                continue;
            }
            // Out of step. Carry on from the next possible start.
            int next = 1;
            while (next < BUNDLE && pending[next] != (byte) 0xff) next++;
            filled = BUNDLE - next;
            System.arraycopy(pending, next, pending, 0, filled);
        }
    }

    private boolean valid() {
        if (pending[0] != (byte) 0xff || pending[6] != 1 || pending[7] != 0 || pending[8] != (byte) 0xc7) return false;
        int check = 0;
        for (byte b : pending) check ^= b;
        return check == 0;
    }

    private void read(long now) {
        int count = pending[9] & 255 | (pending[10] & 255) << 8;
        for (int at = HEADER; count > 0 && at + 2 < BUNDLE; count--) {
            int index = pending[at] & 255, size = pending[at + 1] & 255;
            at += 2;
            if (at + size >= BUNDLE) return;
            if (index <= GEARBOX && size == MESSAGE) {
                System.arraycopy(pending, at, latest[index], 0, size);
                seenAt[index] = now;
            }
            at += size;
        }
    }

    synchronized Frame readings(long now) {
        float boost = Float.NaN, lateral = Float.NaN, longitudinal = Float.NaN, gearbox = Float.NaN;
        if (fresh(TURBO, now) && fresh(AIR, now) && fresh(ENGINE, now)) {
            boost = PerformanceTelemetry.boostPsi(bits(TURBO, 20, 12), bits(AIR, 3, 5), bits(ENGINE, 16, 16) * 0.25f);
        }
        if (fresh(STABILITY, now)) {
            if (bits(STABILITY, 11, 2) == 0) lateral = force(bits(STABILITY, 0, 11));
            if (bits(STABILITY, 24, 2) == 0) longitudinal = force(bits(STABILITY, 13, 11));
        }
        if (fresh(LEVER, now)) {
            int code = bits(LEVER, 32, 8);
            if (code != 0xff) gearbox = code - 40;
        }
        return Frame.fromValues(METRICS, new float[] {boost, lateral, longitudinal, gearbox});
    }

    /** The lever as the gearbox sees it: 0 P, 5 D, 6 N, 7 R. -1 without a current reading. */
    synchronized int lever(long now) {
        int lever = fresh(LEVER, now) ? bits(LEVER, 8, 4) : -1;
        return lever == MANUAL ? DRIVE : lever;
    }

    /** Whether the driver is shifting with the paddles. The lever is still in D. */
    synchronized boolean manual(long now) { return fresh(LEVER, now) && bits(LEVER, 8, 4) == MANUAL; }

    /** The engaged forward gear, or 0 when there is none. */
    synchronized int gear(long now) {
        int gear = fresh(GEARBOX, now) ? bits(GEARBOX, 8, 4) : 0;
        return gear <= 8 ? gear : 0; // Reverse is 14.
    }

    private boolean fresh(int index, long now) { return seenAt[index] > 0 && now - seenAt[index] < MAX_AGE_MS; }

    private static float force(int code) { return code == 0x7ff ? Float.NaN : (float) ((code * 0.01 - 10.23) / G); }

    private int bits(int index, int first, int count) {
        long all = 0;
        for (int i = MESSAGE - 1; i >= 0; i--) all = all << 8 | latest[index][i] & 255;
        return (int) (all >>> first & (1L << count) - 1);
    }
}
