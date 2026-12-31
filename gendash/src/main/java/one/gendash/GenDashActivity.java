// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Choreographer;
import android.view.ContextThemeWrapper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.view.Gravity;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import one.gendash.AccelerationTimer.Target;
import one.gendash.DashboardPages.Dashboard;
import one.gendash.SettingsTiles.Icon;
import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

public final class GenDashActivity extends Activity implements LiveDashboard.Actions {
    private static final String NDASH_AUTHOR = "MDVibeCode7", GENDASH_AUTHOR = "Lunar-Beam";
    private enum Page { DASH, SETTINGS, CUSTOM_LOOK, RPM_REDLINE, LAYOUT, SHIFT_LIGHT, GARAGE, MY_DASH_EDIT, LOOK_SHARE, LOGS, LIVE_PEAKS, LOG_PEAKS, GRAPH, RUNS, RUN_REVIEW,
        BOOST_CHECK, WARMUP, SIGNALS, GEAR_REVIEW, OCTANE, ADVANCED, PAGES, ENGINE_CHECK, SIGNAL_RECORDER }
    private static final String PAGES_TITLE = "Dashboard Pages";
    private static final String LAYOUT_TITLE = "Gauges & Layout";

    private enum SettingsGroup {
        INDEX("GenDash Settings", null, null, null),
        CUSTOM("Customization", INDEX, "Choose the pages, gauges, colors and units.", "set_bg_display_adj_img"),
        GARAGE("Garage", INDEX, "Save named setups and share your look.", "usm_climate_icon_n_sedan_03_dis"),
        SHIFT("RPM & Shift", INDEX, "Set the redline, shift cues and monitors.", "set_etc_drivemode_comfort"),
        LOGS("Logs", INDEX, "Record drives and review saved runs.", "set_bg_adv_custombtn_img_calendar"),
        DIAGNOSTICS("Diagnostics", INDEX, "Check the signals GenDash gets from the car.", "set_bg_systeminfo_img"),
        GENERAL("General", INDEX, "App version and credits.", "set_bg_general_img"),
        THEMES("Themes & Colors", CUSTOM, "Choose the theme or your own colors.", "set_bg_theme_black"),
        MY_DASH("My Dash", CUSTOM, "Arrange a gauge page of your own.", "pro_bg_split_screen"),
        UNITS("Units & Graphs", CUSTOM, "Choose the unit for each reading.", "set_bg_unit_img"),
        TRIBUTE("Easter egg", GENERAL, "One surprise per use.", null);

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
    private SettingsGroup settingsGroup = SettingsGroup.INDEX;
    private SettingsGroup renderedSettingsGroup;
    private ScrollView settingsScroll;
    private static final Dashboard[] DASHBOARDS = Dashboard.values();
    private static final String HOME_LAYOUT = "home.layout.v1";
    private static final String MY_DASH_ENABLED = "mydash.enabled.v1";
    private static final String MY_DASH_LAYOUT = "mydash.layout.v1";
    private static final String STEERING_DIRECTION = "mydash.steering.direction.v1";
    private static final String LIVE_GRAPH_WINDOW = "live.graph.window.v1";
    private static final String GEAR_CAPTURE_BADGE = "●  VOLUNTEER DRIVE CAPTURE ON";
    private static final String MANUAL_TEST_BADGE = "●  6MT TEST RUNNING";
    private static final String OCTANE_CAPTURE_BADGE = "●  OCTANE TEST CAPTURE ON";
    private static final String OCTANE_LOG = "Octane Learning monitor";
    private static final int IMPORT_REFERENCE = 722;
    // Serialize load, save and discard across Activity recreation, not on the telemetry thread.
    private static final ExecutorService REPORT_FILES = Executors.newSingleThreadExecutor();
    // Optional metadata only. Never queue work behind a slow vendor class loader or block telemetry/file I/O.
    private static final Executor OCTANE_NAMES = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new SynchronousQueue<Runnable>());

