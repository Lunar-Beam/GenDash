// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
/** The factory look. The values were read from the menus of a 2022+ G70. */
enum DashboardTheme {
    DARK("Dark", 0xff000000, 0xff111111, 0xff313131, 0xfffafafa, 0xffc1c1c1, 0xffba544d, 0xff242424);

    static final int NEEDLE = 0xffe49f81;
    static final int NEEDLE_GLOW = 0xffc66f64;
    static final int CHROME = 0xffc1c1c1;
    static final int RED = 0xffd9222a;
    static final int RED_FILL = 0xffff4b40;
    static final int LIST_LINE = 0x33888888;

    // Setups saved before Dark became the only theme still name these.
    private static final String RETIRED = "GENESIS|CARBON|ORIGINAL|ARCTIC|PURE|ICE|N_MODE_INSPIRED|N_SLATE";

    final String title;
    final int background, panel, border, text, dim, accent, track;

    DashboardTheme(String title, int background, int panel, int border, int text, int dim, int accent, int track) {
        this.title = title;
        this.background = background;
        this.panel = panel;
        this.border = border;
        this.text = text;
        this.dim = dim;
        this.accent = accent;
        this.track = track;
    }

    /** Renames a retired theme in a saved theme id or custom look. Everything else passes through unchanged. */
    static String current(String saved) {
        return saved == null ? null : saved.replaceFirst("^(v1:|)(?:" + RETIRED + ")(?=:|$)", "$1" + DARK.name());
    }

    static DashboardTheme restore(String id) {
        for (DashboardTheme value : values()) if (value.name().equals(id)) return value;
        return DARK;
    }
}
