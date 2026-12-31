// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;

/** Both G axes worked out from speed and steering, for cars that send no G-force. Same signs as GForceSignal. */
final class GForceEstimate {
    private static final Metric[] AXES = {Metric.G_LATERAL, Metric.G_LONGITUDINAL};
    private static final double G = 9.80665;
    private static final double WHEELBASE_M = 2.835, STEERING_RATIO = 12.9; // G70 figures.
    // shortcut: a typical road car value in radians per g, tune it once a drive has been recorded.
    private static final double UNDERSTEER = 0.035;
    // Speed arrives in coarse steps, so take the slope across a second instead of between two readings.
    private static final int WINDOW_MS = 1000, MIN_SPAN_MS = 300, MAX_GAP_MS = 500;

    private final long[] times = new long[32];
    private final double[] speeds = new double[32];
    private int count;

    Frame add(long now, float kmh, float steeringDegrees) {
        if (!PerformanceTelemetry.isSpeedSample(kmh)) {
            count = 0;
            return PerformanceTelemetry.vehicleUnavailable();
        }
        if (count > 0 && (now <= times[count - 1] || now - times[count - 1] > MAX_GAP_MS)) count = 0;
        int old = 0;
        while (old < count && now - times[old] > WINDOW_MS) old++;
        if (count - old == times.length) old++;
        count -= old;
        System.arraycopy(times, old, times, 0, count);
        System.arraycopy(speeds, old, speeds, 0, count);
        double speed = kmh / 3.6;
        times[count] = now;
        speeds[count++] = speed;
        return Frame.fromValues(AXES, new float[] {rounded(lateral(speed, steeringDegrees)), rounded(longitudinal())});
    }

    private static float rounded(double g) { return Double.isNaN(g) ? Float.NaN : Math.round(g * 100) / 100f; }

    private static double lateral(double speed, float steeringDegrees) {
        double wheel = Math.toRadians(Math.max(-45, Math.min(45, steeringDegrees / STEERING_RATIO)));
        double squared = speed * speed;
        return squared * Math.tan(wheel) / (WHEELBASE_M + UNDERSTEER * squared / G) / G;
    }

    private double longitudinal() {
        if (times[count - 1] - times[0] < MIN_SPAN_MS) return Double.NaN;
        double meanTime = 0, meanSpeed = 0;
        for (int i = 0; i < count; i++) {
            meanTime += (times[i] - times[0]) / 1000.0 / count;
            meanSpeed += speeds[i] / count;
        }
        double rise = 0, run = 0;
        for (int i = 0; i < count; i++) {
            double t = (times[i] - times[0]) / 1000.0 - meanTime;
            rise += t * (speeds[i] - meanSpeed);
            run += t * t;
        }
        return rise / run / G;
    }
}
