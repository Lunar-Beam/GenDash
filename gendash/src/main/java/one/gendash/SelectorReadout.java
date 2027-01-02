// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The selector position, or a target gear when the car reports one. */
final class SelectorReadout extends LinearLayout {
    private final TextView value, caption;
    private final String ordinaryCaption;
    private final DashboardPalette theme;
    private ConfirmedSelector.Readout shown;
    private SelectorPreview.Sample preview = SelectorPreview.Sample.OFF, shownPreview;

    SelectorReadout(Context context, DashStyle style, boolean street, int digits, Runnable graph) {
        super(context);
        theme = style.theme;
        setOrientation(VERTICAL);
        int horizontal = style.dp(street ? 10 : 12), vertical = style.dp(street ? 10 : 9);
        setPadding(horizontal, vertical, horizontal, vertical);
        style.action(this, v -> graph.run());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (street) style.below(this, style.rule(style.theme.accent), 0, 1);
        style.below(this, style.label(street ? "Gear" : "Selector", 15, style.theme.dim), street ? 3 : 0, -2);
        value = new FittedDigits(context, digits, theme.accent);
        value.setGravity(street ? Gravity.CENTER : Gravity.START | Gravity.CENTER_VERTICAL);
        style.fill(this, value);
        ordinaryCaption = street ? "Selector position" : "Position only";
        caption = style.label(ordinaryCaption, street ? 14 : 13, style.theme.dim);
        if (street) caption.setGravity(Gravity.CENTER);
        style.below(this, caption, street ? 0 : 2, -2);
        show(ConfirmedSelector.Readout.UNAVAILABLE);
    }

    void preview(SelectorPreview.Sample sample) { preview = sample; }

    void show(ConfirmedSelector.Readout reading) {
        if (shown == reading && shownPreview == preview) return;
        boolean available = reading != ConfirmedSelector.Readout.UNAVAILABLE;
        boolean agreement = available && preview.readout == reading;
        if (preview != SelectorPreview.Sample.OFF && !agreement) {
            value.setText(preview.label);
            value.setTextColor(theme.dim);
            String qualifier = preview.readout.caption();
            caption.setText(qualifier);
            String label = preview == SelectorPreview.Sample.UNAVAILABLE ? "unavailable" : preview.label;
            setContentDescription(qualifier + " " + label + ".");
            setClickable(false);
            shown = reading;
            shownPreview = preview;
            return;
        }
        value.setText(reading.label);
        if (value.getCurrentTextColor() != theme.accent) value.setTextColor(theme.accent);
        String qualifier = agreement ? reading.caption()
                : reading.targetGear ? reading.label.charAt(0) == 'M' ? "Manual" : "Automatic" : null;
        caption.setText(qualifier == null ? ordinaryCaption : qualifier);
        setClickable(true);
        String label = available ? reading.label : "unavailable";
        setContentDescription("Gear selector " + label + (qualifier == null ? "." : ". " + qualifier + ".") + " Open graph.");
        shown = reading;
        shownPreview = preview;
    }
}