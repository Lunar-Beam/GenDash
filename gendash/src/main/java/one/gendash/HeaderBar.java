// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import one.gendash.DashboardPages.Dashboard;
import one.gendash.GenDashActivity.Page;
import one.gendash.SettingsPages.SettingsGroup;

/** The bar at the top of every page: drive mode, page buttons, clock and title. */
final class HeaderBar {
    private final GenDashActivity app;
    TextView modeCaption, modeValue;
    LinearLayout modeBadge;
    View holdProgress;
    TextView connection;
    TextView oilReminder;
    HeaderArtwork.ParkingBrake parkingBrake;

    HeaderBar(GenDashActivity app) { this.app = app; }

    void updateModeBadge() {
        if (modeValue == null) return;
        modeCaption.setText(app.displayedMode == null ? "Mode" : "Last mode");
        modeValue.setText(app.displayedMode == null ? "—" : app.displayedMode.title);
        // On API 19, setText can skip layout for MATCH_PARENT labels. Remeasure both so the badge can grow or shrink.
        modeCaption.requestLayout();
        modeValue.requestLayout();
        modeBadge.setContentDescription((app.displayedMode == null ? "Drive mode unavailable" : "Last drive mode: " + app.displayedMode.title)
                + " · Exit GenDash");
    }

    LinearLayout dashboardHeader(boolean narrow, int inset) {
        DashStyle bar = new DashStyle(app, app.palette, app.lookPages.redlineRpm);
        boolean showTabs = app.pages.count() > 1;
        boolean inlineTabs = showTabs && app.getResources().getConfiguration().screenWidthDp >= (app.pages.count() == 4 ? 1220 : 1120);
        LinearLayout strip = bar.column();
        strip.setPadding(inset, bar.dp(7), inset, 0);
        strip.setBackgroundColor(bar.theme.background);
        LinearLayout tabs = showTabs ? dashboardTabs(bar, inlineTabs) : null;
        LinearLayout badge = bar.column();
        badge.setGravity(Gravity.CENTER_VERTICAL);
        badge.setMinimumHeight(bar.dp(48));
        badge.setFocusable(true);
        badge.setOnClickListener(v -> app.finish());
        modeBadge = badge;
        modeCaption = bar.label("", 11, bar.theme.dim);
        modeValue = bar.number("", narrow ? 18 : 22, bar.theme.accent);
        bar.below(badge, modeCaption, 0, -2);
        bar.below(badge, modeValue, 0, -2);
        updateModeBadge();
        connection = bar.label("○  Connecting", 14, bar.theme.dim);
        connection.setSingleLine(true);
        connection.setPadding(bar.dp(9), bar.dp(6), bar.dp(9), bar.dp(6));
        connection.setBackground(bar.box(bar.theme.panel, bar.theme.border));
        if (app.preferences.getBoolean(SettingsPages.COLD_OIL_REMINDER, false)) {
            oilReminder = bar.label("Cold oil", 13, bar.theme.dim);
            oilReminder.setVisibility(View.GONE);
        }
        View after = new View(app);
        LinearLayout header;
        if (narrow) {
            header = bar.row();
            header.setBaselineAligned(false);
            bar.beside(header, badge, 0);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(bar.dp(1), bar.dp(27));
            line.leftMargin = bar.dp(13);
            header.addView(bar.rule(bar.theme.border), line);
            addDashboardClock(header, bar);
            bar.share(header, after, 1, 0, 1);
        } else {
            LinearLayout clock = statusClock(bar);
            header = dashboardRow(badge, inlineTabs ? tabs : null, clock, clock.getChildAt(0), after);
            header.setBaselineAligned(false);
            bar.beside(header, badge, 0);
            bar.share(header, new View(app), 1, 0, 1);
            if (inlineTabs) {
                bar.beside(header, tabs, 0);
                bar.share(header, new View(app), 1, 0, 1);
            }
            bar.beside(header, clock, 0);
            bar.share(header, after, 1, 0, 1);
            bar.beside(header, connection, 7);
            if (oilReminder != null) bar.beside(header, oilReminder, 10);
        }
        if (app.dashboard == Dashboard.MY_DASH && app.lookPages.shiftLab.enabled) {
            app.myDashPages.myDashCue = new ShiftLamp(app, bar);
            app.myDashPages.myDashCue.configure(app.lookPages.shiftLab);
            bar.beside(header, app.myDashPages.myDashCue, 5);
        }
        addRecordingTimer(header, bar);
        View settings = new HeaderArtwork.SettingsGear(app, bar);
        bar.action(settings, v -> app.settingsPages.openSettingsGroup(SettingsGroup.INDEX));
        settings.setBackground(bar.flatIcon());
        LinearLayout.LayoutParams gearSize = new LinearLayout.LayoutParams(bar.dp(52), bar.dp(48));
        gearSize.leftMargin = bar.dp(8);
        header.addView(settings, gearSize);
        bar.below(strip, header, 0, -2);
        // Compact displays keep status by the tabs.
        if (!inlineTabs && (tabs != null || narrow)) {
            LinearLayout nav = bar.row();
            if (tabs != null) bar.share(nav, tabs, 1, 0, -2);
            else nav.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            if (narrow) bar.beside(nav, connection, 7);
            bar.below(strip, nav, 4, -2);
        }
        if (narrow && oilReminder != null) bar.below(strip, oilReminder, 0, -2);
        // Use the existing separator margin for feedback, not the placement grid.
        if (app.dashboard == Dashboard.MY_DASH) {
            holdProgress = new View(app);
            holdProgress.setBackgroundColor(bar.theme.accent);
            bar.below(strip, holdProgress, 4, 2);
        }
        bar.below(strip, bar.rule(bar.theme.border), holdProgress == null ? 6 : 0, 1);
        return strip;
    }