    private static final long MAX_REFERENCE_SHIFT_MS = SessionLog.MAX_DURATION_MS;
    private static final Metric[] RUN_CHANNELS = {Metric.SPEED, Metric.RPM, Metric.BOOST, Metric.G_LONGITUDINAL, Metric.G_LATERAL};
    private static final String[] RUN_CHANNEL_LABELS = {"Speed", "RPM", "Boost", "Long. G", "Lat. G"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final PerformanceHistory recent = new PerformanceHistory();
    // Share immutable frames but keep the frequently redrawn dashboard traces short.
    private final PerformanceHistory graphHistory = LiveGraphWindow.newHistory();
    private final PerformanceHistory temperatures = new PerformanceHistory(WarmupPanel.WINDOW_MS, WarmupPanel.INTERVAL_MS);
    private final SignalHealth polledHealth = new SignalHealth();
    private final GearFeedback gearFeedback = new GearFeedback();
    private final ConfirmedDctSelector.Receipt mainReceipt = new ConfirmedDctSelector.Receipt();
    private final ConfirmedDctSelector.Receipt previewReceipt = new ConfirmedDctSelector.Receipt();
    private GearUsbExport gearUsb;

    private final Timeline.Peaks openingPeaks = new Timeline.Peaks();
    private final DashboardUnits units = new DashboardUnits();
    private final MyDashData myDashData = new MyDashData(units);
    private final AccelerationTimer acceleration = new AccelerationTimer();
    private RunHistory.Capture runCapture;
    private Target accelerationTarget = Target.MPH_60;
    private long lastAcceleration = -1;
    private FactoryTelemetryFeed car;
    private BatteryCharge charge;
    private FactoryNModeFeed engine;
    private Choreographer vsync;
    private Frame hscan = PerformanceTelemetry.vehicleUnavailable();
    private FactoryTelemetryFeed.Status carStatus = FactoryTelemetryFeed.Status.CHECKING;
    private boolean foreground;
    private long factorySpeedAt = -1; // Time of SPEED in the current HSCAN frame, not the last good sample.

    private boolean feedbackShownActive;
    private long gearSpeedAt = -1;
    private GearFeedback.Preview gearPreview;
    private int gearPreviewPage;
    private String gearNotice = "";
    private GearReportStore gearStore;
    private boolean gearLoading = true, gearWriting, gearStored;
    private String gearStoreError = "";
    private boolean refreshPending;
    private long openedAt;
    private long nextLogSampleAt;
    private long nextTempSampleAt;
    private long logClock;
    private long logStartedAt;
    private Recording recorder;
    private boolean samplingLog;
    private String stopReason = "";
    private String logNotice = "";
    private SharedPreferences preferences;
    private static final String LAST_MODE = "driveMode.last.v1";
    private DriveModeLink.Mode lastMode, displayedMode;
    private TextView modeCaption, modeValue;
    private LinearLayout modeBadge;
    private DashboardTheme theme;
    private DashboardPalette palette;
    private CustomLook customLook;
    private boolean customLookActive;
    private CustomLookEditor lookEditor;
    private int redlineRpm;
    private DashboardLayout homeLayout;
    private ShiftLab shiftLab;
    private LiveGraphWindow liveGraphWindow;
    private Runnable graphRefresh;
    private long nextGraphAt;
    private ShiftPattern shiftPattern;
    private ShiftLabEditor shiftEditor;
    private GarageProfiles garage;
    // This describes the loaded setup, not the tab's next-entry assignment.
    private boolean usingAssignedSetup;
    private GaragePanel garagePanel;
    private MyDashLayout myCanvas;
    private DashboardPages pages;
    private int steeringDirection;
    private AlertDialog steeringDirectionDialog;
    private MyDashEditor myDashEditor;
    private MyDashDraft myDashDraft; // Carries unsaved work across a rebuild of the editor page.
    private MyDashView myDashView;
    private boolean myDashSelector, myDashResults;
    private ShiftLamp myDashCue;
    private View holdProgress;
    private LookSharePanel lookShare;
    private DashStyle style;
    private File directory;
    private File runsDirectory;
    private Page page = Page.DASH;
    private Dashboard dashboard = Dashboard.STREET;
    private Page graphBack = Page.DASH;
    private Page runsBack = Page.DASH;
    private Page warmupBack = Page.SETTINGS;
    private Page signalsBack = Page.SETTINGS;
    private Page gearReviewBack = Page.ADVANCED;
    private Page octaneBack = Page.DASH;
    private List<RunHistory.Entry> runs = Collections.emptyList();
    private final List<RunHistory.Entry> selectedRuns = new ArrayList<>(2);
    private RunHistory.Entry runA, runB;
    private SessionLog.Data traceA, traceB;
    private Metric runChannel = Metric.SPEED;
    private String runsNotice = "";
    private String pendingReference;
    private boolean documentBusy;
    private SessionLog.Entry boostSession;
    private SessionLog.Data boostTrace, referenceTrace;
    private long referenceShift;
    private Review review;
    private Metric chartMetric;
    private List<SessionLog.Entry> entries = Collections.emptyList();
    private int requestId;
    private boolean loading;

    private LiveDashboard live;
    private TrackDashboard track;
    private DragDashboard drag;
    private DashboardSwipe dashboardScroll;
    private AccelerationPanel accelerationPanel;
    private WarmupPanel warmupPanel;
    private SignalPanel signalPanel;
    private OctanePreview.LivePanel octaneMonitor;
    private TextView connection;
    private static final String COLD_OIL_REMINDER = "coldOilReminder";
    private TextView oilReminder;
    private HeaderArtwork.ParkingBrake parkingBrake;
    private TextView recordingClock;
    private TextView dctStatus;
    private TextView gearCaptureBadge;
    private int gearBadgeSeconds = -1;
    private TextView gearNoticeView;
    private Button recordButton;
    private AlertDialog dialog;

    private final Choreographer.FrameCallback updateRequested = frameTimeNanos -> {
        refreshPending = false;
        if (!foreground) return;
        refreshDriveMode();
        present();
    };
    private final Runnable sample = new Runnable() {
        @Override public void run() {
            if (!foreground) return;
            long nextTick = SystemClock.uptimeMillis() + PerformanceHistory.SAMPLE_INTERVAL_MS;
            long now = SystemClock.elapsedRealtime();
            float speed = hscan.get(Metric.SPEED);
            engine.maintain(now, carStatus == FactoryTelemetryFeed.Status.LIVE
                    && PerformanceTelemetry.isSpeedSample(speed) && speed > 0.5f ? factorySpeedAt : -1);
            Frame extras = engine.readings(now);
            charge.refresh(now);
            Frame values = charge.apply(hscan.withReadingsFrom(extras), now);
            // The other screens do not draw a dashboard frame. Keep session highs independent
            // of tab choice using the existing sample, never by polling for a widget.
            if (page != Page.DASH && page != Page.MY_DASH_EDIT) {
                myDashData.update(freshMyDashPoll(now) ? values : charge.apply(extras, now), engine.temperatureSamples(), now,
                        ConfirmedDctSelector.Readout.UNAVAILABLE);
            }
            sampleGearFeedback(now);
            if (dctStatus != null) {
                String caption = engine.selectorStatus(now);
                if (!TextUtils.equals(caption, dctStatus.getText())) dctStatus.setText(caption);
            }
            long elapsed = now - openedAt;
            recent.add(elapsed, values);
            graphHistory.add(elapsed, values);
            openingPeaks.add(elapsed, values);
            if (elapsed >= nextTempSampleAt) {
                temperatures.add(elapsed, values);
                nextTempSampleAt = elapsed + WarmupPanel.INTERVAL_MS;
                if (warmupPanel != null) warmupPanel.trend(elapsed);
            }
            if (samplingLog && now >= nextLogSampleAt) {
                nextLogSampleAt += SessionLog.SAMPLE_MS;
                if (nextLogSampleAt <= now) nextLogSampleAt = now + SessionLog.SAMPLE_MS;
                long since = now - logClock;
                if (since > SessionLog.MAX_DURATION_MS) stopLog("Two-hour recording limit reached. ");
                else if (!recorder.offer(since, values)) stopLog("Log writer could not keep up. ");
            }
            if (live != null) live.updateTraces(elapsed);
            if (graphRefresh != null && now >= nextGraphAt) {
                // No faster than the trace can move by about a pixel.
                nextGraphAt = now + Math.max(250, liveGraphWindow.millis / 600);
                graphRefresh.run();
            }
            // Also check for readings that have gone stale while the feeds are quiet.
            requestRefresh();
            updateRecording(now);
            ui.postAtTime(this, nextTick);
        }
    };

    private RadioBackup radioBackup;
    private boolean radioConflictShown;
    private boolean interacted;

    private void readDisplaySettings() {
        tributeTime = RpmTribute.Duration.restore(preferences.getString(RpmTribute.TIME_KEY, null));
        tributePulse = preferences.getBoolean(RpmTribute.PULSE_KEY, false);
        garage = GarageProfiles.restore(preferences.getString(GarageProfiles.PREF, null));
        pages = DashboardPages.restore(preferences.getString(DashboardPages.KEY, null), preferences.getBoolean(MY_DASH_ENABLED, false));
        dashboard = pages.start;
        int savedDirection = preferences.getInt(STEERING_DIRECTION, 0);
        steeringDirection = Math.abs(savedDirection) == 1 ? savedDirection : 0;
        MyDashLayout restored = MyDashLayout.parse(preferences.getString(MY_DASH_LAYOUT, null));
        myCanvas = restored == null ? MyDashLayout.EMPTY : restored.shown();
        liveGraphWindow = LiveGraphWindow.restore(preferences.getString(LIVE_GRAPH_WINDOW, null));
        for (Metric metric : Metric.values()) units.set(metric, preferences.getString(unitKey(metric), ""));
        lastMode = DriveModeLink.Mode.restore(preferences.getString(LAST_MODE, null));
        engine.followDriveMode(true);
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        interacted = true;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        vsync = Choreographer.getInstance();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        preferences = getSharedPreferences("dashboard", MODE_PRIVATE);

        directory = new File(getFilesDir(), "sessions");
        runsDirectory = new File(getFilesDir(), "runs");
        gearStore = new GearReportStore(getFilesDir());
        gearUsb = new GearUsbExport(getPackageName());
        openedAt = SystemClock.elapsedRealtime();
        engine = new FactoryNModeFeed(this, ui, this::requestRefresh, gearFeedback);
        readDisplaySettings();
        car = new FactoryTelemetryFeed(this, ui, this::onFactoryReading, this::updateParkingBrake,
                () -> foreground && page == Page.DASH && hasWindowFocus());
        if (state != null) {
            int dashboardIndex = state.getInt("dashboardIndex", -1);
            if (dashboardIndex >= 0 && dashboardIndex < DASHBOARDS.length && pages.index(DASHBOARDS[dashboardIndex]) >= 0)
                dashboard = DASHBOARDS[dashboardIndex];
            pendingReference = state.getString("pendingReference");
        }
        loadDashboardAppearance();
        loadGearReport();
        radioBackup = new RadioBackup(this, preferences, new RadioBackup.Listener() {
            @Override public boolean canRestore() {
                return foreground && !interacted && !isFinishing() && page == Page.DASH
                        && dashboard == Dashboard.STREET && recorder == null && !gearFeedback.active() && dialog == null;
            }
            @Override public void restored() {
                readDisplaySettings();
                loadDashboardAppearance();
                render();
                toast("Dashboard settings restored from this radio");
            }
            @Override public void statusChanged(String status) {
                if (page == Page.SETTINGS && settingsGroup == SettingsGroup.GENERAL
                        && radioBackup.conflict() != radioConflictShown) render();
            }
        });
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("dashboardIndex", dashboard.ordinal());
        state.putString("pendingReference", pendingReference);
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        updateTributeWindow(hasWindowFocus());
        interacted = false;
        radioBackup.start();
        immersive();
        reconnect(false);
        refreshGearTools(); // Report storage can finish while this page is paused.
        ui.post(sample);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        // Split touch can give the second finger a fresh DOWN in another child.
        boolean handled = super.dispatchTouchEvent(event);
        if (event.getPointerCount() > 1 && dashboardScroll != null) dashboardScroll.cancelHold();
        return handled;
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        updateTributeWindow(hasFocus);
        if (!hasFocus) {
            clearRecordedSelector();
            car.clearParkingBrake();
            if (dashboardScroll != null) dashboardScroll.cancelHold();
            hideTribute.run();
        }
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onPause() {
        AdvancedLog token = gearFeedback.advancedScope();
        if (token != null) token.seal();
        engine.suspendRecovery();
        updateTributeWindow(false);
        hideTribute.run();
        if (dashboardScroll != null) dashboardScroll.cancelHold();
        long now = SystemClock.elapsedRealtime();
        gearFeedback.sealManualTest(now);
        foreground = false;
        charge.stop();
        if (oilReminder != null) oilReminder.setVisibility(View.GONE);
        if (parkingBrake != null) parkingBrake.showUntil(-1);
        gearFeedback.stop(now, GearFeedback.End.BACKGROUND);
        storeFinishedGearReport();
        shiftPattern.reset();
        if (shiftEditor != null) shiftEditor.stopPreview();
        vsync.removeFrameCallback(updateRequested);
        refreshPending = false;
        ui.removeCallbacks(sample);
        stopLog("Recording ended when GenDash left the foreground. ");
        clearRun();
        acceleration.lostSpeed();
        car.stop();
        lastMode();
        engine.pause();
        if (dialog != null) dialog.dismiss();
        closeSteeringDirection();
        if (garagePanel != null) garagePanel.dismiss();
        if (advancedReview()) move(Page.ADVANCED);
        if (page == Page.MY_DASH_EDIT) move(Page.DASH);
        if (page == Page.ENGINE_CHECK || page == Page.SIGNAL_RECORDER) move(Page.SETTINGS);
        super.onPause();
    }

    @Override protected void onDestroy() {
        radioBackup.close();
        if (signalRecorder != null) signalRecorder.stop();
        engine.close();
        // Give an already completed run queued for a disk write time to finish.
        files.shutdown();
        super.onDestroy();
    }

    private void reconnect(boolean manual) {
        if (!foreground) return;
        lastMode();
        shiftPattern.reset();
        hscan = PerformanceTelemetry.vehicleUnavailable();
        factorySpeedAt = -1;
        myDashData.disconnect();
        polledHealth.clear();
        clearRecordedSelector();
        if (charge != null) charge.stop();
        charge = new BatteryCharge(getApplicationContext().getClassLoader(), ui);
        engine.restart(manual);
        car.start();
        requestRefresh();
    }

    private void onFactoryReading(FactoryTelemetryFeed.Status status, Frame readings, long speedObservedAt) {
        if (!foreground) return;
        carStatus = status;
        hscan = readings;
        long now = SystemClock.elapsedRealtime();
        factorySpeedAt = speedObservedAt <= now ? speedObservedAt : -1;
        long parkObservedAt = factoryParkObservedAt(now);
        long parkedThisPollAt = dctParkFromCurrentPoll(parkObservedAt);
        // Reuse the delivered round. No new vehicle calls or sampling timer.
        if (status != FactoryTelemetryFeed.Status.CHECKING) {
            FactoryGetter.Sample battery = null;
            if (status == FactoryTelemetryFeed.Status.LIVE || status == FactoryTelemetryFeed.Status.WAITING) {
                FactoryTelemetryFeed.SelectorBatteryDetails round = car.selectorBatteryDetails(now);
                if (speedObservedAt >= 0 && round != null && round.frame == readings && round.observedAt == speedObservedAt) {
                    battery = round.battery;
                }
            } else if (status == FactoryTelemetryFeed.Status.NO_SERVICE || status == FactoryTelemetryFeed.Status.NO_LIBRARY) {
                battery = FactoryGetter.Sample.only(FactoryGetter.Status.NO_SERVICE);
            }
            charge.observe(battery, speedObservedAt, now);
        }
        gearFeedback.factoryObservation.begin(speedObservedAt, readings);
        AdvancedLog capture = gearFeedback.advancedScope();
        if (capture != null) {
            FactoryTelemetryFeed.SelectorBatteryDetails d = car.selectorBatteryDetails(now);
            boolean paired = speedObservedAt >= 0 && d != null && d.observedAt == speedObservedAt && d.frame == readings;
            if (paired) {
                capture.recordFactoryRound(now, speedObservedAt, readings, d.pedal, d.brake, d.steering,
                        d.selector.status, d.park.status, d.park.raw, d.battery.status, d.battery.raw);
            }
        }
        boolean wasActive = acceleration.active();
        float deliveredRange = Float.NaN;
        if (status == FactoryTelemetryFeed.Status.LIVE) {
            if (speedObservedAt <= now) polledHealth.observe(readings, speedObservedAt);
            if (factorySpeedAt >= 0 && PerformanceTelemetry.isSpeedSample(readings.get(Metric.SPEED))) {
                engine.feeds().observe(FeedHealth.Feed.HSCAN, factorySpeedAt);
            }
            // A missing poll can replace this one before the next frame.
            if (speedObservedAt == polledHealth.last(Metric.GEAR_SELECTOR)
                    && !gearFeedback.manualTestActive()) {
                deliveredRange = freshLegacySelector(now);
            }
        }
        engine.updateDctPreview(now, parkedThisPollAt, deliveredRange);
        if (status == FactoryTelemetryFeed.Status.LIVE) {
            if (speedObservedAt >= 0 && speedObservedAt >= gearSpeedAt && speedObservedAt <= now
                    && now - speedObservedAt < ConfirmedDctSelector.DISPLAY_AGE_MS
                    && PerformanceTelemetry.isSpeedSample(readings.get(Metric.SPEED))) gearSpeedAt = speedObservedAt;
            if (parkObservedAt >= 0) engine.observePark(now);
            acceleration.onSpeed(speedObservedAt, readings.get(Metric.SPEED), now);
            if (wasActive && runCapture != null && (acceleration.active() || acceleration.completedMs() >= 0)) {
                runCapture.observe(acceleration, speedObservedAt, readFrame(now));
            }
        } else acceleration.lostSpeed();
        if (wasActive && acceleration.completedMs() >= 0) {
            lastAcceleration = acceleration.completedMs();
            preferences.edit().putLong(accelerationKey(), lastAcceleration).apply();
            if (runCapture != null) saveRun(runCapture.finish(acceleration));
        }
        if (!acceleration.active()) runCapture = null;
        requestRefresh();
    }

    private void requestRefresh() {
        if (foreground && (page == Page.DASH || page == Page.MY_DASH_EDIT || accelerationPanel != null || warmupPanel != null
                || signalPanel != null || octaneMonitor != null) && !refreshPending) {
            refreshPending = true;
            vsync.postFrameCallback(updateRequested);
        }
    }


    private Frame readFrame(long now) { return charge.apply(hscan.withReadingsFrom(engine.readings(now)), now); }

    private void present() {
        if (!foreground) return;
        if (octaneMonitor != null) {
            octaneMonitor.show(engine.octaneContext(hscan, carStatus == FactoryTelemetryFeed.Status.LIVE ? factorySpeedAt : -1));
            return;
        }
        FactoryNModeFeed.DashboardFrame dash = page == Page.DASH || page == Page.MY_DASH_EDIT
                ? engine.dashboard(page == Page.DASH && shiftLab.enabled, shiftPattern, hscan.get(Metric.RPM), factorySpeedAt) : null;
        long now = dash == null ? SystemClock.elapsedRealtime() : dash.at;
        if (accelerationPanel != null) {
            acceleration.tick(now);
            if (!acceleration.active()) runCapture = null;
            accelerationPanel.present(acceleration, accelerationTarget, runCapture, lastAcceleration, now);
        }
        if (warmupPanel != null) { warmupPanel.show(engine.temperatureSamples(), now); return; }
        if (signalPanel != null) { signalPanel.show(now, hscan, polledHealth, carStatus, engine, engine.feeds(), charge.current(now)); return; }
        if (dash == null) return;
        if (page == Page.DASH && tributeLayer != null && hasWindowFocus()) updateTribute(dash);
        Frame values = charge.apply(hscan.withReadingsFrom(dash.readings), now);
        mainReceipt.clear();
        previewReceipt.clear();
        boolean showSelector = live != null || track != null || myDashEditor != null
                || (myDashView != null && myDashSelector);
        float legacy = showSelector ? freshLegacySelector(now) : Float.NaN;
        ConfirmedDctSelector.Readout selector = showSelector
                ? engine.displaySelector(now, legacy, factoryParkConfirmed(now), mainReceipt) : ConfirmedDctSelector.Readout.UNAVAILABLE;
        DctSelectorPreview.Sample preview = showSelector && !gearFeedback.manualTestActive()
                ? engine.dctPreview(now, legacy, previewReceipt) : DctSelectorPreview.Sample.OFF;
        boolean hasSelector = selector != ConfirmedDctSelector.Readout.UNAVAILABLE;
        boolean hasPreview = preview != DctSelectorPreview.Sample.OFF && preview != DctSelectorPreview.Sample.UNAVAILABLE;
        // Street and Track need the original qualification even when main owns the graph.
        if (live != null) live.previewSelector(preview);
        if (track != null) track.previewSelector(preview);
        // Agreement keeps the main graph and ink, but both receipts still qualify the displayed label.
        if (hasSelector && hasPreview && selector.label.equals(preview.label)) preview = DctSelectorPreview.Sample.OFF;
        ConfirmedDctSelector.Readout shownSelector = selector.inGear(car.gear(), car.manualShifting());
        ConfirmedDctSelector.Readout displayedSelector = MyDashData.displayedSelector(shownSelector, preview);
        Frame fresh = freshMyDashPoll(now) ? values : charge.apply(dash.readings, now);
        myDashData.update(fresh, dash.temperatures, now, displayedSelector);
        if (myDashEditor != null) {
            myDashEditor.show(myDashData);
            return;
        }
        openingPeaks.add(now - openedAt, values);
        // Restrict new My Dash HSCAN instruments to the current delivered poll; never clear the independent N Mode frame.
        Frame visibleValues = myDashView != null ? fresh : values;
        boolean hasReadings = visibleValues.hasReadings() || (myDashView != null
                ? displayedSelector != ConfirmedDctSelector.Readout.UNAVAILABLE : hasSelector || hasPreview);
        if (!hasReadings) {
            String state = carStatus == FactoryTelemetryFeed.Status.CHECKING ? "○  Connecting" : "○  No vehicle data";
            if (!TextUtils.equals(connection.getText(), state)) connection.setText(state);
        }
        connection.setVisibility(hasReadings ? View.GONE : View.VISIBLE);
        updateParkingBrake();
        // The dashboard frame contains fresh oil only, unlike the last-known gauge readout.
        if (oilReminder != null) oilReminder.setVisibility(dash.readings.hasColdOil() ? View.VISIBLE : View.GONE);
        ShiftPattern.Cue shift = dash.cue;
        if (live != null) {
            live.show(values, openingPeaks, dash.temperatures, now, shift, shownSelector);
        }
        if (track != null) {
            track.show(values, openingPeaks.high(Metric.SPEED), dash.temperatures, now, shift, shownSelector);
        }
        if (drag != null) drag.show(values, shift);
        if (myDashView != null) {
            myDashView.show(myDashData);
            if (myDashCue != null) myDashCue.show(shift);
        }
        // Keep the dashboard live underneath, but record only a selector the user can see.
        if (tributeLayer != null && tributeLayer.getParent() != null) return;
        if (showSelector) {
            AdvancedLog token = gearFeedback.advancedScope();
            if (token != null) {
                if (!selectorVisible()) {
                    token.hideDisplay();
                    return;
                }
                boolean paired = !Float.isNaN(legacy) && factorySpeedAt == polledHealth.last(Metric.GEAR_SELECTOR)
                        && ConfirmedDctSelector.Readout.position(legacy) == selector;
                token.display(now, selector, preview, paired ? factorySpeedAt : -1, mainReceipt, previewReceipt);
            }
        }
    }

    /** The car reports a mode only when it changes, so keep the last one, also after a restart. */
    private DriveModeLink.Mode lastMode() {
        DriveModeLink.Mode mode = engine.driveMode();
        if (mode != null && mode != lastMode) {
            lastMode = mode;
            preferences.edit().putString(LAST_MODE, mode.name()).apply();
        }
        return lastMode;
    }

    private void refreshDriveMode() {
        if (page != Page.DASH) return;
        DriveModeLink.Mode mode = lastMode();
        if (displayedMode == mode) return;
        displayedMode = mode;
        updateModeBadge();
    }

    private void updateModeBadge() {
        if (modeValue == null) return;
        modeCaption.setText(displayedMode == null ? "Mode" : "Last mode");
        modeValue.setText(displayedMode == null ? "—" : displayedMode.title);
        // On API 19, setText can skip layout for MATCH_PARENT labels. Remeasure both so the badge can grow or shrink.
        modeCaption.requestLayout();
        modeValue.requestLayout();
        modeBadge.setContentDescription((displayedMode == null ? "Drive mode unavailable" : "Last drive mode: " + displayedMode.title)
                + " · Exit GenDash");
    }

    private void render() {
        if (page == Page.MY_DASH_EDIT && myDashEditor != null) {
            // A same-page rebuild replaces the view, not the work.
            myDashDraft = myDashEditor.snapshot();
            requestId++;
        }
        updateTributeWindow(hasWindowFocus());
        if (page != Page.DASH) hideTribute.run();
        if (dashboardScroll != null) dashboardScroll.cancelHold();
        closeSteeringDirection();
        int settingsY = page == Page.SETTINGS && settingsScroll != null && renderedSettingsGroup == settingsGroup
                ? settingsScroll.getScrollY() : 0;
        settingsScroll = null;
        CustomLook pendingLook = page == Page.CUSTOM_LOOK && lookEditor != null ? lookEditor.look() : null;
        lookEditor = null;
        modeValue = modeCaption = null;
        modeBadge = null;
        displayedMode = lastMode();
        palette = customLookActive ? customLook.palette() : DashboardPalette.preset(theme);
        boolean settingsControls = page != Page.DASH && page != Page.MY_DASH_EDIT
                && page != Page.GRAPH && page != Page.LIVE_PEAKS && page != Page.LOG_PEAKS
                && page != Page.RUN_REVIEW && page != Page.RUNS;
        style = new DashStyle(this, palette, redlineRpm, shiftLab, settingsControls);
        if (shiftEditor != null) shiftEditor.stopPreview();
        shiftEditor = null;
        if (garagePanel != null) garagePanel.dismiss();
        if (myDashEditor != null) myDashEditor.dismiss();
        garagePanel = null;
        myDashEditor = null;
        lookShare = null;
        myDashView = null;
        myDashCue = null;
        holdProgress = null;
        clearRecordedSelector();
        live = null;
        track = null;
        drag = null;
        dashboardScroll = null;
        accelerationPanel = null;
        warmupPanel = null;
        signalPanel = null;
        graphRefresh = null;
        octaneMonitor = null;
        connection = oilReminder = null;
        if (parkingBrake != null && page != Page.DASH) car.clearParkingBrake();
        parkingBrake = null;
        recordButton = null;
        recordingClock = null;
        dctStatus = null;
        gearCaptureBadge = null;
        gearNoticeView = advancedStatus = null;
        boolean narrow = getResources().getConfiguration().screenWidthDp < 820;
        boolean dashboard = page == Page.DASH;
        LinearLayout screen = style.column();
        // The factory page frame: status bar, title bar, then a menu, a list and a picture with a short description.
        boolean menu = page == Page.SETTINGS && settingsGroup != SettingsGroup.INDEX && !narrow;
        boolean picture = getResources().getConfiguration().screenWidthDp >= 1200 && settingsGroup.art != null
                && (menu && settingsGroup != SettingsGroup.UNITS || page == Page.RPM_REDLINE || page == Page.GARAGE || page == Page.LOOK_SHARE);
        screen.setBackground(style.backdrop(menu, picture));
        int inset = style.dp(narrow ? 10 : dashboard ? 22 : 17);
        boolean framed = !dashboard && !narrow && page != Page.MY_DASH_EDIT;
        if (dashboard) {
            screen.addView(dashboardHeader(narrow, inset), new LinearLayout.LayoutParams(-1, -2));
        } else if (framed) {
            screen.addView(pageHeader(false), new LinearLayout.LayoutParams(-1, -2));
        } else {
            screen.setPadding(inset, style.dp(5), inset, style.dp(6));
            screen.addView(pageHeader(narrow), new LinearLayout.LayoutParams(-1, -2));
            if (narrow || page == Page.MY_DASH_EDIT) style.below(screen, style.rule(palette.border), 5, 1);
        }

        if (dashboard) {
            int index = pages.index(this.dashboard);
            DashboardPages navigation = pages;
            dashboardScroll = new DashboardSwipe(this, style, index, navigation.count(), direction -> {
                if (navigation == pages && pages.index(this.dashboard) == index)
                    selectDashboard(navigation.at(index + direction));
            }, this::clearHiddenSelector);
        }
        ScrollView scroll = dashboard ? dashboardScroll : new ScrollView(this);
        if (page == Page.SETTINGS) {
            renderedSettingsGroup = settingsGroup;
            settingsScroll = scroll;
            if (settingsY > 0) scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    view.removeOnLayoutChangeListener(this);
                    if (settingsScroll == view) scroll.scrollTo(0, settingsY);
                }
            });
        }
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(page != Page.DASH);
        scroll.setScrollbarFadingEnabled(false);
        if (menu || picture) {
            LinearLayout panes = style.row();
            panes.setBaselineAligned(false);
            if (menu) {
                panes.addView(settingsMenu(), new LinearLayout.LayoutParams(style.dp(250), -1));
                panes.addView(style.rule(palette.track), new LinearLayout.LayoutParams(style.dp(2), -1));
            }
            style.share(panes, scroll, 1, 0, -1);
            if (picture) {
                panes.addView(style.rule(palette.track), new LinearLayout.LayoutParams(style.dp(2), -1));
                panes.addView(settingsPicture(), new LinearLayout.LayoutParams(style.dp(424), -1));
            }
            style.fill(screen, panes);
        } else style.fill(screen, scroll);
        LinearLayout body = style.column();
        int side = menu ? 0 : dashboard || framed ? inset : 0;
        body.setPadding(side, style.dp(menu ? 0 : 8), side, style.dp(6));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        switch (page) {
            case DASH:
                if (this.dashboard == Dashboard.STREET) {
                    live = new LiveDashboard(this, style, units, recent, homeLayout, this);
                    style.below(body, live, 0, -2);
                } else if (this.dashboard == Dashboard.TRACK) {
                    track = new TrackDashboard(this, style, units, this);
                    style.below(body, track, 0, -2);
                } else if (this.dashboard == Dashboard.DRAG) {
                    lastAcceleration = preferences.getLong(accelerationKey(), -1);
                    drag = new DragDashboard(this, style, units, narrow, this::chooseAcceleration, this::handleRunAction,
                            this::browseTimedRuns);
                    accelerationPanel = drag.timer;
                    style.below(body, drag, 0, -2);
                } else showMyDash(body);
                scroll.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                    if (dashboardScroll != view) return;
                    clearHiddenSelector();
                    if (b - t == oldB - oldT) return;
                    int available = b - t - scroll.getPaddingTop() - scroll.getPaddingBottom()
                            - body.getPaddingTop() - body.getPaddingBottom();
                    // Do not request another layout from inside the current layout pass.
                    view.post(() -> {
                        if (dashboardScroll != view) return;
                        if (live != null) live.useViewport(available);
                        if (track != null) track.useViewport(available);
                    });
                });
                break;
            case SETTINGS:
                showSettings(body);
                if (menu) joinRows(body);
                break;
            case PAGES: showPages(body); break;
            case ENGINE_CHECK: showEngineCheck(body); break;
            case SIGNAL_RECORDER: showSignalRecorder(body); break;
            case CUSTOM_LOOK: showCustomLook(body, narrow, pendingLook); break;
            case RPM_REDLINE: showRpmRedline(body); break;
            case SHIFT_LIGHT: showShiftLab(body, narrow); break;
            case GARAGE: showGarage(body); break;
            case MY_DASH_EDIT: style.below(body, myDashEditor, 0, -2); break;
            case LOOK_SHARE: showShareLook(body); break;
            case LAYOUT: showLayout(body, narrow); break;
            case LOGS: showLogs(body); break;
            case LIVE_PEAKS: case LOG_PEAKS: showPeakTable(body, narrow); break;
            case GRAPH: showGraph(body); break;
            case RUNS: showRuns(body); break;
            case RUN_REVIEW: showRunReview(body); break;
            case BOOST_CHECK: showBoostCheck(body); break;
            case WARMUP:
                warmupPanel = new WarmupPanel(this, style, units, temperatures, narrow);
                style.fill(body, warmupPanel);
                warmupPanel.trend(SystemClock.elapsedRealtime() - openedAt);
                break;
            case SIGNALS:
                signalPanel = new SignalPanel(this, style, units, narrow, this::openLogs, () -> openAdvanced(Page.SIGNALS));
                style.below(body, signalPanel, 0, -2);
                break;
            case GEAR_REVIEW: showGearReview(body); break;
            case ADVANCED: showAdvanced(body); break;
            case OCTANE: showOctaneLog(body); break;
        }
        setContentView(screen);
        if (myDashEditor != null || (myDashView != null && myDashResults)) refreshMyDashRuns();
        long now = SystemClock.elapsedRealtime();
        if (live != null) live.updateTraces(now - openedAt);
        present();
        updateRecording(now);
    }

    private LinearLayout dashboardHeader(boolean narrow, int inset) {
        DashStyle bar = new DashStyle(this, palette, redlineRpm);
        boolean showTabs = pages.count() > 1;
        boolean inlineTabs = showTabs && getResources().getConfiguration().screenWidthDp >= (pages.count() == 4 ? 1220 : 1120);
        LinearLayout strip = bar.column();
        strip.setPadding(inset, bar.dp(7), inset, 0);
        strip.setBackgroundColor(bar.theme.background);
        LinearLayout tabs = showTabs ? dashboardTabs(bar, inlineTabs) : null;
        LinearLayout badge = bar.column();
        badge.setGravity(Gravity.CENTER_VERTICAL);
        badge.setMinimumHeight(bar.dp(48));
        badge.setFocusable(true);
        badge.setOnClickListener(v -> finish());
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
        if (preferences.getBoolean(COLD_OIL_REMINDER, false)) {
            oilReminder = bar.label("Cold oil", 13, bar.theme.dim);
            oilReminder.setVisibility(View.GONE);
        }
        View after = new View(this);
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
            bar.share(header, new View(this), 1, 0, 1);
            if (inlineTabs) {
                bar.beside(header, tabs, 0);
                bar.share(header, new View(this), 1, 0, 1);
            }
            bar.beside(header, clock, 0);
            bar.share(header, after, 1, 0, 1);
            bar.beside(header, connection, 7);
            if (oilReminder != null) bar.beside(header, oilReminder, 10);
        }
        if (dashboard == Dashboard.MY_DASH && shiftLab.enabled) {
            myDashCue = new ShiftLamp(this, bar);
            myDashCue.configure(shiftLab);
            bar.beside(header, myDashCue, 5);
        }
        addRecordingTimer(header, bar);
        View settings = new HeaderArtwork.SettingsGear(this, bar);
        bar.action(settings, v -> openSettingsGroup(SettingsGroup.INDEX));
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
        gearCaptureBadge = bar.label(GEAR_CAPTURE_BADGE, 13, bar.theme.recording());
        gearBadgeSeconds = -1;
        updateGearCaptureBadge(SystemClock.elapsedRealtime());
        bar.below(strip, gearCaptureBadge, 3, -2);
        // Use the existing separator margin for feedback, not the placement grid.
        if (dashboard == Dashboard.MY_DASH) {
            holdProgress = new View(this);
            holdProgress.setBackgroundColor(bar.theme.accent);
            bar.below(strip, holdProgress, 4, 2);
        }
        bar.below(strip, bar.rule(bar.theme.border), holdProgress == null ? 6 : 0, 1);
        return strip;
    }

    /** Keeps the time in the middle of the screen, and the page buttons halfway between the drive mode and the clock. */
    private LinearLayout dashboardRow(View mode, View tabs, View clock, View time, View after) {
        int gap = style.dp(12);
        LinearLayout row = new LinearLayout(this) {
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
        LinearLayout row = new LinearLayout(this) {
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

    private void updateParkingBrake() {
        if (parkingBrake == null) return;
        long now = SystemClock.elapsedRealtime();
        parkingBrake.showUntil(car.parkingBrakeApplied(now) ? car.parkingBrakeDeadline() : -1);
    }

    private static final int BAR_HEIGHT = 60;

    /** The time in the middle of the bar with the date after it, as on the factory screen. */
    private LinearLayout statusClock(DashStyle bar) {
        LinearLayout group = bar.row();
        TextClock time = dashboardClock(bar, false);
        time.setTextSize(page == Page.DASH ? 32 : 40);
        bar.beside(group, time, 0);
        bar.beside(group, statusDate(bar), 16);
        if (page == Page.DASH) {
            parkingBrake = new HeaderArtwork.ParkingBrake(this, bar);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(bar.dp(33), bar.dp(26));
            size.leftMargin = bar.dp(16);
            group.addView(parkingBrake, size);
        }
        return group;
    }

    private TextClock statusDate(DashStyle bar) {
        TextClock day = new TextClock(this);
        day.setTypeface(DashStyle.LABEL);
        day.setTextColor(bar.theme.text);
        day.setTextSize(page == Page.DASH ? 23 : 29);
        day.setSingleLine(true);
        day.setIncludeFontPadding(false);
        // May is a whole word, so it takes no period.
        String pattern = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) == java.util.Calendar.MAY ? "EEE, MMM d" : "EEE, MMM. d";
        day.setFormat12Hour(pattern);
        day.setFormat24Hour(pattern);
        return day;
    }

    private void addBarIcon(LinearLayout row, HeaderArtwork.BarIcon.Kind kind, Runnable action) {
        View icon = new HeaderArtwork.BarIcon(this, style, kind);
        icon.setBackground(style.flatIcon());
        icon.setOnClickListener(v -> action.run());
        row.addView(icon, new LinearLayout.LayoutParams(style.dp(128), style.dp(BAR_HEIGHT)));
    }

    /** The factory status bar and title bar, on every page except the dashboards. */
    private LinearLayout factoryHeader(LinearLayout actions) {
        View before = new View(this), after = new View(this);
        LinearLayout clock = statusClock(style);
        LinearLayout bar = centeredRow(clock, clock.getChildAt(0), before, after);
        bar.setPadding(style.dp(8), 0, 0, 0);
        bar.setBackgroundColor(palette.background);
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.BACK, this::onBackPressed);
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.HOME, () -> move(Page.DASH));
        addBarIcon(bar, HeaderArtwork.BarIcon.Kind.MENU, () -> openSettingsGroup(SettingsGroup.INDEX));
        style.share(bar, before, 1, 0, 1);
        style.beside(bar, clock, 0);
        style.share(bar, after, 1, 0, 1);
        android.widget.FrameLayout strip = new android.widget.FrameLayout(this);
        strip.setBackground(style.titleBar());
        TextView title = style.title(pageTitle(), 28);
        strip.addView(title, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        // Title bar buttons start at the left edge and fill the bar.
        for (int i = 0; i < actions.getChildCount(); i++) {
            View action = actions.getChildAt(i);
            if (action instanceof Button) action.getLayoutParams().height = style.dp(BAR_HEIGHT);
        }
        strip.addView(actions, new android.widget.FrameLayout.LayoutParams(-2, -1, Gravity.START));
        LinearLayout header = style.column();
        style.below(header, bar, 0, BAR_HEIGHT);
        style.below(header, strip, 0, BAR_HEIGHT);
        return header;
    }

    private void addDashboardClock(LinearLayout row, DashStyle bar) {
        bar.beside(row, dashboardClock(bar, true), 13);
        parkingBrake = new HeaderArtwork.ParkingBrake(this, bar);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(bar.dp(29), bar.dp(26));
        size.leftMargin = bar.dp(7);
        row.addView(parkingBrake, size);
    }

    private TextClock dashboardClock(DashStyle bar, boolean narrow) {
        // The platform follows local time and the 12/24-hour setting, independently of telemetry.
        TextClock time = new TextClock(this);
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
        for (int i = 0; i < pages.count(); i++) {
            Dashboard choice = pages.at(i);
            Button button = bar.button(choice.label, v -> selectDashboard(choice));
            button.setSelected(dashboard == choice);
            button.setTextColor(dashboard == choice ? bar.theme.accent : bar.theme.text);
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

    private void selectDashboard(Dashboard choice) {
        if (page != Page.DASH || choice == dashboard || pages.index(choice) < 0) return;
        int direction = Integer.signum(pages.index(choice) - pages.index(dashboard));
        leaveTimedView();
        dashboard = choice;
        loadDashboardAppearance();
        render();
        dashboardScroll.slideIn(direction);
    }

    private LinearLayout pageHeader(boolean narrow) {
        if (page == Page.MY_DASH_EDIT) {
            myDashEditor = createMyDashEditor();
            LinearLayout tools = myDashEditor.toolbar(pageTitle(), narrow);
            if (recorder != null) addRecordingTimer(tools, style);
            return tools;
        }
        LinearLayout header = style.row();
        if (narrow) {
            style.beside(header, style.button("‹ Back", v -> onBackPressed()), 0);
            style.share(header, style.title(pageTitle(), 25), 1, 12, -2);
        }
        if (page == Page.PAGES) {
            style.beside(header, style.button("My Dash only", v -> savePages(pages.onlyMyDash())), 5);
            style.beside(header, style.button("Reset pages", v -> savePages(DashboardPages.defaults(false))), 5);
        }
        if (page == Page.CUSTOM_LOOK) style.beside(header, style.button("Save look", v -> saveCustomLook()), 6);
        if (recorder != null || page == Page.SETTINGS && settingsGroup == SettingsGroup.LOGS)
            addRecordingTimer(header, style);
        if (page == Page.GRAPH) {
            style.beside(header, style.button("All peaks", v -> move(review.saved() ? Page.LOG_PEAKS : Page.LIVE_PEAKS)), 6);
        }
        if (page == Page.LIVE_PEAKS) style.beside(header, style.button("Refresh", v -> { review = liveReview(); render(); }), 6);
        if (page == Page.LOGS) {
            style.beside(header, style.button("Run history", v -> browseTimedRuns()), 6);
        }
        if (page == Page.WARMUP) style.beside(header, style.button("Signal check", v -> openSignals(Page.WARMUP)), 6);
        if (page == Page.SIGNALS) style.beside(header, style.button("Selector & 12V details", v -> openSelectorBatteryDetails()), 6);
        return narrow ? header : factoryHeader(header);
    }

    private void addRecordingTimer(LinearLayout header, DashStyle chrome) {
        recordingClock = chrome.label("", 14, chrome.theme.recording());
        chrome.beside(header, recordingClock, 8);
    }

    private final RpmTribute tribute = new RpmTribute();
    private RpmTribute.Duration tributeTime = RpmTribute.Duration.STANDARD;
    private boolean tributePulse;
    private long tributeUntil;
    private TributeLayer tributeLayer;
    private final Runnable hideTribute = this::clearTribute;
    private void updateTributeWindow(boolean focused) {
        tribute.dashboard(foreground && page == Page.DASH && focused, SystemClock.elapsedRealtimeNanos());
    }

    private void clearTribute() {
        ui.removeCallbacks(hideTribute);
        tributeUntil = 0;
        if (tributeLayer == null) return;
        tributeLayer.setPulseDeadline(0);
        if (tributeLayer.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)tributeLayer.getParent()).removeView(tributeLayer);
        if (!tribute.armed()) tributeLayer = null;
    }

    private void updateTribute(FactoryNModeFeed.DashboardFrame dash) {
        long now = dash.at;
        if (tribute.accept(dash.tributeNs)) {
            if (dashboardScroll != null) dashboardScroll.cancelHold();
            tributeUntil = now + tributeTime.ms;
            ui.postDelayed(hideTribute, tributeUntil - SystemClock.elapsedRealtime());
            if (tributePulse) {
                tributeLayer.setPulseDeadline(tributeUntil);
                tributeLayer.startPulse(now);
            }
        }
        if (tributeUntil == 0) return;
        if (SystemClock.elapsedRealtime() >= tributeUntil) {
            clearTribute();
            return;
        }
        float speed = freshMyDashPoll(now) ? hscan.get(Metric.SPEED) : Float.NaN;
        float revs = dash.rpmAt >= 0 && dash.rpmAt <= now && now - dash.rpmAt < 500
                ? hscan.withReadingsFrom(dash.readings).get(Metric.RPM) : Float.NaN;
        tributeLayer.display(units.get(Metric.SPEED), speed, revs, shiftLab, dash.cue, samplingLog);
        // Stay inside GenDash. An automatic theme change can rebuild this activity's content.
        if (tributeLayer.getParent() == null) {
            clearRecordedSelector();
            addContentView(tributeLayer, new android.view.ViewGroup.LayoutParams(-1, -1));
        }
    }

    private void showTributeSettings(LinearLayout body) {
        LinearLayout switches = style.row();
        style.below(body, switches, 8, -2);
        Button arm = settingsButton("Easter egg: " + (tribute.armed() ? "On" : "Off"), v -> {
            if (!foreground) return;
            // Decode only while opting in, not on the live tachometer path.
            tributeLayer = tribute.armed() ? null : new TributeLayer(this, style, tributePulse);
            tribute.toggle(SystemClock.elapsedRealtimeNanos());
            render();
        });
        arm.setSelected(tribute.armed());
        if (tribute.armed()) arm.setTextColor(palette.accent);
        style.share(switches, arm, 1, 0, -2);
        Button pulse = settingsButton("Color pulse: " + (tributePulse ? "On" : "Off"), v -> {
            if (!canSetTributeStyle()) return;
            tributePulse = !tributePulse;
            if (tributeLayer != null) tributeLayer.preparePulse(tributePulse);
            preferences.edit().putBoolean(RpmTribute.PULSE_KEY, tributePulse).apply();
            render();
        });
        pulse.setSelected(tributePulse);
        if (tributePulse) pulse.setTextColor(palette.accent);
        style.share(switches, pulse, 1, 8, -2);
        style.below(body, style.title("Duration", 20), 13, -2);
        LinearLayout choices = style.row();
        style.below(body, choices, 6, -2);
        for (RpmTribute.Duration duration : RpmTribute.Duration.values()) {
            Button choice = style.button(duration.label, v -> {
                if (!canSetTributeStyle() || duration == tributeTime) return;
                tributeTime = duration;
                preferences.edit().putString(RpmTribute.TIME_KEY, duration.name()).apply();
                render();
            });
            choice.setSelected(tributeTime == duration);
            if (choice.isSelected()) choice.setTextColor(palette.accent);
            style.share(choices, choice, 1, choices.getChildCount() == 0 ? 0 : 6, -2);
        }
    }

    private boolean canSetTributeStyle() {
        return page == Page.SETTINGS && settingsGroup == SettingsGroup.TRIBUTE && hasWindowFocus();
    }

    private void showLogSettings(LinearLayout body) {
        recordButton = settingsButton("Start log", v -> toggleLog());
        style.below(body, recordButton, 0, -2);
        style.below(body, settingsButton("Saved drives  ›", v -> openLogs()), 8, -2);
        style.below(body, settingsButton("Run history  ›", v -> browseTimedRuns()), 7, -2);
        style.below(body, settingsButton("Signal recorder  ›", v -> move(Page.SIGNAL_RECORDER)), 7, -2);
    }

    private String pageTitle() {
        switch (page) {
            case SETTINGS: return settingsGroup.title;
            case PAGES: return PAGES_TITLE;
            case ENGINE_CHECK: return "Engine signal check";
            case SIGNAL_RECORDER: return "Signal recorder";
            case CUSTOM_LOOK: return "Custom Look";
            case RPM_REDLINE: return "RPM redline";
            case SHIFT_LIGHT: return "Shift Lab";
            case GARAGE: return "Garage profiles";
            case MY_DASH_EDIT: return "Edit My Dash";
            case LOOK_SHARE: return "Share a Look";
            case LAYOUT: return LAYOUT_TITLE;
            case LOGS: return "Drive logs";
            case LIVE_PEAKS: return "Live peaks";
            case LOG_PEAKS: return "Session peaks";
            case GRAPH: return chartMetric.label;
            case RUNS: return "Run history";
            case RUN_REVIEW: return runB == null ? "Run review" : "Compare runs";
            case BOOST_CHECK: return "Boost reference check";
            case WARMUP: return "Warm-up";
            case SIGNALS: return "Signal check";
            case ADVANCED: return "Advanced Logs";
            case GEAR_REVIEW: return AdvancedLog.isV9(gearFeedback.text()) ? "Review Advanced Logs"
                        : AdvancedLog.isV8(gearFeedback.text()) ? "Review Advanced Logs V8"
                        : AdvancedLog.isV7(gearFeedback.text()) ? "Review Advanced Logs V7"
                    : AdvancedLog.isUnified(gearFeedback.text()) ? "Review Advanced Logs V6" : "Review saved report";
            case OCTANE: return OCTANE_LOG;
            default: return "GenDash";
        }
    }

    private String accelerationKey() { return "timer.last." + accelerationTarget.name(); }

    private void chooseAcceleration(Target target) {
        if (!foreground || acceleration.active() || target == accelerationTarget) return;
        accelerationTarget = target;
        clearRun();
        lastAcceleration = preferences.getLong(accelerationKey(), -1);
        present();
    }

    private void handleRunAction(AccelerationPanel panel, RunHistory.Capture attempt) {
        // A poll can end the attempt before the next draw replaces its Cancel button.
        boolean cancel = attempt != null;
        if (!foreground || panel != accelerationPanel || attempt != runCapture || cancel != acceleration.active()) return;
        long now = SystemClock.elapsedRealtime();
        if (cancel) clearRun();
        else if (acceleration.arm(accelerationTarget, now)) {
            runCapture = new RunHistory.Capture(accelerationTarget, System.currentTimeMillis());
            runCapture.observe(acceleration, acceleration.observedSpeedAt(), readFrame(now));
        }
        present();
    }

    private void clearRun() { runCapture = null; acceleration.reset(); }

    private void leaveTimedView() {
        if (accelerationPanel != null) clearRun();
    }

    private void browseTimedRuns() {
        if (acceleration.active()) { toast("Cancel the current run first."); return; }
        openRuns(page);
    }

    private void saveRun(RunHistory.Completed completed) {
        runsNotice = "";
        files.execute(() -> {
            try { RunHistory.save(runsDirectory, completed); }
            catch (IOException failure) {
                ui.post(() -> {
                    if (isDestroyed()) return;
                    runsNotice = failure.getMessage();
                    if (page == Page.RUNS) render();
                    else if (foreground) toast("The time was saved, but the run was not archived: " + runsNotice);
                });
            }
        });
    }

    private void openRuns(Page back) {
        runsBack = back;
        runs = Collections.emptyList();
        selectedRuns.clear();
        reloadRuns();
    }

    private void reloadRuns() {
        leaveTimedView();
        int request = ++requestId;
        page = Page.RUNS;
        loading = true;
        render();
        files.execute(() -> {
            try {
                List<RunHistory.Entry> found = RunHistory.list(runsDirectory);
                ui.post(() -> {
                    if (!current(Page.RUNS, request)) return;
                    runs = found;
                    loading = false;
                    render();
                });
            } catch (IOException failure) { ui.post(() -> runFailure(request, failure)); }
        });
    }

    private void runFailure(int request, IOException failure) {
        if (!current(Page.RUNS, request)) return;
        runsNotice = failure.getMessage();
        loading = false;
        render();
    }

    private void showRuns(LinearLayout body) {
        LinearLayout toolbar = style.row();
        style.share(toolbar, style.label(loading ? "Loading runs…" : runs.size() + " / " + RunHistory.LIMIT + " saved  ·  "
                + selectedRuns.size() + " selected", 16, palette.dim), 1, 0, -2);
        Button compare = style.button("Compare 2 runs", v -> reviewRuns(selectedRuns.get(0), selectedRuns.get(1)));
        compare.setEnabled(!loading && selectedRuns.size() == 2);
        style.beside(toolbar, compare, 6);
        style.below(body, toolbar, 5, -2);
        if (!runsNotice.isEmpty()) style.below(body, style.label(runsNotice, 16, palette.accent), 6, -2);
        if (!loading && runs.isEmpty()) style.below(body, style.title("No saved runs", 21), 13, -2);
        for (RunHistory.Entry entry : runs) {
            LinearLayout row = style.row();
            row.setPadding(style.dp(12), style.dp(5), style.dp(5), style.dp(5));
            row.setBackground(style.box(palette.panel, palette.border));
            LinearLayout detail = style.column();
            detail.addView(style.title(runTitle(entry), 19));
            style.below(detail, style.label(date(entry.startedAt), 14, palette.dim), 3, -2);
            if (entry.feet60Ms >= 0) style.below(detail, style.label(runSplits(entry), 14, palette.dim), 3, -2);
            style.share(row, detail, 1, 0, -2);
            int index = selectedRun(entry);
            Button mark = style.button(index < 0 ? "Select" : "Run " + (index == 0 ? "A" : "B"), v -> markRun(entry));
            mark.setContentDescription((index < 0 ? "Select " : "Deselect ") + runTitle(entry));
            mark.setSelected(index >= 0);
            mark.setEnabled(!loading);
            style.beside(row, mark, 6);
            Button view = style.button("Review", v -> reviewRuns(entry, null));
            view.setEnabled(!loading);
            style.beside(row, view, 6);
            Button export = style.button("Export CSV to USB", v -> exportCsv(entry.id, true, "GenDash-run-" + entry.startedAt + ".csv"));
            export.setContentDescription("Export " + runTitle(entry) + " CSV to USB");
            export.setEnabled(!loading && !documentBusy);
            style.beside(row, export, 6);
            Button remove = style.button("Delete", v -> confirmDeleteRun(entry));
            remove.setEnabled(!loading);
            style.beside(row, remove, 6);
            style.below(body, row, 7, -2);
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
        else { toast("Deselect a run before adding another."); return; }
        render();
    }

    private void confirmDeleteRun(RunHistory.Entry entry) {
        showDialog(dialogBuilder().setTitle("Delete this run?").setMessage(runTitle(entry) + " will be removed from this device.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (window, ignored) -> {
                    int request = ++requestId;
                    loading = true;
                    render();
                    files.execute(() -> {
                        boolean removed = RunHistory.delete(runsDirectory, entry);
                        ui.post(() -> {
                            if (!current(Page.RUNS, request)) return;
                            int index = selectedRun(entry);
                            if (removed && index >= 0) selectedRuns.remove(index);
                            runsNotice = removed ? "Run deleted." : "Could not delete that run.";
                            reloadRuns();
                        });
                    });
                }));
    }

    private void reviewRuns(RunHistory.Entry first, RunHistory.Entry second) {
        int request = ++requestId;
        loading = true;
        render();
        files.execute(() -> {
            try {
                SessionLog.Data a = RunHistory.read(runsDirectory, first);
                SessionLog.Data b = second == null ? null : RunHistory.read(runsDirectory, second);
                ui.post(() -> {
                    if (!current(Page.RUNS, request)) return;
                    runA = first;
                    runB = second;
                    traceA = a;
                    traceB = b;
                    runChannel = Metric.SPEED;
                    move(Page.RUN_REVIEW);
                });
            } catch (IOException failure) { ui.post(() -> runFailure(request, failure)); }
        });
    }

    private void showRunReview(LinearLayout body) {
        String when = date(runA.startedAt) + (runB == null ? "" : "   /   " + date(runB.startedAt));
        // Traces that start at different points need saying so. Otherwise the target already tells you.
        if (runB != null && runA.target.rolling() != runB.target.rolling()) {
            when += "  ·  Timer start: " + (runA.target.rolling() ? "A 60 mph, B first movement" : "A first movement, B 60 mph");
        }
        style.below(body, style.label(when, 15, palette.dim), 0, -2);
        LinearLayout tabs = style.row();
        for (int i = 0; i < RUN_CHANNELS.length; i++) {
            Metric metric = RUN_CHANNELS[i];
            Button select = style.button(RUN_CHANNEL_LABELS[i], v -> { runChannel = metric; render(); });
            select.setSelected(runChannel == metric);
            style.share(tabs, select, 1, i == 0 ? 0 : 5, -2);
        }
        style.below(body, tabs, 6, -2);
        long end = Math.max(traceA.duration(), traceB == null ? 0 : traceB.duration());
        style.fill(body, new ReviewPlot(this, style, runChannel, units.get(runChannel),
                "A · " + runTitle(runA), traceA, runB == null ? "" : "B · " + runTitle(runB), traceB, 0, end, false));
    }

    private static String runTitle(RunHistory.Entry entry) { return entry.target.label + " · " + DashTime.seconds(entry.elapsedMs); }

    private String runSplits(RunHistory.Entry entry) {
        return "60 ft " + DashTime.seconds(entry.feet60Ms)
                + (entry.target == Target.MILE_4 ? "  ·  1/8 mi " + DashTime.seconds(entry.eighthMs) : "")
                + "  ·  Finish " + units.get(Metric.SPEED).displayWithUnit(entry.finishKmh);
    }

    private boolean canUseSavedFiles(String action) {
        if (!foreground || documentBusy || pendingReference != null) return false;
        if (recorder != null) { toast("Stop and save the active log before " + action + "."); return false; }
        return true;
    }

    private void exportCsv(String id, boolean run, String name) {
        if (!canUseSavedFiles("exporting CSV to USB")) return;
        documentBusy = true;
        displayDocumentNotice("Saving CSV to USB… Leave the drive inserted.");
        files.execute(() -> {
            String notice;
            try {
                SessionLog.Data trace = exportTrace(id, run);
                if (trace.size() == 0) notice = "No complete samples to export. The original log is unchanged.";
                else notice = usbSavedNotice(gearUsb.saveCsv(name, trace, () -> getExternalFilesDirs(null)));
            } catch (GearUsbExport.Unavailable | GearUsbExport.Failure failure) {
                notice = failure.getMessage() + " The original log is unchanged.";
            } catch (IOException | RuntimeException failure) {
                notice = "Could not export CSV to USB. The original log is unchanged.";
            }
            final String result = notice;
            ui.post(() -> documentNotice(result));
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
            startActivityForResult(intent, request);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            toast("The Android file picker is unavailable on this head unit. The original log is unchanged.");
            return false;
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != IMPORT_REFERENCE) return;
        String id = pendingReference;
        pendingReference = null;
        if (id == null || result != RESULT_OK || data == null || documentBusy) return;
        Uri uri = data.getData();
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            toast("No document was selected.");
            return;
        }
        documentBusy = true;
        readReference(uri, id);
    }

    private SessionLog.Entry findSession(String id) throws IOException {
        for (SessionLog.Entry entry : SessionLog.list(directory)) if (entry.id.equals(id)) return entry;
        throw new IOException("Selected drive log is no longer available");
    }

    private SessionLog.Data exportTrace(String id, boolean run) throws IOException {
        if (!run) return SessionLog.read(directory, findSession(id));
        for (RunHistory.Entry entry : RunHistory.list(runsDirectory)) {
            if (entry.id.equals(id)) return RunHistory.read(runsDirectory, entry);
        }
        throw new IOException("Selected run is no longer available");
    }

    private void readReference(Uri uri, String id) {
        int request = requestId;
        files.execute(() -> {
            try {
                SessionLog.Entry entry = findSession(id);
                SessionLog.Data trace = SessionLog.read(directory, entry);
                if (Float.isNaN(trace.peaks.high(Metric.BOOST))) throw new IOException("The selected GenDash log has no boost samples");
                SessionLog.Data received;
                try (InputStream in = getContentResolver().openInputStream(uri)) { received = BoostReference.read(in); }
                ui.post(() -> {
                    documentBusy = false;
                    if (isDestroyed() || requestId != request) return;
                    boostSession = entry;
                    boostTrace = trace;
                    referenceTrace = received;
                    referenceShift = 0;
                    move(Page.BOOST_CHECK);
                });
            } catch (IOException failure) {
                ui.post(() -> documentNotice("Could not compare: " + failure.getMessage() + "."));
            } catch (RuntimeException failure) { ui.post(() -> documentNotice("Could not read the selected reference file.")); }
        });
    }

    private void documentNotice(String notice) {
        documentBusy = false;
        displayDocumentNotice(notice);
    }

    private void displayDocumentNotice(String notice) {
        if (isDestroyed()) return;
        if (page == Page.LOGS) { logNotice = notice; render(); }
        else if (page == Page.RUNS) { runsNotice = notice; render(); }
        else if (page == Page.SIGNAL_RECORDER) { signalNotice = notice; render(); }
        else toast(notice);
    }

    private static String usbSavedNotice(String relativePath) {
        return "Saved to USB: " + relativePath + "\nSafely eject the drive before unplugging.";
    }

    private void showBoostCheck(LinearLayout body) {
        style.below(body, style.label(date(boostSession), 15, palette.dim), 0, -2);
        LinearLayout alignment = style.row(), about = style.column();
        String offset = String.format(java.util.Locale.CANADA, "%+.1f s", referenceShift / 1000.0);
        style.below(about, style.title("Reference offset · " + offset, 18), 0, -2);
        if (referenceShift + referenceTrace.timeAt(0) > boostTrace.duration() || referenceShift + referenceTrace.duration() < 0) {
            style.below(about, style.label("No time overlap", 14, palette.accent), 2, -2);
        }
        style.share(alignment, about, 1, 0, -2);
        style.beside(alignment, style.button("−1 s", v -> shiftReference(-1000)), 5);
        style.beside(alignment, style.button("−0.1 s", v -> shiftReference(-100)), 5);
        style.beside(alignment, style.button("Reset", v -> shiftReference(-referenceShift)), 5);
        style.beside(alignment, style.button("+0.1 s", v -> shiftReference(100)), 5);
        style.beside(alignment, style.button("+1 s", v -> shiftReference(1000)), 5);
        style.below(body, alignment, 5, -2);
        style.fill(body, new ReviewPlot(this, style, Metric.BOOST, units.get(Metric.BOOST),
                "GenDash", boostTrace, "Imported reference", referenceTrace,
                referenceShift, boostTrace.duration(), true));
    }

    private void shiftReference(long by) {
        referenceShift = Math.max(-MAX_REFERENCE_SHIFT_MS, Math.min(MAX_REFERENCE_SHIFT_MS, referenceShift + by));
        render();
    }

    private void openSettingsGroup(SettingsGroup group) {
        settingsGroup = group;
        move(Page.SETTINGS);
    }

    private void showSettings(LinearLayout body) {
        switch (settingsGroup) {
            case INDEX: showSettingsIndex(body); break;
            case CUSTOM: showCustomization(body); break;
            case THEMES: showAppearanceSettings(body); break;
            case MY_DASH: showCanvasSettings(body); break;
            case GARAGE: showSharingSettings(body); break;
            case SHIFT: showPerformanceSettings(body); break;
            case UNITS: showUnitsAndGraphs(body); break;
            case DIAGNOSTICS: showDiagnosticsSettings(body); break;
            case LOGS: showLogSettings(body); break;
            case GENERAL: showGeneral(body); break;
            case TRIBUTE: showTributeSettings(body); break;
        }
    }

    private void groupTile(SettingsTiles grid, SettingsTiles.Icon icon, SettingsGroup target) {
        grid.add(icon, target.title, target.about, () -> openSettingsGroup(target));
    }

    private void groupRow(LinearLayout body, SettingsGroup target, String hint) {
        style.below(body, style.listRow(target.title, hint, true, v -> openSettingsGroup(target)), 0, -2);
    }

    /** Rows in a factory list touch, and loose text starts where the row text does. */
    private void joinRows(LinearLayout body) {
        int edge = style.dp(24);
        for (int i = 0; i < body.getChildCount(); i++) {
            View child = body.getChildAt(i);
            if (child instanceof Button) ((LinearLayout.LayoutParams) child.getLayoutParams()).topMargin = 0;
            else if (child instanceof TextView) child.setPadding(edge, 0, edge, style.dp(4));
        }
    }

    /** The right side of a factory settings page: a picture of the topic under one line about it. */
    private View settingsPicture() {
        android.widget.FrameLayout side = new android.widget.FrameLayout(this);
        if (!palette.custom) {
            android.widget.ImageView art = new android.widget.ImageView(this);
            art.setImageDrawable(style.factoryArt(settingsGroup.art));
            side.addView(art, new android.widget.FrameLayout.LayoutParams(-1, -1));
        }
        TextView about = style.label(settingsGroup.about, 20, palette.dim);
        about.setGravity(Gravity.CENTER);
        about.setPadding(style.dp(8), style.dp(13), style.dp(8), 0);
        side.addView(about, new android.widget.FrameLayout.LayoutParams(-1, -2));
        return side;
    }

    private static final SettingsGroup[] SETTINGS_MENU = {SettingsGroup.CUSTOM, SettingsGroup.GARAGE, SettingsGroup.SHIFT,
            SettingsGroup.LOGS, SettingsGroup.DIAGNOSTICS, SettingsGroup.GENERAL};

    /** Plain text list with the open section highlighted, like the factory Vehicle Settings. */
    private View settingsMenu() {
        SettingsGroup open = settingsGroup;
        while (open.parent != SettingsGroup.INDEX) open = open.parent;
        LinearLayout list = style.column();
        ScrollView scroll = new ScrollView(this);
        for (SettingsGroup group : SETTINGS_MENU) {
            Button item = style.listRow(group.title, null, false, v -> openSettingsGroup(group));
            item.setTextSize(28);
            item.setTextColor(group == open ? palette.accent : palette.dim);
            item.setSelected(group == open);
            item.setPadding(style.dp(22), 0, style.dp(8), 0);
            item.setMinHeight(style.dp(72));
            style.below(list, item, 0, -2);
            // The list is longer than the screen, so bring the open section into view.
            if (group == open) scroll.post(() -> scroll.scrollTo(0, item.getBottom() - scroll.getHeight()));
        }
        scroll.addView(list);
        scroll.setScrollbarFadingEnabled(false);
        return scroll;
    }

    private void showSettingsIndex(LinearLayout body) {
        SettingsTiles grid = new SettingsTiles(body, style);
        groupTile(grid, Icon.TUNE, SettingsGroup.CUSTOM);
        groupTile(grid, Icon.GARAGE, SettingsGroup.GARAGE);
        groupTile(grid, Icon.RPM, SettingsGroup.SHIFT);
        groupTile(grid, Icon.LOGS, SettingsGroup.LOGS);
        groupTile(grid, Icon.SIGNAL, SettingsGroup.DIAGNOSTICS);
        groupTile(grid, Icon.GENERAL, SettingsGroup.GENERAL);
        showAssignedSettingsNote(body);
    }

    private void showCustomization(LinearLayout body) {
        groupRow(body, SettingsGroup.THEMES, customLookActive ? "Custom Look" : theme.title);
        style.below(body, layoutChoice(PAGES_TITLE, null, () -> move(Page.PAGES)), 0, -2);
        style.below(body, layoutChoice(LAYOUT_TITLE, null, () -> move(Page.LAYOUT)), 0, -2);
        groupRow(body, SettingsGroup.MY_DASH, null);
        groupRow(body, SettingsGroup.UNITS, null);
        showAssignedSettingsNote(body);
    }

    private void showAssignedSettingsNote(LinearLayout body) {
        if (!usingAssignedSetup) return;
        LinearLayout note = style.panel(9);
        style.below(note, style.title("Assigned Garage profile", 16), 0, -2);
        style.below(note, style.label("Changes on this tab are temporary.", 14, palette.dim), 3, -2);
        style.below(body, note, body.getChildCount() == 0 ? 0 : 10, -2);
    }

    // "Name  ›" opens a page. "Name: value" puts the value on its own small line.
    private Button settingsButton(String title, View.OnClickListener listener) {
        boolean opens = title.endsWith("›");
        String name = opens ? title.substring(0, title.length() - 1).trim() : title;
        int split = name.indexOf(": ");
        return split < 0 ? style.listRow(name, null, opens, listener)
                : style.listRow(name.substring(0, split), name.substring(split + 2), opens, listener);
    }

    private void showAppearanceSettings(LinearLayout body) {
        showAssignedSettingsNote(body);
        for (DashboardTheme choice : DashboardTheme.values()) {
            style.below(body, SettingsTiles.choice(style, choice.title, null, !customLookActive && choice == theme, false, () -> {
                theme = choice;
                customLookActive = false;
                if (!usingAssignedSetup) {
                    preferences.edit().putString("theme", choice.name()).putBoolean(CustomLook.PREF_ACTIVE, false).apply();
                }
                render();
            }), 0, -2);
        }
        style.below(body, SettingsTiles.choice(style, "Custom Look", null, customLookActive, true,
                () -> move(Page.CUSTOM_LOOK)), 0, -2);
    }

    private void showCanvasSettings(LinearLayout body) {
        style.below(body, settingsButton("Open My Dash  ›", v -> openMyDash()), 0, -2);
        style.below(body, settingsButton("Edit My Dash  ›", v -> {
            openMyDash();
            openMyDashEditor();
        }), 0, -2);
        style.below(body, settingsButton("Steering graphic: " + (steeringDirection > 0 ? "+ turns right"
                : steeringDirection < 0 ? "+ turns left" : "Set direction"), v -> chooseSteeringDirection()), 0, -2);
    }

    private void openMyDash() {
        if (!foreground || page != Page.SETTINGS || settingsGroup != SettingsGroup.MY_DASH) return;
        if (!myDashEnabled()) savePages(pages.toggle(Dashboard.MY_DASH));
        if (dashboard != Dashboard.MY_DASH) {
            dashboard = Dashboard.MY_DASH;
            loadDashboardAppearance();
        }
        move(Page.DASH);
    }

    private void showSharingSettings(LinearLayout body) {
        style.below(body, settingsButton("Garage profiles  ›", v -> {
            if (!foreground || page != Page.SETTINGS) return;
            move(Page.GARAGE);
        }), 7, -2);
        style.below(body, settingsButton("Share a Look  ›", v -> {
            if (!foreground || page != Page.SETTINGS) return;
            move(Page.LOOK_SHARE);
        }), 7, -2);
    }

    private void showGeneral(LinearLayout body) {
        // Nothing to show about the backup unless it holds other settings and needs a choice.
        radioConflictShown = radioBackup.conflict();
        if (radioConflictShown) {
            style.below(body, settingsButton("Radio backup: Use current settings instead  ›", v -> {
                if (!foreground || !radioBackup.conflict()) return;
                showDialog(dialogBuilder().setTitle("Replace the radio backup?")
                        .setMessage("Keep the current dashboard settings instead of the older backup. This cannot be undone.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Replace", (window, which) -> {
                            if (foreground && page == Page.SETTINGS && settingsGroup == SettingsGroup.GENERAL)
                                radioBackup.replace();
                        }));
            }), 0, -2);
        }
        style.below(body, settingsButton("Easter egg  ›", v -> openSettingsGroup(SettingsGroup.TRIBUTE)), 0, -2);
        section(body, "About & credits", "GenDash " + GearFeedback.APP_VERSION + " · Build " + installedAppBuild());
        style.below(body, credit("GenDash for Genesis by", GENDASH_AUTHOR, "GenDash", GENDASH_AUTHOR + "/GenDash"), 6, -2);
        style.below(body, credit("Based on NDash by", "TheStarLordz", NDASH_AUTHOR, NDASH_AUTHOR), 0, -2);
    }

    private void showPerformanceSettings(LinearLayout body) {
        showAssignedSettingsNote(body);
        style.below(body, layoutChoice("RPM redline", rpmLabel(redlineRpm), () -> move(Page.RPM_REDLINE)), 7, -2);
        style.below(body, settingsButton("Shift Lab  ›", v -> {
            if (!foreground || page != Page.SETTINGS) return;
            move(Page.SHIFT_LIGHT);
        }), 6, -2);
        style.below(body, settingsButton("Warm-up  ›", v -> openWarmup(Page.SETTINGS)), 7, -2);
        coldOilSwitch(body);
    }

    private void coldOilSwitch(LinearLayout body) {
        String limit = units.get(Metric.OIL_TEMP).displayWithUnit(PerformanceTelemetry.COLD_OIL_LIMIT_C);
        style.below(body, SettingsTiles.toggle(body, style, "Cold oil reminder",
                "Below " + limit,
                preferences.getBoolean(COLD_OIL_REMINDER, false), on -> {
                    if (!foreground || page != Page.SETTINGS || settingsGroup != SettingsGroup.SHIFT) return;
                    preferences.edit().putBoolean(COLD_OIL_REMINDER, on).apply();
                    render();
                }), 6, -2);
    }

    private void showUnitsAndGraphs(LinearLayout body) {
        style.below(body, layoutChoice("Live graph window", liveGraphWindow.label, this::chooseLiveGraphWindow), 7, -2);
        Metric[] metrics = Metric.shown();
        int columns = getResources().getConfiguration().screenWidthDp < 460 ? 1 : 2;
        for (int i = 0; i < metrics.length; i += columns) {
            LinearLayout pair = style.row();
            style.share(pair, unitRow(metrics[i]), 1, 0, -1);
            if (columns == 2 && i + 1 < metrics.length) style.share(pair, unitRow(metrics[i + 1]), 1, 0, -1);
            style.below(body, pair, 0, -2);
        }
    }

    private SignalInventory.EngineNames engineNames;
    private boolean checkingNames;
    private int namesTicket;

    private void showEngineCheck(LinearLayout body) {
        LinearLayout actions = style.row();
        Button check = style.button(checkingNames ? "Checking…" : "Check factory names", v -> checkEngineNames());
        check.setEnabled(!checkingNames);
        style.share(actions, check, 2, 0, -2);
        String status = engineNames != null ? engineNames.summary() : checkingNames ? "Looking for possible sources" : "";
        style.share(actions, style.title(status, 17), 3, 12, -2);
        style.below(body, actions, 8, -2);
        String[] fields = {"LTFT", "STFT", "Intake air", "Fault codes", "OBD data",
                "Fuel level", "Economy", "Run time", "Oil status", "Charge"};
        for (int i=0; i<fields.length; i++) {
            LinearLayout row = style.row();
            row.setBackground(style.box(palette.panel, palette.border));
            row.setMinimumHeight(style.dp(42));
            style.share(row, style.title(fields[i], 17), 1, 10, -2);
            String result = engineNames == null ? "Not checked" : engineNames.result(i);
            style.share(row, style.label(result, 16, palette.text), 4, 6, -2);
            style.below(body, row, 4, -2);
        }
    }

    private void checkEngineNames() {
        if (!foreground || page != Page.ENGINE_CHECK || checkingNames) return;
        final int ticket = ++namesTicket;
        final ClassLoader loader = getClassLoader();
        try {
            OCTANE_NAMES.execute(() -> {
                SignalInventory.EngineNames result = SignalInventory.engineNames(loader);
                ui.post(() -> {
                    if (!foreground || page != Page.ENGINE_CHECK || ticket != namesTicket) return;
                    checkingNames = false;
                    engineNames = result;
                    render();
                });
            });
            checkingNames = true;
            engineNames = null;
            render();
        } catch (RejectedExecutionException busy) { toast("The factory name check is busy. Try again later."); }
    }

    private SignalRecorder signalRecorder;
    private TextView signalRecorderStatus;
    private String signalNotice;
    private final Runnable signalRecorderTick = this::updateSignalRecorder;

    private File signalRecording() { return new File(getFilesDir(), "signals.zip"); }

    private void showSignalRecorder(LinearLayout body) {
        boolean recording = signalRecorder != null;
        LinearLayout actions = style.row();
        style.share(actions, style.button(recording ? "Stop recording" : "Start recording", v -> toggleSignalRecorder()), 1, 0, -2);
        Button save = style.button("Save to USB", v -> saveSignalRecording());
        save.setEnabled(!recording && signalRecording().exists());
        if (!save.isEnabled()) save.setTextColor(palette.dim);
        style.share(actions, save, 1, 8, -2);
        style.below(body, actions, 8, -2);
        signalRecorderStatus = style.title("", 20);
        style.below(body, signalRecorderStatus, 12, -2);
        LinearLayout row = null;
        for (int i = 0; i < SignalRecorder.MARKS.length; i++) {
            String mark = SignalRecorder.MARKS[i];
            if (i % 4 == 0) {
                row = style.row();
                style.below(body, row, 8, -2);
            }
            Button choice = style.button(mark, v -> {
                if (signalRecorder == null) return;
                // A second tap clears it.
                signalRecorder.mark = mark.equals(signalRecorder.mark) ? "" : mark;
                render();
            });
            choice.setEnabled(recording);
            if (!recording) choice.setTextColor(palette.dim);
            choice.setMinimumHeight(style.dp(76));
            choice.setSelected(recording && mark.equals(signalRecorder.mark));
            if (choice.isSelected()) choice.setTextColor(palette.accent);
            style.share(row, choice, 1, i % 4 == 0 ? 0 : 8, -2);
        }
        updateSignalRecorder();
    }

    private void updateSignalRecorder() {
        ui.removeCallbacks(signalRecorderTick);
        if (page != Page.SIGNAL_RECORDER || signalRecorderStatus == null) return;
        if (signalRecorder == null) {
            signalRecorderStatus.setText(signalNotice != null ? signalNotice : signalRecording().exists() ? "Recording saved · " + date(signalRecording().lastModified())
                    : "No recording");
            return;
        }
        long seconds = signalRecorder.elapsedMs() / 1000;
        signalRecorderStatus.setText(String.format(Locale.US, "Recording · %d:%02d · Car messages: %,d KB",
                seconds / 60, seconds % 60, signalRecorder.messageBytes() / 1024));
        ui.postDelayed(signalRecorderTick, 500);
    }

    private void toggleSignalRecorder() {
        if (signalRecorder != null) { signalRecorder.stop(); return; }
        if (!foreground || page != Page.SIGNAL_RECORDER || documentBusy) return;
        signalNotice = null;
        android.content.Context app = getApplicationContext();
        SignalRecorder[] own = new SignalRecorder[1];
        own[0] = signalRecorder = new SignalRecorder(() -> FactoryTelemetryFeed.recorderSource(app), FactoryTelemetryFeed.carMessages(), signalRecording(),
                "app=" + GearFeedback.APP_VERSION + " firmware=" + Build.VERSION.INCREMENTAL, saved -> ui.post(() -> {
                    if (signalRecorder == own[0]) signalRecorder = null;
                    if (!saved && foreground) toast("Could not record.");
                    if (foreground && page == Page.SIGNAL_RECORDER) render();
                }));
        new Thread(signalRecorder, "GenDash signals").start();
        render();
    }

    private void saveSignalRecording() {
        if (signalRecorder != null || !canUseSavedFiles("saving to USB")) return;
        documentBusy = true;
        displayDocumentNotice("Saving to USB… Leave the drive inserted.");
        files.execute(() -> {
            String notice;
            try { notice = usbSavedNotice(gearUsb.saveSignals(signalRecording(), () -> getExternalFilesDirs(null))); }
            catch (GearUsbExport.Unavailable | GearUsbExport.Failure failure) { notice = failure.getMessage() + " The recording is still in GenDash."; }
            catch (IOException | RuntimeException failure) { notice = "Could not save to USB. The recording is still in GenDash."; }
            final String result = notice;
            ui.post(() -> documentNotice(result));
        });
    }

    private void showDiagnosticsSettings(LinearLayout body) {
        style.below(body, settingsButton("Signal check  ›", v -> openSignals(Page.SETTINGS)), 7, -2);
        style.below(body, settingsButton("Engine signal check  ›", v -> move(Page.ENGINE_CHECK)), 6, -2);
        style.below(body, settingsButton(OCTANE_LOG + "  ›", v -> openOctaneLog(Page.SETTINGS)), 6, -2);
        style.below(body, settingsButton("Advanced Logs  ›", v -> openAdvanced(Page.SETTINGS)), 6, -2);
        style.below(body, settingsButton("Reconnect factory feeds", v -> {
            reconnect(true);
            toast("Checking factory feeds");
        }), 6, -2);
    }

    private void chooseLiveGraphWindow() {
        LiveGraphWindow[] choices = LiveGraphWindow.values();
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) labels[i] = choices[i].label;
        showDialog(dialogBuilder().setTitle("Live graph window")
                .setSingleChoiceItems(labels, liveGraphWindow.ordinal(), (window, which) -> {
                    liveGraphWindow = choices[which];
                    preferences.edit().putString(LIVE_GRAPH_WINDOW, liveGraphWindow.name()).apply();
                    window.dismiss();
                    render();
                }).setNegativeButton("Cancel", null));
    }

    private void showCustomLook(LinearLayout body, boolean narrow, CustomLook pending) {
        CustomLook initial = pending != null ? pending : customLook != null ? customLook : CustomLook.defaults(theme);
        lookEditor = new CustomLookEditor(this, narrow, redlineRpm, initial);
        style.below(body, lookEditor, 8, -2);
    }

    private void saveCustomLook() {
        if (lookEditor == null) return;
        customLook = lookEditor.look();
        customLookActive = customLook.hasOverrides();
        if (!customLookActive) theme = customLook.preset;
        if (!usingAssignedSetup) {
            preferences.edit().putString(CustomLook.PREF_LOOK, customLook.encode()).putBoolean(CustomLook.PREF_ACTIVE, customLookActive)
                    .putString("theme", theme.name()).apply();
        }
        move(Page.SETTINGS);
    }

    private void showRpmRedline(LinearLayout body) {
        LinearLayout panel = style.panel(12);
        TextView value = style.number(rpmLabel(redlineRpm), 32, palette.accent);
        value.setGravity(Gravity.CENTER);
        style.below(panel, value, 0, -2);
        LinearLayout controls = style.row();
        SeekBar slider = new SeekBar(this);
        style.tint(slider);
        slider.setMax(RpmRedline.STEPS);
        slider.setKeyProgressIncrement(1);
        slider.setProgress(RpmRedline.index(redlineRpm));
        slider.setContentDescription("Display redline slider");
        Button down = style.button("−100", view -> slider.setProgress(slider.getProgress() - 1));
        down.setContentDescription("Decrease redline by 100 RPM");
        Button up = style.button("+100", view -> slider.setProgress(slider.getProgress() + 1));
        up.setContentDescription("Increase redline by 100 RPM");
        down.setEnabled(slider.getProgress() > 0);
        up.setEnabled(slider.getProgress() < RpmRedline.STEPS);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(rpmLabel(RpmRedline.atIndex(progress)));
                down.setEnabled(progress > 0);
                up.setEnabled(progress < RpmRedline.STEPS);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        style.beside(controls, down, 0);
        style.share(controls, slider, 1, 6, 48);
        style.beside(controls, up, 6);
        style.below(panel, controls, 7, -2);
        LinearLayout actions = style.row();
        style.share(actions, style.button("Use default · " + rpmLabel(RpmRedline.DEFAULT_RPM),
                view -> slider.setProgress(RpmRedline.index(RpmRedline.DEFAULT_RPM))), 1, 0, -2);
        style.share(actions, style.button("Save redline", view -> {
            redlineRpm = RpmRedline.atIndex(slider.getProgress());
            if (!usingAssignedSetup) preferences.edit().putInt(RpmRedline.PREF, redlineRpm).apply();
            move(Page.SETTINGS);
        }), 1, 7, -2);
        style.below(panel, actions, 9, -2);
        style.below(body, panel, 9, -2);
    }

    private void showShiftLab(LinearLayout body, boolean narrow) {
        shiftEditor = new ShiftLabEditor(this, style, shiftLab, narrow,
                (title, labels, selected, choice) -> showDialog(dialogBuilder().setTitle(title)
                        .setSingleChoiceItems(labels, selected, (window, index) -> {
                            window.dismiss();
                            if (foreground && page == Page.SHIFT_LIGHT) choice.at(index);
                        }).setNegativeButton("Cancel", null)),
                settings -> {
                    if (!foreground || page != Page.SHIFT_LIGHT) return;
                    shiftLab = settings;
                    shiftPattern = new ShiftPattern(shiftLab);
                    if (!usingAssignedSetup) preferences.edit().putString(ShiftLab.PREF, shiftLab.save()).apply();
                    move(Page.SETTINGS);
                }, () -> move(Page.SETTINGS));
        style.below(body, shiftEditor, 0, -2);
    }

    private void loadDashboardAppearance() {
        GarageProfiles.Setup assigned = dashboard == Dashboard.STREET || dashboard == Dashboard.TRACK
                ? garage.assigned(dashboard == Dashboard.TRACK) : null;
        usingAssignedSetup = assigned != null;
        if (assigned != null) {
            applyGarage(assigned);
            return;
        }
        theme = DashboardTheme.restore(preferences.getString("theme", ""));
        customLook = CustomLook.restore(preferences.getString(CustomLook.PREF_LOOK, null));
        customLookActive = customLook != null && customLook.hasOverrides() && preferences.getBoolean(CustomLook.PREF_ACTIVE, false);
        redlineRpm = RpmRedline.restore(preferences.getInt(RpmRedline.PREF, RpmRedline.DEFAULT_RPM));
        homeLayout = DashboardLayout.restore(preferences.getString(HOME_LAYOUT, null));
        useShiftLab(ShiftLab.restore(preferences.getString(ShiftLab.PREF, null),
                preferences.getString(ShiftLab.LEGACY_LIGHT, null), preferences.getString(ShiftLab.LEGACY_MODE, null)));
    }

    private void applyGarage(GarageProfiles.Setup setup) {
        theme = setup.theme;
        customLook = setup.customLook;
        customLookActive = setup.customActive;
        homeLayout = DashboardLayout.restore(setup.layout);
        redlineRpm = setup.redline;
        useShiftLab(setup.shiftLab);
    }

    private void useShiftLab(ShiftLab next) {
        if (shiftLab == null || next.enabled != shiftLab.enabled || next.readyRpm != shiftLab.readyRpm
                || next.shiftRpm != shiftLab.shiftRpm || next.mode != shiftLab.mode) shiftPattern = new ShiftPattern(next);
        shiftLab = next;
    }

    private void saveManualSetup(GarageProfiles.Setup setup) {
        SharedPreferences.Editor editor = preferences.edit().putString("theme", setup.theme.name())
                .putString(HOME_LAYOUT, setup.layout).putBoolean(CustomLook.PREF_ACTIVE, setup.customActive)
                .putInt(RpmRedline.PREF, setup.redline).putString(ShiftLab.PREF, setup.shiftLab.save());
        if (setup.customLook == null) editor.remove(CustomLook.PREF_LOOK);
        else editor.putString(CustomLook.PREF_LOOK, setup.customLook.encode());
        editor.apply();
    }

    private void showGarage(LinearLayout body) {
        garagePanel = new GaragePanel(this, style, garage, new GaragePanel.Actions() {
            @Override public GarageProfiles.Setup current() {
                return new GarageProfiles.Setup(theme, customLook, customLookActive, homeLayout.save(), redlineRpm, shiftLab);
            }
            @Override public void changed(GarageProfiles data) {
                if (!foreground || page != Page.GARAGE) return;
                garage = data;
                preferences.edit().putString(GarageProfiles.PREF, garage.save()).apply();
            }
            @Override public void use(GarageProfiles.Setup setup) {
                if (!foreground || page != Page.GARAGE) return;
                applyGarage(setup);
                usingAssignedSetup = false;
                saveManualSetup(setup);
                move(Page.SETTINGS);
            }
        });
        style.below(body, garagePanel, 0, -2);
    }

    private boolean myDashEnabled() { return pages.index(Dashboard.MY_DASH) >= 0; }

    private void showPages(LinearLayout body) {
        for (int i = 0; i < DASHBOARDS.length; i++) {
            Dashboard d = pages.row(i);
            boolean shown = pages.index(d) >= 0, primary = pages.start == d;
            boolean last = shown && pages.count() == 1;
            LinearLayout row = style.row();
            row.setBackground(style.box(palette.panel, palette.border));
            TextView name = style.title(d.label, 19);
            name.setTextColor(primary ? palette.accent : shown ? palette.text : palette.dim);
            style.share(row, name, 5, 12, -2);
            pageButton(row, "Up", "Move " + d.label + " up", 2, i > 0, false,
                    v -> savePages(pages.move(d, -1)));
            pageButton(row, "Down", "Move " + d.label + " down", 2, i + 1 < DASHBOARDS.length, false,
                    v -> savePages(pages.move(d, 1)));
            pageButton(row, last ? "Only page" : shown ? "Hide" : "Show",
                    last ? "Keep " + d.label + " visible" : (shown ? "Hide " : "Show ") + d.label,
                    3, !last, !shown, v -> savePages(pages.toggle(d)));
            pageButton(row, primary ? "Start page" : "Set as start",
                    primary ? d.label + " is the start page" : "Make " + d.label + " start page",
                    4, !primary, primary, v -> savePages(pages.primary(d)));
            style.below(body, row, 5, -2);
        }
    }

    private void pageButton(LinearLayout row, String title, String accessible, int weight,
                            boolean enabled, boolean selected, View.OnClickListener action) {
        Button b = style.button(title, action);
        b.setContentDescription(accessible);
        b.setPadding(style.dp(3), 0, style.dp(3), 0);
        b.setEnabled(enabled);
        b.setSelected(selected);
        b.setTextColor(selected ? palette.accent : enabled ? palette.text : palette.dim);
        style.share(row, b, weight, 5, -2);
    }

    private void savePages(DashboardPages next) {
        if (!foreground || (page != Page.PAGES && !(page == Page.SETTINGS && settingsGroup == SettingsGroup.MY_DASH))) return;
        boolean switchPage = next.start != pages.start || next.index(dashboard) < 0;
        pages = next;
        preferences.edit().putString(DashboardPages.KEY, pages.encode()).putBoolean(MY_DASH_ENABLED, myDashEnabled()).apply();
        if (switchPage && dashboard != pages.start) {
            dashboard = pages.start;
            loadDashboardAppearance();
        }
        render();
    }

    private boolean canEditMyDash() {
        return page == Page.DASH && dashboard == Dashboard.MY_DASH && myDashEnabled()
                && myDashView != null;
    }

    private void openMyDashEditor() {
        if (canEditMyDash()) move(Page.MY_DASH_EDIT);
    }

    private void showMyDash(LinearLayout body) {
        myDashSelector = myDashResults = false;
        for (int i = 0; i < myCanvas.size(); i++) {
            MyDashLayout.Gauge gauge = myCanvas.tileAt(i).gauge;
            myDashSelector |= gauge == MyDashLayout.Gauge.DCT;
            myDashResults |= gauge.saved();
        }
        myDashView = new MyDashView(this, style, units, myCanvas);
        myDashView.setSteeringGraphicDirection(steeringDirection);
        // Keep the minimum readable grid on short screens and take all spare height on taller ones.
        body.addView(myDashView, new LinearLayout.LayoutParams(-1, 0, 1));
        DashboardSwipe owner = dashboardScroll;
        owner.enableEditHold(holdProgress, new DashboardSwipe.EditHold() {
            @Override public boolean allowed() { return owner == dashboardScroll && canEditMyDash(); }
            @Override public void open() { if (owner == dashboardScroll) openMyDashEditor(); }
        });
    }

    private boolean freshMyDashPoll(long now) {
        return carStatus == FactoryTelemetryFeed.Status.LIVE && factorySpeedAt >= 0 && factorySpeedAt <= now
                && now - factorySpeedAt < ConfirmedDctSelector.DISPLAY_AGE_MS;
    }

    private void chooseSteeringDirection() {
        long now = SystemClock.elapsedRealtime();
        if (page != Page.SETTINGS) return;
        closeSteeringDirection();
        String[] directions = {"Not set (no road movement)", "Positive angle turns left", "Positive angle turns right"};
        float angle = freshMyDashPoll(now) ? hscan.get(Metric.STEERING_ANGLE) : Float.NaN;
        String signedAngle = Float.isNaN(angle) ? "unavailable" : String.format(Locale.CANADA, "%+.1f°", angle);
        AlertDialog picker = dialogBuilder().setTitle("Steering graphic direction")
                .setSingleChoiceItems(directions, steeringDirection < 0 ? 1 : steeringDirection > 0 ? 2 : 0, (window, which) -> {
                    if (steeringDirectionDialog != window) return;
                    closeSteeringDirection();
                    long accepted = SystemClock.elapsedRealtime();
                    if (page != Page.SETTINGS) return;
                    if (which != 0 && (!freshMyDashPoll(accepted) || Float.isNaN(hscan.get(Metric.STEERING_ANGLE)))) {
                        toast("No live steering angle. Check the Steering angle reading first.");
                        return;
                    }
                    steeringDirection = which == 1 ? -1 : which == 2 ? 1 : 0;
                    preferences.edit().putInt(STEERING_DIRECTION, steeringDirection).apply();
                    render();
                }).setNegativeButton("Cancel", null).create();
        TextView guidance = style.label("Steering angle: " + signedAngle,
                15, palette.dim);
        guidance.setPadding(style.dp(20), style.dp(5), style.dp(20), style.dp(6));
        // Put guidance in the title area; setMessage would replace the legacy list.
        LinearLayout heading = style.column();
        TextView title = style.title("Steering graphic direction", 20);
        title.setPadding(style.dp(20), style.dp(14), style.dp(20), 0);
        style.below(heading, title, 0, -2);
        style.below(heading, guidance, 0, -2);
        picker.setCustomTitle(heading);
        steeringDirectionDialog = picker;
        picker.setOnDismissListener(window -> { if (steeringDirectionDialog == window) steeringDirectionDialog = null; });
        picker.show();
        style.dress(picker);
    }

    private void closeSteeringDirection() {
        AlertDialog old = steeringDirectionDialog;
        steeringDirectionDialog = null;
        if (old != null) old.dismiss();
    }

    private void refreshMyDashRuns() {
        // A view replacement invalidates even an outstanding read for the same page.
        final MyDashView view = myDashView;
        final MyDashEditor editor = myDashEditor;
        myDashData.runs(Collections.emptyList());
        files.execute(() -> {
            try {
                List<RunHistory.Entry> index = RunHistory.list(runsDirectory);
                ui.post(() -> {
                    if (isDestroyed() || view != myDashView || editor != myDashEditor) return;
                    myDashData.runs(index);
                    requestRefresh();
                });
            } catch (IOException unavailable) {
                ui.post(() -> {
                    if (!isDestroyed() && foreground && view == myDashView && editor == myDashEditor) {
                        toast("Saved timing results are unavailable. Check Run history.");
                    }
                });
            }
        });
    }

    private MyDashEditor createMyDashEditor() {
        final int request = requestId;
        MyDashEditor.Gate allowed = () -> foreground && current(Page.MY_DASH_EDIT, request) && !isFinishing();
        MyDashEditor editor = new MyDashEditor(this, style, units, myCanvas, allowed, next -> {
            String wire = next.encode();
            if (!allowed.allowed()) return;
            myCanvas = next;
            preferences.edit().putString(MY_DASH_LAYOUT, wire).apply();
            move(Page.DASH);
        }, () -> {
            if (current(Page.MY_DASH_EDIT, request)) move(Page.DASH);
        }, () -> {
            if (allowed.allowed()) {
                myDashData.clearPeaks();
                requestRefresh();
            }
        }, myDashDraft);
        myDashDraft = null;
        editor.setSteeringGraphicDirection(steeringDirection);
        return editor;
    }

    private void showShareLook(LinearLayout body) {
        DashboardTheme base = customLookActive ? customLook.preset : theme;
        String code = LookCode.encode(base, customLookActive ? customLook : null, homeLayout, myCanvas.encode());
        lookShare = new LookSharePanel(this, style, units, redlineRpm, code, myCanvas,
                this::applySharedPreset, new LookSharePanel.Usb() {
                    @Override public void save(LookSharePanel owner, DashPreset preset) {
                        if (preset == null) { owner.statusText("Could not make a valid look preset."); return; }
                        lookUsb(owner, "Saving preset to USB…", request -> gearUsb.savePreset(preset, () -> getExternalFilesDirs(null), request),
                                path -> owner.statusText(usbSavedNotice(path)));
                    }

                    @Override public void browse(LookSharePanel owner) {
                        lookUsb(owner, "Looking for presets on USB…", request -> gearUsb.listPresets(() -> getExternalFilesDirs(null)),
                                owner::showUsbChoices);
                    }

                    @Override public void open(LookSharePanel owner, GearUsbExport.PresetSource source) {
                        lookUsb(owner, "Reading the selected preset…", request -> gearUsb.readPreset(source),
                                preset -> owner.showPreview(preset, source));
                    }

                    @Override public void confirm(LookSharePanel owner, GearUsbExport.PresetSource source, DashPreset previewed) {
                        GearUsbExport media = gearUsb;
                        lookUsb(owner, "Rechecking the USB preset…", request -> {
                            media.verifyPreset(source, previewed);
                            return previewed;
                        }, checked -> {
                            try { media.verifyPresetMount(source); }
                            catch (GearUsbExport.Unavailable problem) { owner.statusText(problem.getMessage()); return; }
                            catch (IOException | SecurityException problem) {
                                owner.statusText("The USB drive could not be rechecked. Nothing was applied.");
                                return;
                            }
                            applySharedPreset(checked);
                        });
                    }
                });
        style.below(body, lookShare, 0, -2);
    }

    private void applySharedPreset(DashPreset preset) {
        if (page != Page.LOOK_SHARE || documentBusy) return;
        myCanvas = preset.canvas.shown();
        SharedPreferences.Editor editor = preferences.edit().putString(MY_DASH_LAYOUT, myCanvas.encode());
        LookCode.Look look = preset.look;
        if (look != null) {
            theme = look.theme;
            customLookActive = look.custom != null;
            if (customLookActive) customLook = look.custom;
            homeLayout = DashboardLayout.restore(look.layout);
            editor.putString("theme", look.theme.name()).putString(HOME_LAYOUT, look.layout)
                    .putBoolean(CustomLook.PREF_ACTIVE, customLookActive);
            // A preset-only code deactivates custom colors without touching the manual palette slot.
            if (look.custom != null) editor.putString(CustomLook.PREF_LOOK, look.custom.encode());
        }
        editor.apply();
        move(Page.SETTINGS);
        toast(look == null ? "My Dash layout applied. Other settings are unchanged." : "Look applied. The shift RPM and redline are unchanged.");
    }

    private interface UsbWork<T> { T run(LookSharePanel.UsbRequest request) throws IOException; }
    private interface UsbResult<T> { void show(T value); }

    private <T> void lookUsb(LookSharePanel owner, String waiting, UsbWork<T> operation, UsbResult<T> show) {
        if (owner != lookShare || page != Page.LOOK_SHARE) return;
        if (documentBusy) { owner.statusText("Wait for the current file operation to finish."); return; }
        LookSharePanel.UsbRequest request = owner.beginUsb(waiting);
        documentBusy = true;
        try {
            files.execute(() -> {
                T result = null;
                String error = null;
                try {
                    request.check();
                    result = operation.run(request);
                    request.check();
                }
                catch (GearUsbExport.Unavailable | GearUsbExport.Failure problem) { error = problem.getMessage(); }
                catch (IOException | RuntimeException problem) { error = "The USB preset transfer did not finish. Nothing was applied."; }
                T value = result;
                String notice = error;
                ui.post(() -> {
                    documentBusy = false;
                    if (isDestroyed() || owner != lookShare || !owner.finishUsb(request)) return;
                    if (notice != null) owner.statusText(notice);
                    else show.show(value);
                });
            });
        } catch (RejectedExecutionException stopped) {
            documentBusy = false;
            if (owner.finishUsb(request)) owner.statusText("USB is not available. Open Share a Look and try again.");
        }
    }

    private static String rpmLabel(int rpm) { return Unit.RPM.display(rpm) + " RPM"; }

    private void showLayout(LinearLayout body, boolean narrow) {
        for (int i = 0; i < DashboardLayout.SLOTS; i += 4) {
            style.below(body, style.title(i == 0 ? "Upper tiles" : "Lower tiles", 17), 10, -2);
            LinearLayout row = null;
            int columns = narrow ? 2 : 4;
            for (int j = 0; j < 4; j++) {
                if (j % columns == 0) {
                    row = style.row();
                    style.below(body, row, 5, -2);
                }
                int slot = i + j;
                String name = "Tile " + (slot + 1);
                DashboardLayout.Tile current = homeLayout.tile(slot);
                style.share(row, layoutChoice(name, current.label, () -> {
                    DashboardLayout.Tile[] choices = DashboardLayout.Tile.shown();
                    String[] labels = new String[choices.length];
                    for (int k = 0; k < choices.length; k++) {
                        labels[k] = choices[k].label + (choices[k] == DashboardLayout.Tile.OCTANE_LEARNING ? " (preview)" : "");
                    }
                    showDialog(dialogBuilder().setTitle(name).setSingleChoiceItems(labels, Arrays.asList(choices).indexOf(current), (window, which) -> {
                        homeLayout.choose(slot, choices[which]);
                        window.dismiss();
                        saveLayout();
                    }).setNegativeButton("Cancel", null));
                }), 1, j % columns == 0 ? 0 : 7, -2);
            }
        }
        LinearLayout row = style.row();
        for (boolean large : new boolean[]{false, true}) {
            String name = large ? "Featured panel" : "Center panel";
            DashboardLayout.Focus current = homeLayout.focus(large);
            style.share(row, layoutChoice(name, current.label, () -> {
                DashboardLayout.Focus[] choices = DashboardLayout.Focus.values();
                String[] labels = new String[choices.length];
                for (int i = 0; i < choices.length; i++) labels[i] = choices[i].label;
                showDialog(dialogBuilder().setTitle(name).setSingleChoiceItems(labels, current.ordinal(), (window, which) -> {
                    homeLayout.chooseFocus(large, choices[which]);
                    window.dismiss();
                    saveLayout();
                }).setNegativeButton("Cancel", null));
            }), 1, large ? 7 : 0, -2);
        }
        style.below(body, row, 11, -2);
        style.below(body, style.button("Reset layout", v -> showDialog(dialogBuilder().setTitle("Reset layout?")
                .setMessage("Restore the original tile positions. Themes, units and logs stay as they are.")
                .setNegativeButton("Cancel", null).setPositiveButton("Reset", (window, which) -> {
                    homeLayout.reset();
                    saveLayout();
                }))), 12, 48);
    }

    private Button layoutChoice(String name, String value, Runnable edit) {
        return style.listRow(name, value, true, v -> edit.run());
    }

    private void saveLayout() {
        if (!usingAssignedSetup) preferences.edit().putString(HOME_LAYOUT, homeLayout.save()).apply();
        render();
    }

    private LinearLayout credit(String role, String name, String label, String path) {
        LinearLayout row = style.row();
        row.setPadding(style.dp(24), style.dp(6), style.dp(22), style.dp(6));
        LinearLayout byline = style.column();
        style.below(byline, style.label(role, 14, palette.dim), 0, -2);
        style.below(byline, style.title(name, 20), 2, -2);
        style.share(row, byline, 1, 0, -2);
        style.beside(row, style.button("GitHub · " + label, v -> openLink(label + " on GitHub", "https://github.com/" + path)), 8);
        return row;
    }

    private void openLink(String title, String address) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
        } catch (ActivityNotFoundException | SecurityException noBrowser) {
            showDialog(dialogBuilder().setTitle(title).setMessage(address).setPositiveButton("OK", null));
        }
    }

    private View unitRow(Metric metric) {
        Unit[] choices = DashboardUnits.options(metric);
        Unit current = units.get(metric);
        if (choices.length > 1) {
            return style.listRow(metric.label, current.label, true, v -> chooseUnit(metric, choices, (Button) v));
        }
        Button row = style.listRow(metric.label, metric.numeric() ? "Raw only" : "Unscaled positions", false, null);
        row.setClickable(false);
        row.setFocusable(false);
        return row;
    }

    private void chooseUnit(Metric metric, Unit[] options, Button button) {
        Unit current = units.get(metric);
        String[] labels = new String[options.length];
        int selected = -1;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i].label;
            if (options[i] == current) selected = i;
        }
        showDialog(dialogBuilder().setTitle(metric.label + " units")
                .setSingleChoiceItems(labels, selected, (window, which) -> {
                    String id = options[which].name();
                    if (units.set(metric, id)) {
                        preferences.edit().putString(unitKey(metric), id).apply();
                        button.setText(style.rowText(metric.label, options[which].label));
                        button.setContentDescription(metric.label + ", " + options[which].label);
                    }
                    window.dismiss();
                }).setNegativeButton("Cancel", null));
    }


    private static String unitKey(Metric metric) { return "unit." + metric.name(); }

    private void showLogs(LinearLayout body) {
        if (!logNotice.isEmpty()) style.below(body, style.label(logNotice, 16, palette.accent), 6, -2);
        if (loading) style.below(body, style.label("Loading logs…", 17, palette.text), 12, -2);
        else if (entries.isEmpty()) style.below(body, style.title("No saved sessions", 23), 15, -2);
        for (SessionLog.Entry entry : entries) {
            LinearLayout line = style.row();
            line.setPadding(style.dp(12), style.dp(4), style.dp(4), style.dp(4));
            line.setBackground(style.box(palette.panel, palette.border));
            style.share(line, style.title(date(entry), 17), 1, 0, -2);
            Button view = style.button("View peaks", v -> openSaved(entry));
            view.setEnabled(!loading);
            Button delete = style.button("Delete", v -> confirmDelete(entry));
            delete.setEnabled(!loading);
            style.beside(line, view, 5);
            Button export = style.button("Export CSV to USB", v -> exportCsv(entry.id, false, "GenDash-drive-" + entry.startedAt + ".csv"));
            export.setEnabled(!loading && !documentBusy);
            style.beside(line, export, 5);
            Button reference = style.button("Boost check", v -> chooseReference(entry));
            reference.setEnabled(!loading);
            style.beside(line, reference, 5);
            style.beside(line, delete, 5);
            style.below(body, line, 7, -2);
        }
    }

    private Page logsBack = Page.DASH;

    private void openLogs() {
        if (page == Page.SETTINGS || page == Page.DASH || page == Page.SIGNALS) logsBack = page;
        leaveTimedView();
        if (page != Page.LOGS) entries = Collections.emptyList();
        int request = ++requestId;
        page = Page.LOGS;
        loading = true;
        render();
        final long currentLog = recorder == null ? -1 : logStartedAt;
        files.execute(() -> {
            List<SessionLog.Entry> found = new ArrayList<>();
            String error = null;
            try {
                for (SessionLog.Entry entry : SessionLog.list(directory)) if (entry.startedAt != currentLog) found.add(entry);
            } catch (IOException failure) { error = failure.getMessage(); }
            String message = error;
            ui.post(() -> {
                if (!current(request)) return;
                entries = found;
                loading = false;
                if (message != null) logNotice = message;
                render();
            });
        });
    }

    private boolean current(int request) { return current(Page.LOGS, request); }

    private boolean current(Page expected, int request) { return !isDestroyed() && page == expected && request == requestId; }

    private void openSaved(SessionLog.Entry entry) {
        int request = ++requestId;
        loading = true;
        render();
        files.execute(() -> {
            try {
                SessionLog.Data data = SessionLog.read(directory, entry);
                ui.post(() -> {
                    if (!current(request)) return;
                    if (data.size() == 0) {
                        loading = false;
                        logNotice = "No complete readings in that log.";
                        render();
                        return;
                    }
                    review = new Review(entry, data, data.peaks, 0, data.duration());
                    move(Page.LOG_PEAKS);
                });
            } catch (IOException failure) {
                ui.post(() -> {
                    if (!current(request)) return;
                    loading = false;
                    logNotice = "Could not open that log.";
                    render();
                });
            }
        });
    }

    private void confirmDelete(SessionLog.Entry entry) {
        showDialog(dialogBuilder().setTitle("Delete this log?")
                .setMessage(date(entry) + " will be removed from this device.")
                .setPositiveButton("Delete", (window, selection) -> delete(entry))
                .setNegativeButton("Cancel", null));
    }

    private void delete(SessionLog.Entry entry) {
        int request = ++requestId;
        loading = true;
        render();
        files.execute(() -> {
            boolean removed = SessionLog.delete(directory, entry);
            ui.post(() -> {
                if (!current(request)) return;
                logNotice = removed ? "Log deleted." : "Could not delete that log.";
                openLogs();
            });
        });
    }

    private void toggleLog() {
        if (samplingLog) {
            stopLog("");
        } else if (recorder == null && foreground) {
            logStartedAt = System.currentTimeMillis();
            logClock = SystemClock.elapsedRealtime();
            nextLogSampleAt = logClock + SessionLog.SAMPLE_MS;
            stopReason = "";
            logNotice = "";
            recorder = new Recording(directory, logStartedAt, result -> ui.post(() -> finished(result)));
            samplingLog = true;
            recorder.offer(0, readFrame(logClock));
            if (page == Page.LOGS) render();
            else updateRecording(logClock);
        }
    }

    private void stopLog(String reason) {
        if (!samplingLog) return;
        samplingLog = false;
        stopReason = reason;
        recorder.finish();
        updateRecording(SystemClock.elapsedRealtime());
    }

    private void finished(Recording.Result result) {
        recorder = null;
        samplingLog = false;
        if (isDestroyed()) return;
        String notice;
        if (result.error != null) {
            notice = result.entry == null ? "Log not saved: " + result.error.getMessage()
                    : "Recording stopped early. Readable samples were saved.";
        } else notice = result.entry != null ? "Log saved." : "No vehicle samples were received, so no log was saved.";
        logNotice = stopReason + notice;
        if (foreground && page != Page.LOGS) toast(logNotice);
        if (page == Page.LOGS) openLogs();
        else updateRecording(SystemClock.elapsedRealtime());
    }

    private void updateRecording(long now) {
        if (recordingClock == null) return;
        if (recordButton != null) {
            String action = samplingLog ? "Stop log" : recorder == null ? "Start log" : "Saving…";
            if (!TextUtils.equals(recordButton.getText(), action)) recordButton.setText(action);
            recordButton.setSelected(samplingLog);
            recordButton.setEnabled(recorder == null || samplingLog);
            recordButton.setTextColor(samplingLog ? palette.recording() : page == Page.SETTINGS ? palette.dim : palette.text);
        }
        long seconds = (now - logClock) / 1000;
        if (samplingLog) {
            if (recordingClock.getVisibility() != View.VISIBLE) recordingClock.setVisibility(View.VISIBLE);
            String clock = "●  " + DashTime.elapsed(seconds * 1000);
            if (!TextUtils.equals(recordingClock.getText(), clock)) recordingClock.setText(clock);
        } else recordingClock.setVisibility(View.GONE);
    }

    @Override public void metric(Metric metric) {
        review = liveReview();
        graphBack = Page.DASH;
        chartMetric = metric;
        move(Page.GRAPH);
    }

    @Override public void allPeaks() {
        review = liveReview();
        move(Page.LIVE_PEAKS);
    }

    @Override public void openTile(DashboardLayout.Focus focus) {
        if (focus == DashboardLayout.Focus.TIMER) {
            if (pages.index(Dashboard.DRAG) < 0) toast("Drag is hidden. Show it in Customization → Dashboard Pages.");
            else selectDashboard(Dashboard.DRAG);
        }
        else if (focus == DashboardLayout.Focus.LOGS) openLogs();
        else if (focus == DashboardLayout.Focus.WARMUP) openWarmup(Page.DASH);
        else if (focus == DashboardLayout.Focus.RUNS) openRuns(Page.DASH);
        else if (focus == DashboardLayout.Focus.SIGNALS) openSignals(Page.DASH);
    }

    @Override public void openOctaneLearning() { openOctaneLog(Page.DASH); }

    private void openWarmup(Page back) { warmupBack = back; move(Page.WARMUP); }

    private void openSignals(Page back) { signalsBack = back; move(Page.SIGNALS); }

    private float freshLegacySelector(long now) {
        float legacy = hscan.get(Metric.GEAR_SELECTOR);
        return carStatus == FactoryTelemetryFeed.Status.LIVE && SignalHealth.state(legacy,
                polledHealth.last(Metric.GEAR_SELECTOR), now, SignalPanel.POLL_AGE_MS) == SignalHealth.State.LIVE
                ? legacy : Float.NaN;
    }

    private boolean selectorVisible() {
        // A dialog can already be open before the dashboard loses window focus.
        if (!hasWindowFocus() || dialog != null) return false;
        if (live != null) return live.selectorVisible();
        if (track != null) return track.selectorVisible();
        return myDashView != null && myDashSelector && myDashView.selectorVisible();
    }

    // A scroll or resize can hide and reveal the digits between frames. Only present() may restore them.
    private void clearHiddenSelector() {
        AdvancedLog token = gearFeedback.advancedScope();
        if (token != null && !selectorVisible()) token.hideDisplay();
    }

    private void clearRecordedSelector() {
        AdvancedLog token = gearFeedback.advancedScope();
        if (token != null) token.hideDisplay();
    }

    private boolean factoryParkConfirmed(long now) {
        return factoryParkObservedAt(now) >= 0;
    }

    private long factoryParkObservedAt(long now) {
        if (carStatus != FactoryTelemetryFeed.Status.LIVE) return -1;
        FactoryTelemetryFeed.SelectorBatteryDetails details = car.selectorBatteryDetails(now);
        return details != null && now - details.observedAt < ConfirmedDctSelector.DISPLAY_AGE_MS
                && details.park.status == FactoryGetter.Status.VALUE && details.park.raw == 1
                && details.frame.get(Metric.GEAR_SELECTOR) == 0
                && PerformanceTelemetry.canConfirmPark(details.frame.get(Metric.SPEED), Float.NaN) ? details.observedAt : -1;
    }

    private long dctParkFromCurrentPoll(long parkObservedAt) {
        // Require Park and fresh stopped speed from the same already delivered HSCAN poll.
        return parkObservedAt >= 0 && parkObservedAt == factorySpeedAt && factorySpeedAt >= gearSpeedAt
                && hscan.get(Metric.GEAR_SELECTOR) == 0
                && PerformanceTelemetry.canConfirmPark(hscan.get(Metric.SPEED), Float.NaN) ? parkObservedAt : -1;
    }

    private void sampleGearFeedback(long now) {
        if (gearFeedback.advancedScope() != null) sampleVolunteerContext(now);
        AdvancedLog log = gearFeedback.advancedScope();
        if (advancedStatus != null && log != null) {
            String status = log.status(now);
            if (!TextUtils.equals(advancedStatus.getText(), status)) advancedStatus.setText(status);
        }
        if (!gearFeedback.active()) storeFinishedGearReport();
        if (page == Page.ADVANCED && feedbackShownActive != gearFeedback.active()) render();
        updateGearCaptureBadge(now);
    }

    private void sampleVolunteerContext(long now) {
        FactoryTelemetryFeed.SelectorBatteryDetails d = carStatus == FactoryTelemetryFeed.Status.LIVE
                && factorySpeedAt >= gearSpeedAt ? car.selectorBatteryDetails(now) : null;
        boolean paired = d != null && d.frame == hscan && d.observedAt == factorySpeedAt;
        clearHiddenSelector();
        gearFeedback.pollAdvanced(now, hscan, paired ? factorySpeedAt : -1,
                paired && d.selector.status == FactoryGetter.Status.VALUE ? d.selector.raw : Float.NaN,
                paired && d.park.status == FactoryGetter.Status.VALUE ? d.park.raw : Float.NaN,
                paired ? d.selector.status : null, paired ? d.park.status : null,
                paired ? d.battery.status : null, carStatus.name(), engine.selectorDetection());
    }

    private void updateGearCaptureBadge(long now) {
        if (gearCaptureBadge == null) return;
        int visibility = gearFeedback.active() ? View.VISIBLE : View.GONE;
        if (gearCaptureBadge.getVisibility() != visibility) gearCaptureBadge.setVisibility(visibility);
        AdvancedLog log = gearFeedback.advancedScope();
        int seconds = visibility == View.GONE ? -1 : log != null ? log.elapsedSeconds(now) : gearFeedback.manualElapsedSeconds(now);
        if (seconds >= 0 && gearBadgeSeconds == seconds) return;
        gearBadgeSeconds = seconds;
        if (visibility == View.GONE) return;
        String caption = seconds >= 0 ? (log == null ? MANUAL_TEST_BADGE : "●  ADVANCED LOG") + "  ·  " + DashTime.elapsed(seconds * 1000L)
                : gearFeedback.octaneActive() ? OCTANE_CAPTURE_BADGE : GEAR_CAPTURE_BADGE;
        if (!TextUtils.equals(caption, gearCaptureBadge.getText())) gearCaptureBadge.setText(caption);
    }

    // Session options are user notes, never inferred from the engine or carried across captures.
    private OctaneEvidence.Phase advancedPhase = OctaneEvidence.Phase.UNMARKED;
    private OctaneEvidence.DriveModeNote advancedMode = OctaneEvidence.DriveModeNote.UNKNOWN;
    private OctaneEvidence.CalibrationNote advancedCalibration = OctaneEvidence.CalibrationNote.UNKNOWN;
    private GearFeedback.Transmission advancedTransmission = GearFeedback.Transmission.UNSPECIFIED;
    private TextView advancedStatus;
    private boolean archivePreparing;
    private Page advancedBack = Page.SETTINGS;
    private SupportAttachments attachments = SupportAttachments.NONE;
    private int archiveRequest;
    private long modalGeneration;

    private boolean advancedReview() { return page == Page.GEAR_REVIEW; }

    private void openAdvanced(Page back) {
        if (!gearControlsAllowed()) return;
        advancedBack = back;
        move(Page.ADVANCED);
    }

    private void showAdvanced(LinearLayout body) {
        AdvancedLog token = gearFeedback.advancedScope();
        String report = gearFeedback.text();
        feedbackShownActive = gearFeedback.active();
        if (gearLoading) {
            section(body, "Private report", "Checking local storage…");
            return;
        }
        if (token != null) {
            section(body, "Recording", null);
            advancedStatus = style.label(token.status(SystemClock.elapsedRealtime()), 17, palette.text);
            style.below(body, advancedStatus, 6, -2);
            style.below(body, style.button("Stop advanced log", v -> {
                long now = SystemClock.elapsedRealtime();
                if (page != Page.ADVANCED || gearFeedback.advancedScope() != token || !gearControlsAllowed()) return;
                gearFeedback.stop(now, GearFeedback.End.USER);
                storeFinishedGearReport();
                render();
            }), 8, -2);
        } else if (report != null) {
            section(body, AdvancedLog.isUnified(report) ? "Capture complete" : "Saved report · earlier format",
                    gearWriting ? "Saving a private copy…" : gearCopyNotice());
            style.below(body, style.button("Review report", v -> openGearReview(report)), 8, -2);
            if (AdvancedLog.isReport(report)) style.below(body, style.label(AdvancedLog.summary(report), 16, palette.text), 6, -2);
            if (ManualGearCapture.isReport(report)) style.below(body, style.label(ManualGearCapture.summary(report), 16, palette.text), 6, -2);
            if (!gearStoreError.isEmpty()) style.below(body, style.label(gearStoreError, 15, palette.text), 4, -2);
        } else if (!gearStoreError.isEmpty()) {
            section(body, "Private storage", gearStoreError);
            style.below(body, style.button("Discard unreadable copy", v -> confirmDiscardGearReport()), 5, -2);
        } else if (!feedbackShownActive) {
            style.below(body, style.button("Start advanced log", v -> confirmAdvanced()), 7, -2);
            section(body, "Optional notes", null);
            style.below(body, advancedChoice("Transmission", new GearFeedback.Transmission[] {
                            GearFeedback.Transmission.DCT, GearFeedback.Transmission.UNSPECIFIED}, advancedTransmission,
                    value -> advancedTransmission = value), 6, -2);
            style.below(body, advancedChoice("Refuel context", OctaneEvidence.Phase.values(), advancedPhase,
                    value -> advancedPhase = value), 6, -2);
            style.below(body, advancedChoice("Drive mode note", OctaneEvidence.DriveModeNote.values(), advancedMode,
                    value -> advancedMode = value), 6, -2);
            style.below(body, advancedChoice("Factory/tuned note", OctaneEvidence.CalibrationNote.values(), advancedCalibration,
                    value -> advancedCalibration = value), 6, -2);
        }
        section(body, "Factory gear feed", null);
        dctStatus = style.label(engine.selectorStatus(SystemClock.elapsedRealtime()), 16, palette.text);
        style.below(body, dctStatus, 5, -2);
    }

    private boolean canStartAdvanced() {
        return page == Page.ADVANCED && !gearLoading && gearStoreError.isEmpty() && !gearFeedback.active()
                && gearFeedback.text() == null && gearControlsAllowed();
    }

    private void confirmAdvanced() {
        final GearFeedback.Transmission transmission = advancedTransmission;
        if (!canStartAdvanced()) return;
        final int appBuild = installedAppBuild();
        final OctaneEvidence.Phase phase = advancedPhase;
        final OctaneEvidence.DriveModeNote mode = advancedMode;
        final OctaneEvidence.CalibrationNote calibration = advancedCalibration;
        showDialog(dialogBuilder().setTitle("Record a private log?")
                .setMessage("Records speed, gear, other available readings, software versions, factory signal names and your notes. "
                        + "No VIN, GPS, ECU scan or upload.\n\n"
                        + "The log stays on this head unit until you export it to USB. It stops after 10 minutes or when you leave GenDash. "
                        + "The driver should not use the screen while moving.")
                .setNegativeButton("Cancel", null).setPositiveButton("I accept · Start", (d, n) -> {
                    long now = SystemClock.elapsedRealtime();
                    if (!canStartAdvanced()) return;
                    AdvancedLog token = gearFeedback.startAdvanced(phase, mode, calibration,
                            Build.PRODUCT, Build.VERSION.INCREMENTAL, now, getPackageName(), appBuild, transmission,
                            new UnifiedEvidence.Device(Build.MODEL, Build.DEVICE, Build.VERSION.RELEASE, Build.VERSION.SDK_INT));
                    if (token == null) return;
                    engine.noteListener(token);
                    advancedPhase = OctaneEvidence.Phase.UNMARKED;
                    advancedMode = OctaneEvidence.DriveModeNote.UNKNOWN;
                    advancedCalibration = OctaneEvidence.CalibrationNote.UNKNOWN;
                    advancedTransmission = GearFeedback.Transmission.UNSPECIFIED;
                    gearNotice = "";
                    final ClassLoader loader = getClassLoader();
                    try {
                        OCTANE_NAMES.execute(() -> {
                            if (gearFeedback.advancedScope() != token) return;
                            VehicleDiscovery discovery = new VehicleDiscovery();
                            String names = SignalInventory.collect(loader, discovery);
                            if (gearFeedback.advancedScope() != token) return;
                            String deep = DeepInventory.collect(loader);
                            if (gearFeedback.advancedScope() != token) return;
                            token.inventory(names, CaptureCandidates.scan(loader), discovery, deep, SystemClock.elapsedRealtime());
                        });
                    } catch (RejectedExecutionException busy) { /* Report marks inventory not completed. */ }
                    move(Page.DASH);
                }));
    }

    private void openOctaneLog(Page back) {
        if (!gearControlsAllowed()) return;
        octaneBack = back;
        move(Page.OCTANE);
    }

    private boolean gearControlsAllowed() { return foreground && !documentBusy; }

    private boolean reportControlsAllowed(String report) {
        return report != null && gearControlsAllowed();
    }

    private void openGearReview(String report) {
        if (page != Page.ADVANCED || report == null || report != gearFeedback.text() || !reportControlsAllowed(report)) return;
        gearReviewBack = page;
        attachments = SupportAttachments.NONE;
        gearPreviewPage = 0;
        move(Page.GEAR_REVIEW);
    }

    private void showOctaneLog(LinearLayout body) {
        OctanePreview.showStatus(body, style);
        octaneMonitor = new OctanePreview.LivePanel(body, style, units);
        style.below(body, style.button("Advanced Logs  ›", v -> openAdvanced(Page.OCTANE)), 5, -2);
    }

    private interface OctaneNoteSelection<T> { void select(T value); }

    private <T extends Enum<T>> Button advancedChoice(String title, T[] choices, T selected, OctaneNoteSelection<T> selection) {
        return style.button(title + ": " + selected, v -> {
            if (page != Page.ADVANCED || !gearControlsAllowed()) return;
            String[] labels = new String[choices.length];
            for (int i = 0; i < choices.length; i++) labels[i] = choices[i].toString();
            showDialog(dialogBuilder().setTitle(title).setSingleChoiceItems(labels, selected.ordinal(), (d, which) -> {
                d.dismiss();
                if (page != Page.ADVANCED || !gearControlsAllowed()) return;
                selection.select(choices[which]);
                render();
            }).setNegativeButton("Cancel", null));
        });
    }

    private void loadGearReport() {
        REPORT_FILES.execute(() -> {
            String saved = null;
            boolean read = false;
            try { saved = gearStore.load(); read = true; }
            catch (IOException | RuntimeException ignored) { }
            final String recovered = saved;
            final boolean readable = read;
            ui.post(() -> {
                if (isDestroyed()) return;
                gearFeedback.restore(recovered);
                gearStored = recovered != null;
                gearLoading = false;
                if (!readable) gearStoreError = "Could not read the report stored on this head unit.";
                refreshGearTools();
            });
        });
    }

    private void refreshGearTools() {
        if (foreground && !isDestroyed() && (page == Page.GEAR_REVIEW || page == Page.ADVANCED)) render();
    }

    private void storeFinishedGearReport() {
        if (gearLoading || gearStored || gearWriting || !gearStoreError.isEmpty()) return;
        String report = gearFeedback.text();
        if (report == null) return;
        gearWriting = true;
        REPORT_FILES.execute(() -> {
            boolean saved = false;
            try { gearStore.save(report); saved = true; }
            catch (IOException | RuntimeException ignored) { }
            final boolean verified = saved;
            ui.post(() -> {
                if (isDestroyed()) return;
                gearWriting = false;
                gearStored = verified;
                if (!verified) gearStoreError = "Could not store a private copy. Export the report before closing GenDash.";
                refreshGearTools();
            });
        });
    }

    private boolean gearExportAllowed(String report) {
        if (!reportControlsAllowed(report) || report != gearFeedback.text()) return false;
        storeFinishedGearReport();
        if (!gearWriting) return true;
        showGearNotice("Wait for the private copy to finish, then retry.");
        return false;
    }

    private String gearCopyNotice() {
        return gearStored ? "Stored privately on this head unit." : "The report is only in memory. Do not close GenDash.";
    }

    private int installedAppBuild() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; }
        catch (PackageManager.NameNotFoundException unavailable) { return -1; }
    }

    private void showGearReview(LinearLayout body) {
        String report = gearFeedback.text();
        if (report == null) {
            style.below(body, style.label("No finished report.", 16, palette.dim), 0, -2);
            return;
        }
        if (AdvancedLog.isReport(report)) style.below(body, style.label(AdvancedLog.summary(report), 16, palette.text), 5, -2);
        if (ManualGearCapture.isReport(report)) style.below(body, style.label(ManualGearCapture.summary(report), 16, palette.text), 5, -2);
        LinearLayout row = style.row();
        style.share(row, style.button("Save to USB", v -> saveGearReportToUsb(report)), 1, 0, -2);
        style.share(row, style.button("Discard report", v -> confirmDiscardGearReport()), 1, 6, -2);
        style.below(body, row, 5, -2);
        style.below(body, style.label(gearWriting ? "Storing a private copy…" : gearCopyNotice(), 15, palette.dim), 6, -2);
        if (!gearStoreError.isEmpty()) {
            style.below(body, style.label(gearStoreError, 15, palette.text), 5, -2);
            style.below(body, style.button("Retry local save", v -> {
                if (!gearExportAllowed(report)) return;
                gearStoreError = "";
                storeFinishedGearReport();
                render();
            }), 5, -2);
        }
        gearNoticeView = style.label(gearNotice, 15, palette.text);
        gearNoticeView.setVisibility(gearNotice.isEmpty() ? View.GONE : View.VISIBLE);
        style.below(body, gearNoticeView, 6, -2);

        if (AdvancedLog.isUnified(report)) {
            section(body, "Optional saved drives & runs", attachments.empty()
                    ? "None included"
                    : archiveSelectionSummary());
            style.below(body, style.button("Choose saved records…", v -> chooseReportArchives(report)), 6, -2);
        }
        if (AdvancedLog.hasHistory(report)) {
            section(body, "Drive mode history", AdvancedLog.history(report));
        }
        if (gearPreview == null) gearPreview = new GearFeedback.Preview(report);
        if (gearPreview.size() > 1) {
            row = style.row();
            Button previous = style.button("Previous page", v -> pageGearPreview(-1));
            previous.setEnabled(gearPreviewPage > 0);
            Button next = style.button("Next page", v -> pageGearPreview(1));
            next.setEnabled(gearPreviewPage + 1 < gearPreview.size());
            style.share(row, previous, 1, 0, -2);
            style.beside(row, style.label("Page " + (gearPreviewPage + 1) + " of " + gearPreview.size(), 14, palette.dim), 6);
            style.share(row, next, 1, 6, -2);
            style.below(body, row, 5, -2);
        }
        TextView preview = style.label(gearPreview.displayPage(gearPreviewPage), 14, palette.text);
        preview.setTypeface(android.graphics.Typeface.MONOSPACE);
        preview.setTextIsSelectable(true);
        style.below(body, preview, 8, -2);
    }

    private static String archiveLabel(SupportAttachments.Choice choice) {
        return choice.label() + " · " + date(choice.startedAt);
    }

    private String archiveDetails(SupportAttachments.Reviewed record) {
        return DashTime.elapsed(record.duration) + " · " + record.samples + " samples · Peak speed "
                + units.get(Metric.SPEED).displayWithUnit(record.peakSpeed);
    }

    private String archiveSelectionSummary() {
        StringBuilder text = new StringBuilder().append(attachments.size()).append(" selected · Max 8 MiB total history");
        int shown = 0;
        for (SupportAttachments.Reviewed record : attachments.records()) {
            if (shown++ >= 3) { text.append("\nMore are selected."); break; }
            text.append('\n').append(archiveLabel(record.source)).append('\n').append(archiveDetails(record));
        }
        return text.toString();
    }

    private boolean archiveReviewAllowed(String report) {
        return !isDestroyed() && advancedReview() && AdvancedLog.isUnified(report)
                && report == gearFeedback.text() && reportControlsAllowed(report);
    }

    private boolean archiveRequestCurrent(int ticket, long modal, String report) {
        return ticket == archiveRequest && modal == modalGeneration
                && dialog == null && archiveReviewAllowed(report);
    }

    private void chooseReportArchives(String report) {
        if (dialog != null || archivePreparing || !archiveReviewAllowed(report)) return;
        final int ticket = ++archiveRequest;
        final long modal = modalGeneration;
        final long activeDrive = recorder == null ? -1 : logStartedAt;
        showGearNotice("Looking up saved records…");
        files.execute(() -> {
            List<SupportAttachments.Choice> choices;
            try { choices = SupportAttachments.list(directory, runsDirectory, activeDrive); }
            catch (IOException | RuntimeException invalid) {
                ui.post(() -> {
                    if (archiveRequestCurrent(ticket, modal, report)) showGearNotice("Could not read saved records.");
                });
                return;
            }
            ui.post(() -> {
                if (!archiveRequestCurrent(ticket, modal, report)) return;
                showGearNotice(choices.isEmpty() ? "No completed drive logs or timing runs saved." : "");
                if (choices.isEmpty()) return;
                String[] labels = new String[choices.size()];
                boolean[] selected = new boolean[choices.size()];
                for (int i = 0; i < choices.size(); i++) {
                    SupportAttachments.Choice choice = choices.get(i);
                    labels[i] = archiveLabel(choice);
                    for (SupportAttachments.Reviewed prior : attachments.records()) {
                        if (prior.source.same(choice)) {
                            selected[i] = true;
                            labels[i] += "\n" + archiveDetails(prior);
                        }
                    }
                }
                showDialog(dialogBuilder().setTitle("Include these records? · 8 MiB limit")
                        .setMultiChoiceItems(labels, selected, (d, which, checked) -> selected[which] = checked)
                        .setNegativeButton("Cancel", null).setPositiveButton("Use selection", (d, which) -> {
                            if (d != dialog || ticket != archiveRequest || !archiveReviewAllowed(report)) return;
                            List<SupportAttachments.Choice> checked = new ArrayList<>();
                            for (int i = 0; i < selected.length; i++) if (selected[i]) checked.add(choices.get(i));
                            // Release the owned modal now; its queued onDismiss may arrive after a fast file result.
                            dialog = null;
                            d.dismiss();
                            prepareReviewedArchives(report, checked);
                        }));
            });
        });
    }

    private void prepareReviewedArchives(String report, List<SupportAttachments.Choice> choices) {
        final int ticket = ++archiveRequest;
        final long modal = modalGeneration;
        archivePreparing = true;
        attachments = SupportAttachments.NONE;
        render();
        showGearNotice("Checking selected records for review…");
        files.execute(() -> {
            SupportAttachments verified = SupportAttachments.NONE;
            String notice = "";
            try {
                verified = SupportAttachments.review(choices);
                if (!verified.empty()) notice = "Check the selected record summary below before saving to USB.";
            } catch (GearUsbExport.Unavailable rejected) { notice = rejected.getMessage(); }
            catch (IOException | RuntimeException failure) { notice = "Could not verify the selected records. No history was attached."; }
            final SupportAttachments reviewed = verified;
            final String outcome = notice;
            ui.post(() -> {
                if (ticket != archiveRequest) return;
                archivePreparing = false;
                if (!archiveRequestCurrent(ticket, modal, report)) return;
                attachments = reviewed;
                showGearNotice(outcome);
                render();
            });
        });
    }

    private void pageGearPreview(int direction) {
        if (!reportControlsAllowed(gearFeedback.text())) return;
        gearPreviewPage = Math.max(0, Math.min(gearPreview.size() - 1, gearPreviewPage + direction));
        render();
    }

    private void confirmDiscardGearReport() {
        if (!canDiscardGearReport() || gearWriting || gearLoading) return;
        final String shown = gearFeedback.text();
        showDialog(dialogBuilder().setTitle("Discard this report?")
                .setMessage("This clears the in-app copy. Files you already saved to USB are unaffected.")
                .setNegativeButton("Cancel", null).setPositiveButton("Discard", (d, n) -> {
                    if (shown != gearFeedback.text()) return;
                    if (!canDiscardGearReport() || gearWriting) return;
                    documentBusy = true;
                    REPORT_FILES.execute(() -> {
                        boolean deleted = false;
                        try { gearStore.discard(); deleted = true; }
                        catch (IOException | RuntimeException ignored) { }
                        final boolean removed = deleted;
                        ui.post(() -> {
                            if (isDestroyed()) return;
                            documentBusy = false;
                            if (!removed) {
                                if (page == Page.GEAR_REVIEW) showGearNotice("Could not discard the local report.");
                                else if (foreground) toast("Could not discard the local report.");
                                return;
                            }
                            gearFeedback.discard();
                            gearStored = false;
                            gearStoreError = "";
                            gearPreview = null;
                            gearNotice = "";
                            if (page == Page.GEAR_REVIEW) move(gearReviewBack);
                            else refreshGearTools();
                        });
                    });
                }));
    }

    private boolean canDiscardGearReport() {
        String report = gearFeedback.text();
        if (report != null) return page == Page.GEAR_REVIEW && reportControlsAllowed(report);
        return page == Page.ADVANCED && !gearStoreError.isEmpty() && gearControlsAllowed();
    }

    private void saveGearReportToUsb(String report) {
        if (page != Page.GEAR_REVIEW || !gearExportAllowed(report)) return;
        if (archivePreparing) { showGearNotice("Wait for the selected records to finish checking."); return; }
        archiveRequest++;
        final SupportAttachments selected = attachments;
        documentBusy = true;
        final String localStatus = gearCopyNotice();
        showGearNotice("Saving to USB… Leave the drive inserted.");
        files.execute(() -> {
            String notice;
            try { notice = usbSavedNotice(gearUsb.saveReport(report, () -> getExternalFilesDirs(null), () -> { }, selected)); }
            catch (GearUsbExport.Unavailable unavailable) { notice = unavailable.getMessage(); }
            catch (GearUsbExport.Failure failure) { notice = failure.getMessage() + " " + localStatus; }
            catch (IOException | RuntimeException failure) { notice = "The USB export did not finish. " + localStatus; }
            final String result = notice;
            ui.post(() -> finishGearSave(result));
        });
    }

    private void showGearNotice(String notice) {
        gearNotice = notice;
        if (gearNoticeView != null && !isDestroyed()) {
            gearNoticeView.setText(notice);
            gearNoticeView.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private void finishGearSave(String notice) {
        documentBusy = false;
        showGearNotice(notice);
    }

    private void openSelectorBatteryDetails() {
        long now = SystemClock.elapsedRealtime();
        FactoryTelemetryFeed.SelectorBatteryDetails details = car.selectorBatteryDetails(now);
        String report = details == null ? "No recent factory poll.\n" + carStatus.label : details.describe();
        showDialog(dialogBuilder().setTitle("Selector & 12V details")
                .setMessage(report + "\n" + charge.describe(now) + car.selectorHistory())
                .setPositiveButton("Close", null));
    }

    @Override public void gForceGraphs() {
        Metric[] axes = {Metric.G_LONGITUDINAL, Metric.G_LATERAL};
        showDialog(dialogBuilder().setTitle("G-force graphs")
                .setItems(new String[] {axes[0].label, axes[1].label}, (window, which) -> metric(axes[which]))
                .setNegativeButton("Cancel", null));
    }

    private Review liveReview() {
        long end = SystemClock.elapsedRealtime() - openedAt;
        long start = liveGraphWindow.startAt(end);
        return new Review(null, graphHistory.snapshot(start), openingPeaks.copy(), start, end);
    }

    private void showPeakTable(LinearLayout body, boolean narrow) {
        style.below(body, style.label(review.saved() ? date(review.entry) + "  ·  " + DashTime.elapsed(review.to) + "  ·  "
                + review.series.size() + " samples" : "Since GenDash opened", 18, palette.dim), 0, -2);
        Metric[] metrics = Metric.shown();
        int columns = narrow ? 2 : 5;
        LinearLayout row = null;
        for (int i = 0; i < metrics.length; i++) {
            if (i % columns == 0) {
                row = style.row();
                row.setMinimumHeight(style.dp(84));
                style.fill(body, row);
                ((LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = style.dp(6);
            }
            Metric metric = metrics[i];
            LinearLayout card = style.panel(8);
            style.action(card, v -> {
                graphBack = page;
                chartMetric = metric;
                move(Page.GRAPH);
            });
            card.addView(style.title(metric.label, 16));
            String high = metric.numeric() ? units.get(metric).displayWithUnit(review.peaks.high(metric)) : "View positions";
            style.below(card, style.number(high, metric.numeric() ? 25 : 17, palette.accent), 2, -2);
            long time = review.peaks.at(metric);
            style.below(card, style.label(!metric.numeric() ? "P / R / N / D  ›" : time < 0 ? "No signal  ›"
                    : "Peak at " + DashTime.scrub(time) + "  ›", 12, palette.dim), 2, -2);
            style.share(row, card, 1, i % columns == 0 ? 0 : 6, -1);
        }
        // Keep the last row in line with the ones above.
        for (int i = metrics.length; i % columns != 0; i++) style.share(row, new View(this), 1, 6, -1);
    }

    private void showGraph(LinearLayout body) {
        Metric metric = chartMetric;
        Unit unit = units.get(metric);
        LinearLayout plot = style.column();
        if (review.saved()) style.below(plot, style.label(date(review.entry), 18, palette.dim), 0, -2);
        float peak = review.peaks.high(metric);
        long at = review.peaks.at(metric);
        TextView reading = style.number("—", 30, palette.accent);
        TextView timestamp = style.label("", 16, palette.dim);
        SessionGraph graph = new SessionGraph(this, style, review.series, metric, unit, review.from, review.to, peak, at, !review.saved(),
                (time, value) -> {
                    reading.setText(unit.displayWithUnit(value));
                    timestamp.setText(time < 0 ? ""
                            : "At " + DashTime.precise(time) + (Float.isNaN(value) ? " · no reading" : ""));
                });
        graph.setBackground(style.box(palette.panel, palette.border));
        graph.setMinimumHeight(style.dp(140));
        style.fill(plot, graph);
        if (review.saved()) ((LinearLayout.LayoutParams) graph.getLayoutParams()).topMargin = style.dp(6);
        style.below(plot, graph.navigation(), 6, -2);
        View cursor = stat(review.saved() ? "Cursor" : "Reading", reading, timestamp);
        TextView high = style.number("", 30, palette.accent), highAt = style.label("", 16, palette.dim);
        TextView low = style.number("", 30, palette.accent);
        Runnable readings = () -> {
            high.setText(unit.displayWithUnit(review.peaks.high(metric)));
            long time = review.peaks.at(metric);
            highAt.setText(time < 0 ? "No reading" : "At " + DashTime.scrub(time) + (time < review.from ? " · before this graph" : ""));
            low.setText(unit.displayWithUnit(review.peaks.low(metric)));
            if (graph.following()) {
                int last = review.series.size() - 1;
                reading.setText(unit.displayWithUnit(last < 0 ? Float.NaN : review.series.valueAt(last, metric)));
                timestamp.setText("Now");
            }
        };
        readings.run();
        if (!review.saved()) graphRefresh = () -> {
            if (!graph.following()) return;
            review = liveReview();
            graph.follow(review.series, review.from, review.to, review.peaks.high(metric), review.peaks.at(metric));
            readings.run();
        };
        if (!metric.numeric()) {
            style.graphPage(body, plot, cursor);
            return;
        }
        style.graphPage(body, plot,
                stat(review.saved() ? "Session peak" : "Peak since opening", high, highAt),
                stat(review.saved() ? "Session low" : "Low since opening", low, style.label("", 16, palette.dim)),
                cursor);
    }

    private View stat(String label, TextView number, TextView footer) {
        LinearLayout tile = style.panel(10);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.addView(style.label(label, 18, palette.dim));
        style.below(tile, number, 2, -2);
        style.below(tile, footer, 2, -2);
        return tile;
    }

    private void section(LinearLayout content, String title, String caption) {
        style.below(content, style.title(title, 24), content.getChildCount() == 0 ? 12 : 18, -2);
        if (caption != null) style.below(content, style.label(caption, 18, palette.dim), 3, -2);
    }

    private AlertDialog.Builder dialogBuilder() {
        int choice = style.lightChrome() ? android.R.style.Theme_Holo_Light_Dialog : android.R.style.Theme_Holo_Dialog;
        return new AlertDialog.Builder(new ContextThemeWrapper(this, choice));
    }

    private void showDialog(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        modalGeneration++;
        clearRecordedSelector();
        dialog = builder.show();
        style.dress(dialog);
        dialog.setOnDismissListener(window -> { if (dialog == window) dialog = null; });
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    private static String date(SessionLog.Entry session) {
        return date(session.startedAt);
    }

    private static String date(long millis) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(millis));
    }

    private void move(Page next) {
        if (page == Page.ENGINE_CHECK && next != page) {
            namesTicket++;
            checkingNames = false;
            engineNames = null;
        }
        if (page == Page.SIGNAL_RECORDER && next != page) {
            signalNotice = null;
            if (signalRecorder != null) signalRecorder.stop();
        }
        if (page == Page.GEAR_REVIEW && next != Page.GEAR_REVIEW) {
            if (dialog != null) dialog.dismiss();
            archiveRequest++;
            archivePreparing = false;
            attachments = SupportAttachments.NONE;
        }
        if (page != next) leaveTimedView();
        if (next != Page.DASH) shiftPattern.reset();
        if (page == Page.RUN_REVIEW && next != Page.RUN_REVIEW) traceA = traceB = null;
        page = next;
        requestId++;
        loading = false;
        render();
    }

    // Some radios reject Android's finishActivity call. Keep the app alive for
    // the normal pause/resume handoff instead of losing LAST MODE in a crash.
    @Override public void finish() {
        try {
            super.finish();
        } catch (SecurityException denied) {
            try {
                if (moveTaskToBack(false)) return; // Only background our own root task.
            } catch (SecurityException unavailable) {
                // The radio can refuse both actions. Let the user choose Home.
            }
            toast("Use Home to leave GenDash.");
        }
    }

    @Override public void onBackPressed() {
        if (tributeUntil > 0) { clearTribute(); return; }
        switch (page) {
            case DASH:
                if (dashboard == pages.start) super.onBackPressed();
                else selectDashboard(pages.start);
                break;
            case SETTINGS:
                if (settingsGroup == SettingsGroup.INDEX) move(Page.DASH);
                else openSettingsGroup(settingsGroup.parent);
                break;
            case GRAPH: move(graphBack); break;
            case LOGS: move(logsBack); break;
            case LOG_PEAKS: openLogs(); break;
            case RUNS:
                if (runsBack == Page.LOGS) openLogs(); else move(runsBack);
                break;
            case RUN_REVIEW: move(Page.RUNS); break;
            case BOOST_CHECK: boostTrace = referenceTrace = null; openLogs(); break;
            case WARMUP: move(warmupBack); break;
            case SIGNALS: move(signalsBack); break;
            case GEAR_REVIEW: move(gearReviewBack); break;
            case ADVANCED: move(advancedBack); break;
            case OCTANE: move(octaneBack); break;
            case PAGES: case ENGINE_CHECK: case SIGNAL_RECORDER:
            case CUSTOM_LOOK: case RPM_REDLINE: case LAYOUT: move(Page.SETTINGS); break;
            case SHIFT_LIGHT: case GARAGE: case LOOK_SHARE: move(Page.SETTINGS); break;
            case MY_DASH_EDIT: move(Page.DASH); break;
            default: move(Page.DASH);
        }
    }

    private static final class Review {
        final SessionLog.Entry entry;
        final Timeline series;
        final Timeline.Peaks peaks;
        final long from, to;
        Review(SessionLog.Entry entry, Timeline series, Timeline.Peaks peaks, long from, long to) {
            this.entry = entry;
            this.series = series;
            this.peaks = peaks;
            this.from = from;
            this.to = to;
        }
        boolean saved() { return entry != null; }
    }
}
