// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.ContextThemeWrapper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import one.gendash.DashboardPages.Dashboard;
import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.SettingsPages.SettingsGroup;

public final class GenDashActivity extends Activity implements LiveDashboard.Actions {
    static final String APP_VERSION = "0.5.10";
    enum Page { DASH, SETTINGS, CUSTOM_LOOK, RPM_REDLINE, LAYOUT, SHIFT_LIGHT, GARAGE, MY_DASH_EDIT, LOOK_SHARE, LOGS, LIVE_PEAKS, LOG_PEAKS, GRAPH, RUNS, RUN_REVIEW,
        BOOST_CHECK, WARMUP, SIGNALS, ADVANCED, PAGES, ENGINE_CHECK }
    static final Dashboard[] DASHBOARDS = Dashboard.values();
    static final String LIVE_GRAPH_WINDOW = "live.graph.window.v1";

    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService files = Executors.newSingleThreadExecutor();
    private final PerformanceHistory recent = new PerformanceHistory();
    // Share immutable frames but keep the frequently redrawn dashboard traces short.
    final PerformanceHistory graphHistory = LiveGraphWindow.newHistory();
    private final PerformanceHistory temperatures = new PerformanceHistory(WarmupPanel.WINDOW_MS, WarmupPanel.INTERVAL_MS);
    private final SignalHealth polledHealth = new SignalHealth();
    GearUsbExport gearUsb;

    final Timeline.Peaks openingPeaks = new Timeline.Peaks();
    final DashboardUnits units = new DashboardUnits();
    final MyDashData myDashData = new MyDashData(units);
    FactoryTelemetryFeed car;
    BatteryCharge charge;
    private FactoryEngineFeed engine;
    private Choreographer vsync;
    Frame hscan = PerformanceTelemetry.vehicleUnavailable();
    FactoryTelemetryFeed.Status carStatus = FactoryTelemetryFeed.Status.CHECKING;
    boolean foreground;
    private long factorySpeedAt = -1; // Time of SPEED in the current HSCAN frame, not the last good sample.

    private long gearSpeedAt = -1;
    private boolean refreshPending;
    long openedAt;
    private long nextTempSampleAt;
    SharedPreferences preferences;
    private static final String LAST_MODE = "driveMode.last.v1";
    DriveModeLink.Mode lastMode, displayedMode;
    DashboardPalette palette;
    LiveGraphWindow liveGraphWindow;
    DashboardPages pages;
    DashStyle style;

    final HeaderBar headerBar = new HeaderBar(this);
    final SettingsPages settingsPages = new SettingsPages(this);
    final LookPages lookPages = new LookPages(this);
    final MyDashPages myDashPages = new MyDashPages(this);
    final RunPages runPages = new RunPages(this);
    final LogPages logPages = new LogPages(this);
    final GraphPages graphPages = new GraphPages(this);
    final AdvancedLogPage advancedPage = new AdvancedLogPage(this);
    File directory;
    File runsDirectory;
    Page page = Page.DASH;
    Dashboard dashboard = Dashboard.STREET;
    private Page warmupBack = Page.SETTINGS;
    private Page signalsBack = Page.SETTINGS;
    int requestId;
    boolean loading;

