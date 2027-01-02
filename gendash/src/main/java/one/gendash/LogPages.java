// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import one.gendash.GenDashActivity.Page;
import one.gendash.GraphPages.Review;
import one.gendash.PerformanceTelemetry.Metric;

/** Drive logs: recording, the saved list, CSV export and the boost check. */
final class LogPages {
    private final GenDashActivity app;
    static final int IMPORT_REFERENCE = 722;
    private static final long MAX_REFERENCE_SHIFT_MS = SessionLog.MAX_DURATION_MS;
    long nextLogSampleAt;
    long logClock;
    private long logStartedAt;
    Recording recorder;
    boolean samplingLog;
    private String stopReason = "";
    private String logNotice = "";
    String pendingReference;
    boolean documentBusy;
    private SessionLog.Entry boostSession;
    SessionLog.Data boostTrace, referenceTrace;
    private long referenceShift;
    private List<SessionLog.Entry> entries = Collections.emptyList();
    TextView recordingClock;
    Button recordButton;

    LogPages(GenDashActivity app) { this.app = app; }

    boolean canUseSavedFiles(String action) {
        if (!app.foreground || documentBusy || pendingReference != null) return false;
        if (recorder != null) { app.toast("Stop and save the active log before " + action + "."); return false; }
        return true;
    }

    void exportCsv(String id, boolean run, String name) {
        if (!canUseSavedFiles("exporting CSV to USB")) return;
        documentBusy = true;
        displayDocumentNotice("Saving CSV to USB… Leave the drive inserted.");
        app.files.execute(() -> {
            String notice;
            try {
                SessionLog.Data trace = exportTrace(id, run);
                if (trace.size() == 0) notice = "No complete samples to export. The original log is unchanged.";
                else notice = usbSavedNotice(app.gearUsb.saveCsv(name, trace, () -> app.getExternalFilesDirs(null)));
            } catch (GearUsbExport.Unavailable | GearUsbExport.Failure failure) {
                notice = failure.getMessage() + " The original log is unchanged.";
            } catch (IOException | RuntimeException failure) {
                notice = "Could not export CSV to USB. The original log is unchanged.";
            }
            final String result = notice;
            app.ui.post(() -> documentNotice(result));
        });
    }

    private void chooseReference(SessionLog.Entry entry) {
        if (!canUseSavedFiles("opening the file picker")) return;
        pendingReference = entry.id;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        if (!chooseDocument(intent, IMPORT_REFERENCE)) pendingReference = null;
    }

    private boolean chooseDocument(Intent intent, int request) {
        try {
            app.startActivityForResult(intent, request);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            app.toast("The Android file picker is unavailable on this head unit. The original log is unchanged.");
            return false;
        }
    }

