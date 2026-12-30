// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

/** A/B review surface with a common time axis and a cursor that never invents data. */
final class ReviewPlot extends LinearLayout {
    ReviewPlot(Context context, DashStyle style, Metric metric, Unit unit, String first, SessionLog.Data a,
               String second, SessionLog.Data b, long offset, long end, boolean difference) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(0, style.dp(8), 0, 0);
        LinearLayout plot = style.column();
        LinearLayout header = style.row();
        TextView cursor = style.label("Drag to inspect", 18, style.theme.dim);
        style.share(header, style.title(metric.label + " · " + unit.label, 20), 1, 0, -2);
        style.beside(header, cursor, 6);
        style.below(plot, header, 0, -2);

        TextView aValue = style.number(unit.displayWithUnit(a.peaks.high(metric)), 30, style.theme.accent);
        TextView bValue = style.number(b == null ? "—" : unit.displayWithUnit(b.peaks.high(metric)), 30, style.theme.text);
        TextView delta = style.number("—", 30, style.theme.text);
        SessionGraph.CompareCursor update = (time, left, right) -> {
            aValue.setText(unit.displayWithUnit(left));
            bValue.setText(unit.displayWithUnit(right));
            if (difference) delta.setText(unit.displayWithUnit(left - right));
            cursor.setText(time < 0 ? "Drag to inspect" : "At " + DashTime.precise(time));
        };
        SessionGraph graph = b != null
                ? new SessionGraph(context, style, a, TraceAlignment.shifted(b, offset), metric, unit, 0, end, update)
                : new SessionGraph(context, style, a, metric, unit, 0, end, a.peaks.high(metric), a.peaks.at(metric),
                        (time, value) -> update.show(time, value, Float.NaN));
        graph.setBackground(style.box(style.theme.panel, style.theme.border));
        graph.setMinimumHeight(style.dp(120));
        style.fill(plot, graph);
        ((LayoutParams) graph.getLayoutParams()).topMargin = style.dp(6);
        if (b != null) style.below(plot, style.label((difference ? "Solid: GenDash · Dashed: reference" : "Solid: run A · Dashed: run B")
                + " · Peaks show until you drag. Gaps are missing readings.", 15, style.theme.dim), 5, -2);
        if (b == null) style.graphPage(this, plot, tile(style, first, aValue));
        else if (difference) style.graphPage(this, plot, tile(style, first, aValue), tile(style, second, bValue), tile(style, "Difference at cursor", delta));
        else style.graphPage(this, plot, tile(style, first, aValue), tile(style, second, bValue));
    }

    private static LinearLayout tile(DashStyle style, String label, TextView value) {
        LinearLayout panel = style.panel(8);
        panel.setGravity(android.view.Gravity.CENTER_VERTICAL);
        panel.addView(style.label(label, 18, style.theme.dim));
        style.below(panel, value, 1, -2);
        return panel;
    }
}
