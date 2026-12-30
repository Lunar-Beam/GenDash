// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import one.gendash.PerformanceTelemetry.Metric;
import one.gendash.PerformanceTelemetry.Unit;

final class GaugeViews {
    static final class Arc extends View {
        private final DashStyle style;
        private final Unit unit;
        private final boolean engine;
        private final float max;
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private final String minimum;
        private final String maximum;
        private final float sp;
        private float reading = Float.NaN;
        private String value = PerformanceTelemetry.UNAVAILABLE;

        Arc(Context context, DashStyle style, Unit unit, boolean engine) {
            super(context);
            this.style = style;
            this.unit = unit;
            this.engine = engine;
            max = engine ? PerformanceTelemetry.RPM_SCALE : PerformanceTelemetry.BOOST_SCALE;
            minimum = unit.display(0);
            maximum = unit.display(max);
            sp = getResources().getDisplayMetrics().scaledDensity;
            digits.setTextAlign(Paint.Align.CENTER);
            digits.setTypeface(DashStyle.DIGITS);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void update(float sample) {
            if (Float.compare(sample, reading) == 0) return;
            reading = sample;
            value = unit.display(sample);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float x = getWidth() * 0.5f;
            float y = engine ? getHeight() - style.dp(27) : getHeight() * 0.5f;
            float radius = engine ? Math.min(x - style.dp(13), y - style.dp(6))
                    : Math.min(x - style.dp(10), getHeight() * .43f);
            if (radius < style.dp(12)) return;
            digits.setColor(style.theme.text);
            digits.setTextSize(Math.min((engine ? 59 : 63) * sp, radius * .66f));
            float space = radius * (engine ? 1.2f : 1.1f);
            float reserve = Math.max(digits.measureText(value), digits.measureText(engine ? maximum : "88.8"));
            if (reserve > space) digits.setTextSize(digits.getTextSize() * space / reserve);
            float baseline = engine ? y - style.dp(2) : y - (digits.ascent() + digits.descent()) * .5f;
            drawDial(canvas, x, y, radius);
            canvas.drawText(value, x, baseline, digits);
        }

        /** The G70 cluster: a chrome rim with ticks, a red arc at the limit and a glowing copper needle. */
        private void drawDial(Canvas canvas, float x, float y, float radius) {
            float portion = Float.isNaN(reading) ? -1 : Math.max(0, Math.min(1, reading / max));
            float start = engine ? 180 : 145, sweep = engine ? 180 : 250;
            float limit = engine ? style.redline : 1;
            int majors = engine ? 8 : unit == Unit.PSI ? 6 : 3;
            int minors = majors * (engine ? 5 : unit == Unit.PSI ? 5 : 10);
            float face = radius * .19f;
            ink.setStrokeCap(Paint.Cap.BUTT);
            ink.setStyle(Paint.Style.STROKE);
            ring(x, y, radius - face * .5f, face);
            dialSpan(canvas, start, sweep, 0, 1, style.theme.track);
            ring(x, y, radius, style.dp(2));
            dialSpan(canvas, start, sweep, 0, limit, style.chrome());
            dialSpan(canvas, start, sweep, limit, 1, style.redGuide());
            for (int i = 0; i <= minors; i++) {
                boolean major = i % (minors / majors) == 0;
                float at = i / (float) minors;
                ink.setColor(at >= limit && engine ? style.redGuide() : major ? style.theme.text : style.theme.dim);
                ink.setStrokeWidth(style.dp(major ? 2 : 1));
                mark(canvas, x, y, start + sweep * at, radius - style.dp(major ? 9 : 5), radius);
            }
            if (engine && style.theme.custom) {
                // A custom panel can hide the red, so the limit also gets a mark in the text color.
                ink.setColor(style.theme.text);
                ink.setStrokeWidth(style.dp(2.5f));
                mark(canvas, x, y, start + sweep * limit, radius + style.dp(1), radius + style.dp(6));
            }
            if (portion >= 0) {
                boolean high = engine && portion > limit;
                int color = high ? style.redFill() : style.gaugeFill(), glow = high ? color : style.gaugeGlow();
                ring(x, y, radius - face, style.dp(8));
                dialSpan(canvas, start, sweep, 0, portion, glow & 0x00ffffff | 0x50000000);
                ring(x, y, radius - face, style.dp(3));
                dialSpan(canvas, start, sweep, 0, portion, color);
                float angle = start + sweep * portion;
                ink.setColor(glow & 0x00ffffff | 0x60000000);
                ink.setStrokeWidth(style.dp(9));
                mark(canvas, x, y, angle, radius - face, radius);
                ink.setColor(color);
                ink.setStrokeWidth(style.dp(3));
                mark(canvas, x, y, angle, radius - face, radius);
            }
            ink.setStyle(Paint.Style.FILL);
            ink.setTypeface(DashStyle.LABEL);
            ink.setColor(style.theme.dim);
            ink.setTextSize(13 * sp);
            if (engine) {
                float textY = y + style.dp(17);
                canvas.drawText(minimum, x - radius, textY, ink);
                canvas.drawText(maximum, x + radius - ink.measureText(maximum), textY, ink);
                return;
            }
            canvas.drawText(unit.label, x - ink.measureText(unit.label) / 2, y + radius * .62f, ink);
            if (radius < style.dp(120)) return; // The scale would run into the reading.
            ink.setColor(style.theme.text);
            float reach = radius - face - style.dp(20), drop = (ink.ascent() + ink.descent()) / 2;
            for (int i = 0; i <= majors; i++) {
                String label = unit == Unit.PSI ? Integer.toString(Math.round(max * i / majors)) : unit.display(max * i / majors);
                double angle = Math.toRadians(start + sweep * i / majors);
                canvas.drawText(label, x + (float) Math.cos(angle) * reach - ink.measureText(label) / 2,
                        y + (float) Math.sin(angle) * reach - drop, ink);
            }
        }

        private void ring(float x, float y, float radius, float width) {
            arc.set(x - radius, y - radius, x + radius, y + radius);
            ink.setStrokeWidth(width);
        }

        private void mark(Canvas canvas, float x, float y, float degrees, float inner, float outer) {
            double angle = Math.toRadians(degrees);
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            canvas.drawLine(x + cos * inner, y + sin * inner, x + cos * outer, y + sin * outer, ink);
        }

        private void dialSpan(Canvas canvas, float start, float sweep, float from, float to, int color) {
            if (to <= from) return;
            ink.setColor(color);
            canvas.drawArc(arc, start + sweep * from, sweep * (to - from), false, ink);
        }
    }

