"""Source contract supplement to native touch, migration and rendering QA."""
from pathlib import Path
import unittest

java = Path(__file__).resolve().parents[1] / 'gendash/src/main/java/one/gendash'
activity = (java / 'GenDashActivity.java').read_text()
display = activity.split('private void present() {')[1].split('private DriveModeLink.Mode lastMode()')[0]


class CanvasIntegration(unittest.TestCase):
    def test_current_frame_feeds_live_canvas_and_editor(self):
        self.assertIn('myDashView.show(myDashData)', display)
        self.assertIn('myDashEditor.show(myDashData)', display)
        self.assertIn('freshMyDashPoll(now)', display)
        self.assertEqual(display.count('engine.dashboard('), 1)
        self.assertIn('myDashData.disconnect();', activity)

    def test_nothing_is_locked_while_driving(self):
        for path in java.glob('*.java'):
            for text in path.read_text().split('"')[1::2]:
                self.assertNotRegex(text, r'(?i)park safely|safely park|when parked|park (before|to) |factory park\.', path.name)
        self.assertNotIn('gearLastMoving', activity)
        for name in ('canEditMyDash', 'toggleSignalRecorder', 'canUseSavedFiles', 'gearControlsAllowed', 'canSetTributeStyle'):
            body = activity.split(' ' + name + '(', 1)[1].split('\n    }', 1)[0]
            self.assertNotIn('Park', body)
            self.assertNotIn('Metric.SPEED', body)

    def test_editor_rebuild_keeps_the_draft(self):
        editor = (java / 'MyDashEditor.java').read_text()
        self.assertIn('new MyDashDraft(saved, draft, selected, history)', editor)
        self.assertIn('resume.copyHistory()', editor)
        self.assertIn('myDashDraft = myDashEditor.snapshot();', activity)
        create = activity.split('private MyDashEditor createMyDashEditor() {', 1)[1].split('\n    }', 1)[0]
        self.assertLess(create.index('if (!allowed.allowed()) return;'), create.index('myCanvas = next;'))
        self.assertIn('myDashDraft = null;', create)

    def test_one_automatic_selector_before_canvas_and_editor(self):
        self.assertEqual(display.count('engine.dctPreview('), 1)
        self.assertLess(display.index('engine.dctPreview('), display.index('myDashData.update('))
        self.assertRegex(display, r'boolean showSelector = live != null \|\| track != null \|\| myDashEditor != null\s+'
                                  r'\|\| \(myDashView != null && myDashSelector\);')
        self.assertIn('myDashSelector |= gauge == MyDashLayout.Gauge.DCT;', activity)
        self.assertRegex(display, r'preview = showSelector && !gearFeedback.manualTestActive\(\)\s+'
                                  r'\? engine.dctPreview\(now, legacy, previewReceipt\) : DctSelectorPreview.Sample.OFF;')
        self.assertIn('myDashData.update(fresh, dash.temperatures, now, displayedSelector);', display)
        self.assertLess(display.index('myDashData.update('), display.index('myDashEditor.show('))
        self.assertIn('live.previewSelector(preview);', display)
        self.assertIn('track.previewSelector(preview);', display)
        self.assertIn('openingPeaks.add(now - openedAt, values);', display)

    def test_selector_only_data_counts_for_banner_not_graphs(self):
        self.assertIn('displayedSelector = MyDashData.displayedSelector(shownSelector, preview);', display)
        banner = display.split('boolean hasReadings = ')[1].split(';')[0]
        self.assertIn('displayedSelector != ConfirmedDctSelector.Readout.UNAVAILABLE', banner)
        self.assertIn('connection.setVisibility(hasReadings ? View.GONE : View.VISIBLE);', display)
        self.assertNotIn('graphHistory.add(', display)
        self.assertIn('if (sample && g.numeric()) trace[next][i] = x;', (java / 'MyDashData.java').read_text())

    def test_only_visible_dashboard_records_the_paired_selector(self):
        self.assertLess(display.index('myDashView.show('), display.index('token.display('))
        self.assertRegex(display, r'if \(myDashEditor != null\) \{\s+myDashEditor.show\(myDashData\);\s+return;')
        self.assertLess(display.index('myDashEditor.show('), display.index('token.display('))
        self.assertEqual(display.count('freshLegacySelector(now)'), 1)
        self.assertIn('engine.displaySelector(now, legacy, factoryParkConfirmed(now), mainReceipt)', display)
        fold = 'if (hasSelector && hasPreview && selector.label.equals(preview.label)) preview = DctSelectorPreview.Sample.OFF;'
        self.assertLess(display.index(fold), display.index('MyDashData.displayedSelector('))
        self.assertEqual(display.count('token.display('), 1)
        self.assertRegex(display, r'if \(showSelector\) \{\s+AdvancedLog token = gearFeedback.advancedScope\(\);\s+if \(token != null\)')
        self.assertIn('factorySpeedAt == polledHealth.last(Metric.GEAR_SELECTOR)', display)
        self.assertIn('ConfirmedDctSelector.Readout.position(legacy) == selector;', display)
        self.assertIn('token.display(now, selector, preview, paired ? factorySpeedAt : -1, mainReceipt, previewReceipt);', display)
        self.assertNotIn('startAdvanced(', display)
        self.assertIn('clearRecordedSelector();', activity.split('private void render() {')[1].split('if (dashboard) {')[0])

    def test_v9_requires_complete_digits_or_any_whole_dct_tile(self):
        record = display.split('if (showSelector) {', 1)[1].split('token.display(', 1)[0]
        self.assertRegex(record, r'if \(!selectorVisible\(\)\) \{\s+token.hideDisplay\(\);\s+return;')
        visible = activity.split('private boolean selectorVisible() {', 1)[1].split('\n    }', 1)[0]
        for page, name in (('live', 'LiveDashboard'), ('track', 'TrackDashboard')):
            self.assertIn(page + '.selectorVisible()', visible)
            self.assertIn('return selector.valueVisible();', (java / (name + '.java')).read_text())
        readout = (java / 'SelectorReadout.java').read_text()
        self.assertIn('return fullyVisible(value, clip);', readout)
        # Centred Street digits can be internally scrolled. Compare extents, not a zero origin.
        bounds = readout.split('static boolean fullyVisible(', 1)[1].split('\n    }', 1)[0]
        for check in ('view.isAttachedToWindow()', 'view.isShown()', 'view.isLaidOut()',
                      'view.getWidth() > 0', 'view.getHeight() > 0', 'view.getGlobalVisibleRect(clip)',
                      'clip.width() == view.getWidth()', 'clip.height() == view.getHeight()'):
            self.assertIn(check, bounds)
        self.assertNotIn('new Rect', bounds)
        self.assertIn('myDashView.selectorVisible()', visible)
        canvas = (java / 'MyDashView.java').read_text().split('boolean selectorVisible() {', 1)[1].split('\n    }', 1)[0]
        self.assertIn('i < getChildCount()', canvas)
        self.assertIn('if (child.tile.gauge == Gauge.DCT && SelectorReadout.fullyVisible(child, bounds)) return true;', canvas)
        self.assertTrue(canvas.rstrip().endswith('return false;'))

    def test_v9_concealment_is_synchronous_and_never_republishes_on_return(self):
        # A scroll or resize can hide and reveal the value between two presents, even before one poll.
        scroll = (java / 'DashboardSwipe.java').read_text().split('void onScrollChanged(', 1)[1].split('\n    }', 1)[0]
        self.assertIn('scrolled.run();', scroll)
        self.assertNotIn('post(', scroll)
        dashboard = activity.split('dashboardScroll = new DashboardSwipe(', 1)[1].split('case SETTINGS:', 1)[0]
        self.assertIn('this::clearHiddenSelector', dashboard)
        layout = dashboard.split('scroll.addOnLayoutChangeListener((view,', 1)[1].split('if (b - t == oldB - oldT)', 1)[0]
        self.assertIn('clearHiddenSelector();', layout)
        poll = activity.split('private void sampleVolunteerContext(', 1)[1].split('gearFeedback.pollAdvanced(', 1)[0]
        self.assertIn('clearHiddenSelector();', poll)
        clear = activity.split('private void clearHiddenSelector() {', 1)[1].split('\n    }', 1)[0]
        self.assertIn('if (token != null && !selectorVisible()) token.hideDisplay();', clear)
        self.assertNotIn('present();', scroll + layout + poll + clear)

    def test_v9_focus_loss_invalidates_until_a_focused_presentation(self):
        # Focus can leave and return without a pause, sample or presentation in between.
        focus = activity.split('void onWindowFocusChanged(boolean hasFocus) {', 1)[1].split('\n    }', 1)[0]
        self.assertRegex(focus, r'if \(!hasFocus\) \{\s+clearRecordedSelector\(\);')
        self.assertNotIn('present();', focus)
        visible = activity.split('private boolean selectorVisible() {', 1)[1].split('if (live != null)', 1)[0]
        self.assertIn('!hasWindowFocus()', visible)
        self.assertNotIn('!hasWindowFocus()', display)  # Keep feeding the live views underneath.
        poll = activity.split('private void sampleVolunteerContext(', 1)[1].split('\n    }', 1)[0]
        self.assertRegex(poll, r'clearHiddenSelector\(\);\s+gearFeedback.pollAdvanced\(')

    def test_v9_dialog_blocks_even_before_window_focus_changes(self):
        # A same-turn present must not refill the cache, even if the dialog misses the digits.
        show = activity.split('private void showDialog(AlertDialog.Builder builder) {', 1)[1].split('\n    }', 1)[0]
        self.assertRegex(show, r'clearRecordedSelector\(\);\s+dialog = builder\.show\(\);')
        self.assertIn('if (dialog == window) dialog = null;', show)
        self.assertNotIn('present();', show)
        visible = activity.split('private boolean selectorVisible() {', 1)[1].split('if (live != null)', 1)[0]
        self.assertIn('if (!hasWindowFocus() || dialog != null) return false;', visible)

    def test_v9_swipe_rechecks_clipping_before_reversal_or_cancel(self):
        # Horizontal drift doesn't fire onScrollChanged. Check the translated bounds on each move,
        # not just on release, and let a short drag or a second whole DCT tile keep the sample.
        swipe = (java / 'DashboardSwipe.java').read_text()
        touch = swipe.split('boolean dispatchTouchEvent(', 1)[1].split('\n    }', 1)[0]
        before, move = touch.split('float drift = ', 1)
        self.assertNotIn('scrolled.run();', before)
        self.assertRegex(move, r'setTranslationX\(Math\.copySign\(drift, delta\)\);\s+'
                               r'if \(scrolled != null\) scrolled\.run\(\);')
        self.assertIn('}, this::clearHiddenSelector);', activity)

    def test_v9_entry_slide_checks_clipping_before_settling(self):
        swipe = (java / 'DashboardSwipe.java').read_text()
        entry = swipe.split('void slideIn(int direction) {', 1)[1].split('\n    }', 1)[0]
        self.assertRegex(entry, r'setTranslationX\(direction \* slide\);\s+'
                                r'if \(scrolled != null\) scrolled\.run\(\);\s+settle\(')
        settle = swipe.split('private void settle(long ms) {', 1)[1].split('\n    }', 1)[0]
        self.assertNotIn('scrolled.run();', settle)  # Zero offset can't increase clipping.

    def test_full_screen_attachment_clears_the_previous_selector(self):
        attach = activity.split('private void updateTribute(', 1)[1].split('private void showTributeSettings(', 1)[0]
        self.assertRegex(attach, r'if \(tributeLayer\.getParent\(\) == null\) \{\s+'
                                 r'clearRecordedSelector\(\);\s+addContentView\(tributeLayer,')
        clear = activity.split('private void clearRecordedSelector() {', 1)[1].split('\n    }', 1)[0]
        self.assertIn('if (token != null) token.hideDisplay();', clear)

    def test_cover_blocks_only_evidence_until_a_visible_present(self):
        # A preloaded but unattached layer must not suppress a visible selector.
        after_draw = display.split('myDashView.show(myDashData);', 1)[1].split('if (showSelector) {', 1)[0]
        self.assertIn('if (tributeLayer != null && tributeLayer.getParent() != null) return;', after_draw)
        dismiss = activity.split('private void clearTribute() {', 1)[1].split('\n    }', 1)[0]
        self.assertNotIn('present();', dismiss)
        self.assertEqual(activity.count('token.display('), 1)

    def test_no_run_disk_access_in_presentation(self):
        self.assertNotIn('RunHistory.list', display)
        loader = activity.split('private void refreshMyDashRuns() {', 1)[-1].split('\n    }', 1)[0]
        self.assertIn('files.execute(', loader)
        self.assertLess(loader.index('files.execute('), loader.index('RunHistory.list('))
        self.assertIn('ui.post(', loader)
        for name in ('MyDashView', 'MyDashEditor', 'MyDashData'):
            source = (java / (name + '.java')).read_text()
            for token in ('RunHistory.list(', 'FactoryTelemetryFeed', 'FactoryNModeFeed', 'android.os.Handler', 'java.io.File'):
                self.assertNotIn(token, source, name)

    def test_v9_fractional_translation_checks_real_edges_before_rounding(self):
        # Exercise the production predicates on the host. Only the View coordinates and
        # Android's two horizontal getChildVisibleRect rounding policies are stand-ins.
        import os
        import subprocess
        import tempfile

        source = (java / 'SelectorReadout.java').read_text()
        gate = source[source.index('    static boolean fullyVisible('):source.index('    void preview(')]
        canvas = (java / 'MyDashView.java').read_text()
        start = canvas.index('    boolean selectorVisible() {')
        any_tile = canvas[start:canvas.index('\n    }', start) + len('\n    }')]
        probe = '''
class SelectorReadout {
    static final int VISIBLE = 0;
    static boolean outward;
    static class Rect {
        int w, h;
        int width() { return w; } int height() { return h; }
    }
    static class View {
        final View parent;
        final int x, w;
        int scroll, padding, extra;
        float tx, scale = 1;
        View(View parent, int x, int width) { this.parent = parent; this.x = x; w = width; }
        boolean isAttachedToWindow() { return true; } boolean isShown() { return true; }
        boolean isLaidOut() { return true; } int getWindowVisibility() { return VISIBLE; }
        View getParent() { return parent; }
        int getWidth() { return w; } int getHeight() { return 48; }
        int getLeft() { return x; } int getTop() { return 0; }
        int getScrollX() { return scroll; } int getScrollY() { return 0; }
        int getPaddingLeft() { return padding; } int getPaddingRight() { return padding; }
        int getPaddingTop() { return 0; } int getPaddingBottom() { return 0; }
        float getTranslationX() { return tx; } float getTranslationY() { return 0; }
        float getScaleX() { return scale; } float getScaleY() { return 1; }
        float getRotation() { return 0; } float getRotationX() { return 0; } float getRotationY() { return 0; }
        boolean getGlobalVisibleRect(Rect clip) {
            int l = 0, r = w;
            for (View v = this; v.parent != null; v = v.parent) {
                int offset = v.x - v.parent.scroll;
                float left = Math.max(0, l + v.tx + offset);
                float right = Math.min(v.parent.w, r + v.tx + offset);
                if (right <= left) return false;
                l = outward ? (int) Math.floor(left) : Math.round(left);
                r = outward ? (int) Math.ceil(right) : Math.round(right);
            }
            clip.w = r - l + extra; clip.h = getHeight();
            return true;
        }
    }
    enum Gauge { DCT }
    static class GaugeTile extends View {
        final GaugeTile tile = this;
        final Gauge gauge = Gauge.DCT;
        GaugeTile(View parent, int x) { super(parent, x, 110); }
    }
    final Rect bounds = new Rect();
    GaugeTile edge, middle;
    int getChildCount() { return middle == null ? 2 : 3; }
    View getChildAt(int i) { return i == 1 ? edge : middle; }
''' + gate + any_tile + '''
    void run(int width, int move, int direction) {
        int gap = move / 4;
        View screen = new View(null, 0, width);
        View viewport = new View(screen, 0, width);
        View body = new View(viewport, 0, width);
        body.padding = gap - 5;
        View dash = new View(body, body.padding, width - 2 * body.padding);
        edge = new GaugeTile(dash, direction > 0 ? dash.w - 115 : 5);
        View digits = new View(dash, dash.w / 2, 72);
        digits.scroll = -width;  // Internal single-line Street scroll is not a viewport offset.
        String failures = "";
        edge.extra = 1;
        if (selectorVisible()) failures += " rest+1";
        edge.extra = 0;
        body.tx = direction * 41 * .25f;
        if (!fullyVisible(digits, bounds)) failures += " digits";
        if (!selectorVisible()) failures += " short";
        body.scale = 1.01f;
        if (selectorVisible()) failures += " scaled";
        body.scale = 1;
        body.tx = direction * move * .25f;
        if (selectorVisible()) failures += " over.75";
        middle = new GaugeTile(dash, dash.w / 2);
        if (!selectorVisible()) failures += " second";
        middle = null;
        body.tx = direction * (gap + .25f);
        if (selectorVisible()) failures += " over.25";
        body.tx = direction * Math.nextUp((float) gap);
        if (selectorVisible()) failures += " over.ulp";
        body.tx = direction * gap;
        if (!selectorVisible()) failures += " flush";
        body.tx = direction * (gap - .25f);
        if (!selectorVisible()) failures += " inside";
        viewport.padding = 1;
        if (selectorVisible()) failures += " padded";
        viewport.scroll = direction;
        if (!selectorVisible()) failures += " scrolled";
        viewport.scroll = viewport.padding = 0;
        body.tx = direction * 2.71828f; // Fractional entry/settle, not restricted to quarter pixels.
        if (!selectorVisible()) failures += " settling";
        if (!failures.isEmpty()) System.out.println(width + " / " + direction +
                (outward ? " outward:" : " nearest:") + failures);
    }
    public static void main(String[] args) {
        for (boolean out : new boolean[]{false, true}) {
            outward = out;
            for (int dir : new int[]{1, -1}) {
                new SelectorReadout().run(1920, 155, dir);
                new SelectorReadout().run(540, 83, dir);
            }
        }
    }
}
'''
        build = Path(__file__).resolve().parents[1] / 'build'
        build.mkdir(exist_ok=True)
        launcher = Path(os.environ['JAVA_HOME']) / 'bin/java' if os.environ.get('JAVA_HOME') else 'java'
        with tempfile.TemporaryDirectory(dir=build) as directory:
            path = Path(directory) / 'SelectorReadout.java'
            path.write_text(probe)
            failures = subprocess.check_output([str(launcher), str(path)], text=True)
        if failures:
            self.fail(failures)


if __name__ == '__main__':
    unittest.main()
