// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.RejectedExecutionException;

import one.gendash.DashboardPages.Dashboard;
import one.gendash.GenDashActivity.Page;
import one.gendash.PerformanceTelemetry.Unit;

/** Themes, tile layout, redline, Shift Lab, garage profiles and shared looks. */
final class LookPages {
    private final GenDashActivity app;
    private static final String HOME_LAYOUT = "home.layout.v1";
    DashboardTheme theme;
    CustomLook customLook;
    boolean customLookActive;
    CustomLookEditor lookEditor;
    int redlineRpm;
    DashboardLayout homeLayout;
    ShiftLab shiftLab;
    ShiftPattern shiftPattern;
    ShiftLabEditor shiftEditor;
    GarageProfiles garage;
    // This describes the loaded setup, not the tab's next-entry assignment.
    boolean usingAssignedSetup;
    GaragePanel garagePanel;
    LookSharePanel lookShare;

    LookPages(GenDashActivity app) { this.app = app; }

    void showAppearanceSettings(LinearLayout body) {
        app.settingsPages.showAssignedSettingsNote(body);
        for (DashboardTheme choice : DashboardTheme.values()) {
            app.style.below(body, SettingsTiles.choice(app.style, choice.title, null, !customLookActive && choice == theme, false, () -> {
                theme = choice;
                customLookActive = false;
                if (!usingAssignedSetup) {
                    app.preferences.edit().putString("theme", choice.name()).putBoolean(CustomLook.PREF_ACTIVE, false).apply();
                }
                app.render();
            }), 0, -2);
        }
        app.style.below(body, SettingsTiles.choice(app.style, "Custom Look", null, customLookActive, true,
                () -> app.move(Page.CUSTOM_LOOK)), 0, -2);
    }

    void showCustomLook(LinearLayout body, boolean narrow, CustomLook pending) {
        CustomLook initial = pending != null ? pending : customLook != null ? customLook : CustomLook.defaults(theme);
        lookEditor = new CustomLookEditor(app, narrow, redlineRpm, initial);
        app.style.below(body, lookEditor, 8, -2);
    }

    void saveCustomLook() {
        if (lookEditor == null) return;
        customLook = lookEditor.look();
        customLookActive = customLook.hasOverrides();
        if (!customLookActive) theme = customLook.preset;
        if (!usingAssignedSetup) {
            app.preferences.edit().putString(CustomLook.PREF_LOOK, customLook.encode()).putBoolean(CustomLook.PREF_ACTIVE, customLookActive)
                    .putString("theme", theme.name()).apply();
        }
        app.move(Page.SETTINGS);
    }

    void showRpmRedline(LinearLayout body) {
        LinearLayout panel = app.style.panel(12);
        TextView value = app.style.number(rpmLabel(redlineRpm), 32, app.palette.accent);
        value.setGravity(Gravity.CENTER);
        app.style.below(panel, value, 0, -2);
        LinearLayout controls = app.style.row();
        SeekBar slider = new SeekBar(app);
        app.style.tint(slider);
        slider.setMax(RpmRedline.STEPS);
        slider.setKeyProgressIncrement(1);
        slider.setProgress(RpmRedline.index(redlineRpm));
        slider.setContentDescription("Display redline slider");
        Button down = app.style.button("−100", view -> slider.setProgress(slider.getProgress() - 1));
        down.setContentDescription("Decrease redline by 100 RPM");
        Button up = app.style.button("+100", view -> slider.setProgress(slider.getProgress() + 1));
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
        app.style.beside(controls, down, 0);
        app.style.share(controls, slider, 1, 6, 48);
        app.style.beside(controls, up, 6);
        app.style.below(panel, controls, 7, -2);
        LinearLayout actions = app.style.row();
        app.style.share(actions, app.style.button("Use default · " + rpmLabel(RpmRedline.DEFAULT_RPM),
                view -> slider.setProgress(RpmRedline.index(RpmRedline.DEFAULT_RPM))), 1, 0, -2);
        app.style.share(actions, app.style.button("Save redline", view -> {
            redlineRpm = RpmRedline.atIndex(slider.getProgress());
            if (!usingAssignedSetup) app.preferences.edit().putInt(RpmRedline.PREF, redlineRpm).apply();
            app.move(Page.SETTINGS);
        }), 1, 7, -2);
        app.style.below(panel, actions, 9, -2);
        app.style.below(body, panel, 9, -2);
    }

