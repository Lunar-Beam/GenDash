package one.gendash;

import one.gendash.DashboardLayout.Focus;
import one.gendash.DashboardLayout.Tile;

import static one.gendash.GenDashSettingsTest.require;

final class DashboardLayoutTest {
    public static void main(String[] args) {
        DashboardLayout layout = DashboardLayout.restore(null);
        require(layout.tile(0) == Tile.OIL && layout.save().startsWith("v2,OIL,COOLANT,GEARBOX,PEAK_RPM,ACCELERATOR,BRAKE,STEERING,"), "standard tile order");
        String earlier = "v2,OIL,COOLANT,PEAK_RPM,STEERING,ACCELERATOR,BRAKE,POWER,TORQUE,FORCE,BOOST";
        require(DashboardLayout.restore(earlier).save().equals(earlier), "a saved layout does not move when the standard one changes");
        String prior = "v1,TORQUE,COOLANT,CHARGE,EMPTY,ACCELERATOR,BRAKE,POWER,OIL,FORCE,TIMER";
        DashboardLayout upgraded = DashboardLayout.restore(prior);
        require("Peak RPM".equals(upgraded.tile(2).label) && upgraded.save().startsWith("v2,TORQUE,")
                && upgraded.tile(3) == Tile.EMPTY && upgraded.focus(true) == Focus.TIMER,
                "upgrade replaces only the prior default charge slot, preserving other choices");
        require(DashboardLayout.restore(prior.replace("CHARGE,EMPTY", "EMPTY,CHARGE")).tile(3) == Tile.CHARGE,
                "do not change a manually moved 12V tile");
        require(DashboardLayout.restore(prior.replace("CHARGE,EMPTY", "CHARGE,CHARGE")).tile(0) == Tile.OIL,
                "reject duplicate legacy charge IDs before applying the migration");
        upgraded.choose(2, Tile.CHARGE);
        require(DashboardLayout.restore(upgraded.save()).tile(2) == Tile.CHARGE,
                "12V remains an explicit choice after the upgrade");
        require(layout.focus(false) == Focus.FORCE && layout.focus(true) == Focus.BOOST, "original focus panels");
        require(DashboardLayout.restore(earlier).tile(6) == Tile.EMPTY && layout.tile(7) == Tile.EMPTY
                && !java.util.Arrays.asList(Tile.shown()).contains(Tile.POWER) && Tile.shown().length == Tile.values().length - 2,
                "power and torque stay off screen but keep their saved places");
        layout.choose(0, Tile.TORQUE);
        require(layout.save().startsWith("v2,TORQUE,") && layout.tile(7) == Tile.OIL, "selecting a visible tile swaps positions");
        layout.choose(1, Tile.EMPTY);
        layout.choose(2, Tile.EMPTY);
        require(layout.tile(1) == Tile.EMPTY && layout.tile(2) == Tile.EMPTY, "more than one slot can be intentionally empty");
        layout.choose(2, Tile.BOOST);
        require(layout.tile(2) == Tile.BOOST, "slots can surface a different supported reading");
        layout.chooseFocus(true, Focus.FORCE);
        require(layout.focus(true) == Focus.FORCE && layout.focus(false) == Focus.BOOST, "focus panels can be swapped");
        layout.chooseFocus(false, Focus.WARMUP);
        String saved = layout.save();
        require(DashboardLayout.restore(saved).save().equals(saved), "choices survive process restart");
        String defaults = DashboardLayout.restore(null).save();
        require(DashboardLayout.restore(saved.replace("TORQUE", "UNSUPPORTED")).save().equals(defaults), "unknown saved IDs fall back safely");
        require(DashboardLayout.restore(saved.replace("OIL", "TORQUE")).save().equals(defaults), "corrupted duplicates do not drop readings");
        require(DashboardLayout.restore("v1").save().equals(defaults), "truncated prefs restore the standard dash");
        layout.reset();
        require(layout.save().equals(defaults), "reset restores only the layout");
        removedTileKeepsTheRest(defaults);
        System.out.println("GenDash selectable dashboard tiles, swaps, persistence, defaults and removed tile checks passed.");
    }

    private static void removedTileKeepsTheRest(String defaults) {
        DashboardLayout layout = DashboardLayout.restore(defaults.replace(Tile.COOLANT.name(), "OCTANE_LEARNING"));
        require(layout.tile(1) == Tile.EMPTY && layout.tile(0) == Tile.OIL && layout.tile(2) == Tile.GEARBOX,
                "a removed tile leaves its place empty and the other tiles where they were");
    }
}
