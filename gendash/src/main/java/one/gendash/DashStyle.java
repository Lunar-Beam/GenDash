// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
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
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.CheckedTextView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;

final class DashStyle {
    /** The menu font is already on the radio. The PC build points this property at its own copy. */
    static final Typeface LABEL = menuFont(new File(System.getProperty("gendash.font", "/system/fonts/Mobis-Bold.ttf")));
    static final Typeface TITLE = LABEL, DIGITS = LABEL;

    private static Typeface menuFont(File file) {
        return file.canRead() ? Typeface.createFromFile(file) : Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    private final Context context;
    final DashboardPalette theme;
    final ShiftLab shiftLab;
    final float redline;
    private final float density;
    private final boolean settingsControls;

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
        density = context.getResources().getDisplayMetrics().density;
    }

    boolean lightChrome() { return theme.text == 0xff000000; }
    int redGuide() { return lightChrome() ? 0xffa02c3d : DashboardTheme.RED; }
    int redFill() { return lightChrome() ? 0xff751426 : DashboardTheme.RED_FILL; }
    private boolean ownAccent() { return theme.accent != theme.preset.accent; }
    int gaugeFill() { return ownAccent() ? theme.accent : DashboardTheme.NEEDLE; }
    int gaugeGlow() { return ownAccent() ? theme.accent : DashboardTheme.NEEDLE_GLOW; }
    int chrome() { return theme.custom ? theme.dim : DashboardTheme.CHROME; }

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
        button.setTextSize(settingsControls ? 20 : 15);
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
            row.setText(rowText(name, value));
            row.setContentDescription(name + ", " + value);
        }
        row.setTextSize(26);
        row.setTextColor(theme.dim);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setPadding(dp(24), dp(4), dp(22), dp(4));
        row.setMinHeight(dp(70));
        row.setBackground(flatRow());
        if (opens) row.setCompoundDrawablesWithIntrinsicBounds(null, null, new Lines(dp(22), theme.text, path(9, 5, 16, 12, 9, 19)), null);
        return row;
    }

    CharSequence rowText(String name, String value) {
        SpannableString text = new SpannableString(name + "\n" + value);
        text.setSpan(new RelativeSizeSpan(22 / 26f), name.length() + 1, text.length(), 0);
        text.setSpan(new ForegroundColorSpan(theme.dim), name.length() + 1, text.length(), 0);
        return text;
    }

    /** Points on a 24 unit grid, joined by lines. */
    private static Path path(int... points) {
        Path path = new Path();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        return path;
    }

    private static final class Lines extends ShapeDrawable {
        Lines(int size, int color, Path path) {
            super(new PathShape(path, 24, 24));
            setIntrinsicWidth(size);
            setIntrinsicHeight(size);
            getPaint().setColor(color);
            getPaint().setAntiAlias(true);
            getPaint().setStyle(Paint.Style.STROKE);
            getPaint().setStrokeWidth(size / 11f);
        }
    }

    ImageButton arrow(boolean up, String accessible, boolean enabled, View.OnClickListener listener) {
        ImageButton button = new ImageButton(context);
        Path path = up ? path(5, 11, 12, 4, 19, 11) : path(5, 13, 12, 20, 19, 13);
        path.addPath(path(12, 4, 12, 20));
        button.setImageDrawable(new Lines(dp(26), enabled ? theme.text : theme.dim, path));
        button.setContentDescription(accessible);
        button.setBackground(selectable());
        button.setEnabled(enabled);
        button.setOnClickListener(listener);
        return button;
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

    /** Keeps a graph and its readings on one screen: side by side, or stacked when the screen is narrow. */
    void graphPage(LinearLayout body, LinearLayout plot, View... readings) {
        boolean narrow = context.getResources().getConfiguration().screenWidthDp < 820;
        LinearLayout tiles = narrow ? row() : column();
        for (View tile : readings) {
            boolean first = tiles.getChildCount() == 0;
            if (narrow) share(tiles, tile, 1, first ? 0 : 7, -1);
            else {
                fill(tiles, tile);
                if (!first) ((LinearLayout.LayoutParams) tile.getLayoutParams()).topMargin = dp(7);
            }
        }
        if (narrow) {
            below(body, tiles, 7, -2);
            fill(body, plot);
            return;
        }
        LinearLayout sides = row();
        sides.setBaselineAligned(false);
        share(sides, plot, 1, 0, -1);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(dp(270), -1);
        right.leftMargin = dp(10);
        sides.addView(tiles, right);
        fill(body, sides);
    }

    View rule(int color) {
        View line = new View(context);
        // The glint on a factory button edge. The accent itself is kept for whatever is selected.
        int glint = (ownAccent() ? theme.accent : 0xf9cabf) & 0x00ffffff;
        if (theme.factoryPanel && color == theme.accent) line.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{glint, glint | 0x51000000, glint}));
        else line.setBackgroundColor(color);
        return line;
    }

    Drawable box(int fill, int line) {
        if (theme.factoryPanel && fill == theme.panel && !(ownAccent() && line == theme.accent)) return new Plate(line == theme.accent ? Plate.SELECTED : Plate.NORMAL, false);
        GradientDrawable box = new GradientDrawable();
        box.setColor(fill);
        box.setStroke(Math.max(1, dp(1)), line);
        return box;
    }

    /** A factory button face. The gradients and edges were measured from the car's own menus. */
    private static final class Plate extends Drawable {
        // Each face: the fill, the outline, and whether the fill runs across instead of down.
        static final int[][] NORMAL = {{0x33a8a8a8, 0x1c999999, 0x04848484, 0x002d2d2d, 0x185e5e5e}, {0xff444444, 0xff313131, 0xff252525}};
        static final int[][] SELECTED = {{0x660e0a08, 0x660e0a08}, {0xffba544d, 0xffba544d}};
        static final int[][] PRESSED = {{0x3a050201, 0x91521e16, 0xbf521e16, 0x94521e16, 0x3a050201}, {0x007c381d, 0xbf7c381d, 0x007c381d}};
        static final int[][] FOCUSED = {{0x00c66f64, 0x30c66f64, 0x53c66f64, 0x31c66f64, 0x00c66f64}, {0x00db9e95, 0x70db9e95, 0x00db9e95}};
        private final int[][] face;
        private final boolean across;
        private final Paint fill = new Paint(), edge = new Paint();

        Plate(int[][] face, boolean across) {
            this.face = face;
            this.across = across;
        }

        @Override protected void onBoundsChange(android.graphics.Rect area) {
            fill.setShader(shade(area, face[0]));
            edge.setShader(shade(area, face[1]));
        }

        private Shader shade(android.graphics.Rect area, int[] colors) {
            return new LinearGradient(area.left, area.top, across ? area.right : area.left, across ? area.top : area.bottom,
                    colors, null, Shader.TileMode.CLAMP);
        }

        @Override public void draw(Canvas canvas) {
            android.graphics.Rect r = getBounds();
            canvas.drawRect(r, fill);
            canvas.drawRect(r.left, r.top, r.right, r.top + 1, edge);
            canvas.drawRect(r.left, r.bottom - 1, r.right, r.bottom, edge);
            if (across) return;
            canvas.drawRect(r.left, r.top + 1, r.left + 1, r.bottom - 1, edge);
            canvas.drawRect(r.right - 1, r.top + 1, r.right, r.bottom - 1, edge);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** A picture from the owner's own car, added by the build from gendash/oem. Null when it is not there. */
    Drawable factoryArt(String name) {
        android.content.res.Resources all = context.getResources();
        int id = all.getIdentifier(name, "drawable", all.getResourcePackageName(R.drawable.gendash));
        return id == 0 ? null : all.getDrawable(id);
    }

    Drawable backdrop() { return backdrop(false); }

    /** The lit part of the factory background moves away from a picture on the right. */
    Drawable backdrop(boolean rightCovered) {
        if (!theme.factoryBackground) return new ColorDrawable(theme.background);
        Drawable art = factoryArt(rightCovered ? "bg_right" : "bg");
        if (!(art instanceof BitmapDrawable)) return mesh();
        Bitmap picture = ((BitmapDrawable) art).getBitmap();
        Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
        return new ColorDrawable(theme.background) {
            @Override public void draw(Canvas canvas) {
                super.draw(canvas);
                android.graphics.Rect area = getBounds();
                int height = Math.round(picture.getHeight() * area.width() / (float) picture.getWidth());
                canvas.drawBitmap(picture, null, new android.graphics.Rect(area.left, area.bottom - height, area.right, area.bottom), smooth);
            }
        };
    }

    /** Stands in for the factory background when the build has none. */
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

    /** Gives a shown popup the factory font, colors and round marks instead of the platform's blue. */
    void dress(AlertDialog popup) {
        if (!theme.factoryPanel) return;
        for (String panel : new String[]{"topPanel", "contentPanel", "customPanel", "buttonPanel"}) {
            View part = platformView(popup, panel);
            if (part != null) part.setBackground(null);
        }
        View frame = platformView(popup, "parentPanel"), line = platformView(popup, "titleDivider");
        if (frame != null) {
            GradientDrawable face = new GradientDrawable();
            face.setColor(0xff111111);
            face.setStroke(Math.max(1, dp(1)), 0xff4d4d4d);
            frame.setBackground(face);
        }
        if (line != null) line.setBackgroundColor(0xff4d4d4d);
        popupText(platformView(popup, "alertTitle"), 26, theme.text);
        popupText(popup.findViewById(android.R.id.message), 20, theme.dim);
        for (int which = AlertDialog.BUTTON_NEUTRAL; which <= AlertDialog.BUTTON_POSITIVE; which++) {
            popupText(popup.getButton(which), 22, theme.text);
        }
        ListView list = popup.getListView();
        if (list == null) return;
        list.setSelector(flatIcon());
        list.setDivider(new ColorDrawable(DashboardTheme.LIST_LINE));
        list.setDividerHeight(Math.max(1, dp(1)));
        for (int i = 0; i < list.getChildCount(); i++) dressRow(list.getChildAt(i));
        list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) { dressRow(child); }
            @Override public void onChildViewRemoved(View parent, View child) { }
        });
    }

    private View platformView(AlertDialog popup, String name) {
        return popup.findViewById(context.getResources().getIdentifier(name, "id", "android"));
    }

    private static void popupText(View view, int size, int color) {
        if (!(view instanceof TextView)) return;
        TextView text = (TextView) view;
        text.setTypeface(LABEL);
        text.setTextSize(size);
        text.setTextColor(color);
    }

    private void dressRow(View row) {
        popupText(row, 22, theme.dim);
        if (!(row instanceof CheckedTextView) || ((CheckedTextView) row).getCheckMarkDrawable() == null) return;
        StateListDrawable mark = new StateListDrawable();
        mark.addState(new int[]{android.R.attr.state_checked}, SettingsTiles.radio(this, true));
        mark.addState(new int[0], SettingsTiles.radio(this, false));
        ((CheckedTextView) row).setCheckMarkDrawable(mark);
    }

    Drawable titleBar() {
        return !theme.factoryPanel ? new ColorDrawable(theme.panel)
                : new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xff1d1d1d, 0xff161616});
    }

    /** A flat list row: no box, a hairline underneath, and the highlight only while touched. */
    Drawable flatRow() {
        StateListDrawable states = flatIcon();
        // Push the other three edges of the outline out of view.
        GradientDrawable outline = new GradientDrawable();
        outline.setStroke(Math.max(1, dp(1)), theme.factoryBackground ? DashboardTheme.LIST_LINE : theme.border);
        LayerDrawable line = new LayerDrawable(new Drawable[]{outline});
        line.setLayerInset(0, -dp(3), -dp(3), -dp(3), 0);
        states.addState(new int[0], line);
        return states;
    }

    StateListDrawable flatIcon() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, touched(Plate.PRESSED));
        states.addState(new int[]{android.R.attr.state_focused}, touched(Plate.FOCUSED));
        return states;
    }

    private Drawable touched(int[][] face) {
        return ownAccent() || !theme.factoryPanel ? box(theme.panel, theme.accent) : new Plate(face, true);
    }

    private StateListDrawable selectable() {
        StateListDrawable states = flatIcon();
        states.addState(new int[]{android.R.attr.state_selected}, box(theme.panel, theme.accent));
        states.addState(new int[0], box(theme.panel, theme.border));
        return states;
    }
}