    void showShiftLab(LinearLayout body, boolean narrow) {
        shiftEditor = new ShiftLabEditor(app, app.style, shiftLab, narrow,
                (title, labels, selected, choice) -> app.showDialog(app.dialogBuilder().setTitle(title)
                        .setSingleChoiceItems(labels, selected, (window, index) -> {
                            window.dismiss();
                            if (app.foreground && app.page == Page.SHIFT_LIGHT) choice.at(index);
                        }).setNegativeButton("Cancel", null)),
                settings -> {
                    if (!app.foreground || app.page != Page.SHIFT_LIGHT) return;
                    shiftLab = settings;
                    shiftPattern = new ShiftPattern(shiftLab);
                    if (!usingAssignedSetup) app.preferences.edit().putString(ShiftLab.PREF, shiftLab.save()).apply();
                    app.move(Page.SETTINGS);
                }, () -> app.move(Page.SETTINGS));
        app.style.below(body, shiftEditor, 0, -2);
    }

    void loadDashboardAppearance() {
        GarageProfiles.Setup assigned = app.dashboard == Dashboard.STREET || app.dashboard == Dashboard.TRACK
                ? garage.assigned(app.dashboard == Dashboard.TRACK) : null;
        usingAssignedSetup = assigned != null;
        if (assigned != null) {
            applyGarage(assigned);
            return;
        }
        theme = DashboardTheme.restore(app.preferences.getString("theme", ""));
        customLook = CustomLook.restore(app.preferences.getString(CustomLook.PREF_LOOK, null));
        customLookActive = customLook != null && customLook.hasOverrides() && app.preferences.getBoolean(CustomLook.PREF_ACTIVE, false);
        redlineRpm = RpmRedline.restore(app.preferences.getInt(RpmRedline.PREF, RpmRedline.DEFAULT_RPM));
        homeLayout = DashboardLayout.restore(app.preferences.getString(HOME_LAYOUT, null));
        useShiftLab(ShiftLab.restore(app.preferences.getString(ShiftLab.PREF, null),
                app.preferences.getString(ShiftLab.LEGACY_LIGHT, null), app.preferences.getString(ShiftLab.LEGACY_MODE, null)));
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
        SharedPreferences.Editor editor = app.preferences.edit().putString("theme", setup.theme.name())
                .putString(HOME_LAYOUT, setup.layout).putBoolean(CustomLook.PREF_ACTIVE, setup.customActive)
                .putInt(RpmRedline.PREF, setup.redline).putString(ShiftLab.PREF, setup.shiftLab.save());
        if (setup.customLook == null) editor.remove(CustomLook.PREF_LOOK);
        else editor.putString(CustomLook.PREF_LOOK, setup.customLook.encode());
        editor.apply();
    }

    void showGarage(LinearLayout body) {
        garagePanel = new GaragePanel(app, app.style, garage, new GaragePanel.Actions() {
            @Override public GarageProfiles.Setup current() {
                return new GarageProfiles.Setup(theme, customLook, customLookActive, homeLayout.save(), redlineRpm, shiftLab);
            }
            @Override public void changed(GarageProfiles data) {
                if (!app.foreground || app.page != Page.GARAGE) return;
                garage = data;
                app.preferences.edit().putString(GarageProfiles.PREF, garage.save()).apply();
            }
            @Override public void use(GarageProfiles.Setup setup) {
                if (!app.foreground || app.page != Page.GARAGE) return;
                applyGarage(setup);
                usingAssignedSetup = false;
                saveManualSetup(setup);
                app.move(Page.SETTINGS);
            }
        });
        app.style.below(body, garagePanel, 0, -2);
    }

