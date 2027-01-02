// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import one.gendash.GenDashActivity.Page;
import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

/** The reading graphs and peak tables, live and from a saved drive. */
final class GraphPages {
    private final GenDashActivity app;
    Runnable graphRefresh;
    long nextGraphAt;
    Page graphBack = Page.DASH;
    Review review;
    Metric chartMetric;

    GraphPages(GenDashActivity app) { this.app = app; }

    Review liveReview() {
        long end = SystemClock.elapsedRealtime() - app.openedAt;
        long start = app.liveGraphWindow.startAt(end);
        return new Review(null, app.graphHistory.snapshot(start), app.openingPeaks.copy(), start, end);
    }

    void showPeakTable(LinearLayout body, boolean narrow) {
        app.style.below(body, app.style.label(review.saved() ? GenDashActivity.date(review.entry.startedAt) + "  ·  " + DashTime.elapsed(review.to) + "  ·  "
                + review.series.size() + " samples" : "Since GenDash opened", 18, app.palette.dim), 0, -2);
        Metric[] metrics = Metric.shown();
        int columns = narrow ? 2 : 5;
        LinearLayout row = null;
        for (int i = 0; i < metrics.length; i++) {
            if (i % columns == 0) {
                row = app.style.row();
                row.setMinimumHeight(app.style.dp(84));
                app.style.fill(body, row);
                ((LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = app.style.dp(6);
            }
            Metric metric = metrics[i];
            LinearLayout card = app.style.panel(8);
            app.style.action(card, v -> {
                graphBack = app.page;
                chartMetric = metric;
                app.move(Page.GRAPH);
            });
            card.addView(app.style.title(metric.label, 16));
            String high = metric.numeric() ? app.units.get(metric).displayWithUnit(review.peaks.high(metric)) : "View positions";
            app.style.below(card, app.style.number(high, metric.numeric() ? 25 : 17, app.palette.accent), 2, -2);
            long time = review.peaks.at(metric);
            app.style.below(card, app.style.label(!metric.numeric() ? "P / R / N / D  ›" : time < 0 ? "No signal  ›"
                    : "Peak at " + DashTime.scrub(time) + "  ›", 12, app.palette.dim), 2, -2);
            app.style.share(row, card, 1, i % columns == 0 ? 0 : 6, -1);
        }
        // Keep the last row in line with the ones above.
        for (int i = metrics.length; i % columns != 0; i++) app.style.share(row, new View(app), 1, 6, -1);
    }

    void showGraph(LinearLayout body) {
        Metric metric = chartMetric;
        Unit unit = app.units.get(metric);
        LinearLayout plot = app.style.column();
        if (review.saved()) app.style.below(plot, app.style.label(GenDashActivity.date(review.entry.startedAt), 18, app.palette.dim), 0, -2);
        float peak = review.peaks.high(metric);
        long at = review.peaks.at(metric);
        TextView reading = app.style.number("—", 30, app.palette.accent);
        TextView timestamp = app.style.label("", 16, app.palette.dim);
        SessionGraph graph = new SessionGraph(app, app.style, review.series, metric, unit, review.from, review.to, peak, at, !review.saved(),
                (time, value) -> {
                    reading.setText(unit.displayWithUnit(value));
                    timestamp.setText(time < 0 ? ""
                            : "At " + DashTime.precise(time) + (Float.isNaN(value) ? " · no reading" : ""));
                });
        graph.setBackground(app.style.box(app.palette.panel, app.palette.border));
        graph.setMinimumHeight(app.style.dp(140));
        app.style.fill(plot, graph);
        if (review.saved()) ((LinearLayout.LayoutParams) graph.getLayoutParams()).topMargin = app.style.dp(6);
        app.style.below(plot, graph.navigation(), 6, -2);
        View cursor = stat(review.saved() ? "Cursor" : "Reading", reading, timestamp);
        TextView high = app.style.number("", 30, app.palette.accent), highAt = app.style.label("", 16, app.palette.dim);
        TextView low = app.style.number("", 30, app.palette.accent);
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
            app.style.graphPage(body, plot, cursor);
            return;
        }
        app.style.graphPage(body, plot,
                stat(review.saved() ? "Session peak" : "Peak since opening", high, highAt),
                stat(review.saved() ? "Session low" : "Low since opening", low, app.style.label("", 16, app.palette.dim)),
                cursor);
    }

    private View stat(String label, TextView number, TextView footer) {
        LinearLayout tile = app.style.panel(10);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.addView(app.style.label(label, 18, app.palette.dim));
        app.style.below(tile, number, 2, -2);
        app.style.below(tile, footer, 2, -2);
        return tile;
    }

    static final class Review {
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
