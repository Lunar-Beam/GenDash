// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Native category icons and rows. The Activity owns navigation and preference changes. */
final class SettingsTiles {
    /** Each has a drawn symbol, used when the build has no factory art. */
    enum Icon {
        TUNE("hom_theme_layout_66"), GARAGE("hom_userprofile_66"), RPM("hom_indi_mode_66"),
        LOGS("hom_calendar_66x66"), SIGNAL("hom_ve_diag_66"), GENERAL("hom_set_general_66");
        private final String art;
        Icon(String art) { this.art = art; }
    }
    private final LinearLayout body;
    private final DashStyle style;
    private final boolean compact;
    private final int columns;
    private LinearLayout row;
    private int slot;

    SettingsTiles(LinearLayout body, DashStyle style) {
        this.body = body;
        this.style = style;
        int width = body.getResources().getConfiguration().screenWidthDp;
        compact = width < 820;
        columns = width < 540 ? 1 : width < 1040 ? 2 : 3;
    }

    void add(Icon icon, String title, String hint, Runnable action) {
        if (slot == 0) {
            row = style.row();
            style.below(body, row, body.getChildCount() == 0 ? 0 : 6, -2);
        }
        LinearLayout card = style.column();
        card.setBackground(style.flatIcon());
        card.setFocusable(true);
        card.setOnClickListener(v -> action.run());
        card.setContentDescription(title + ". " + hint);
        card.setGravity(Gravity.CENTER);
        int pad = style.dp(6);
        card.setPadding(pad, pad, pad, pad);
        card.setMinimumHeight(style.dp(compact ? 100 : 165));
        int size = style.dp(compact ? 40 : 66);
        Drawable art = style.factoryArt(icon.art);
        View picture = art == null ? new Symbol(card.getContext(), icon, style.theme.text, style.theme.accent) : new View(card.getContext());
        if (art != null) picture.setBackground(art);
        card.addView(picture, new LinearLayout.LayoutParams(size, size));
        TextView name = style.label(title, compact ? 18 : 26, style.theme.text);
        name.setGravity(Gravity.CENTER);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        style.below(card, name, compact ? 6 : 12, -2);
        style.share(row, card, 1, slot == 0 ? 0 : 7, -1);
        slot = (slot + 1) % columns;
    }

    interface Change { void set(boolean enabled); }

