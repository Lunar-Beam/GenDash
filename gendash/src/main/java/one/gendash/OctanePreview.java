// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

/** Optional tile and passive context display. No ECU learning-state input is verified. */
final class OctanePreview {
    private static final String NAME = DashboardLayout.Tile.OCTANE_LEARNING.label;
    private static final String REASON = "Source unverified";

    private OctanePreview() {}

    static View tile(DashStyle style, View.OnClickListener open) {
        LinearLayout tile = style.panel(0);
        tile.setPadding(style.dp(8), style.dp(2), style.dp(8), style.dp(2));
        tile.setGravity(Gravity.CENTER_VERTICAL);
        style.action(tile, open);
        tile.setContentDescription(NAME + " unavailable. " + REASON + ". Open monitor.");
        style.below(tile, style.title(NAME, 14), 0, -2);
        style.below(tile, style.number("—", 20, style.theme.text), 1, -2);
        style.below(tile, style.label(REASON, 12, style.theme.dim), 1, -2);
        return tile;
    }

    static void showStatus(LinearLayout body, DashStyle style) {
        LinearLayout status = style.panel(12);
        style.below(status, style.rule(style.theme.accent), 0, 2);
        style.below(status, style.label("ECU learning status", 15, style.theme.dim), 6, -2);
        style.below(status, style.title("Unavailable", 28), 2, -2);
        style.below(body, status, 0, -2);
    }

    static final class LivePanel {
        private final Reading[] readings;

        LivePanel(LinearLayout body, DashStyle style, DashboardUnits units) {
            LinearLayout panel = style.panel(12);
            style.below(panel, style.title("Live context", 16), 0, -2);
            LinearLayout row = style.row();
            readings = new Reading[]{
                    new Reading(row, style, units, Metric.SPEED, "Speed", "HSCAN", 0),
                    new Reading(row, style, units, Metric.RPM, "Engine speed", "N Mode", 6),
                    new Reading(row, style, units, Metric.BOOST, "Boost estimate", null, 6),
                    new Reading(row, style, units, Metric.PEDAL_INPUT, "Raw pedal", null, 6)
            };
            style.below(panel, row, 6, -2);
            style.below(body, panel, 6, -2);
        }

        void show(OctaneEvidence.LiveSample sample) {
            for (Reading reading : readings) reading.show(sample);
        }
    }

    private static final class Reading {
        final Metric metric;
        final Unit unit;
        final TextView value, freshness;
        private float last = Float.NaN;

        Reading(LinearLayout row, DashStyle style, DashboardUnits units, Metric metric, String title, String source, int gap) {
            this.metric = metric;
            this.unit = units.get(metric);
            LinearLayout card = style.panel(8);
            value = new FittedDigits(row.getContext(), 25, style.theme.text);
            freshness = style.label("No sample", 13, style.theme.dim);
            style.below(card, style.title(title, 13), 0, -2);
            style.below(card, value, 2, 31);
            if (source != null) style.below(card, style.label(source, 13, style.theme.dim), 1, -2);
            style.below(card, freshness, 2, -2);
            style.share(row, card, 1, gap, -1);
        }

        void show(OctaneEvidence.LiveSample sample) {
            float next = sample.value(metric);
            if (Float.compare(last, next) != 0) {
                last = next;
                String text = unit.displayWithUnit(next);
                if (!TextUtils.equals(value.getText(), text)) value.setText(text);
            }
            String caption = !Float.isNaN(next) ? "Fresh" : sample.expired(metric) ? "Expired" : "No sample";
            if (!TextUtils.equals(freshness.getText(), caption)) freshness.setText(caption);
        }
    }

}