package one.gendash;

import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

final class GenDashSettingsTest {
    public static void main(String[] args) {
        DashboardUnits units = new DashboardUnits();
        require(units.get(Metric.SPEED) == Unit.MPH && units.get(Metric.BOOST) == Unit.PSI
                && units.get(Metric.POWER) == Unit.HP && units.get(Metric.TORQUE) == Unit.LB_FT
                && units.get(Metric.OIL_TEMP) == Unit.FAHRENHEIT && units.get(Metric.COOLANT_TEMP) == Unit.FAHRENHEIT, "imperial defaults");
        require(units.get(Metric.OIL_TEMP).displayWithUnit(60).equals("140 °F"), "a Celsius reading is converted, not relabeled");
        require(units.set(Metric.SPEED, "KMH") && units.get(Metric.SPEED) == Unit.KMH, "a saved metric choice still wins");
        require(units.set(Metric.SPEED, "MPH"), "Speed can be set separately");
        require(units.set(Metric.OIL_TEMP, "CELSIUS"), "Oil can be set separately");
        require(units.set(Metric.BOOST, "BAR"), "Boost also supports bar");
        require(units.get(Metric.COOLANT_TEMP) == Unit.FAHRENHEIT, "Changing oil does not change coolant");
        require(units.get(Metric.SPEED).displayWithUnit(100).equals("62 mph"), "Conversion keeps canonical data unchanged");
        require(units.get(Metric.BOOST).displayWithUnit(14.503774f).equals("1.00 bar"), "Gauge pressure conversion");
        require(!units.set(Metric.BRAKE_INPUT, "BAR"), "Uncalibrated input cannot masquerade as physical pressure");
        require(!units.set(Metric.SPEED, "not-a-unit") && units.get(Metric.SPEED) == Unit.MPH,
                "An invalid preference leaves the selected unit unchanged");
        require(DashboardUnits.options(Metric.BATTERY_CHARGE).length == 2, "Charge supports percent or fraction");
        require(DashboardUnits.options(Metric.GEAR_SELECTOR).length == 1, "Gear position is categorical");
        themeChoices();
        darkContrast();
        gaugeScale();
        System.out.println("GenDash unit settings and theme checks passed.");
    }

    private static void themeChoices() {
        require(DashboardTheme.values().length == 1 && DashboardTheme.DARK.title.equals("Dark"), "Dark is the only theme");
        for (String id : new String[]{null, "", "invalid", "DARK", "GENESIS", "CARBON"})
            require(DashboardTheme.restore(id) == DashboardTheme.DARK, "any saved theme opens as Dark: " + id);
        for (String old : new String[]{"GENESIS", "CARBON", "ORIGINAL", "ARCTIC", "PURE", "ICE", "N_MODE_INSPIRED", "N_SLATE"}) {
            require("DARK".equals(DashboardTheme.current(old)), "rename the retired theme " + old);
            require("v1:DARK:-:00FFAA:-".equals(DashboardTheme.current("v1:" + old + ":-:00FFAA:-")), "keep the colors of a look based on " + old);
        }
        for (String other : new String[]{"", "DARK", "BAD_THEME", "PURE_", "v2:PURE:-:-:-", "My PURE setup"})
            require(other.equals(DashboardTheme.current(other)), "leave everything else alone: " + other);
        require(DashboardTheme.current(null) == null, "nothing saved stays nothing");
    }

    private static void darkContrast() {
        DashboardTheme theme = DashboardTheme.DARK;
        // The lightest point of a button face over the brightest spot of the factory background is about #3b3b3b.
        for (int surface : new int[]{theme.background, theme.panel, 0xff3b3b3b}) {
            for (int ink : new int[]{theme.text, theme.dim}) requireContrast(ink, surface, 4.5);
        }
        for (int surface : new int[]{theme.background, theme.panel}) {
            requireContrast(DashboardTheme.NEEDLE, surface, 4.5);
            // The factory's own highlight, used on large text and marks.
            requireContrast(theme.accent, surface, 3);
        }
        require(DashboardTheme.RED != DashboardTheme.NEEDLE, "the redline must not blend into the needle");
    }

    private static void gaugeScale() {
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1})
            require(RpmRedline.progress(invalid) < 0, "Invalid RPM has no pointer");
        require(RpmRedline.progress(0) == 0 && RpmRedline.progress(4000) == .5f
                        && RpmRedline.progress(8000) == 1 && RpmRedline.progress(8500) == 1,
                "Preserve the existing RPM scale and saturate only the drawing");
    }

    private static void requireContrast(int foreground, int background, double minimum) {
        double a = luminance(foreground);
        double b = luminance(background);
        double ratio = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
        require(ratio >= minimum, "Contrast #" + Integer.toHexString(foreground) + " on #"
                + Integer.toHexString(background) + " is " + ratio + "; expected at least " + minimum);
    }

    private static double luminance(int argb) {
        return .2126 * linear(argb >> 16) + .7152 * linear(argb >> 8) + .0722 * linear(argb);
    }

    private static double linear(int channel) {
        double s = (channel & 0xff) / 255.0;
        return s <= .04045 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4);
    }

    static void require(boolean value, String description) {
        if (!value) throw new AssertionError(description);
    }
}
