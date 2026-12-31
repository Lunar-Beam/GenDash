// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Clipboard and USB sharing; preview is local and never changes settings without Apply. */
final class LookSharePanel extends LinearLayout {
    interface Apply { void use(DashPreset preset); }
    interface Usb {
        void save(LookSharePanel owner, DashPreset preset);
        void browse(LookSharePanel owner);
        void open(LookSharePanel owner, GearUsbExport.PresetSource source);
        void confirm(LookSharePanel owner, GearUsbExport.PresetSource source, DashPreset previewed);
    }

    /** One USB request. Leaving the page or editing the code cancels it. */
    static final class UsbRequest implements GearUsbExport.SaveGuard {
        private volatile boolean canceled;
        void cancel() { canceled = true; }
        @Override public void check() throws GearUsbExport.Unavailable {
            if (canceled) throw new GearUsbExport.Unavailable("USB transfer canceled.");
        }
    }

    private final DashStyle style;
    private final DashboardUnits units;
    private final int redline;
    private final Apply apply;
    private final Usb usb;
    private final EditText input;
    private final LinearLayout preview;
    private final TextView status;
    private DashPreset candidate;
    private AlertDialog usbChooser;
    // A late USB result cannot restore the draft after Back or a manual edit.
    private UsbRequest usbRequest;

