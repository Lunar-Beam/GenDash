// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import one.gendash.AccelerationTimer.Target;
import one.gendash.GenDashActivity.Page;
import one.gendash.PerformanceTelemetry.Metric;

/** The acceleration timer, run history and run review. */
final class RunPages {
    private final GenDashActivity app;
    private static final Metric[] RUN_CHANNELS = {Metric.SPEED, Metric.RPM, Metric.BOOST, Metric.G_LONGITUDINAL, Metric.G_LATERAL};
    private static final String[] RUN_CHANNEL_LABELS = {"Speed", "RPM", "Boost", "Long. G", "Lat. G"};
    final AccelerationTimer acceleration = new AccelerationTimer();
    RunHistory.Capture runCapture;
    Target accelerationTarget = Target.MPH_60;
    long lastAcceleration = -1;
    Page runsBack = Page.DASH;
    private List<RunHistory.Entry> runs = Collections.emptyList();
    private final List<RunHistory.Entry> selectedRuns = new ArrayList<>(2);
    RunHistory.Entry runA, runB;
    SessionLog.Data traceA, traceB;
    private Metric runChannel = Metric.SPEED;
    String runsNotice = "";
    AccelerationPanel accelerationPanel;

    RunPages(GenDashActivity app) { this.app = app; }

    String accelerationKey() { return "timer.last." + accelerationTarget.name(); }

    void chooseAcceleration(Target target) {
        if (!app.foreground || acceleration.active() || target == accelerationTarget) return;
        accelerationTarget = target;
        clearRun();
        lastAcceleration = app.preferences.getLong(accelerationKey(), -1);
        app.present();
    }

    void handleRunAction(AccelerationPanel panel, RunHistory.Capture attempt) {
        // A poll can end the attempt before the next draw replaces its Cancel button.
        boolean cancel = attempt != null;
        if (!app.foreground || panel != accelerationPanel || attempt != runCapture || cancel != acceleration.active()) return;
        long now = SystemClock.elapsedRealtime();
        if (cancel) clearRun();
        else if (acceleration.arm(accelerationTarget, now)) {
            runCapture = new RunHistory.Capture(accelerationTarget, System.currentTimeMillis());
            runCapture.observe(acceleration, acceleration.observedSpeedAt(), app.readFrame(now));
        }
        app.present();
    }

    void clearRun() { runCapture = null; acceleration.reset(); }

    void leaveTimedView() {
        if (accelerationPanel != null) clearRun();
    }

    void browseTimedRuns() {
        if (acceleration.active()) { app.toast("Cancel the current run first."); return; }
        openRuns(app.page);
    }

    void saveRun(RunHistory.Completed completed) {
        runsNotice = "";
        app.files.execute(() -> {
            try { RunHistory.save(app.runsDirectory, completed); }
            catch (IOException failure) {
                app.ui.post(() -> {
                    if (app.isDestroyed()) return;
                    runsNotice = failure.getMessage();
                    if (app.page == Page.RUNS) app.render();
                    else if (app.foreground) app.toast("The time was saved, but the run was not archived: " + runsNotice);
                });
            }
        });
    }

    void openRuns(Page back) {
        runsBack = back;
        runs = Collections.emptyList();
        selectedRuns.clear();
        reloadRuns();
    }

    private void reloadRuns() {
        leaveTimedView();
        int request = ++app.requestId;
        app.page = Page.RUNS;
        app.loading = true;
        app.render();
        app.files.execute(() -> {
            try {
                List<RunHistory.Entry> found = RunHistory.list(app.runsDirectory);
                app.ui.post(() -> {
                    if (!app.current(Page.RUNS, request)) return;
                    runs = found;
                    app.loading = false;
                    app.render();
                });
            } catch (IOException failure) { app.ui.post(() -> runFailure(request, failure)); }
        });
    }

    private void runFailure(int request, IOException failure) {
        if (!app.current(Page.RUNS, request)) return;
        runsNotice = failure.getMessage();
        app.loading = false;
        app.render();
    }

