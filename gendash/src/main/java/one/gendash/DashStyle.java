// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

final class DashStyle {
    static final Typeface DIGITS = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface LABEL = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface TITLE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final Context context;
    final DashboardPalette theme;
    final ShiftLab shiftLab;
    final float redline;
    private final float density;
    private final boolean nMode, settingsControls;
    final boolean genesis;

    DashStyle(Context context, DashboardTheme theme) {
        this(context, theme, RpmRedline.DEFAULT_RPM);
    }

    DashStyle(Context context, DashboardTheme theme, int redlineRpm) {
        this(context, DashboardPalette.preset(theme), redlineRpm);
    }

    DashStyle(Context context, DashboardPalette theme, int redlineRpm) {
        this(context, theme, redlineRpm, null);
    }

    DashStyle(Context context, DashboardPalette theme, int redlineRpm, ShiftLab shiftLab) {
        this(context, theme, redlineRpm, shiftLab, false);
    }

    DashStyle(Context context, DashboardPalette theme, int redlineRpm, ShiftLab shiftLab, boolean settingsControls) {
        this.settingsControls = settingsControls;
        this.context = context;
        this.theme = theme;
        this.shiftLab = shiftLab;
        redline = RpmRedline.fraction(redlineRpm);
        nMode = !theme.custom && theme.preset == DashboardTheme.N_MODE_INSPIRED;
        genesis = !theme.custom && theme.preset == DashboardTheme.GENESIS;
        density = context.getResources().getDisplayMetrics().density;
    }

    boolean lightChrome() { return theme.custom ? theme.text == 0xff000000 : theme.preset == DashboardTheme.ARCTIC; }
    int redGuide() {
        if (lightChrome()) return 0xffa02c3d;
        if (genesis) return DashboardTheme.GENESIS_RED;
        return theme.preset == DashboardTheme.N_MODE_INSPIRED ? DashboardTheme.RpmStripe.RED_GUIDE : DashboardTheme.SlateDial.RED_TRACK;
    }
    int redFill() { return genesis ? DashboardTheme.GENESIS_RED_FILL : lightChrome() ? 0xff751426 : DashboardTheme.SlateDial.RED_FILL; }
    int gaugeFill() { return genesis ? DashboardTheme.GENESIS_NEEDLE : theme.accent; }
    int redlineNotch() { return DashboardPalette.preferredText(redFill()); }

    int dp(float n) { return Math.round(n * density); }

    TextView label(String value, float size, int color) {
        TextView text = new TextView(context);
        text.setIncludeFontPadding(false);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(LABEL);
        text.setText(value);
        return text;
    }

    TextView title(String value, float size) {
        TextView view = label(value, size, theme.text);
        view.setTypeface(TITLE);
        return view;
    }

    TextView number(String value, float size, int color) {
        TextView text = label(value, size, color);
        text.setTypeface(DIGITS);
        text.setSingleLine(true);
        return text;
    }

    Button button(String value, View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(settingsControls ? 17 : 15);
        button.setTextColor(theme.text);
        button.setTypeface(TITLE);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setMinimumWidth(dp(48));
        button.setMinWidth(dp(48));
        int height = dp(settingsControls ? 54 : 48);
        button.setMinimumHeight(height);
        button.setMinHeight(height);
        button.setGravity(Gravity.CENTER);
        button.setBackground(selectable());
        button.setOnClickListener(listener);
        return button;
    }

