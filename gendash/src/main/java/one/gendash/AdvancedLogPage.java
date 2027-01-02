// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.os.Build;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

import one.gendash.GenDashActivity.Page;

/** Advanced Logs: records every car message to one file for USB. */
final class AdvancedLogPage {
    private final GenDashActivity app;
    SignalRecorder advancedRecorder;
    TextView advancedStatus;
    String advancedNotice;
    private final Runnable advancedTick = this::updateAdvanced;

    AdvancedLogPage(GenDashActivity app) { this.app = app; }

    private File advancedFile() { return new File(app.getFilesDir(), "signals.zip"); }

    void showAdvancedLog(LinearLayout body) {
        boolean recording = advancedRecorder != null;
        LinearLayout actions = app.style.row();
        app.style.share(actions, app.style.button(recording ? "Stop recording" : "Start recording", v -> toggleAdvanced()), 1, 0, -2);
        Button save = app.style.button("Save to USB", v -> saveAdvanced());
        save.setEnabled(!recording && advancedFile().exists());
        if (!save.isEnabled()) save.setTextColor(app.palette.dim);
        app.style.share(actions, save, 1, 8, -2);
        app.style.below(body, actions, 8, -2);
        advancedStatus = app.style.title("", 20);
        app.style.below(body, advancedStatus, 12, -2);
        LinearLayout row = null;
        for (int i = 0; i < SignalRecorder.MARKS.length; i++) {
            String mark = SignalRecorder.MARKS[i];
            if (i % 4 == 0) {
                row = app.style.row();
                app.style.below(body, row, 8, -2);
            }
            Button choice = app.style.button(mark, v -> {
                if (advancedRecorder == null) return;
                // A second tap clears it.
                advancedRecorder.mark = mark.equals(advancedRecorder.mark) ? "" : mark;
                app.render();
            });
            choice.setEnabled(recording);
            if (!recording) choice.setTextColor(app.palette.dim);
            choice.setMinimumHeight(app.style.dp(76));
            choice.setSelected(recording && mark.equals(advancedRecorder.mark));
            if (choice.isSelected()) choice.setTextColor(app.palette.accent);
            app.style.share(row, choice, 1, i % 4 == 0 ? 0 : 8, -2);
        }
        updateAdvanced();
    }

    private void updateAdvanced() {
        app.ui.removeCallbacks(advancedTick);
        if (app.page != Page.ADVANCED || advancedStatus == null) return;
        if (advancedRecorder == null) {
            advancedStatus.setText(advancedNotice != null ? advancedNotice : advancedFile().exists() ? "Recording saved · " + GenDashActivity.date(advancedFile().lastModified())
                    : "No recording");
            return;
        }
        long seconds = advancedRecorder.elapsedMs() / 1000;
        advancedStatus.setText(String.format(Locale.US, "Recording · %d:%02d · Car messages: %,d KB",
                seconds / 60, seconds % 60, advancedRecorder.messageBytes() / 1024));
        app.ui.postDelayed(advancedTick, 500);
    }

    private void toggleAdvanced() {
        if (advancedRecorder != null) { advancedRecorder.stop(); return; }
        if (!app.foreground || app.page != Page.ADVANCED || app.logPages.documentBusy) return;
        advancedNotice = null;
        android.content.Context context = app.getApplicationContext();
        SignalRecorder[] own = new SignalRecorder[1];
        own[0] = advancedRecorder = new SignalRecorder(() -> FactoryTelemetryFeed.recorderSource(context), FactoryTelemetryFeed.carMessages(), advancedFile(),
                "app=" + GenDashActivity.APP_VERSION + " firmware=" + Build.VERSION.INCREMENTAL, saved -> app.ui.post(() -> {
                    if (advancedRecorder == own[0]) advancedRecorder = null;
                    if (!saved && app.foreground) app.toast("Could not record.");
                    if (app.foreground && app.page == Page.ADVANCED) app.render();
                }));
        new Thread(advancedRecorder, "GenDash Advanced Logs").start();
        app.render();
    }

    private void saveAdvanced() {
        if (advancedRecorder != null || !app.logPages.canUseSavedFiles("saving to USB")) return;
        app.logPages.documentBusy = true;
        app.logPages.displayDocumentNotice("Saving to USB… Leave the drive inserted.");
        app.files.execute(() -> {
            String notice;
            try { notice = LogPages.usbSavedNotice(app.gearUsb.saveAdvanced(advancedFile(), () -> app.getExternalFilesDirs(null))); }
            catch (GearUsbExport.Unavailable | GearUsbExport.Failure failure) { notice = failure.getMessage() + " The recording is still in GenDash."; }
            catch (IOException | RuntimeException failure) { notice = "Could not save to USB. The recording is still in GenDash."; }
            final String result = notice;
            app.ui.post(() -> app.logPages.documentNotice(result));
        });
    }
}
