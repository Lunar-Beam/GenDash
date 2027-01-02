// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import one.gendash.DashboardPages.Dashboard;
import one.gendash.GenDashActivity.Page;
import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;
import one.gendash.SettingsTiles.Icon;

/** The settings menus, units, dashboard pages and signal checks. */
final class SettingsPages {
    private final GenDashActivity app;
    private static final String NDASH_AUTHOR = "MDVibeCode7", GENDASH_AUTHOR = "Lunar-Beam";
    static final String PAGES_TITLE = "Dashboard Pages";
    static final String LAYOUT_TITLE = "Gauges & Layout";

    SettingsPages(GenDashActivity app) { this.app = app; }

    enum SettingsGroup {
        INDEX("GenDash Settings", null, null, null),
        CUSTOM("Customization", INDEX, "Choose the pages, colors and units, and save your setups.", "customize"),
        SHIFT("Engine & Shift", INDEX, "Set the redline, shift cues and warm-up.", "drivetrain"),
        LOGS("Logs", INDEX, "Record drives and review saved runs.", "menu_backgrounds_logs"),
        DIAGNOSTICS("Diagnostics", INDEX, "Check the signals GenDash gets from the car.", "system_info"),
        GENERAL("General", INDEX, "App version and credits.", "menu_backgrounds_general"),
        THEMES("Themes & Colors", CUSTOM, "Choose the theme or your own colors.", "menu_backgrounds_theme"),
        MY_DASH("My Dash", CUSTOM, "Arrange a gauge page of your own.", "dashboard"),
        UNITS("Units & Graphs", CUSTOM, "Choose the unit for each reading.", "unit");

