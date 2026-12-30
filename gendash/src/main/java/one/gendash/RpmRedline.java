// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
/** A visual marker on the fixed gauge scale. Not a measured ECU rev limiter or shift trigger. */
final class RpmRedline {
    static final String PREF = "rpm.redline.display.v1";
    static final int MIN_RPM = 5000;
    static final int MAX_RPM = 7800;
    static final int STEP_RPM = 100;
    static final int DEFAULT_RPM = 6000;
    static final int STEPS = (MAX_RPM - MIN_RPM) / STEP_RPM;

    static int restore(int rpm) {
        return rpm >= MIN_RPM && rpm <= MAX_RPM && rpm % STEP_RPM == 0 ? rpm : DEFAULT_RPM;
    }
    static int index(int rpm) { return (restore(rpm) - MIN_RPM) / STEP_RPM; }
    static int atIndex(int index) { return MIN_RPM + Math.max(0, Math.min(STEPS, index)) * STEP_RPM; }
    static float fraction(int rpm) { return restore(rpm) / PerformanceTelemetry.RPM_SCALE; }
    /** Where a reading sits on the gauge, or -1 when there is none. Zero is a reading. */
    static float progress(float rpm) {
        if (rpm < 0 || Float.isNaN(rpm) || Float.isInfinite(rpm)) return -1;
        return Math.min(1, rpm / PerformanceTelemetry.RPM_SCALE);
    }
    private RpmRedline() { }
}
