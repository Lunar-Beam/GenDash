// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

/** PC build only. A made-up car: every reading is a pure function of the scene and its elapsed time. */
public final class SimCar {
    public enum Scene { PARKED, DRIVE, PULL, LOST, G70 }

    private static final double G_KMH_PER_S = 35.30394;
    private static final double G_PER_COUNT = 0.000127465;
    private static final double AMBIENT_MBAR = (458.98 + 28 * 10.731613) * 1.333;
    private static final int FRICTION = 20, REFERENCE_NM = 400;
    // Speed in km/h at 1,000 rpm. Generic eight-speed figures, not measured from a G70.
    private static final double[] GEARS = {9, 14, 21, 30, 38, 48, 60, 75};
    // Seconds, km/h.
    private static final double[][] ROUTE = {{0, 0}, {4, 0}, {14, 50}, {24, 50}, {30, 80}, {40, 80}, {48, 30}, {54, 30}, {60, 0}, {64, 0}};

    // Units match what the app shows: km/h, rpm, psi, °C, degrees, g. Load is 0 to 1.
    public final double speed, rpm, boost, load, oil, coolant, gearbox, steering, lateral, longitudinal;
    public final boolean park, handbrake, signal, performance, manual;
    public final int mode, gear; // The engaged forward gear, from 1.

    private SimCar(Scene scene, double t) {
        signal = scene != Scene.LOST || t % 25 < 12;
        performance = scene != Scene.G70; // A real G70 sent temperatures but no other engine packets.
        park = handbrake = scene == Scene.PARKED;
        manual = scene == Scene.G70 && t % 40 > 20; // Half the time with the paddles.
        mode = scene == Scene.G70 && t < 10 ? -1 : scene == Scene.PULL || scene == Scene.G70 ? 1 : 0; // Not announced yet, Sport, Normal.
        speed = speed(scene, t);
        double accel = (speed(scene, t + 0.05) - speed(scene, Math.max(0, t - 0.05))) / (t < 0.05 ? t + 0.05 : 0.1);
        longitudinal = accel / G_KMH_PER_S;
        boolean pulling = scene == Scene.PULL && accel > 0.1;
        double shiftAt = pulling ? 6300 : 2400;
        int gear = 0;
        while (gear < GEARS.length - 1 && speed / GEARS[gear] * 1000 > shiftAt) gear++;
        this.gear = gear + 1;
        rpm = Math.max(750 + 15 * Math.sin(t * 2), speed / GEARS[gear] * 1000);
        load = pulling ? 1 : speed < 0.1 ? 0 : clamp(0.12 + longitudinal * 2.5, 0, 1);
        boost = 15 * clamp((load - 0.3) / 0.7, 0, 1) * clamp((rpm - 1200) / 1800, 0, 1);
        double warm = 1 - Math.exp(-t / 60);
        oil = 35 + 60 * warm;
        coolant = 45 + 45 * warm;
        gearbox = 30 + 55 * warm;
        lateral = scene == Scene.PARKED || scene == Scene.PULL ? 0 : 0.35 * Math.sin(t / 3) * clamp((speed - 15) / 25, 0, 1);
        double metresPerSecond = speed / 3.6;
        steering = lateral == 0 ? 0
                : clamp(Math.toDegrees(lateral * 9.80665 * 2.8 / (metresPerSecond * metresPerSecond)) * 15, -120, 120);
    }

    public static SimCar at(Scene scene, double seconds) { return new SimCar(scene, seconds); }

    private static double speed(Scene scene, double t) {
        if (scene == Scene.PARKED) return 0;
        if (scene == Scene.PULL) {
            t %= 45;
            if (t < 3) return 0;
            if (t < 27) return 240 * (1 - Math.exp(-(t - 3) / 9));
            return Math.max(0, 240 * (1 - Math.exp(-24 / 9.0)) - 25 * (t - 27));
        }
        t %= ROUTE[ROUTE.length - 1][0];
        int i = 1;
        while (t > ROUTE[i][0]) i++;
        double[] from = ROUTE[i - 1], to = ROUTE[i];
        double part = (t - from[0]) / (to[0] - from[0]);
        return from[1] + (to[1] - from[1]) * (1 - Math.cos(Math.PI * part)) / 2;
    }

    public int selector() { return park || !performance ? 0 : 5; } // Raw 0 needs the separate Park signal. A real G70 always sends 0.
    public int lever() { return park ? 0 : manual ? 12 : 5; }
    public int pedal() { return (int) Math.round(load * 200); }
    public int brake() { return longitudinal < -0.05 ? (int) Math.round(-longitudinal * 100) : 0; }

    /** The inverse of PerformanceTelemetry.enginePower and EngineOutput.acceptPower. */
    public byte[] powerPacket() {
        int engine = (int) Math.round(rpm * 4);
        int pressure = (int) Math.round((boost * 68.94757 + AMBIENT_MBAR) / 1.322);
        int torque = FRICTION + (int) Math.round(load * 220 * clamp(rpm / 2000, 0, 1) * clamp((8500 - rpm) / 3000, 0, 1));
        int reference = REFERENCE_NM / 10;
        return new byte[] {(byte) torque, (byte) (engine >> 8), (byte) engine, 0, (byte) (28 << 2 | 3),
                (byte) (pressure >> 4), (byte) ((pressure & 15) << 4 | reference >> 2), (byte) ((reference & 3) << 6)};
    }

    /** The inverse of GForceSignal.decode. Byte 3 also carries engine friction. */
    public byte[] chassisPacket() {
        int lat = 0x8000 + (int) Math.round(lateral / G_PER_COUNT), lon = 0x8000 - (int) Math.round(longitudinal / G_PER_COUNT);
        return new byte[] {(byte) (lat >> 8), (byte) lat, 0, FRICTION, (byte) (lon >> 8), (byte) lon, 0, 0};
    }

    /** The inverse of CarValues: one bundle as a 2022+ G70's radio passes it on. */
    public byte[] carMessages() {
        byte[] bundle = new byte[264];
        byte[] header = {(byte) 0xff, 0x0b, (byte) 0x8e, 1, (byte) 0x8b, (byte) 0xc7, 1, 0, (byte) 0xc7, 6, 0};
        System.arraycopy(header, 0, bundle, 0, header.length);
        int pressure = (int) Math.round((boost * 68.94757 + AMBIENT_MBAR) / 1.322);
        long[][] messages = {
                {0x20, Math.round(rpm * 4) << 16}, {0x22, 28 << 3}, {0x26, (long) pressure << 20},
                {0x30, Math.round((lateral * 9.80665 + 10.23) * 100) | Math.round((longitudinal * 9.80665 + 10.23) * 100) << 13},
                {0x5e, (long) lever() << 8 | Math.round(gearbox + 40) << 32}, {0x5f, (park ? 0L : gear) << 8}};
        int at = header.length;
        for (long[] message : messages) {
            bundle[at++] = (byte) message[0];
            bundle[at++] = 8;
            for (int i = 0; i < 8; i++) bundle[at++] = (byte) (message[1] >> i * 8);
        }
        for (int i = 0; i < 263; i++) bundle[263] ^= bundle[i];
        return bundle;
    }

    /** The inverse of PerformanceTelemetry.engineTemperatures. */
    public byte[] temperaturePacket() {
        return new byte[] {(byte) Math.round((oil + 40) / 0.75), (byte) Math.round((coolant + 48) / 0.75)};
    }

    private static double clamp(double value, double low, double high) { return Math.max(low, Math.min(high, value)); }
}