    static final class MiniTrace extends View {
        private final DashStyle style;
        private final PerformanceHistory history;
        private final Metric metric;
        private final float scale, floor;
        private final Path path = new Path();
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long now;
        private int window;

        MiniTrace(Context context, DashStyle style, PerformanceHistory history, Metric metric, float scale) {
            this(context, style, history, metric, 0, scale);
        }

        MiniTrace(Context context, DashStyle style, PerformanceHistory history, Metric metric, float floor, float scale) {
            super(context);
            this.style = style;
            this.history = history;
            this.metric = metric;
            this.floor = floor;
            this.scale = scale;
            window = history.windowMs;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void update(long time) { update(time, history.windowMs); }

        void update(long time, int spanMs) { now = time; window = spanMs; invalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            float edge = style.dp(2);
            float span = getHeight() - edge * 2;
            if (span <= 0) return;
            float maximum = scale;
            long cutoff = now - window;
            for (int i = 0; i < history.size(); i++) {
                if (history.timeAt(i) >= cutoff) maximum = Math.max(maximum, finiteOrZero(history.valueAt(i, metric)));
            }
            ink.setColor(style.theme.border);
            ink.setStrokeWidth(style.dp(1));
            canvas.drawLine(0, getHeight() - edge, getWidth(), getHeight() - edge, ink);
            path.reset();
            boolean connected = false;
            long previous = 0;
            for (int i = 0; i < history.size(); i++) {
                long at = history.timeAt(i);
                float value = history.valueAt(i, metric);
                if (at < cutoff || Float.isNaN(value)) { connected = false; continue; }
                float x = (at - cutoff) / (float) window * (getWidth() - edge);
                float y = getHeight() - edge - Math.max(0, Math.min(1, (value - floor) / (maximum - floor))) * span;
                if (!connected || at - previous > Math.max(Timeline.BREAK_MS, 2 * history.intervalMs)) {
                    path.moveTo(x, y);
                    path.lineTo(x + .5f, y);
                } else path.lineTo(x, y);
                connected = true;
                previous = at;
            }
            ink.setColor(style.gaugeFill());
            ink.setStrokeWidth(style.dp(2));
            ink.setStyle(Paint.Style.STROKE);
            canvas.drawPath(path, ink);
            ink.setStyle(Paint.Style.FILL);
        }

        private float finiteOrZero(float value) { return Float.isNaN(value) ? 0 : value; }
    }

    private GaugeViews() {}
}