    /** Use a single native checkable touch target, not an icon and a separate button. */
    static Switch toggle(LinearLayout body, DashStyle style, String title, String hint, boolean on, Change change) {
        Switch control = new Switch(body.getContext());
        DashboardPalette p = style.theme;
        SpannableString label = new SpannableString(title + "\n" + hint);
        label.setSpan(new RelativeSizeSpan(20 / 26f), title.length() + 1, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        control.setText(label);
        control.setTextSize(26);
        control.setTypeface(DashStyle.LABEL);
        control.setTextColor(p.dim);
        control.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        control.setBackground(style.flatRow());
        control.setPadding(style.dp(24), style.dp(6), style.dp(16), style.dp(6));
        control.setMinHeight(style.dp(76));
        control.setSwitchPadding(style.dp(16));
        control.setTextOn("");
        control.setTextOff("");
        // A factory check box instead of a sliding switch: the box is the track, and the thumb is invisible.
        int size = style.dp(40);
        control.setSwitchMinWidth(size);
        control.setTrackDrawable(new Mark(size, p, on, false));
        GradientDrawable thumb = new GradientDrawable();
        thumb.setSize(size / 2, size);
        control.setThumbDrawable(thumb);
        control.setChecked(on);
        control.setContentDescription(title + (on ? ": On" : ": Off"));
        control.setOnCheckedChangeListener((v, enabled) -> change.set(enabled));
        return control;
    }

    /** One of a set of choices: a round mark, and a chevron when it opens a page. */
    static Button choice(DashStyle style, String title, String value, boolean on, boolean opens, Runnable action) {
        Button row = style.listRow(title, value, opens, v -> action.run());
        row.setCompoundDrawablePadding(style.dp(14));
        row.setCompoundDrawablesWithIntrinsicBounds(radio(style, on), null, row.getCompoundDrawables()[2], null);
        row.setContentDescription(title + (on ? ", selected" : ", not selected"));
        return row;
    }

    static Drawable radio(DashStyle style, boolean on) { return new Mark(style.dp(40), style.theme, on, true); }

    /** The factory check box and radio button, on a 40 unit grid. */
    private static final class Mark extends Drawable {
        private final int size;
        private final DashboardPalette colors;
        private final boolean on, round;
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tick = new Path();

        Mark(int size, DashboardPalette colors, boolean on, boolean round) {
            this.size = size;
            this.colors = colors;
            this.on = on;
            this.round = round;
            tick.moveTo(12, 18);
            tick.lineTo(18, 26);
            tick.lineTo(31, 7);
            tick.lineTo(18.5f, 19.5f);
            tick.close();
        }

        @Override public void draw(Canvas canvas) {
            canvas.save();
            canvas.translate(getBounds().left, getBounds().exactCenterY() - size / 2f);
            canvas.scale(size / 40f, size / 40f);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(1.4f);
            ink.setColor(colors.dim);
            if (round) canvas.drawCircle(20, 20, 11, ink);
            else canvas.drawRoundRect(new RectF(9, 9, 31, 31), 3, 3, ink);
            if (on) {
                ink.setStyle(Paint.Style.FILL);
                ink.setColor(colors.accent);
                if (round) canvas.drawCircle(20, 20, 6, ink);
                else canvas.drawPath(tick, ink);
            }
            canvas.restore();
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** One consistent, scalable line weight without an icon font or framework vector support. */
    private static final class Symbol extends View {
        private final Icon icon;
        private final int main, detail;
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        Symbol(Context context, Icon icon, int main, int detail) {
            super(context);
            this.icon = icon;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            this.main = main;
            this.detail = detail;
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(1.7f);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
        }
        private void line(Canvas c, float x, float y, float r, float b) { c.drawLine(x, y, r, b, ink); }
        private void rect(Canvas c, int l, int t, int r, int b) {
            box.set(l,t,r,b);
            c.drawRoundRect(box, 1.5f, 1.5f, ink);
        }
        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / 24f, getHeight() / 24f);
            ink.setColor(main);
            switch (icon) {
                case TUNE:
                    for (int i = 0; i < 3; i++) {
                        int y = 5 + i * 7, x = i == 1 ? 16 : 8;
                        line(c,2,y,x-2,y); ink.setColor(detail); c.drawCircle(x,y,2,ink); ink.setColor(main); line(c,x+2,y,22,y);
                    }
                    break;
                case GARAGE:
                    line(c,2,8,12,2); line(c,12,2,22,8); line(c,3,8,3,21); line(c,21,8,21,21);
                    rect(c,6,10,18,21); ink.setColor(detail); line(c,6,14,18,14); line(c,6,17,18,17); break;
                case RPM:
                    box.set(2,4,22,24); c.drawArc(box,155,230,false,ink);
                    ink.setColor(detail); line(c,12,14,18,8); c.drawCircle(12,14,1.5f,ink); ink.setColor(main); line(c,8,20,16,20); break;
                case LOGS:
                    rect(c,4,3,20,21); ink.setColor(detail); for(int y=8;y<=16;y+=4)line(c,8,y,16,y); break;
                case SIGNAL:
                    line(c,2,13,7,13); ink.setColor(detail); line(c,7,13,10,4); line(c,10,4,14,20);
                    line(c,14,20,17,10); line(c,17,10,19,13); ink.setColor(main); line(c,19,13,22,13); break;
                case GENERAL:
                    c.drawCircle(12,12,7,ink); ink.setColor(detail); c.drawCircle(12,12,2.5f,ink); ink.setColor(main);
                    for(int i=0;i<8;i++){ line(c,12,2,12,5);c.rotate(45,12,12); } break;
            }
            c.restore();
        }
    }
}