    /** Keeps the time in the middle of the screen, and the page buttons halfway between the drive mode and the clock. */
    private LinearLayout dashboardRow(View mode, View tabs, View clock, View time, View after) {
        int gap = app.style.dp(12);
        LinearLayout row = new LinearLayout(app) {
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                int free = clock.getLeft() - mode.getRight() - (tabs == null ? gap : tabs.getWidth() + 2 * gap);
                int delta = (r - l) / 2 - time.getLeft() - time.getWidth() / 2 - clock.getLeft();
                clock.offsetLeftAndRight(Math.max(-Math.max(0, free), Math.min(after.getWidth(), delta)));
                if (tabs != null) tabs.offsetLeftAndRight((mode.getRight() + clock.getLeft() - tabs.getWidth()) / 2 - tabs.getLeft());
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    // Use only free space on either side. The middle of the child lines up with the screen.
    private LinearLayout centeredRow(final View group, final View child, final View before, final View after) {
        LinearLayout row = new LinearLayout(app) {
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                int middle = child.getLeft() + child.getWidth() / 2;
                int delta = (r - l) / 2 - middle - group.getLeft();
                group.offsetLeftAndRight(Math.max(-before.getWidth(), Math.min(after.getWidth(), delta)));
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    void updateParkingBrake() {
        if (parkingBrake == null) return;
        long now = SystemClock.elapsedRealtime();
        parkingBrake.showUntil(app.car.parkingBrakeApplied(now) ? app.car.parkingBrakeDeadline() : -1);
    }

    private static final int BAR_HEIGHT = 60;

    /** The time in the middle of the bar with the date after it, as on the factory screen. */
    private LinearLayout statusClock(DashStyle bar) {
        LinearLayout group = bar.row();
        TextClock time = dashboardClock(bar, false);
        time.setTextSize(app.page == Page.DASH ? 32 : 40);
        bar.beside(group, time, 0);
        bar.beside(group, statusDate(bar), 16);
        if (app.page == Page.DASH) {
            parkingBrake = new HeaderArtwork.ParkingBrake(app, bar);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(bar.dp(33), bar.dp(26));
            size.leftMargin = bar.dp(16);
            group.addView(parkingBrake, size);
        }
        return group;
    }

    private TextClock statusDate(DashStyle bar) {
        TextClock day = new TextClock(app);
        day.setTypeface(DashStyle.LABEL);
        day.setTextColor(bar.theme.text);
        day.setTextSize(app.page == Page.DASH ? 23 : 29);
        day.setSingleLine(true);
        day.setIncludeFontPadding(false);
        // May is a whole word, so it takes no period.
        String pattern = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) == java.util.Calendar.MAY ? "EEE, MMM d" : "EEE, MMM. d";
        day.setFormat12Hour(pattern);
        day.setFormat24Hour(pattern);
        return day;
    }

    private void addBarIcon(LinearLayout row, HeaderArtwork.BarIcon.Kind kind, Runnable action) {
        View icon = new HeaderArtwork.BarIcon(app, app.style, kind);
        icon.setBackground(app.style.flatIcon());
        icon.setOnClickListener(v -> action.run());
        row.addView(icon, new LinearLayout.LayoutParams(app.style.dp(128), app.style.dp(BAR_HEIGHT)));
    }

    /** The factory status bar and title bar, on every page except the dashboards. */
    private LinearLayout factoryHeader(LinearLayout actions) {
        View before = new View(app), after = new View(app);
        LinearLayout clock = statusClock(app.style);
        LinearLayout bar = centeredRow(clock, clock.getChildAt(0), before, after);
        bar.setPadding(app.style.dp(8), 0, 0, 0);
        bar.setBackgroundColor(app.palette.background);
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.BACK, app::onBackPressed);
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.HOME, () -> app.move(Page.DASH));
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.MENU, () -> app.settingsPages.openSettingsGroup(SettingsGroup.INDEX));
        app.style.share(bar, before, 1, 0, 1);
        app.style.beside(bar, clock, 0);
        app.style.share(bar, after, 1, 0, 1);
        android.widget.FrameLayout strip = new android.widget.FrameLayout(app);
        strip.setBackground(app.style.titleBar());
        TextView title = app.style.title(pageTitle(), 28);
        strip.addView(title, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        // Title bar buttons start at the left edge and fill the bar.
        for (int i = 0; i < actions.getChildCount(); i++) {
            View action = actions.getChildAt(i);
            if (action instanceof Button) action.getLayoutParams().height = app.style.dp(BAR_HEIGHT);
        }
        strip.addView(actions, new android.widget.FrameLayout.LayoutParams(-2, -1, Gravity.START));
        LinearLayout header = app.style.column();
        app.style.below(header, bar, 0, BAR_HEIGHT);
        app.style.below(header, strip, 0, BAR_HEIGHT);
        return header;
    }

    private void addDashboardClock(LinearLayout row, DashStyle bar) {
        bar.beside(row, dashboardClock(bar, true), 13);
        parkingBrake = new HeaderArtwork.ParkingBrake(app, bar);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(bar.dp(29), bar.dp(26));
        size.leftMargin = bar.dp(7);
        row.addView(parkingBrake, size);
    }

    private TextClock dashboardClock(DashStyle bar, boolean narrow) {
        // The platform follows local time and the 12/24-hour setting, independently of telemetry.
        TextClock time = new TextClock(app);
        time.setTypeface(DashStyle.TITLE);
        time.setTextColor(bar.theme.text);
        time.setTextSize(narrow ? 21 : 24);
        time.setSingleLine(true);
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        SpannableString pattern = new SpannableString("h:mm a");
        int suffix = pattern.length() - 1;
        pattern.setSpan(new RelativeSizeSpan(.46f), suffix, pattern.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        time.setFormat12Hour(pattern);
        time.setFormat24Hour("HH:mm");
        time.setPadding(0, 0, bar.dp(3), 0); // The scaled suffix measures a hair short.
        return time;
    }

    private LinearLayout dashboardTabs(DashStyle bar, boolean inline) {
        LinearLayout tabs = bar.row();
        for (int i = 0; i < app.pages.count(); i++) {
            Dashboard choice = app.pages.at(i);
            Button button = bar.button(choice.label, v -> app.selectDashboard(choice));
            button.setSelected(app.dashboard == choice);
            button.setTextColor(app.dashboard == choice ? bar.theme.accent : bar.theme.text);
            int gap = i == 0 ? 0 : 5;
            if (inline) {
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(bar.dp(75), bar.dp(48));
                size.leftMargin = bar.dp(gap);
                tabs.addView(button, size);
            } else {
                button.setPadding(bar.dp(6), 0, bar.dp(6), 0);
                bar.share(tabs, button, 1, gap, -2);
            }
        }
        return tabs;
    }

    LinearLayout pageHeader(boolean narrow) {
        if (app.page == Page.MY_DASH_EDIT) {
            app.myDashPages.myDashEditor = app.myDashPages.createMyDashEditor();
            LinearLayout tools = app.myDashPages.myDashEditor.toolbar(pageTitle(), narrow);
            if (app.logPages.recorder != null) addRecordingTimer(tools, app.style);
            return tools;
        }
        LinearLayout header = app.style.row();
        if (narrow) {
            app.style.beside(header, app.style.button("‹ Back", v -> app.onBackPressed()), 0);
            app.style.share(header, app.style.title(pageTitle(), 25), 1, 12, -2);
        }
        if (app.page == Page.PAGES) {
            app.style.beside(header, app.style.button("My Dash only", v -> app.settingsPages.savePages(app.pages.onlyMyDash())), 5);
            app.style.beside(header, app.style.button("Reset pages", v -> app.settingsPages.savePages(DashboardPages.defaults(false))), 5);
        }
        if (app.page == Page.CUSTOM_LOOK) app.style.beside(header, app.style.button("Save look", v -> app.lookPages.saveCustomLook()), 6);
        if (app.logPages.recorder != null || app.page == Page.SETTINGS && app.settingsPages.settingsGroup == SettingsGroup.LOGS)
            addRecordingTimer(header, app.style);
        if (app.page == Page.GRAPH) {
            app.style.beside(header, app.style.button("All peaks", v -> app.move(app.graphPages.review.saved() ? Page.LOG_PEAKS : Page.LIVE_PEAKS)), 6);
        }
        if (app.page == Page.LIVE_PEAKS) app.style.beside(header, app.style.button("Refresh", v -> { app.graphPages.review = app.graphPages.liveReview(); app.render(); }), 6);
        if (app.page == Page.LOGS) {
            app.style.beside(header, app.style.button("Run history", v -> app.runPages.browseTimedRuns()), 6);
        }
        if (app.page == Page.WARMUP) app.style.beside(header, app.style.button("Signal check", v -> app.openSignals(Page.WARMUP)), 6);
        if (app.page == Page.SIGNALS) app.style.beside(header, app.style.button("Selector & 12V details", v -> app.settingsPages.openSelectorBatteryDetails()), 6);
        return narrow ? header : factoryHeader(header);
    }

    private void addRecordingTimer(LinearLayout header, DashStyle chrome) {
        app.logPages.recordingClock = chrome.label("", 14, chrome.theme.recording());
        chrome.beside(header, app.logPages.recordingClock, 8);
    }

    private String pageTitle() {
        switch (app.page) {
            case SETTINGS: return app.settingsPages.settingsGroup.title;
            case PAGES: return SettingsPages.PAGES_TITLE;
            case ENGINE_CHECK: return "Engine signal check";
            case CUSTOM_LOOK: return "Custom Look";
            case RPM_REDLINE: return "RPM redline";
            case SHIFT_LIGHT: return "Shift Lab";
            case GARAGE: return "Garage profiles";
            case MY_DASH_EDIT: return "Edit My Dash";
            case LOOK_SHARE: return "Share a Look";
            case LAYOUT: return SettingsPages.LAYOUT_TITLE;
            case LOGS: return "Drive logs";
            case LIVE_PEAKS: return "Live peaks";
            case LOG_PEAKS: return "Session peaks";
            case GRAPH: return app.graphPages.chartMetric.label;
            case RUNS: return "Run history";
            case RUN_REVIEW: return app.runPages.runB == null ? "Run review" : "Compare runs";
            case BOOST_CHECK: return "Boost reference check";
            case WARMUP: return "Warm-up";
            case SIGNALS: return "Signal check";
            case ADVANCED: return "Advanced Logs";
            default: return "GenDash";
        }
    }
}
