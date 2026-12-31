// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.widget.ImageButton;

/** API 19-compatible header artwork. No external logo asset or icon font is needed. */
final class HeaderArtwork {
    /** Back, Home and Menu, as in the factory status bar. */
    static final class BarIcon extends ImageButton {
        enum Kind { BACK("Back"), HOME("Dashboard"), MENU("Settings menu");
            final String spoken;
            Kind(String spoken) { this.spoken = spoken; }
        }
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final float dp;

        BarIcon(Context context, DashStyle style, Kind kind) {
            super(context);
            dp = style.dp(100) / 100f;
            setContentDescription(kind.spoken);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2);
            ink.setStrokeJoin(Paint.Join.MITER);
            ink.setColor(style.theme.text);
            if (kind == Kind.BACK) line(6.5f, -9.8f, -6, 0, 6.5f, 9.8f);
            else if (kind == Kind.HOME) { line(0, -8.8f, 9.6f, -1, 9.6f, 9, -9.6f, 9, -9.6f, -1); shape.close(); }
            else { line(-9.3f, -6.3f, 9.3f, -6.3f); line(-9.3f, 0, 9.3f, 0); line(-9.3f, 6.3f, 9.3f, 6.3f); }
        }

        private void line(float... points) {
            shape.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) shape.lineTo(points[i], points[i + 1]);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            canvas.scale(dp, dp);
            canvas.drawPath(shape, ink);
            canvas.restore();
        }
    }

    /** Mechanical parking brake: a ringed P with two brake shoes, not a selector letter. */
    static final class ParkingBrake extends View {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path symbol = new Path();
        private long visibleUntil = -1;
        private final Runnable checkExpiry = new Runnable() {
            @Override public void run() {
                long remaining = visibleUntil - SystemClock.elapsedRealtime();
                if (remaining > 0) postDelayed(this, remaining);
                else showUntil(-1);
            }
        };

        ParkingBrake(Context context, DashStyle bar) {
            super(context);
            // Keep the warning red even if a custom header uses that exact color.
            int red = 0xffff434b;
            if (!DashboardPalette.hasSignalContrast(red, bar.theme.background)) {
                setBackground(bar.box(0xff150d10, 0xff150d10));
            }
            setContentDescription("Parking brake applied");
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setVisibility(GONE);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2.15f);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            ink.setColor(red);
            symbol.addCircle(0, 0, 9.6f, Path.Direction.CW);
            symbol.moveTo(-10.5f, -8.5f);
            symbol.cubicTo(-14.6f, -3.6f, -14.6f, 3.6f, -10.5f, 8.5f);
            symbol.moveTo(10.5f, -8.5f);
            symbol.cubicTo(14.6f, -3.6f, 14.6f, 3.6f, 10.5f, 8.5f);
            symbol.moveTo(-2.3f, 4.8f);
            symbol.lineTo(-2.3f, -4.8f);
            symbol.lineTo(.6f, -4.8f);
            symbol.cubicTo(4.6f, -4.8f, 4.6f, .7f, .6f, .7f);
            symbol.lineTo(-2.3f, .7f);
        }

        void showUntil(long deadline) {
            if (deadline == visibleUntil) return;
            long now = SystemClock.elapsedRealtime();
            if (deadline <= now || !isAttachedToWindow()) {
                visibleUntil = -1;
                removeCallbacks(checkExpiry);
                setVisibility(GONE);
                return;
            }
            // A renewal can reuse the one pending wakeup; it checks the latest deadline.
            long previous = visibleUntil;
            visibleUntil = deadline;
            if (previous > now && deadline > previous) return;
            if (previous >= 0) removeCallbacks(checkExpiry);
            setVisibility(VISIBLE);
            invalidate();
            checkExpiry.run();
        }

        @Override protected void onDetachedFromWindow() {
            showUntil(-1);
            super.onDetachedFromWindow();
        }

        @Override public void draw(Canvas canvas) {
            // A draw can beat a delayed timer. Gate the contrast backing as well as the ink.
            if (SystemClock.elapsedRealtime() < visibleUntil) super.draw(canvas);
        }

        @Override protected void onDraw(Canvas canvas) {
            float scale = Math.min(getWidth() / 30f, getHeight() / 24f);
            canvas.save();
            canvas.translate(getWidth() * .5f, getHeight() * .5f);
            canvas.scale(scale, scale);
            canvas.drawPath(symbol, ink);
            canvas.restore();
        }
    }

    static final class SettingsGear extends ImageButton {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path gear = new Path();
        private final float size;

        SettingsGear(Context context, DashStyle style) {
            super(context);
            size = style.dp(29);
            ink.setColor(style.theme.text);
            setContentDescription("Settings");
            for (int tooth = 0; tooth < 8; tooth++) {
                float middle = tooth * 45;
                corner(middle - 22.5f, 8.6f, tooth == 0);
                corner(middle - 13, 8.6f, false);
                corner(middle - 10, 12, false);
                corner(middle + 10, 12, false);
                corner(middle + 13, 8.6f, false);
            }
            gear.close();
            gear.addCircle(0, 0, 4.2f, Path.Direction.CW);
            gear.setFillType(Path.FillType.EVEN_ODD);
        }

        private void corner(float degrees, float radius, boolean first) {
            double angle = Math.toRadians(degrees);
            float x = (float) Math.cos(angle) * radius;
            float y = (float) Math.sin(angle) * radius;
            if (first) gear.moveTo(x, y);
            else gear.lineTo(x, y);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate(getWidth() * .5f, getHeight() * .5f);
            canvas.scale(size / 24f, size / 24f);
            canvas.drawPath(gear, ink);
            canvas.restore();
        }
    }

    private HeaderArtwork() {}
}