    private LiveDashboard live;
    private TrackDashboard track;
    private DragDashboard drag;
    DashboardSwipe dashboardScroll;
    private WarmupPanel warmupPanel;
    private SignalPanel signalPanel;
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
                        ConfirmedSelector.Readout.UNAVAILABLE);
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
            if (logPages.samplingLog && now >= logPages.nextLogSampleAt) {
                logPages.nextLogSampleAt += SessionLog.SAMPLE_MS;
                if (logPages.nextLogSampleAt <= now) logPages.nextLogSampleAt = now + SessionLog.SAMPLE_MS;
                long since = now - logPages.logClock;
                if (since > SessionLog.MAX_DURATION_MS) logPages.stopLog("Two-hour recording limit reached. ");
                else if (!logPages.recorder.offer(since, values)) logPages.stopLog("Log writer could not keep up. ");
            }
            if (live != null) live.updateTraces(elapsed);
            if (graphPages.graphRefresh != null && now >= graphPages.nextGraphAt) {
                // No faster than the trace can move by about a pixel.
                graphPages.nextGraphAt = now + Math.max(250, liveGraphWindow.millis / 600);
                graphPages.graphRefresh.run();
            }
            // Also check for readings that have gone stale while the feeds are quiet.
            requestRefresh();
            logPages.updateRecording(now);
            ui.postAtTime(this, nextTick);
        }
    };

    RadioBackup radioBackup;
    private boolean interacted;

    private void readDisplaySettings() {
        lookPages.garage = GarageProfiles.restore(preferences.getString(GarageProfiles.PREF, null));
        pages = DashboardPages.restore(preferences.getString(DashboardPages.KEY, null), preferences.getBoolean(MyDashPages.MY_DASH_ENABLED, false));
        dashboard = pages.start;
        int savedDirection = preferences.getInt(MyDashPages.STEERING_DIRECTION, 0);
        myDashPages.steeringDirection = Math.abs(savedDirection) == 1 ? savedDirection : 0;
        MyDashLayout restored = MyDashLayout.parse(preferences.getString(MyDashPages.MY_DASH_LAYOUT, null));
        myDashPages.myCanvas = restored == null ? MyDashLayout.EMPTY : restored.shown();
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
        gearUsb = new GearUsbExport(getPackageName());
        openedAt = SystemClock.elapsedRealtime();
        engine = new FactoryEngineFeed(this, ui, this::requestRefresh);
        readDisplaySettings();
        car = new FactoryTelemetryFeed(this, ui, this::onFactoryReading, headerBar::updateParkingBrake,
                () -> foreground && page == Page.DASH && hasWindowFocus());
        if (state != null) {
            int dashboardIndex = state.getInt("dashboardIndex", -1);
            if (dashboardIndex >= 0 && dashboardIndex < DASHBOARDS.length && pages.index(DASHBOARDS[dashboardIndex]) >= 0)
                dashboard = DASHBOARDS[dashboardIndex];
            logPages.pendingReference = state.getString("pendingReference");
        }
        lookPages.loadDashboardAppearance();
        radioBackup = new RadioBackup(this, preferences, new RadioBackup.Listener() {
            @Override public boolean canRestore() {
                return foreground && !interacted && !isFinishing() && page == Page.DASH
                        && dashboard == Dashboard.STREET && logPages.recorder == null && dialog == null;
            }
            @Override public void restored() {
                readDisplaySettings();
                lookPages.loadDashboardAppearance();
                render();
                toast("Dashboard settings restored from this radio");
            }
            @Override public void statusChanged(String status) {
                if (page == Page.SETTINGS && settingsPages.settingsGroup == SettingsGroup.GENERAL
                        && radioBackup.conflict() != settingsPages.radioConflictShown) render();
            }
        });
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("dashboardIndex", dashboard.ordinal());
        state.putString("pendingReference", logPages.pendingReference);
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        interacted = false;
        radioBackup.start();
        immersive();
        reconnect(false);
        ui.post(sample);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        // Split touch can give the second finger a fresh DOWN in another child.
        boolean handled = super.dispatchTouchEvent(event);
        if (event.getPointerCount() > 1 && dashboardScroll != null) dashboardScroll.cancelHold();
        return handled;
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) {
            car.clearParkingBrake();
            if (dashboardScroll != null) dashboardScroll.cancelHold();
        }
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onPause() {
        engine.suspendRecovery();
        if (dashboardScroll != null) dashboardScroll.cancelHold();
        foreground = false;
        charge.stop();
        if (headerBar.oilReminder != null) headerBar.oilReminder.setVisibility(View.GONE);
        if (headerBar.parkingBrake != null) headerBar.parkingBrake.showUntil(-1);
        lookPages.shiftPattern.reset();
        if (lookPages.shiftEditor != null) lookPages.shiftEditor.stopPreview();
        vsync.removeFrameCallback(updateRequested);
        refreshPending = false;
        ui.removeCallbacks(sample);
        logPages.stopLog("Recording ended when GenDash left the foreground. ");
        runPages.clearRun();
        runPages.acceleration.lostSpeed();
        car.stop();
        lastMode();
        engine.pause();
        if (dialog != null) dialog.dismiss();
        myDashPages.closeSteeringDirection();
        if (lookPages.garagePanel != null) lookPages.garagePanel.dismiss();
        if (page == Page.MY_DASH_EDIT) move(Page.DASH);
        if (page == Page.ENGINE_CHECK || page == Page.ADVANCED) move(Page.SETTINGS);
        super.onPause();
    }

    @Override protected void onDestroy() {
        radioBackup.close();
        if (advancedPage.advancedRecorder != null) advancedPage.advancedRecorder.stop();
        engine.close();
        // Give an already completed run queued for a disk write time to finish.
        files.shutdown();
        super.onDestroy();
    }

    void reconnect(boolean manual) {
        if (!foreground) return;
        lastMode();
        lookPages.shiftPattern.reset();
        hscan = PerformanceTelemetry.vehicleUnavailable();
        factorySpeedAt = -1;
        myDashData.disconnect();
        polledHealth.clear();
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
        long parkedThisPollAt = parkFromCurrentPoll(parkObservedAt);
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
        engine.factoryObservation.begin(speedObservedAt, readings);
        boolean wasActive = runPages.acceleration.active();
        float deliveredRange = Float.NaN;
        if (status == FactoryTelemetryFeed.Status.LIVE) {
            if (speedObservedAt <= now) polledHealth.observe(readings, speedObservedAt);
            if (factorySpeedAt >= 0 && PerformanceTelemetry.isSpeedSample(readings.get(Metric.SPEED))) {
                engine.feeds().observe(FeedHealth.Feed.HSCAN, factorySpeedAt);
            }
            // A missing poll can replace this one before the next frame.
            if (speedObservedAt == polledHealth.last(Metric.GEAR_SELECTOR)) {
                deliveredRange = freshLegacySelector(now);
            }
        }
        engine.updateSelectorPreview(now, parkedThisPollAt, deliveredRange);
        if (status == FactoryTelemetryFeed.Status.LIVE) {
            if (speedObservedAt >= 0 && speedObservedAt >= gearSpeedAt && speedObservedAt <= now
                    && now - speedObservedAt < ConfirmedSelector.DISPLAY_AGE_MS
                    && PerformanceTelemetry.isSpeedSample(readings.get(Metric.SPEED))) gearSpeedAt = speedObservedAt;
            if (parkObservedAt >= 0) engine.observePark(now);
            runPages.acceleration.onSpeed(speedObservedAt, readings.get(Metric.SPEED), now);
            if (wasActive && runPages.runCapture != null && (runPages.acceleration.active() || runPages.acceleration.completedMs() >= 0)) {
                runPages.runCapture.observe(runPages.acceleration, speedObservedAt, readFrame(now));
            }
        } else runPages.acceleration.lostSpeed();
        if (wasActive && runPages.acceleration.completedMs() >= 0) {
            runPages.lastAcceleration = runPages.acceleration.completedMs();
            preferences.edit().putLong(runPages.accelerationKey(), runPages.lastAcceleration).apply();
            if (runPages.runCapture != null) runPages.saveRun(runPages.runCapture.finish(runPages.acceleration));
        }
        if (!runPages.acceleration.active()) runPages.runCapture = null;
        requestRefresh();
    }

    void requestRefresh() {
        if (foreground && (page == Page.DASH || page == Page.MY_DASH_EDIT || runPages.accelerationPanel != null || warmupPanel != null
                || signalPanel != null) && !refreshPending) {
            refreshPending = true;
            vsync.postFrameCallback(updateRequested);
        }
    }

    Frame readFrame(long now) { return charge.apply(hscan.withReadingsFrom(engine.readings(now)), now); }

    void present() {
        if (!foreground) return;
        FactoryEngineFeed.DashboardFrame dash = page == Page.DASH || page == Page.MY_DASH_EDIT
                ? engine.dashboard(page == Page.DASH && lookPages.shiftLab.enabled, lookPages.shiftPattern, hscan.get(Metric.RPM), factorySpeedAt) : null;
        long now = dash == null ? SystemClock.elapsedRealtime() : dash.at;
        if (runPages.accelerationPanel != null) {
            runPages.acceleration.tick(now);
            if (!runPages.acceleration.active()) runPages.runCapture = null;
            runPages.accelerationPanel.present(runPages.acceleration, runPages.accelerationTarget, runPages.runCapture, runPages.lastAcceleration, now);
        }
        if (warmupPanel != null) { warmupPanel.show(engine.temperatureSamples(), now); return; }
        if (signalPanel != null) { signalPanel.show(now, hscan, polledHealth, carStatus, engine, engine.feeds(), charge.current(now)); return; }
        if (dash == null) return;
        Frame values = charge.apply(hscan.withReadingsFrom(dash.readings), now);
        boolean showSelector = live != null || track != null || myDashPages.myDashEditor != null
                || (myDashPages.myDashView != null && myDashPages.myDashSelector);
        float legacy = showSelector ? freshLegacySelector(now) : Float.NaN;
        ConfirmedSelector.Readout selector = showSelector
                ? engine.displaySelector(now, legacy, factoryParkConfirmed(now)) : ConfirmedSelector.Readout.UNAVAILABLE;
        SelectorPreview.Sample preview = showSelector
                ? engine.selectorPreview(now, legacy) : SelectorPreview.Sample.OFF;
        boolean hasSelector = selector != ConfirmedSelector.Readout.UNAVAILABLE;
        boolean hasPreview = preview != SelectorPreview.Sample.OFF && preview != SelectorPreview.Sample.UNAVAILABLE;
        // Street and Track need the original qualification even when main owns the graph.
        if (live != null) live.previewSelector(preview);
        if (track != null) track.previewSelector(preview);
        // Agreement keeps the main graph and ink.
        if (hasSelector && hasPreview && selector.label.equals(preview.label)) preview = SelectorPreview.Sample.OFF;
        ConfirmedSelector.Readout shownSelector = selector.inGear(car.gear(), car.manualShifting());
        ConfirmedSelector.Readout displayedSelector = MyDashData.displayedSelector(shownSelector, preview);
        Frame fresh = freshMyDashPoll(now) ? values : charge.apply(dash.readings, now);
        myDashData.update(fresh, dash.temperatures, now, displayedSelector);
        if (myDashPages.myDashEditor != null) {
            myDashPages.myDashEditor.show(myDashData);
            return;
        }
        openingPeaks.add(now - openedAt, values);
        // Restrict new My Dash HSCAN instruments to the current delivered poll; never clear the independent engine frame.
        Frame visibleValues = myDashPages.myDashView != null ? fresh : values;
        boolean hasReadings = visibleValues.hasReadings() || (myDashPages.myDashView != null
                ? displayedSelector != ConfirmedSelector.Readout.UNAVAILABLE : hasSelector || hasPreview);
        if (!hasReadings) {
            String state = carStatus == FactoryTelemetryFeed.Status.CHECKING ? "○  Connecting" : "○  No vehicle data";
            if (!TextUtils.equals(headerBar.connection.getText(), state)) headerBar.connection.setText(state);
        }
        headerBar.connection.setVisibility(hasReadings ? View.GONE : View.VISIBLE);
        headerBar.updateParkingBrake();
        // The dashboard frame contains fresh oil only, unlike the last-known gauge readout.
        if (headerBar.oilReminder != null) headerBar.oilReminder.setVisibility(dash.readings.hasColdOil() ? View.VISIBLE : View.GONE);
        ShiftPattern.Cue shift = dash.cue;
        if (live != null) {
            live.show(values, openingPeaks, dash.temperatures, now, shift, shownSelector);
        }
        if (track != null) {
            track.show(values, openingPeaks.high(Metric.SPEED), dash.temperatures, now, shift, shownSelector);
        }
        if (drag != null) drag.show(values, shift);
        if (myDashPages.myDashView != null) {
            myDashPages.myDashView.show(myDashData);
            if (myDashPages.myDashCue != null) myDashPages.myDashCue.show(shift);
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
        headerBar.updateModeBadge();
    }

    void render() {
        if (page == Page.MY_DASH_EDIT && myDashPages.myDashEditor != null) {
            // A same-page rebuild replaces the view, not the work.
            myDashPages.myDashDraft = myDashPages.myDashEditor.snapshot();
            requestId++;
        }
        if (dashboardScroll != null) dashboardScroll.cancelHold();
        myDashPages.closeSteeringDirection();
        int settingsY = page == Page.SETTINGS && settingsPages.settingsScroll != null && settingsPages.renderedSettingsGroup == settingsPages.settingsGroup
                ? settingsPages.settingsScroll.getScrollY() : 0;
        settingsPages.settingsScroll = null;
        CustomLook pendingLook = page == Page.CUSTOM_LOOK && lookPages.lookEditor != null ? lookPages.lookEditor.look() : null;
        lookPages.lookEditor = null;
        headerBar.modeValue = headerBar.modeCaption = null;
        headerBar.modeBadge = null;
        displayedMode = lastMode();
        palette = lookPages.customLookActive ? lookPages.customLook.palette() : DashboardPalette.preset(lookPages.theme);
        boolean settingsControls = page != Page.DASH && page != Page.MY_DASH_EDIT
                && page != Page.GRAPH && page != Page.LIVE_PEAKS && page != Page.LOG_PEAKS
                && page != Page.RUN_REVIEW && page != Page.RUNS;
        style = new DashStyle(this, palette, lookPages.redlineRpm, lookPages.shiftLab, settingsControls);
        if (lookPages.shiftEditor != null) lookPages.shiftEditor.stopPreview();
        lookPages.shiftEditor = null;
        if (lookPages.garagePanel != null) lookPages.garagePanel.dismiss();
        if (myDashPages.myDashEditor != null) myDashPages.myDashEditor.dismiss();
        lookPages.garagePanel = null;
        myDashPages.myDashEditor = null;
        lookPages.lookShare = null;
        myDashPages.myDashView = null;
        myDashPages.myDashCue = null;
        headerBar.holdProgress = null;
        live = null;
        track = null;
        drag = null;
        dashboardScroll = null;
        runPages.accelerationPanel = null;
        warmupPanel = null;
        signalPanel = null;
        graphPages.graphRefresh = null;
        headerBar.connection = headerBar.oilReminder = null;
        if (headerBar.parkingBrake != null && page != Page.DASH) car.clearParkingBrake();
        headerBar.parkingBrake = null;
        logPages.recordButton = null;
        logPages.recordingClock = null;
        advancedPage.advancedStatus = null;
        boolean narrow = getResources().getConfiguration().screenWidthDp < 820;
        boolean dashboard = page == Page.DASH;
        LinearLayout screen = style.column();
        // The factory page frame: status bar, title bar, then a list and a picture with a short description.
        boolean list = page == Page.SETTINGS && settingsPages.settingsGroup != SettingsGroup.INDEX && !narrow;
        boolean picture = getResources().getConfiguration().screenWidthDp >= 1200 && settingsPages.settingsGroup.art != null
                && (list || page == Page.RPM_REDLINE || page == Page.GARAGE || page == Page.LOOK_SHARE);
        screen.setBackground(style.backdrop(picture));
        int inset = style.dp(narrow ? 10 : dashboard ? 22 : 17);
        boolean framed = !dashboard && !narrow && page != Page.MY_DASH_EDIT;
        if (dashboard) {
            screen.addView(headerBar.dashboardHeader(narrow, inset), new LinearLayout.LayoutParams(-1, -2));
        } else if (framed) {
            screen.addView(headerBar.pageHeader(false), new LinearLayout.LayoutParams(-1, -2));
        } else {
            screen.setPadding(inset, style.dp(5), inset, style.dp(6));
            screen.addView(headerBar.pageHeader(narrow), new LinearLayout.LayoutParams(-1, -2));
            if (narrow || page == Page.MY_DASH_EDIT) style.below(screen, style.rule(palette.border), 5, 1);
        }

        if (dashboard) {
            int index = pages.index(this.dashboard);
            DashboardPages navigation = pages;
            dashboardScroll = new DashboardSwipe(this, style, index, navigation.count(), direction -> {
                if (navigation == pages && pages.index(this.dashboard) == index)
                    selectDashboard(navigation.at(index + direction));
            });
        }
        ScrollView scroll = dashboard ? dashboardScroll : new ScrollView(this);
        if (page == Page.SETTINGS) {
            settingsPages.renderedSettingsGroup = settingsPages.settingsGroup;
            settingsPages.settingsScroll = scroll;
            if (settingsY > 0) scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    view.removeOnLayoutChangeListener(this);
                    if (settingsPages.settingsScroll == view) scroll.scrollTo(0, settingsY);
                }
            });
        }
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(page != Page.DASH);
        scroll.setScrollbarFadingEnabled(false);
        if (picture) {
            LinearLayout panes = style.row();
            panes.setBaselineAligned(false);
            style.share(panes, scroll, 1, 0, -1);
            panes.addView(style.rule(palette.track), new LinearLayout.LayoutParams(style.dp(2), -1));
            panes.addView(settingsPages.settingsPicture(), new LinearLayout.LayoutParams(style.dp(424), -1));
            style.fill(screen, panes);
        } else style.fill(screen, scroll);
        LinearLayout body = style.column();
        int side = list ? 0 : dashboard || framed ? inset : 0;
        body.setPadding(side, style.dp(list ? 0 : 8), side, style.dp(6));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        switch (page) {
            case DASH:
                if (this.dashboard == Dashboard.STREET) {
                    live = new LiveDashboard(this, style, units, recent, lookPages.homeLayout, this);
                    style.below(body, live, 0, -2);
                } else if (this.dashboard == Dashboard.TRACK) {
                    track = new TrackDashboard(this, style, units, this);
                    style.below(body, track, 0, -2);
                } else if (this.dashboard == Dashboard.DRAG) {
                    runPages.lastAcceleration = preferences.getLong(runPages.accelerationKey(), -1);
                    drag = new DragDashboard(this, style, units, narrow, runPages::chooseAcceleration, runPages::handleRunAction,
                            runPages::browseTimedRuns);
                    runPages.accelerationPanel = drag.timer;
                    style.below(body, drag, 0, -2);
                } else myDashPages.showMyDash(body);
                scroll.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                    if (dashboardScroll != view) return;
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
                settingsPages.showSettings(body);
                if (list) settingsPages.joinRows(body);
                break;
            case PAGES: settingsPages.showPages(body); break;
            case ENGINE_CHECK: settingsPages.showEngineCheck(body); break;
            case CUSTOM_LOOK: lookPages.showCustomLook(body, narrow, pendingLook); break;
            case RPM_REDLINE: lookPages.showRpmRedline(body); break;
            case SHIFT_LIGHT: lookPages.showShiftLab(body, narrow); break;
            case GARAGE: lookPages.showGarage(body); break;
            case MY_DASH_EDIT: style.below(body, myDashPages.myDashEditor, 0, -2); break;
            case LOOK_SHARE: lookPages.showShareLook(body); break;
            case LAYOUT: lookPages.showLayout(body, narrow); break;
            case LOGS: logPages.showLogs(body); break;
            case LIVE_PEAKS: case LOG_PEAKS: graphPages.showPeakTable(body, narrow); break;
            case GRAPH: graphPages.showGraph(body); break;
            case RUNS: runPages.showRuns(body); break;
            case RUN_REVIEW: runPages.showRunReview(body); break;
            case BOOST_CHECK: logPages.showBoostCheck(body); break;
            case WARMUP:
                warmupPanel = new WarmupPanel(this, style, units, temperatures, narrow);
                style.fill(body, warmupPanel);
                warmupPanel.trend(SystemClock.elapsedRealtime() - openedAt);
                break;
            case SIGNALS:
                signalPanel = new SignalPanel(this, style, units, narrow);
                style.below(body, signalPanel, 0, -2);
                break;
            case ADVANCED: advancedPage.showAdvancedLog(body); break;
        }
        setContentView(screen);
        if (myDashPages.myDashEditor != null || (myDashPages.myDashView != null && myDashPages.myDashResults)) myDashPages.refreshMyDashRuns();
        long now = SystemClock.elapsedRealtime();
        if (live != null) live.updateTraces(now - openedAt);
        present();
        logPages.updateRecording(now);
    }

    void selectDashboard(Dashboard choice) {
        if (page != Page.DASH || choice == dashboard || pages.index(choice) < 0) return;
        int direction = Integer.signum(pages.index(choice) - pages.index(dashboard));
        runPages.leaveTimedView();
        dashboard = choice;
        lookPages.loadDashboardAppearance();
        render();
        dashboardScroll.slideIn(direction);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == LogPages.IMPORT_REFERENCE) logPages.referenceChosen(result, data);
    }

    boolean freshMyDashPoll(long now) {
        return carStatus == FactoryTelemetryFeed.Status.LIVE && factorySpeedAt >= 0 && factorySpeedAt <= now
                && now - factorySpeedAt < ConfirmedSelector.DISPLAY_AGE_MS;
    }

    static String unitKey(Metric metric) { return "unit." + metric.name(); }

    boolean current(Page expected, int request) { return !isDestroyed() && page == expected && request == requestId; }

    @Override public void metric(Metric metric) {
        graphPages.review = graphPages.liveReview();
        graphPages.graphBack = Page.DASH;
        graphPages.chartMetric = metric;
        move(Page.GRAPH);
    }

    @Override public void allPeaks() {
        graphPages.review = graphPages.liveReview();
        move(Page.LIVE_PEAKS);
    }

    @Override public void openTile(DashboardLayout.Focus focus) {
        if (focus == DashboardLayout.Focus.TIMER) {
            if (pages.index(Dashboard.DRAG) < 0) toast("Drag is hidden. Show it in Customization → Dashboard Pages.");
            else selectDashboard(Dashboard.DRAG);
        }
        else if (focus == DashboardLayout.Focus.LOGS) logPages.openLogs();
        else if (focus == DashboardLayout.Focus.WARMUP) openWarmup(Page.DASH);
        else if (focus == DashboardLayout.Focus.RUNS) runPages.openRuns(Page.DASH);
        else if (focus == DashboardLayout.Focus.SIGNALS) openSignals(Page.DASH);
    }

    void openWarmup(Page back) { warmupBack = back; move(Page.WARMUP); }

    void openSignals(Page back) { signalsBack = back; move(Page.SIGNALS); }

    private float freshLegacySelector(long now) {
        float legacy = hscan.get(Metric.GEAR_SELECTOR);
        return carStatus == FactoryTelemetryFeed.Status.LIVE && SignalHealth.state(legacy,
                polledHealth.last(Metric.GEAR_SELECTOR), now, SignalPanel.POLL_AGE_MS) == SignalHealth.State.LIVE
                ? legacy : Float.NaN;
    }

    private boolean factoryParkConfirmed(long now) {
        return factoryParkObservedAt(now) >= 0;
    }

    private long factoryParkObservedAt(long now) {
        if (carStatus != FactoryTelemetryFeed.Status.LIVE) return -1;
        FactoryTelemetryFeed.SelectorBatteryDetails details = car.selectorBatteryDetails(now);
        return details != null && now - details.observedAt < ConfirmedSelector.DISPLAY_AGE_MS
                && details.park.status == FactoryGetter.Status.VALUE && details.park.raw == 1
                && details.frame.get(Metric.GEAR_SELECTOR) == 0
                && PerformanceTelemetry.canConfirmPark(details.frame.get(Metric.SPEED), Float.NaN) ? details.observedAt : -1;
    }

    private long parkFromCurrentPoll(long parkObservedAt) {
        // Require Park and fresh stopped speed from the same already delivered HSCAN poll.
        return parkObservedAt >= 0 && parkObservedAt == factorySpeedAt && factorySpeedAt >= gearSpeedAt
                && hscan.get(Metric.GEAR_SELECTOR) == 0
                && PerformanceTelemetry.canConfirmPark(hscan.get(Metric.SPEED), Float.NaN) ? parkObservedAt : -1;
    }

    @Override public void gForceGraphs() {
        Metric[] axes = {Metric.G_LONGITUDINAL, Metric.G_LATERAL};
        showDialog(dialogBuilder().setTitle("G-force graphs")
                .setItems(new String[] {axes[0].label, axes[1].label}, (window, which) -> metric(axes[which]))
                .setNegativeButton("Cancel", null));
    }

    AlertDialog.Builder dialogBuilder() {
        int choice = style.lightChrome() ? android.R.style.Theme_Holo_Light_Dialog : android.R.style.Theme_Holo_Dialog;
        return new AlertDialog.Builder(new ContextThemeWrapper(this, choice));
    }

    void showDialog(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.show();
        style.dress(dialog);
        dialog.setOnDismissListener(window -> { if (dialog == window) dialog = null; });
    }

    void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    static String date(long millis) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(millis));
    }

    void move(Page next) {
        if (page == Page.ENGINE_CHECK && next != page) {
            settingsPages.namesTicket++;
            settingsPages.checkingNames = false;
            settingsPages.engineNames = null;
        }
        if (page == Page.ADVANCED && next != page) {
            advancedPage.advancedNotice = null;
            if (advancedPage.advancedRecorder != null) advancedPage.advancedRecorder.stop();
        }
        if (page != next) runPages.leaveTimedView();
        if (next != Page.DASH) lookPages.shiftPattern.reset();
        if (page == Page.RUN_REVIEW && next != Page.RUN_REVIEW) runPages.traceA = runPages.traceB = null;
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
        switch (page) {
            case DASH:
                if (dashboard == pages.start) super.onBackPressed();
                else selectDashboard(pages.start);
                break;
            case SETTINGS:
                if (settingsPages.settingsGroup == SettingsGroup.INDEX) move(Page.DASH);
                else settingsPages.openSettingsGroup(settingsPages.settingsGroup.parent);
                break;
            case GRAPH: move(graphPages.graphBack); break;
            case LOGS: move(logPages.logsBack); break;
            case LOG_PEAKS: logPages.openLogs(); break;
            case RUNS:
                if (runPages.runsBack == Page.LOGS) logPages.openLogs(); else move(runPages.runsBack);
                break;
            case RUN_REVIEW: move(Page.RUNS); break;
            case BOOST_CHECK: logPages.boostTrace = logPages.referenceTrace = null; logPages.openLogs(); break;
            case WARMUP: move(warmupBack); break;
            case SIGNALS: move(signalsBack); break;
            case PAGES: case ENGINE_CHECK: case ADVANCED:
            case CUSTOM_LOOK: case RPM_REDLINE: case LAYOUT: move(Page.SETTINGS); break;
            case SHIFT_LIGHT: case GARAGE: case LOOK_SHARE: move(Page.SETTINGS); break;
            case MY_DASH_EDIT: move(Page.DASH); break;
            default: move(Page.DASH);
        }
    }
}
