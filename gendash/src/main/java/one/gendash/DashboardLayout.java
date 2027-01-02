// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import java.util.ArrayList;
import java.util.EnumSet;
import one.gendash.PerformanceTelemetry.Metric;

/** Layout preferences, independent of the underlying telemetry and display units. */
final class DashboardLayout {
    enum Tile {
        OIL(Metric.OIL_TEMP, "Engine oil"), COOLANT(Metric.COOLANT_TEMP, "Coolant"),
        CHARGE(Metric.BATTERY_CHARGE, "12V charge"), STEERING(Metric.STEERING_ANGLE, "Steering angle"),
        ACCELERATOR(Metric.PEDAL_INPUT, "Accelerator"), BRAKE(Metric.BRAKE_INPUT, "Brake"),
        POWER(Metric.POWER, "Power est."), TORQUE(Metric.TORQUE, "Torque est."),
        BOOST(Metric.BOOST, "Turbo boost"), LONG_G(Metric.G_LONGITUDINAL, "Long. G"),
        LAT_G(Metric.G_LATERAL, "Lateral G"), PEAK_RPM(Metric.RPM, "Peak RPM"),
        GEARBOX(Metric.GEARBOX_TEMP, "Gearbox oil"), EMPTY(null, "Empty");

        final Metric metric;
        final String label;
        Tile(Metric metric, String label) { this.metric = metric; this.label = label; }

        private boolean onScreen() { return metric == null || metric.onScreen(); }

        static Tile[] shown() {
            ArrayList<Tile> shown = new ArrayList<>();
            for (Tile tile : values()) if (tile.onScreen()) shown.add(tile);
            return shown.toArray(new Tile[0]);
        }
    }

    enum Focus {
        BOOST("Turbo boost"), FORCE("G-force"), WARMUP("Oil + coolant"), TIMER("Acceleration timer"), LOGS("Drive logs"),
        RUNS("Run history"), SIGNALS("Signal check");
        final String label;
        Focus(String label) { this.label = label; }
    }

    private static final int OLD_CHARGE_SLOT = 2;
    private static final Tile[] STANDARD = {Tile.OIL, Tile.COOLANT, Tile.GEARBOX, Tile.PEAK_RPM,
            Tile.ACCELERATOR, Tile.BRAKE, Tile.STEERING, Tile.TORQUE};
    static final int SLOTS = STANDARD.length;
    private final Tile[] tiles = STANDARD.clone();
    private Focus centre = Focus.FORCE;
    private Focus featured = Focus.BOOST;

    static DashboardLayout restore(String saved) {
        DashboardLayout result = new DashboardLayout();
        if (saved == null) return result;
        String[] parts = saved.split(",", -1);
        boolean legacy = "v1".equals(parts[0]);
        if (parts.length != SLOTS + 3 || (!legacy && !"v2".equals(parts[0]))) return result;
        try {
            EnumSet<Tile> used = EnumSet.noneOf(Tile.class);
            for (int i = 0; i < SLOTS; i++) {
                // A tile that GenDash no longer has. Keep the rest of the layout.
                Tile item = "OCTANE_LEARNING".equals(parts[i + 1]) ? Tile.EMPTY : Tile.valueOf(parts[i + 1]);
                if (legacy && item == Tile.PEAK_RPM) throw new IllegalArgumentException("Unknown legacy tile");
                if (item != Tile.EMPTY && !used.add(item)) throw new IllegalArgumentException("Duplicate tile");
                result.tiles[i] = legacy && i == OLD_CHARGE_SLOT && item == Tile.CHARGE ? Tile.PEAK_RPM : item;
            }
            result.centre = Focus.valueOf(parts[SLOTS + 1]);
            result.featured = Focus.valueOf(parts[SLOTS + 2]);
            if (result.centre == result.featured) result.reset();
        } catch (IllegalArgumentException invalid) { result.reset(); }
        return result;
    }

    /** A hidden tile reads as empty but stays saved, so it returns to its place when it is shown again. */
    Tile tile(int index) { return tiles[index].onScreen() ? tiles[index] : Tile.EMPTY; }
    Focus focus(boolean large) { return large ? featured : centre; }

    void choose(int index, Tile choice) {
        Tile previous = tiles[index];
        if (previous == choice) return;
        if (choice != Tile.EMPTY) {
            for (int i = 0; i < SLOTS; i++) if (tiles[i] == choice) { tiles[i] = previous; break; }
        }
        tiles[index] = choice;
    }

    void chooseFocus(boolean large, Focus choice) {
        if (large) {
            if (choice == centre) centre = featured;
            featured = choice;
        } else {
            if (choice == featured) featured = centre;
            centre = choice;
        }
    }

    void reset() {
        System.arraycopy(STANDARD, 0, tiles, 0, SLOTS);
        centre = Focus.FORCE;
        featured = Focus.BOOST;
    }

    String save() {
        StringBuilder text = new StringBuilder("v2");
        for (Tile tile : tiles) text.append(',').append(tile.name());
        return text.append(',').append(centre.name()).append(',').append(featured.name()).toString();
    }
}