    void showRuns(LinearLayout body) {
        LinearLayout toolbar = app.style.row();
        app.style.share(toolbar, app.style.label(app.loading ? "Loading runs…" : runs.size() + " / " + RunHistory.LIMIT + " saved  ·  "
                + selectedRuns.size() + " selected", 16, app.palette.dim), 1, 0, -2);
        Button compare = app.style.button("Compare 2 runs", v -> reviewRuns(selectedRuns.get(0), selectedRuns.get(1)));
        compare.setEnabled(!app.loading && selectedRuns.size() == 2);
        app.style.beside(toolbar, compare, 6);
        app.style.below(body, toolbar, 5, -2);
        if (!runsNotice.isEmpty()) app.style.below(body, app.style.label(runsNotice, 16, app.palette.accent), 6, -2);
        if (!app.loading && runs.isEmpty()) app.style.below(body, app.style.title("No saved runs", 21), 13, -2);
        for (RunHistory.Entry entry : runs) {
            LinearLayout row = app.style.row();
            row.setPadding(app.style.dp(12), app.style.dp(5), app.style.dp(5), app.style.dp(5));
            row.setBackground(app.style.box(app.palette.panel, app.palette.border));
            LinearLayout detail = app.style.column();
            detail.addView(app.style.title(runTitle(entry), 19));
            app.style.below(detail, app.style.label(GenDashActivity.date(entry.startedAt), 14, app.palette.dim), 3, -2);
            if (entry.feet60Ms >= 0) app.style.below(detail, app.style.label(runSplits(entry), 14, app.palette.dim), 3, -2);
            app.style.share(row, detail, 1, 0, -2);
            int index = selectedRun(entry);
            Button mark = app.style.button(index < 0 ? "Select" : "Run " + (index == 0 ? "A" : "B"), v -> markRun(entry));
            mark.setContentDescription((index < 0 ? "Select " : "Deselect ") + runTitle(entry));
            mark.setSelected(index >= 0);
            mark.setEnabled(!app.loading);
            app.style.beside(row, mark, 6);
            Button view = app.style.button("Review", v -> reviewRuns(entry, null));
            view.setEnabled(!app.loading);
            app.style.beside(row, view, 6);
            Button export = app.style.button("Export CSV to USB", v -> app.logPages.exportCsv(entry.id, true, "GenDash-run-" + entry.startedAt + ".csv"));
            export.setContentDescription("Export " + runTitle(entry) + " CSV to USB");
            export.setEnabled(!app.loading && !app.logPages.documentBusy);
            app.style.beside(row, export, 6);
            Button remove = app.style.button("Delete", v -> confirmDeleteRun(entry));
            remove.setEnabled(!app.loading);
            app.style.beside(row, remove, 6);
            app.style.below(body, row, 7, -2);
        }
    }

    private int selectedRun(RunHistory.Entry entry) {
        for (int i = 0; i < selectedRuns.size(); i++) if (selectedRuns.get(i).id.equals(entry.id)) return i;
        return -1;
    }

    private void markRun(RunHistory.Entry entry) {
        int index = selectedRun(entry);
        if (index >= 0) selectedRuns.remove(index);
        else if (selectedRuns.size() < 2) selectedRuns.add(entry);
        else { app.toast("Deselect a run before adding another."); return; }
        app.render();
    }

    private void confirmDeleteRun(RunHistory.Entry entry) {
        app.showDialog(app.dialogBuilder().setTitle("Delete this run?").setMessage(runTitle(entry) + " will be removed from this device.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (window, ignored) -> {
                    int request = ++app.requestId;
                    app.loading = true;
                    app.render();
                    app.files.execute(() -> {
                        boolean removed = RunHistory.delete(app.runsDirectory, entry);
                        app.ui.post(() -> {
                            if (!app.current(Page.RUNS, request)) return;
                            int index = selectedRun(entry);
                            if (removed && index >= 0) selectedRuns.remove(index);
                            runsNotice = removed ? "Run deleted." : "Could not delete that run.";
                            reloadRuns();
                        });
                    });
                }));
    }

    private void reviewRuns(RunHistory.Entry first, RunHistory.Entry second) {
        int request = ++app.requestId;
        app.loading = true;
        app.render();
        app.files.execute(() -> {
            try {
                SessionLog.Data a = RunHistory.read(app.runsDirectory, first);
                SessionLog.Data b = second == null ? null : RunHistory.read(app.runsDirectory, second);
                app.ui.post(() -> {
                    if (!app.current(Page.RUNS, request)) return;
                    runA = first;
                    runB = second;
                    traceA = a;
                    traceB = b;
                    runChannel = Metric.SPEED;
                    app.move(Page.RUN_REVIEW);
                });
            } catch (IOException failure) { app.ui.post(() -> runFailure(request, failure)); }
        });
    }

    void showRunReview(LinearLayout body) {
        String when = GenDashActivity.date(runA.startedAt) + (runB == null ? "" : "   /   " + GenDashActivity.date(runB.startedAt));
        // Traces that start at different points need saying so. Otherwise the target already tells you.
        if (runB != null && runA.target.rolling() != runB.target.rolling()) {
            when += "  ·  Timer start: " + (runA.target.rolling() ? "A 60 mph, B first movement" : "A first movement, B 60 mph");
        }
        app.style.below(body, app.style.label(when, 15, app.palette.dim), 0, -2);
        LinearLayout tabs = app.style.row();
        for (int i = 0; i < RUN_CHANNELS.length; i++) {
            Metric metric = RUN_CHANNELS[i];
            Button select = app.style.button(RUN_CHANNEL_LABELS[i], v -> { runChannel = metric; app.render(); });
            select.setSelected(runChannel == metric);
            app.style.share(tabs, select, 1, i == 0 ? 0 : 5, -2);
        }
        app.style.below(body, tabs, 6, -2);
        long end = Math.max(traceA.duration(), traceB == null ? 0 : traceB.duration());
        app.style.fill(body, new ReviewPlot(app, app.style, runChannel, app.units.get(runChannel),
                "A · " + runTitle(runA), traceA, runB == null ? "" : "B · " + runTitle(runB), traceB, 0, end, false));
    }

    private static String runTitle(RunHistory.Entry entry) { return entry.target.label + " · " + DashTime.seconds(entry.elapsedMs); }

    private String runSplits(RunHistory.Entry entry) {
        return "60 ft " + DashTime.seconds(entry.feet60Ms)
                + (entry.target == Target.MILE_4 ? "  ·  1/8 mi " + DashTime.seconds(entry.eighthMs) : "")
                + "  ·  Finish " + app.units.get(Metric.SPEED).displayWithUnit(entry.finishKmh);
    }
}