    /** A settings row: the name, an optional small value underneath, and a chevron. */
    Button listRow(String name, String value, boolean opens, View.OnClickListener listener) {
        Button row = button(name, listener);
        if (value != null) {
            SpannableString text = new SpannableString(name + "\n" + value);
            text.setSpan(new RelativeSizeSpan(.78f), name.length() + 1, text.length(), 0);
            text.setSpan(new ForegroundColorSpan(theme.dim), name.length() + 1, text.length(), 0);
            row.setText(text);
            row.setContentDescription(name + ", " + value);
        }
        row.setTypeface(LABEL);
        row.setTextSize(20);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(64));
        row.setBackground(flatRow());
        if (opens) row.setCompoundDrawablesWithIntrinsicBounds(null, null, new Chevron(dp(22), theme.text), null);
        return row;
    }

    private static final class Chevron extends ShapeDrawable {
        Chevron(int size, int color) {
            super(new PathShape(path(), 24, 24));
            setIntrinsicWidth(size);
            setIntrinsicHeight(size);
            getPaint().setColor(color);
            getPaint().setAntiAlias(true);
            getPaint().setStyle(Paint.Style.STROKE);
            getPaint().setStrokeWidth(size / 11f);
        }
        private static Path path() {
            Path path = new Path();
            path.moveTo(9, 5);
            path.lineTo(16, 12);
            path.lineTo(9, 19);
            return path;
        }
    }

    /** Tints the platform slider, which is blue whatever the theme. Filters, because the radio predates tint lists. */
    void tint(SeekBar slider) {
        slider.getProgressDrawable().mutate().setColorFilter(theme.accent, PorterDuff.Mode.SRC_IN);
        slider.getThumb().mutate().setColorFilter(theme.accent, PorterDuff.Mode.SRC_IN);
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    LinearLayout column() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    LinearLayout panel(int inset) {
        LinearLayout panel = column();
        int pad = dp(inset);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(box(theme.panel, theme.border));
        return panel;
    }

    void action(View view, View.OnClickListener onClick) {
        view.setBackground(selectable());
        view.setFocusable(true);
        view.setOnClickListener(onClick);
    }

    void below(LinearLayout parent, View view, int gap, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
        lp.topMargin = dp(gap);
        parent.addView(view, lp);
    }

    void beside(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(gap);
        parent.addView(child, lp);
    }

    void share(LinearLayout row, View child, int weight, int gap, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height < 0 ? height : dp(height), weight);
        lp.leftMargin = dp(gap);
        row.addView(child, lp);
    }

    void fill(LinearLayout column, View child) {
        column.addView(child, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    View rule(int color) {
        View line = new View(context);
        if (genesis && color == theme.accent) {
            // A chrome glint. Coral is kept for whatever is selected, as on the factory screen.
            line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x00ffffff, 0x70ffffff, 0x00ffffff}));
        } else if (nMode && color == theme.accent) {
            line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{DashboardTheme.RpmStripe.BLUE, color}));
        } else line.setBackgroundColor(!theme.custom && theme.preset == DashboardTheme.N_SLATE && color == theme.accent ? theme.border : color);
        return line;
    }

    GradientDrawable box(int fill, int line) {
        GradientDrawable box;
        if (genesis && fill == theme.panel) {
            box = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, line == theme.accent
                    ? new int[]{DashboardTheme.GENESIS_SELECTED_TOP, DashboardTheme.GENESIS_SELECTED_BOTTOM}
                    : new int[]{DashboardTheme.GENESIS_PANEL_TOP, DashboardTheme.GENESIS_PANEL_BOTTOM});
        } else if (nMode && fill == theme.panel) {
            box = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{fill, theme.background, DashboardTheme.N_MODE_PANEL_EDGE});
        } else if (!theme.custom && theme.preset == DashboardTheme.N_SLATE && fill == theme.panel) {
            box = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{DashboardTheme.SLATE_PANEL_TOP, fill});
        } else {
            box = new GradientDrawable();
            box.setColor(fill);
        }
        box.setCornerRadius(dp(genesis ? 1 : 3));
        box.setStroke(Math.max(1, dp(1)), line);
        return box;
    }

    Drawable backdrop() {
        if (nMode) {
            return new LayerDrawable(new Drawable[]{new ColorDrawable(theme.background),
                    slantedBand(DashboardTheme.N_MODE_FIELD_BAND, 83, 64, 16),
                    slantedBand(DashboardTheme.N_MODE_FIELD_RAIL, 86, 67, 1.4f)});
        }
        if (genesis) return mesh();
        if (theme.custom || !theme.preset.carbon) return new ColorDrawable(theme.background);
        int step = Math.max(3, dp(3));
        Bitmap tile = Bitmap.createBitmap(step * 4, step * 4, Bitmap.Config.ARGB_8888);
        tile.setDensity(context.getResources().getDisplayMetrics().densityDpi);
        Canvas canvas = new Canvas(tile);
        Paint p = new Paint();
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                boolean along = (x - y + 4) % 4 < 2;
                p.setColor(along ? 0xff131215 : 0xff0e0e11);
                canvas.drawRect(x * step, y * step, (x + 1) * step, (y + 1) * step, p);
                p.setColor(along ? 0xff18171a : 0xff141317);
                canvas.drawRect(x * step, y * step, x * step + (along ? step : 1),
                        y * step + (along ? 1 : step), p);
            }
        }
        BitmapDrawable result = new BitmapDrawable(context.getResources(), tile);
        result.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        return result;
    }

    /** The woven texture on the factory menus: absent at the top, faint toward the bottom. */
    private Drawable mesh() {
        int size = Math.max(6, dp(9));
        Bitmap tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        tile.setDensity(context.getResources().getDisplayMetrics().densityDpi);
        Canvas canvas = new Canvas(tile);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeWidth(Math.max(1, dp(1.4f)));
        p.setColor(0xff232226);
        canvas.drawLine(0, 0, size, size, p);
        canvas.drawLine(0, size, size, 0, p);
        BitmapDrawable weave = new BitmapDrawable(context.getResources(), tile);
        weave.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        int solid = theme.background, clear = solid & 0x00ffffff;
        return new LayerDrawable(new Drawable[]{new ColorDrawable(solid), weave,
                new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{solid, solid, clear | 0x59000000})});
    }

    /** A flat list row: no box, a hairline underneath, and the highlight only while touched. */
    Drawable flatRow() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, box(theme.panel, theme.accent));
        states.addState(new int[]{android.R.attr.state_focused}, box(theme.panel, theme.accent));
        // Push the other three edges of the outline out of view.
        GradientDrawable outline = new GradientDrawable();
        outline.setStroke(Math.max(1, dp(1)), theme.border);
        LayerDrawable line = new LayerDrawable(new Drawable[]{outline});
        line.setLayerInset(0, -dp(3), -dp(3), -dp(3), 0);
        states.addState(new int[0], line);
        return states;
    }

    Drawable flatIcon() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, box(theme.panel, theme.accent));
        states.addState(new int[]{android.R.attr.state_focused}, box(theme.panel, theme.accent));
        return states;
    }

    private static ShapeDrawable slantedBand(int color, float top, float bottom, float width) {
        Path path = new Path();
        path.moveTo(top, 0);
        path.lineTo(top + width, 0);
        path.lineTo(bottom + width, 100);
        path.lineTo(bottom, 100);
        path.close();
        ShapeDrawable band = new ShapeDrawable(new PathShape(path, 100, 100));
        band.getPaint().setColor(color);
        band.getPaint().setAntiAlias(true);
        return band;
    }

    private StateListDrawable selectable() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, box(theme.custom ? theme.background : theme.track, theme.accent));
        states.addState(new int[]{android.R.attr.state_focused}, box(theme.panel, theme.accent));
        states.addState(new int[]{android.R.attr.state_selected}, box(theme.panel, theme.accent));
        states.addState(new int[0], box(theme.panel, theme.border));
        return states;
    }
}