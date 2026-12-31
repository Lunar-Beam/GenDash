// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;

import static one.gendash.GenDashSettingsTest.require;

final class GForceEstimateTest {
    public static void main(String[] args) {
        for (int step : new int[] {64, 125}) {
            // 0.4 g for 4 seconds, then 0.8 g of braking, with speed only in whole km/h.
            GForceEstimate force = new GForceEstimate();
            for (int t = 0; t <= 5500; t += step) {
                double kmh = t < 4000 ? .4 * 35.30394 * t / 1000 : .4 * 35.30394 * 4 - .8 * 35.30394 * (t - 4000) / 1000;
                float g = force.add(1000 + t, Math.round(kmh), 0).get(Metric.G_LONGITUDINAL);
                if (t < 300) require(Float.isNaN(g), "too little history must stay blank");
                if (t > 1100 && t < 4000) near(g, .4, .06, "acceleration");
                if (t > 5100) near(g, -.8, .06, "braking");
            }
            require(Float.isNaN(force.add(9000, 50, 0).get(Metric.G_LONGITUDINAL)), "a gap must start over");
            Frame lost = force.add(9100, Float.NaN, 0);
            require(!lost.hasReadings(), "no speed, no estimate");
        }
        GForceEstimate corner = new GForceEstimate();
        near(corner.add(0, 0, 400).get(Metric.G_LATERAL), 0, .001, "turning the wheel while stopped");
        float slow = corner.add(100, 50, 45).get(Metric.G_LATERAL);
        require(slow > .3 && slow < .45, "a 45 degree wheel angle at 50 km/h, was " + slow);
        near(corner.add(200, 50, -45).get(Metric.G_LATERAL), -slow, .011, "the other way");
        require(Float.isNaN(corner.add(300, 50, Float.NaN).get(Metric.G_LATERAL)), "no steering, no lateral");

        require(PerformanceTelemetry.selectorCode(0, 0, 5) == 5, "a gas G70 getter is always zero, use the announcement");
        require(PerformanceTelemetry.selectorCode(0, 1, 5) == 0, "a confirmed Park wins over an old announcement");
        require(PerformanceTelemetry.selectorCode(6, Float.NaN, 5) == 6, "a working getter wins");
        require(PerformanceTelemetry.selectorCode(0, 0, 0) == 0, "an announced zero is not a position");
        System.out.println("PASS: G-force estimate and announced gear checks");
    }

    private static void near(double actual, double expected, double limit, String what) {
        require(Math.abs(actual - expected) <= limit, what + ": " + actual + " not " + expected);
    }
}