        final String title, about, art;
        final SettingsGroup parent;
        SettingsGroup(String title, SettingsGroup parent, String about, String art) {
            this.title = title;
            this.parent = parent;
            this.about = about;
            this.art = art;
        }
    }
    // Keep the category for child-screen returns, not as a saved preference.
    SettingsGroup settingsGroup = SettingsGroup.INDEX;
    SettingsGroup renderedSettingsGroup;
    ScrollView settingsScroll;
    // Optional metadata only. Never queue work behind a slow vendor class loader or block telemetry/file I/O.
    private static final Executor NAME_SCANS = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new SynchronousQueue<Runnable>());
    static final String COLD_OIL_REMINDER = "coldOilReminder";
    boolean radioConflictShown;

    private void showLogSettings(LinearLayout body) {
        app.logPages.recordButton = settingsButton("Start log", v -> app.logPages.toggleLog());
        app.style.below(body, app.logPages.recordButton, 0, -2);
        app.style.below(body, settingsButton("Saved drives  ›", v -> app.logPages.openLogs()), 8, -2);
        app.style.below(body, settingsButton("Run history  ›", v -> app.runPages.browseTimedRuns()), 7, -2);
        app.style.below(body, settingsButton("Advanced Logs  ›", v -> app.move(Page.ADVANCED)), 7, -2);
    }

    void openSettingsGroup(SettingsGroup group) {
        settingsGroup = group;
        app.move(Page.SETTINGS);
    }

    void showSettings(LinearLayout body) {
        switch (settingsGroup) {
            case INDEX: showSettingsIndex(body); break;
            case CUSTOM: showCustomization(body); break;
            case THEMES: app.lookPages.showAppearanceSettings(body); break;
            case MY_DASH: app.myDashPages.showCanvasSettings(body); break;
            case SHIFT: showPerformanceSettings(body); break;
            case UNITS: showUnitsAndGraphs(body); break;
            case DIAGNOSTICS: showDiagnosticsSettings(body); break;
            case LOGS: showLogSettings(body); break;
            case GENERAL: showGeneral(body); break;
        }
    }

    private void groupTile(SettingsTiles grid, SettingsTiles.Icon icon, SettingsGroup target) {
        grid.add(icon, target.title, target.about, () -> openSettingsGroup(target));
    }

    private void groupRow(LinearLayout body, SettingsGroup target, String hint) {
        app.style.below(body, app.style.listRow(target.title, hint, true, v -> openSettingsGroup(target)), 0, -2);
    }

    /** Rows in a factory list touch, and loose text starts where the row text does. */
    void joinRows(LinearLayout body) {
        int edge = app.style.dp(24);
        for (int i = 0; i < body.getChildCount(); i++) {
            View child = body.getChildAt(i);
            if (child instanceof Button) ((LinearLayout.LayoutParams) child.getLayoutParams()).topMargin = 0;
            else if (child instanceof TextView) child.setPadding(edge, 0, edge, app.style.dp(4));
        }
    }

    /** The right side of a factory settings page: a picture of the topic under one line about it. */
    View settingsPicture() {
        android.widget.FrameLayout side = new android.widget.FrameLayout(app);
        if (app.palette.factoryBackground) {
            android.widget.ImageView art = new android.widget.ImageView(app);
            art.setImageDrawable(app.style.factoryArt(settingsGroup.art));
            side.addView(art, new android.widget.FrameLayout.LayoutParams(-1, -1));
        }
        TextView about = app.style.label(settingsGroup.about, 20, app.palette.dim);
        about.setGravity(Gravity.CENTER);
        about.setPadding(app.style.dp(8), app.style.dp(13), app.style.dp(8), 0);
        side.addView(about, new android.widget.FrameLayout.LayoutParams(-1, -2));
        return side;
    }

    private void showSettingsIndex(LinearLayout body) {
        SettingsTiles grid = new SettingsTiles(body, app.style);
        groupTile(grid, Icon.TUNE, SettingsGroup.CUSTOM);
        groupTile(grid, Icon.RPM, SettingsGroup.SHIFT);
        groupTile(grid, Icon.LOGS, SettingsGroup.LOGS);
        groupTile(grid, Icon.SIGNAL, SettingsGroup.DIAGNOSTICS);
        groupTile(grid, Icon.GENERAL, SettingsGroup.GENERAL);
        grid.finish();
        showAssignedSettingsNote(body);
    }

    private void showCustomization(LinearLayout body) {
        groupRow(body, SettingsGroup.THEMES, app.lookPages.customLookActive ? "Custom Look" : app.lookPages.theme.title);
        app.style.below(body, layoutChoice(PAGES_TITLE, null, () -> app.move(Page.PAGES)), 0, -2);
        app.style.below(body, layoutChoice(LAYOUT_TITLE, null, () -> app.move(Page.LAYOUT)), 0, -2);
        groupRow(body, SettingsGroup.MY_DASH, null);
        groupRow(body, SettingsGroup.UNITS, null);
        app.style.below(body, layoutChoice("Garage profiles", null, () -> app.move(Page.GARAGE)), 0, -2);
        app.style.below(body, layoutChoice("Share a Look", null, () -> app.move(Page.LOOK_SHARE)), 0, -2);
        showAssignedSettingsNote(body);
    }

    void showAssignedSettingsNote(LinearLayout body) {
        if (!app.lookPages.usingAssignedSetup) return;
        LinearLayout note = app.style.panel(9);
        app.style.below(note, app.style.title("Assigned Garage profile", 16), 0, -2);
        app.style.below(note, app.style.label("Changes on this tab are temporary.", 14, app.palette.dim), 3, -2);
        app.style.below(body, note, body.getChildCount() == 0 ? 0 : 10, -2);
    }

    // "Name  ›" opens a page. "Name: value" puts the value on its own small line.
    Button settingsButton(String title, View.OnClickListener listener) {
        boolean opens = title.endsWith("›");
        String name = opens ? title.substring(0, title.length() - 1).trim() : title;
        int split = name.indexOf(": ");
        return split < 0 ? app.style.listRow(name, null, opens, listener)
                : app.style.listRow(name.substring(0, split), name.substring(split + 2), opens, listener);
    }

    private void showGeneral(LinearLayout body) {
        // Nothing to show about the backup unless it holds other settings and needs a choice.
        radioConflictShown = app.radioBackup.conflict();
        if (radioConflictShown) {
            app.style.below(body, settingsButton("Radio backup: Use current settings instead  ›", v -> {
                if (!app.foreground || !app.radioBackup.conflict()) return;
                app.showDialog(app.dialogBuilder().setTitle("Replace the radio backup?")
                        .setMessage("Keep the current dashboard settings instead of the older backup. This cannot be undone.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Replace", (window, which) -> {
                            if (app.foreground && app.page == Page.SETTINGS && settingsGroup == SettingsGroup.GENERAL)
                                app.radioBackup.replace();
                        }));
            }), 0, -2);
        }
        section(body, "About & credits", "GenDash " + GenDashActivity.APP_VERSION + " · Build " + installedAppBuild());
        app.style.below(body, credit("GenDash for Genesis by", GENDASH_AUTHOR, "GenDash", GENDASH_AUTHOR + "/GenDash"), 6, -2);
        app.style.below(body, credit("Based on NDash by", "TheStarLordz", NDASH_AUTHOR, NDASH_AUTHOR), 0, -2);
    }

    private void showPerformanceSettings(LinearLayout body) {
        showAssignedSettingsNote(body);
        app.style.below(body, layoutChoice("RPM redline", LookPages.rpmLabel(app.lookPages.redlineRpm), () -> app.move(Page.RPM_REDLINE)), 7, -2);
        app.style.below(body, settingsButton("Shift Lab  ›", v -> {
            if (!app.foreground || app.page != Page.SETTINGS) return;
            app.move(Page.SHIFT_LIGHT);
        }), 6, -2);
        app.style.below(body, settingsButton("Warm-up  ›", v -> app.openWarmup(Page.SETTINGS)), 7, -2);
        coldOilSwitch(body);
    }

    private void coldOilSwitch(LinearLayout body) {
        String limit = app.units.get(Metric.OIL_TEMP).displayWithUnit(PerformanceTelemetry.COLD_OIL_LIMIT_C);
        app.style.below(body, SettingsTiles.toggle(body, app.style, "Cold oil reminder",
                "Below " + limit,
                app.preferences.getBoolean(COLD_OIL_REMINDER, false), on -> {
                    if (!app.foreground || app.page != Page.SETTINGS || settingsGroup != SettingsGroup.SHIFT) return;
                    app.preferences.edit().putBoolean(COLD_OIL_REMINDER, on).apply();
                    app.render();
                }), 6, -2);
    }

    private void showUnitsAndGraphs(LinearLayout body) {
        app.style.below(body, layoutChoice("Live graph window", app.liveGraphWindow.label, this::chooseLiveGraphWindow), 7, -2);
        Metric[] metrics = Metric.shown();
        int columns = app.getResources().getConfiguration().screenWidthDp < 460 ? 1 : 2;
        for (int i = 0; i < metrics.length; i += columns) {
            LinearLayout pair = app.style.row();
            app.style.share(pair, unitRow(metrics[i]), 1, 0, -1);
            if (columns == 2 && i + 1 < metrics.length) app.style.share(pair, unitRow(metrics[i + 1]), 1, 0, -1);
            app.style.below(body, pair, 0, -2);
        }
    }

    SignalInventory.EngineNames engineNames;
    boolean checkingNames;
    int namesTicket;

    void showEngineCheck(LinearLayout body) {
        LinearLayout actions = app.style.row();
        Button check = app.style.button(checkingNames ? "Checking…" : "Check factory names", v -> checkEngineNames());
        check.setEnabled(!checkingNames);
        app.style.share(actions, check, 2, 0, -2);
        String status = engineNames != null ? engineNames.summary() : checkingNames ? "Looking for possible sources" : "";
        app.style.share(actions, app.style.title(status, 17), 3, 12, -2);
        app.style.below(body, actions, 8, -2);
        String[] fields = {"LTFT", "STFT", "Intake air", "Fault codes", "OBD data",
                "Fuel level", "Economy", "Run time", "Oil status", "Charge"};
        for (int i=0; i<fields.length; i++) {
            LinearLayout row = app.style.row();
            row.setBackground(app.style.box(app.palette.panel, app.palette.border));
            row.setMinimumHeight(app.style.dp(42));
            app.style.share(row, app.style.title(fields[i], 17), 1, 10, -2);
            String result = engineNames == null ? "Not checked" : engineNames.result(i);
            app.style.share(row, app.style.label(result, 16, app.palette.text), 4, 6, -2);
            app.style.below(body, row, 4, -2);
        }
    }

    private void checkEngineNames() {
        if (!app.foreground || app.page != Page.ENGINE_CHECK || checkingNames) return;
        final int ticket = ++namesTicket;
        final ClassLoader loader = app.getClassLoader();
        try {
            NAME_SCANS.execute(() -> {
                SignalInventory.EngineNames result = SignalInventory.engineNames(loader);
                app.ui.post(() -> {
                    if (!app.foreground || app.page != Page.ENGINE_CHECK || ticket != namesTicket) return;
                    checkingNames = false;
                    engineNames = result;
                    app.render();
                });
            });
            checkingNames = true;
            engineNames = null;
            app.render();
        } catch (RejectedExecutionException busy) { app.toast("The factory name check is busy. Try again later."); }
    }

    private void showDiagnosticsSettings(LinearLayout body) {
        app.style.below(body, settingsButton("Signal check  ›", v -> app.openSignals(Page.SETTINGS)), 7, -2);
        app.style.below(body, settingsButton("Engine signal check  ›", v -> app.move(Page.ENGINE_CHECK)), 6, -2);
        app.style.below(body, settingsButton("Reconnect factory feeds", v -> {
            app.reconnect(true);
            app.toast("Checking factory feeds");
        }), 6, -2);
    }

    private void chooseLiveGraphWindow() {
        LiveGraphWindow[] choices = LiveGraphWindow.values();
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) labels[i] = choices[i].label;
        app.showDialog(app.dialogBuilder().setTitle("Live graph window")
                .setSingleChoiceItems(labels, app.liveGraphWindow.ordinal(), (window, which) -> {
                    app.liveGraphWindow = choices[which];
                    app.preferences.edit().putString(GenDashActivity.LIVE_GRAPH_WINDOW, app.liveGraphWindow.name()).apply();
                    window.dismiss();
                    app.render();
                }).setNegativeButton("Cancel", null));
    }

    void showPages(LinearLayout body) {
        for (int i = 0; i < GenDashActivity.DASHBOARDS.length; i++) {
            Dashboard d = app.pages.row(i);
            boolean shown = app.pages.index(d) >= 0, primary = app.pages.start == d;
            boolean last = shown && app.pages.count() == 1;
            LinearLayout row = app.style.row();
            row.setBackground(app.style.box(app.palette.panel, app.palette.border));
            TextView name = app.style.title(d.label, 19);
            name.setTextColor(primary ? app.palette.accent : shown ? app.palette.text : app.palette.dim);
            app.style.share(row, name, 5, 12, -2);
            app.style.share(row, app.style.arrow(true, "Move " + d.label + " up", i > 0, v -> savePages(app.pages.move(d, -1))), 2, 5, -1);
            app.style.share(row, app.style.arrow(false, "Move " + d.label + " down", i + 1 < GenDashActivity.DASHBOARDS.length,
                    v -> savePages(app.pages.move(d, 1))), 2, 5, -1);
            pageButton(row, primary ? "Default" : "Set as default",
                    primary ? d.label + " is the default page" : "Make " + d.label + " the default page",
                    4, !primary, primary, v -> savePages(app.pages.primary(d)));
            pageButton(row, last ? "Only page" : shown ? "Hide" : "Show",
                    last ? "Keep " + d.label + " visible" : (shown ? "Hide " : "Show ") + d.label,
                    3, !last, !shown, v -> savePages(app.pages.toggle(d)));
            app.style.below(body, row, 5, -2);
        }
    }

    private void pageButton(LinearLayout row, String title, String accessible, int weight,
                            boolean enabled, boolean selected, View.OnClickListener action) {
        Button b = app.style.button(title, action);
        b.setContentDescription(accessible);
        b.setPadding(app.style.dp(3), 0, app.style.dp(3), 0);
        b.setEnabled(enabled);
        b.setSelected(selected);
        b.setTextColor(selected ? app.palette.accent : enabled ? app.palette.text : app.palette.dim);
        app.style.share(row, b, weight, 5, -2);
    }

    void savePages(DashboardPages next) {
        if (!app.foreground || (app.page != Page.PAGES && !(app.page == Page.SETTINGS && settingsGroup == SettingsGroup.MY_DASH))) return;
        boolean switchPage = next.start != app.pages.start || next.index(app.dashboard) < 0;
        app.pages = next;
        app.preferences.edit().putString(DashboardPages.KEY, app.pages.encode()).putBoolean(MyDashPages.MY_DASH_ENABLED, app.myDashPages.myDashEnabled()).apply();
        if (switchPage && app.dashboard != app.pages.start) {
            app.dashboard = app.pages.start;
            app.lookPages.loadDashboardAppearance();
        }
        app.render();
    }

    Button layoutChoice(String name, String value, Runnable edit) {
        return app.style.listRow(name, value, true, v -> edit.run());
    }

    private LinearLayout credit(String role, String name, String label, String path) {
        LinearLayout row = app.style.row();
        row.setPadding(app.style.dp(24), app.style.dp(6), app.style.dp(22), app.style.dp(6));
        LinearLayout byline = app.style.column();
        app.style.below(byline, app.style.label(role, 14, app.palette.dim), 0, -2);
        app.style.below(byline, app.style.title(name, 20), 2, -2);
        app.style.share(row, byline, 1, 0, -2);
        app.style.beside(row, app.style.button("GitHub · " + label, v -> openLink(label + " on GitHub", "https://github.com/" + path)), 8);
        return row;
    }

    private void openLink(String title, String address) {
        try {
            app.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
        } catch (ActivityNotFoundException | SecurityException noBrowser) {
            app.showDialog(app.dialogBuilder().setTitle(title).setMessage(address).setPositiveButton("OK", null));
        }
    }

    private View unitRow(Metric metric) {
        Unit[] choices = DashboardUnits.options(metric);
        Unit current = app.units.get(metric);
        if (choices.length > 1) {
            return app.style.listRow(metric.label, current.label, true, v -> chooseUnit(metric, choices, (Button) v));
        }
        Button row = app.style.listRow(metric.label, metric.numeric() ? "Raw only" : "Unscaled positions", false, null);
        row.setClickable(false);
        row.setFocusable(false);
        return row;
    }

    private void chooseUnit(Metric metric, Unit[] options, Button button) {
        Unit current = app.units.get(metric);
        String[] labels = new String[options.length];
        int selected = -1;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i].label;
            if (options[i] == current) selected = i;
        }
        app.showDialog(app.dialogBuilder().setTitle(metric.label + " units")
                .setSingleChoiceItems(labels, selected, (window, which) -> {
                    String id = options[which].name();
                    if (app.units.set(metric, id)) {
                        app.preferences.edit().putString(GenDashActivity.unitKey(metric), id).apply();
                        button.setText(app.style.rowText(metric.label, options[which].label));
                        button.setContentDescription(metric.label + ", " + options[which].label);
                    }
                    window.dismiss();
                }).setNegativeButton("Cancel", null));
    }

    private int installedAppBuild() {
        try { return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionCode; }
        catch (PackageManager.NameNotFoundException unavailable) { return -1; }
    }

    void openSelectorBatteryDetails() {
        long now = SystemClock.elapsedRealtime();
        FactoryTelemetryFeed.SelectorBatteryDetails details = app.car.selectorBatteryDetails(now);
        String report = details == null ? "No recent factory poll.\n" + app.carStatus.label : details.describe();
        app.showDialog(app.dialogBuilder().setTitle("Selector & 12V details")
                .setMessage(report + "\n" + app.charge.describe(now) + app.car.selectorHistory())
                .setPositiveButton("Close", null));
    }

    private void section(LinearLayout content, String title, String caption) {
        app.style.below(content, app.style.title(title, 24), content.getChildCount() == 0 ? 12 : 18, -2);
        if (caption != null) app.style.below(content, app.style.label(caption, 18, app.palette.dim), 3, -2);
    }
}
