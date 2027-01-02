"""Source contract supplement to native touch, migration and rendering QA."""
import unittest

from app_source import APP as activity, JAVA as java

display = activity.split('void present() {')[1].split('DriveModeLink.Mode lastMode()')[0]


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
        for name in ('canEditMyDash', 'toggleAdvanced', 'canUseSavedFiles'):
            body = activity.split(' ' + name + '(', 1)[1].split('\n    }', 1)[0]
            self.assertNotIn('Park', body)
            self.assertNotIn('Metric.SPEED', body)

    def test_editor_rebuild_keeps_the_draft(self):
        editor = (java / 'MyDashEditor.java').read_text()
        self.assertIn('new MyDashDraft(saved, draft, selected, history)', editor)
        self.assertIn('resume.copyHistory()', editor)
        self.assertIn('myDashDraft = myDashEditor.snapshot();', activity)
        create = activity.split('MyDashEditor createMyDashEditor() {', 1)[1].split('\n    }', 1)[0]
        self.assertLess(create.index('if (!allowed.allowed()) return;'), create.index('myCanvas = next;'))
        self.assertIn('myDashDraft = null;', create)

    def test_one_automatic_selector_before_canvas_and_editor(self):
        self.assertEqual(display.count('engine.selectorPreview('), 1)
        self.assertLess(display.index('engine.selectorPreview('), display.index('myDashData.update('))
        self.assertRegex(display, r'boolean showSelector = live != null \|\| track != null \|\| myDashEditor != null\s+'
                                  r'\|\| \(myDashView != null && myDashSelector\);')
        self.assertIn('myDashSelector |= gauge == MyDashLayout.Gauge.DCT;', activity)
        self.assertRegex(display, r'preview = showSelector\s+'
                                  r'\? engine.selectorPreview\(now, legacy\) : SelectorPreview.Sample.OFF;')
        self.assertIn('myDashData.update(fresh, dash.temperatures, now, displayedSelector);', display)
        self.assertLess(display.index('myDashData.update('), display.index('myDashEditor.show('))
        self.assertIn('live.previewSelector(preview);', display)
        self.assertIn('track.previewSelector(preview);', display)
        self.assertIn('openingPeaks.add(now - openedAt, values);', display)

    def test_selector_only_data_counts_for_banner_not_graphs(self):
        self.assertIn('displayedSelector = MyDashData.displayedSelector(shownSelector, preview);', display)
        banner = display.split('boolean hasReadings = ')[1].split(';')[0]
        self.assertIn('displayedSelector != ConfirmedSelector.Readout.UNAVAILABLE', banner)
        self.assertIn('connection.setVisibility(hasReadings ? View.GONE : View.VISIBLE);', display)
        self.assertNotIn('graphHistory.add(', display)
        self.assertIn('if (sample && g.numeric()) trace[next][i] = x;', (java / 'MyDashData.java').read_text())

    def test_editor_and_dashboard_share_one_selector_reading(self):
        self.assertRegex(display, r'if \(myDashEditor != null\) \{\s+myDashEditor.show\(myDashData\);\s+return;')
        self.assertEqual(display.count('freshLegacySelector(now)'), 1)
        self.assertIn('engine.displaySelector(now, legacy, factoryParkConfirmed(now))', display)
        fold = 'if (hasSelector && hasPreview && selector.label.equals(preview.label)) preview = SelectorPreview.Sample.OFF;'
        self.assertLess(display.index(fold), display.index('MyDashData.displayedSelector('))

    def test_no_run_disk_access_in_presentation(self):
        self.assertNotIn('RunHistory.list', display)
        loader = activity.split('void refreshMyDashRuns() {', 1)[-1].split('\n    }', 1)[0]
        self.assertIn('files.execute(', loader)
        self.assertLess(loader.index('files.execute('), loader.index('RunHistory.list('))
        self.assertIn('ui.post(', loader)
        for name in ('MyDashView', 'MyDashEditor', 'MyDashData'):
            source = (java / (name + '.java')).read_text()
            for token in ('RunHistory.list(', 'FactoryTelemetryFeed', 'FactoryEngineFeed', 'android.os.Handler', 'java.io.File'):
                self.assertNotIn(token, source, name)


if __name__ == '__main__':
    unittest.main()
