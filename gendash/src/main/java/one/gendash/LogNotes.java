// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
/** Notes the user can add to an advanced log. Never inferred from the car. */
final class LogNotes {
    enum Phase {
        UNMARKED("unmarked", "Not marked"),
        BEFORE_REFUEL("before_refuel", "Before refuel"),
        AFTER_REFUEL("after_refuel", "After refuel");

        final String id, label;
        Phase(String id, String label) { this.id = id; this.label = label; }
        @Override public String toString() { return label; }
    }

    enum DriveModeNote {
        UNKNOWN("unknown", "Unknown"), COMFORT("comfort", "Comfort"), ECO("eco", "Eco"), SPORT("sport", "Sport"),
        SPORT_PLUS("sport_plus", "Sport+"), CUSTOM("custom", "Custom"), MIXED("mixed", "Mixed or other");

        final String id, label;
        DriveModeNote(String id, String label) { this.id = id; this.label = label; }
        @Override public String toString() { return label; }
    }

    enum CalibrationNote {
        UNKNOWN("unknown", "Unknown"), STOCK("stock", "Factory (stock)"), TUNED("tuned", "Tuned");

        final String id, label;
        CalibrationNote(String id, String label) { this.id = id; this.label = label; }
        @Override public String toString() { return label; }
    }

    private LogNotes() {}
}
