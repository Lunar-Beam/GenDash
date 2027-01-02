// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.app.AlertDialog;
import android.os.SystemClock;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import one.gendash.DashboardPages.Dashboard;
import one.gendash.GenDashActivity.Page;
import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.SettingsPages.SettingsGroup;

/** The My Dash page, its editor and its settings. */
final class MyDashPages {
    private final GenDashActivity app;
    static final String MY_DASH_ENABLED = "mydash.enabled.v1";
    static final String MY_DASH_LAYOUT = "mydash.layout.v1";
    static final String STEERING_DIRECTION = "mydash.steering.direction.v1";
    MyDashLayout myCanvas;
    int steeringDirection;
    private AlertDialog steeringDirectionDialog;
    MyDashEditor myDashEditor;
    MyDashDraft myDashDraft; // Carries unsaved work across a rebuild of the editor page.
    MyDashView myDashView;
    boolean myDashSelector, myDashResults;
    ShiftLamp myDashCue;

    MyDashPages(GenDashActivity app) { this.app = app; }

    void showCanvasSettings(LinearLayout body) {
        app.style.below(body, app.settingsPages.settingsButton("Open My Dash  ›", v -> openMyDash()), 0, -2);
        app.style.below(body, app.settingsPages.settingsButton("Edit My Dash  ›", v -> {
            openMyDash();
            openMyDashEditor();
        }), 0, -2);
        app.style.below(body, app.settingsPages.settingsButton("Steering graphic: " + (steeringDirection > 0 ? "+ turns right"
                : steeringDirection < 0 ? "+ turns left" : "Set direction"), v -> chooseSteeringDirection()), 0, -2);
    }

    private void openMyDash() {
        if (!app.foreground || app.page != Page.SETTINGS || app.settingsPages.settingsGroup != SettingsGroup.MY_DASH) return;
        if (!myDashEnabled()) app.settingsPages.savePages(app.pages.toggle(Dashboard.MY_DASH));
        if (app.dashboard != Dashboard.MY_DASH) {
            app.dashboard = Dashboard.MY_DASH;
            app.lookPages.loadDashboardAppearance();
        }
        app.move(Page.DASH);
    }

    boolean myDashEnabled() { return app.pages.index(Dashboard.MY_DASH) >= 0; }

    private boolean canEditMyDash() {
        return app.page == Page.DASH && app.dashboard == Dashboard.MY_DASH && myDashEnabled()
                && myDashView != null;
    }

    private void openMyDashEditor() {
        if (canEditMyDash()) app.move(Page.MY_DASH_EDIT);
    }

    void showMyDash(LinearLayout body) {
        myDashSelector = myDashResults = false;
        for (int i = 0; i < myCanvas.size(); i++) {
            MyDashLayout.Gauge gauge = myCanvas.tileAt(i).gauge;
            myDashSelector |= gauge == MyDashLayout.Gauge.DCT;
            myDashResults |= gauge.saved();
        }
        myDashView = new MyDashView(app, app.style, app.units, myCanvas);
        myDashView.setSteeringGraphicDirection(steeringDirection);
        // Keep the minimum readable grid on short screens and take all spare height on taller ones.
        body.addView(myDashView, new LinearLayout.LayoutParams(-1, 0, 1));
        DashboardSwipe owner = app.dashboardScroll;
        owner.enableEditHold(app.headerBar.holdProgress, new DashboardSwipe.EditHold() {
            @Override public boolean allowed() { return owner == app.dashboardScroll && canEditMyDash(); }
            @Override public void open() { if (owner == app.dashboardScroll) openMyDashEditor(); }
        });
    }