    void referenceChosen(int result, Intent data) {
        String id = pendingReference;
        pendingReference = null;
        if (id == null || result != Activity.RESULT_OK || data == null || documentBusy) return;
        Uri uri = data.getData();
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            app.toast("No document was selected.");
            return;
        }
        documentBusy = true;
        readReference(uri, id);
    }

    private SessionLog.Entry findSession(String id) throws IOException {
        for (SessionLog.Entry entry : SessionLog.list(app.directory)) if (entry.id.equals(id)) return entry;
        throw new IOException("Selected drive log is no longer available");
    }

    private SessionLog.Data exportTrace(String id, boolean run) throws IOException {
        if (!run) return SessionLog.read(app.directory, findSession(id));
        for (RunHistory.Entry entry : RunHistory.list(app.runsDirectory)) {
            if (entry.id.equals(id)) return RunHistory.read(app.runsDirectory, entry);
        }
        throw new IOException("Selected run is no longer available");
    }

    private void readReference(Uri uri, String id) {
        int request = app.requestId;
        app.files.execute(() -> {
            try {
                SessionLog.Entry entry = findSession(id);
                SessionLog.Data trace = SessionLog.read(app.directory, entry);
                if (Float.isNaN(trace.peaks.high(Metric.BOOST))) throw new IOException("The selected GenDash log has no boost samples");
                SessionLog.Data received;
                try (InputStream in = app.getContentResolver().openInputStream(uri)) { received = BoostReference.read(in); }
                app.ui.post(() -> {
                    documentBusy = false;
                    if (app.isDestroyed() || app.requestId != request) return;
                    boostSession = entry;
                    boostTrace = trace;
                    referenceTrace = received;
                    referenceShift = 0;
                    app.move(Page.BOOST_CHECK);
                });
            } catch (IOException failure) {
                app.ui.post(() -> documentNotice("Could not compare: " + failure.getMessage() + "."));
            } catch (RuntimeException failure) { app.ui.post(() -> documentNotice("Could not read the selected reference file.")); }
        });
    }

    void documentNotice(String notice) {
        documentBusy = false;
        displayDocumentNotice(notice);
    }

    void displayDocumentNotice(String notice) {
        if (app.isDestroyed()) return;
        if (app.page == Page.LOGS) { logNotice = notice; app.render(); }
        else if (app.page == Page.RUNS) { app.runPages.runsNotice = notice; app.render(); }
        else if (app.page == Page.ADVANCED) { app.advancedPage.advancedNotice = notice; app.render(); }
        else app.toast(notice);
    }

    static String usbSavedNotice(String relativePath) {
        return "Saved to USB: " + relativePath + "\nSafely eject the drive before unplugging.";
    }

    void showBoostCheck(LinearLayout body) {
        app.style.below(body, app.style.label(GenDashActivity.date(boostSession.startedAt), 15, app.palette.dim), 0, -2);
        LinearLayout alignment = app.style.row(), about = app.style.column();
        String offset = String.format(java.util.Locale.CANADA, "%+.1f s", referenceShift / 1000.0);
        app.style.below(about, app.style.title("Reference offset · " + offset, 18), 0, -2);
        if (referenceShift + referenceTrace.timeAt(0) > boostTrace.duration() || referenceShift + referenceTrace.duration() < 0) {
            app.style.below(about, app.style.label("No time overlap", 14, app.palette.accent), 2, -2);
        }
        app.style.share(alignment, about, 1, 0, -2);
        app.style.beside(alignment, app.style.button("−1 s", v -> shiftReference(-1000)), 5);
        app.style.beside(alignment, app.style.button("−0.1 s", v -> shiftReference(-100)), 5);
        app.style.beside(alignment, app.style.button("Reset", v -> shiftReference(-referenceShift)), 5);
        app.style.beside(alignment, app.style.button("+0.1 s", v -> shiftReference(100)), 5);
        app.style.beside(alignment, app.style.button("+1 s", v -> shiftReference(1000)), 5);
        app.style.below(body, alignment, 5, -2);
        app.style.fill(body, new ReviewPlot(app, app.style, Metric.BOOST, app.units.get(Metric.BOOST),
                "GenDash", boostTrace, "Imported reference", referenceTrace,
                referenceShift, boostTrace.duration(), true));
    }

    private void shiftReference(long by) {
        referenceShift = Math.max(-MAX_REFERENCE_SHIFT_MS, Math.min(MAX_REFERENCE_SHIFT_MS, referenceShift + by));
        app.render();
    }

    void showLogs(LinearLayout body) {
        if (!logNotice.isEmpty()) app.style.below(body, app.style.label(logNotice, 16, app.palette.accent), 6, -2);
        if (app.loading) app.style.below(body, app.style.label("Loading logs…", 17, app.palette.text), 12, -2);
        else if (entries.isEmpty()) app.style.below(body, app.style.title("No saved sessions", 23), 15, -2);
        for (SessionLog.Entry entry : entries) {
            LinearLayout line = app.style.row();
            line.setPadding(app.style.dp(12), app.style.dp(4), app.style.dp(4), app.style.dp(4));
            line.setBackground(app.style.box(app.palette.panel, app.palette.border));
            app.style.share(line, app.style.title(GenDashActivity.date(entry.startedAt), 17), 1, 0, -2);
            Button view = app.style.button("View peaks", v -> openSaved(entry));
            view.setEnabled(!app.loading);
            Button delete = app.style.button("Delete", v -> confirmDelete(entry));
            delete.setEnabled(!app.loading);
            app.style.beside(line, view, 5);
            Button export = app.style.button("Export CSV to USB", v -> exportCsv(entry.id, false, "GenDash-drive-" + entry.startedAt + ".csv"));
            export.setEnabled(!app.loading && !documentBusy);
            app.style.beside(line, export, 5);
            Button reference = app.style.button("Boost check", v -> chooseReference(entry));
            reference.setEnabled(!app.loading);
            app.style.beside(line, reference, 5);
            app.style.beside(line, delete, 5);
            app.style.below(body, line, 7, -2);
        }
    }

    Page logsBack = Page.DASH;

    void openLogs() {
        if (app.page == Page.SETTINGS || app.page == Page.DASH) logsBack = app.page;
        app.runPages.leaveTimedView();
        if (app.page != Page.LOGS) entries = Collections.emptyList();
        int request = ++app.requestId;
        app.page = Page.LOGS;
        app.loading = true;
        app.render();
        final long currentLog = recorder == null ? -1 : logStartedAt;
        app.files.execute(() -> {
            List<SessionLog.Entry> found = new ArrayList<>();
            String error = null;
            try {
                for (SessionLog.Entry entry : SessionLog.list(app.directory)) if (entry.startedAt != currentLog) found.add(entry);
            } catch (IOException failure) { error = failure.getMessage(); }
            String message = error;
            app.ui.post(() -> {
                if (!app.current(Page.LOGS, request)) return;
                entries = found;
                app.loading = false;
                if (message != null) logNotice = message;
                app.render();
            });
        });
    }

    private void openSaved(SessionLog.Entry entry) {
        int request = ++app.requestId;
        app.loading = true;
        app.render();
        app.files.execute(() -> {
            try {
                SessionLog.Data data = SessionLog.read(app.directory, entry);
                app.ui.post(() -> {
                    if (!app.current(Page.LOGS, request)) return;
                    if (data.size() == 0) {
                        app.loading = false;
                        logNotice = "No complete readings in that log.";
                        app.render();
                        return;
                    }
                    app.graphPages.review = new Review(entry, data, data.peaks, 0, data.duration());
                    app.move(Page.LOG_PEAKS);
                });
            } catch (IOException failure) {
                app.ui.post(() -> {
                    if (!app.current(Page.LOGS, request)) return;
                    app.loading = false;
                    logNotice = "Could not open that log.";
                    app.render();
                });
            }
        });
    }

    private void confirmDelete(SessionLog.Entry entry) {
        app.showDialog(app.dialogBuilder().setTitle("Delete this log?")
                .setMessage(GenDashActivity.date(entry.startedAt) + " will be removed from this device.")
                .setPositiveButton("Delete", (window, selection) -> delete(entry))
                .setNegativeButton("Cancel", null));
    }

    private void delete(SessionLog.Entry entry) {
        int request = ++app.requestId;
        app.loading = true;
        app.render();
        app.files.execute(() -> {
            boolean removed = SessionLog.delete(app.directory, entry);
            app.ui.post(() -> {
                if (!app.current(Page.LOGS, request)) return;
                logNotice = removed ? "Log deleted." : "Could not delete that log.";
                openLogs();
            });
        });
    }

    void toggleLog() {
        if (samplingLog) {
            stopLog("");
        } else if (recorder == null && app.foreground) {
            logStartedAt = System.currentTimeMillis();
            logClock = SystemClock.elapsedRealtime();
            nextLogSampleAt = logClock + SessionLog.SAMPLE_MS;
            stopReason = "";
            logNotice = "";
            recorder = new Recording(app.directory, logStartedAt, result -> app.ui.post(() -> finished(result)));
            samplingLog = true;
            recorder.offer(0, app.readFrame(logClock));
            if (app.page == Page.LOGS) app.render();
            else updateRecording(logClock);
        }
    }

    void stopLog(String reason) {
        if (!samplingLog) return;
        samplingLog = false;
        stopReason = reason;
        recorder.finish();
        updateRecording(SystemClock.elapsedRealtime());
    }

    private void finished(Recording.Result result) {
        recorder = null;
        samplingLog = false;
        if (app.isDestroyed()) return;
        String notice;
        if (result.error != null) {
            notice = result.entry == null ? "Log not saved: " + result.error.getMessage()
                    : "Recording stopped early. Readable samples were saved.";
        } else notice = result.entry != null ? "Log saved." : "No vehicle samples were received, so no log was saved.";
        logNotice = stopReason + notice;
        if (app.foreground && app.page != Page.LOGS) app.toast(logNotice);
        if (app.page == Page.LOGS) openLogs();
        else updateRecording(SystemClock.elapsedRealtime());
    }

    void updateRecording(long now) {
        if (recordingClock == null) return;
        if (recordButton != null) {
            String action = samplingLog ? "Stop log" : recorder == null ? "Start log" : "Saving…";
            if (!TextUtils.equals(recordButton.getText(), action)) recordButton.setText(action);
            recordButton.setSelected(samplingLog);
            recordButton.setEnabled(recorder == null || samplingLog);
            recordButton.setTextColor(samplingLog ? app.palette.recording() : app.page == Page.SETTINGS ? app.palette.dim : app.palette.text);
        }
        long seconds = (now - logClock) / 1000;
        if (samplingLog) {
            if (recordingClock.getVisibility() != View.VISIBLE) recordingClock.setVisibility(View.VISIBLE);
            String clock = "●  " + DashTime.elapsed(seconds * 1000);
            if (!TextUtils.equals(recordingClock.getText(), clock)) recordingClock.setText(clock);
        } else recordingClock.setVisibility(View.GONE);
    }
}