    void showShareLook(LinearLayout body) {
        DashboardTheme base = customLookActive ? customLook.preset : theme;
        String code = LookCode.encode(base, customLookActive ? customLook : null, homeLayout, app.myDashPages.myCanvas.encode());
        lookShare = new LookSharePanel(app, app.style, app.units, redlineRpm, code, app.myDashPages.myCanvas,
                this::applySharedPreset, new LookSharePanel.Usb() {
                    @Override public void save(LookSharePanel owner, DashPreset preset) {
                        if (preset == null) { owner.statusText("Could not make a valid look preset."); return; }
                        lookUsb(owner, "Saving preset to USB…", request -> app.gearUsb.savePreset(preset, () -> app.getExternalFilesDirs(null), request),
                                path -> owner.statusText(LogPages.usbSavedNotice(path)));
                    }

                    @Override public void browse(LookSharePanel owner) {
                        lookUsb(owner, "Looking for presets on USB…", request -> app.gearUsb.listPresets(() -> app.getExternalFilesDirs(null)),
                                owner::showUsbChoices);
                    }

                    @Override public void open(LookSharePanel owner, GearUsbExport.PresetSource source) {
                        lookUsb(owner, "Reading the selected preset…", request -> app.gearUsb.readPreset(source),
                                preset -> owner.showPreview(preset, source));
                    }

                    @Override public void confirm(LookSharePanel owner, GearUsbExport.PresetSource source, DashPreset previewed) {
                        GearUsbExport media = app.gearUsb;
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
        app.style.below(body, lookShare, 0, -2);
    }

    private void applySharedPreset(DashPreset preset) {
        if (app.page != Page.LOOK_SHARE || app.logPages.documentBusy) return;
        app.myDashPages.myCanvas = preset.canvas.shown();
        SharedPreferences.Editor editor = app.preferences.edit().putString(MyDashPages.MY_DASH_LAYOUT, app.myDashPages.myCanvas.encode());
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
        app.move(Page.SETTINGS);
        app.toast(look == null ? "My Dash layout applied. Other settings are unchanged." : "Look applied. The shift RPM and redline are unchanged.");
    }

    private interface UsbWork<T> { T run(LookSharePanel.UsbRequest request) throws IOException; }
    private interface UsbResult<T> { void show(T value); }

    private <T> void lookUsb(LookSharePanel owner, String waiting, UsbWork<T> operation, UsbResult<T> show) {
        if (owner != lookShare || app.page != Page.LOOK_SHARE) return;
        if (app.logPages.documentBusy) { owner.statusText("Wait for the current file operation to finish."); return; }
        LookSharePanel.UsbRequest request = owner.beginUsb(waiting);
        app.logPages.documentBusy = true;
        try {
            app.files.execute(() -> {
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
                app.ui.post(() -> {
                    app.logPages.documentBusy = false;
                    if (app.isDestroyed() || owner != lookShare || !owner.finishUsb(request)) return;
                    if (notice != null) owner.statusText(notice);
                    else show.show(value);
                });
            });
        } catch (RejectedExecutionException stopped) {
            app.logPages.documentBusy = false;
            if (owner.finishUsb(request)) owner.statusText("USB is not available. Open Share a Look and try again.");
        }
    }

    static String rpmLabel(int rpm) { return Unit.RPM.display(rpm) + " RPM"; }

    void showLayout(LinearLayout body, boolean narrow) {
        for (int i = 0; i < DashboardLayout.SLOTS; i += 4) {
            app.style.below(body, app.style.title(i == 0 ? "Upper tiles" : "Lower tiles", 17), 10, -2);
            LinearLayout row = null;
            int columns = narrow ? 2 : 4;
            for (int j = 0; j < 4; j++) {
                if (j % columns == 0) {
                    row = app.style.row();
                    app.style.below(body, row, 5, -2);
                }
                int slot = i + j;
                String name = "Tile " + (slot + 1);
                DashboardLayout.Tile current = homeLayout.tile(slot);
                app.style.share(row, app.settingsPages.layoutChoice(name, current.label, () -> {
                    DashboardLayout.Tile[] choices = DashboardLayout.Tile.shown();
                    String[] labels = new String[choices.length];
                    for (int k = 0; k < choices.length; k++) labels[k] = choices[k].label;
                    app.showDialog(app.dialogBuilder().setTitle(name).setSingleChoiceItems(labels, Arrays.asList(choices).indexOf(current), (window, which) -> {
                        homeLayout.choose(slot, choices[which]);
                        window.dismiss();
                        saveLayout();
                    }).setNegativeButton("Cancel", null));
                }), 1, j % columns == 0 ? 0 : 7, -2);
            }
        }
        LinearLayout row = app.style.row();
        for (boolean large : new boolean[]{false, true}) {
            String name = large ? "Featured panel" : "Center panel";
            DashboardLayout.Focus current = homeLayout.focus(large);
            app.style.share(row, app.settingsPages.layoutChoice(name, current.label, () -> {
                DashboardLayout.Focus[] choices = DashboardLayout.Focus.values();
                String[] labels = new String[choices.length];
                for (int i = 0; i < choices.length; i++) labels[i] = choices[i].label;
                app.showDialog(app.dialogBuilder().setTitle(name).setSingleChoiceItems(labels, current.ordinal(), (window, which) -> {
                    homeLayout.chooseFocus(large, choices[which]);
                    window.dismiss();
                    saveLayout();
                }).setNegativeButton("Cancel", null));
            }), 1, large ? 7 : 0, -2);
        }
        app.style.below(body, row, 11, -2);
        app.style.below(body, app.style.button("Reset layout", v -> app.showDialog(app.dialogBuilder().setTitle("Reset layout?")
                .setMessage("Restore the original tile positions. Themes, units and logs stay as they are.")
                .setNegativeButton("Cancel", null).setPositiveButton("Reset", (window, which) -> {
                    homeLayout.reset();
                    saveLayout();
                }))), 12, 48);
    }

    private void saveLayout() {
        if (!usingAssignedSetup) app.preferences.edit().putString(HOME_LAYOUT, homeLayout.save()).apply();
        app.render();
    }
}