    private void chooseSteeringDirection() {
        long now = SystemClock.elapsedRealtime();
        if (app.page != Page.SETTINGS) return;
        closeSteeringDirection();
        String[] directions = {"Not set (no road movement)", "Positive angle turns left", "Positive angle turns right"};
        float angle = app.freshMyDashPoll(now) ? app.hscan.get(Metric.STEERING_ANGLE) : Float.NaN;
        String signedAngle = Float.isNaN(angle) ? "unavailable" : String.format(Locale.CANADA, "%+.1f°", angle);
        AlertDialog picker = app.dialogBuilder().setTitle("Steering graphic direction")
                .setSingleChoiceItems(directions, steeringDirection < 0 ? 1 : steeringDirection > 0 ? 2 : 0, (window, which) -> {
                    if (steeringDirectionDialog != window) return;
                    closeSteeringDirection();
                    long accepted = SystemClock.elapsedRealtime();
                    if (app.page != Page.SETTINGS) return;
                    if (which != 0 && (!app.freshMyDashPoll(accepted) || Float.isNaN(app.hscan.get(Metric.STEERING_ANGLE)))) {
                        app.toast("No live steering angle. Check the Steering angle reading first.");
                        return;
                    }
                    steeringDirection = which == 1 ? -1 : which == 2 ? 1 : 0;
                    app.preferences.edit().putInt(STEERING_DIRECTION, steeringDirection).apply();
                    app.render();
                }).setNegativeButton("Cancel", null).create();
        TextView guidance = app.style.label("Steering angle: " + signedAngle,
                15, app.palette.dim);
        guidance.setPadding(app.style.dp(20), app.style.dp(5), app.style.dp(20), app.style.dp(6));
        // Put guidance in the title area; setMessage would replace the legacy list.
        LinearLayout heading = app.style.column();
        TextView title = app.style.title("Steering graphic direction", 20);
        title.setPadding(app.style.dp(20), app.style.dp(14), app.style.dp(20), 0);
        app.style.below(heading, title, 0, -2);
        app.style.below(heading, guidance, 0, -2);
        picker.setCustomTitle(heading);
        steeringDirectionDialog = picker;
        picker.setOnDismissListener(window -> { if (steeringDirectionDialog == window) steeringDirectionDialog = null; });
        picker.show();
        app.style.dress(picker);
    }

    void closeSteeringDirection() {
        AlertDialog old = steeringDirectionDialog;
        steeringDirectionDialog = null;
        if (old != null) old.dismiss();
    }

    void refreshMyDashRuns() {
        // A view replacement invalidates even an outstanding read for the same page.
        final MyDashView view = myDashView;
        final MyDashEditor editor = myDashEditor;
        app.myDashData.runs(Collections.emptyList());
        app.files.execute(() -> {
            try {
                List<RunHistory.Entry> index = RunHistory.list(app.runsDirectory);
                app.ui.post(() -> {
                    if (app.isDestroyed() || view != myDashView || editor != myDashEditor) return;
                    app.myDashData.runs(index);
                    app.requestRefresh();
                });
            } catch (IOException unavailable) {
                app.ui.post(() -> {
                    if (!app.isDestroyed() && app.foreground && view == myDashView && editor == myDashEditor) {
                        app.toast("Saved timing results are unavailable. Check Run history.");
                    }
                });
            }
        });
    }

    MyDashEditor createMyDashEditor() {
        final int request = app.requestId;
        MyDashEditor.Gate allowed = () -> app.foreground && app.current(Page.MY_DASH_EDIT, request) && !app.isFinishing();
        MyDashEditor editor = new MyDashEditor(app, app.style, app.units, myCanvas, allowed, next -> {
            String wire = next.encode();
            if (!allowed.allowed()) return;
            myCanvas = next;
            app.preferences.edit().putString(MY_DASH_LAYOUT, wire).apply();
            app.move(Page.DASH);
        }, () -> {
            if (app.current(Page.MY_DASH_EDIT, request)) app.move(Page.DASH);
        }, () -> {
            if (allowed.allowed()) {
                app.myDashData.clearPeaks();
                app.requestRefresh();
            }
        }, myDashDraft);
        myDashDraft = null;
        editor.setSteeringGraphicDirection(steeringDirection);
        return editor;
    }
}