    LookSharePanel(Context context, DashStyle style, DashboardUnits units, int redline, String ownCode,
                   MyDashLayout ownCanvas, Apply apply, Usb usb) {
        super(context);
        this.style = style;
        this.units = units;
        this.redline = redline;
        this.apply = apply;
        this.usb = usb;
        setOrientation(VERTICAL);
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        style.below(this, style.button("Copy my look code", view -> {
            if (clipboard == null) { statusText("The clipboard is unavailable."); return; }
            clipboard.setPrimaryClip(ClipData.newPlainText("GenDash look", ownCode));
            statusText("Look code copied.");
        }), 7, -2);
        input = new EditText(context);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(LookCode.MAX_LENGTH)});
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setMinLines(2);
        input.setMaxLines(3);
        input.setTextSize(14);
        input.setTextColor(style.theme.text);
        input.setHintTextColor(style.theme.dim);
        input.setHint("Look code");
        input.setContentDescription("Look code");
        input.setPadding(style.dp(8), style.dp(7), style.dp(8), style.dp(7));
        input.setBackground(style.box(style.theme.panel, style.theme.border));
        style.below(this, input, 7, -2);
        LinearLayout actions = style.row();
        style.share(actions, style.button("Paste code", view -> {
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
            if (text == null || text.length() > LookCode.MAX_LENGTH) { statusText("The clipboard has no supported look code."); return; }
            input.setText(text.toString());
            input.setSelection(input.length());
            statusText("Code pasted.");
        }), 1, 0, -2);
        style.share(actions, style.button("Preview look", view -> preview()), 1, 6, -2);
        style.below(this, actions, 7, -2);
        style.below(this, style.title("Share on USB", 16), 10, -2);
        LinearLayout transfer = style.row();
        style.share(transfer, style.button("Export look to USB", view -> usb.save(this, DashPreset.fromLook(ownCode))), 1, 0, -2);
        style.share(transfer, style.button("Export My Dash to USB", view -> usb.save(this, DashPreset.fromCanvas(ownCanvas))), 1, 6, -2);
        style.share(transfer, style.button("Import from USB", view -> usb.browse(this)), 1, 6, -2);
        style.below(this, transfer, 5, -2);
        status = style.label("", 15, style.theme.dim);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        style.below(this, status, 7, -2);
        preview = style.column();
        style.below(this, preview, 7, -2);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                abandonUsb();
                clearPreview();
            }
            @Override public void afterTextChanged(Editable ignored) { }
        });
        setFocusableInTouchMode(true);
        requestFocus();
    }

    void statusText(String text) { status.setText(text); }

    UsbRequest beginUsb(String status) {
        abandonUsb();
        clearPreview();
        usbRequest = new UsbRequest();
        statusText(status);
        return usbRequest;
    }

    boolean finishUsb(UsbRequest request) {
        if (usbRequest != request || !isAttachedToWindow()) return false;
        abandonUsb();
        return true;
    }

    void showUsbChoices(List<GearUsbExport.PresetSource> sources) {
        if (sources.isEmpty()) {
            statusText("No .ndashlook or .ndashdash preset found. Put a preset file in the top folder of the USB drive and try again.");
            return;
        }
        String[] labels = new String[sources.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = sources.get(i).name;
        int theme = style.lightChrome() ? android.R.style.Theme_Holo_Light_Dialog : android.R.style.Theme_Holo_Dialog;
        usbChooser = new AlertDialog.Builder(new ContextThemeWrapper(getContext(), theme))
                .setTitle("Choose a USB preset")
                .setItems(labels, (window, which) -> {
                    if (usbChooser != window) return;
                    closeUsbChooser();
                    usb.open(this, sources.get(which));
                }).setNegativeButton("Cancel", null).create();
        usbChooser.setOnDismissListener(window -> { if (usbChooser == window) usbChooser = null; });
        usbChooser.show();
        style.dress(usbChooser);
        statusText("");
    }

    private void closeUsbChooser() {
        AlertDialog picker = usbChooser;
        usbChooser = null;
        if (picker != null) picker.dismiss();
    }

    private void abandonUsb() {
        if (usbRequest != null) usbRequest.cancel();
        usbRequest = null;
        closeUsbChooser();
    }

    @Override protected void onDetachedFromWindow() {
        abandonUsb();
        super.onDetachedFromWindow();
    }

    private void clearPreview() {
        candidate = null;
        preview.removeAllViews();
    }

    private void preview() {
        abandonUsb();
        clearPreview();
        DashPreset preset = DashPreset.fromLook(input.getText().toString());
        if (preset == null) { statusText("The look code was not recognized. Nothing changed."); return; }
        showPreview(preset, null);
    }

    void showPreview(DashPreset preset, GearUsbExport.PresetSource source) {
        clearPreview();
        candidate = preset;
        LookCode.Look look = preset.look;
        MyDashLayout canvas = preset.canvas.shown();
        DashboardPalette colors = look == null ? style.theme : look.custom == null ? DashboardPalette.preset(look.theme) : look.custom.palette();
        DashStyle next = new DashStyle(getContext(), colors, redline);
        LinearLayout swatch = next.panel(12);
        swatch.setBackgroundColor(colors.background);
        next.below(swatch, next.title(look == null ? "My Dash preview" : "Look preview · " + look.theme.title, 19), 0, -2);
        next.below(swatch, next.rule(colors.accent), 4, 3);
        LinearLayout card = next.panel(9);
        String scope = look == null ? "Replaces only the saved My Dash layout. Keeps your colors and Street tiles."
                : "Applies the colors and replaces the saved tile layouts.";
        next.below(card, next.label("My Dash gauges: " + canvas.size() + " · " + scope, 15, colors.text), 0, -2);
        next.below(swatch, card, 6, -2);
        next.below(preview, swatch, 0, -2);
        LinearLayout actions = style.row();
        style.share(actions, style.button("Cancel preview", view -> { clearPreview(); statusText("The look was not applied."); }), 1, 0, -2);
        style.share(actions, style.button(look == null ? "Apply My Dash layout" : "Apply this look", view -> {
            if (candidate == preset) {
                if (source == null) apply.use(preset);
                else usb.confirm(this, source, preset);
            }
        }), 1, 6, -2);
        style.below(preview, actions, 7, -2);
        if (canvas.size() > 0) next.below(preview, new MyDashView(getContext(), next, units, canvas), 8, -2);
        statusText("Preview");
        actions.post(() -> {
            if (candidate == preset && actions.isAttachedToWindow()) {
                actions.requestRectangleOnScreen(new android.graphics.Rect(0, 0, actions.getWidth(), actions.getHeight()));
            }
        });
    }
}
