"""Signed native QA covers the four pages; keep the permanent header contract in source too."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1] / 'gendash/src/main/java/one/gendash'
app = (root / 'GenDashActivity.java').read_text()
header = app.split('private LinearLayout dashboardHeader(', 1)[1].split('return strip;', 1)[0]
assert 'engine.followDriveMode(true)' in app, 'mode tracking not permanent'
assert 'DriveModeLink.BADGE' not in app and 'modeBadgeEnabled' not in app, 'stale saved switch can hide mode'
assert 'modeBadge = badge;' in header and 'updateModeBadge();' in header
assert 'Emblem' not in app, 'no logo in the top bar'
assert re.search(r'dashboardRow\(badge, inlineTabs \? tabs : null, clock,', header), 'mode, page buttons, clock'
assert 'dashboard.buttons.hidden' not in app and 'driveModeClock' not in app, 'an old top bar choice can hide or move something'
assert 'Theme by drive mode' not in app and 'Drive Mode Themes' not in app, 'one theme leaves nothing to switch by mode'
assert '"Customization"' in app and '"Clock & Top Bar"' not in app
assert 'My Dash tab: ' not in app and '"Profiles & Sharing"' not in app
assert 'Show drive mode:' not in app and 'SettingsGear' in header
index = app.split('private void showSettingsIndex(', 1)[1].split('private void showCustomization(', 1)
assert re.findall(r'groupTile\(grid, Icon\.\w+, SettingsGroup\.(\w+)\)', index[0]) == [
    'CUSTOM', 'SHIFT', 'LOGS', 'DIAGNOSTICS', 'GENERAL']
custom = index[1].split('private void showAssignedSettingsNote', 1)[0]
assert custom.count('groupRow(body,') + custom.count('layoutChoice(') == 7
for page in ['SIGNAL_RECORDER', 'ENGINE_CHECK', 'LAYOUT', 'PAGES', 'GARAGE', 'LOOK_SHARE', 'SHIFT_LIGHT']:
    assert app.count(f'move(Page.{page})') == 1, f'{page} must have one place in the menus'
assert 'openSettingsGroup(settingsGroup.parent)' in app
assert 'settingsMenu' not in app, 'sections are chosen on GenDash Settings only'
assert 'new Switch(' in (root / 'SettingsTiles.java').read_text()
assert 'HeaderArtwork.ParkingBrake' in app, 'missing shared mechanical parking-brake lamp'
assert 'Parking brake applied' in (root / 'HeaderArtwork.java').read_text()
assert 'car.parkingBrakeApplied(now)' in app, 'the header must use the live display signal'
assert 'getEPBStatus' not in (root / 'FactoryTelemetryFeed.java').read_text()
assert 'getEPBStatus' not in (root / 'ParkingBrakeLamp.java').read_text()
for path in ['GenDashActivity.java', 'DashboardTheme.java']:
    assert not re.search(r'"[^"\n]*\bPerformance\b', (root / path).read_text()), path
print('PASS: five Settings sections, seven customization choices, permanent mode badge, no logo, one theme.')

# Check visible strings, including labels drawn on Canvas and spoken descriptions.
notices = re.compile(r'\b(?:(?:un)?calibrated|scale (?:un)?verified|not a percentage)\b', re.I)
hits = []
for path in root.rglob('*.java'):
    literals = re.findall(r'"([^"\n]*)"', path.read_text())
    hits.extend((path.name, label) for label in literals if notices.search(label))
for path in (root.parents[2] / 'res').rglob('*.xml'):
    hits.extend((path.name, line) for line in path.read_text().splitlines() if notices.search(line))
assert not hits, 'Unexpected gauge notices: ' + repr(hits)
assert '" *"' not in (root / 'SignalPanel.java').read_text(), 'orphan signal footnote marker'
print('PASS: no scale or calibration captions on dashboard, monitor, diagnostics or comparison surfaces.')

# GenDash is for a Genesis. Only the radio's own class names, which it needs to connect, may name N Mode.
other_car = re.compile(r'N[ -]?Mode|N Custom|N Add Info|\bDCT\b|6MT|[Oo]ctane [LTt]|Hyundai|Elantra|Veloster')
old_logs = {'\\n# N Add Info: '}  # Read from a saved log and replaced.
for path in root.rglob('*.java'):
    for label in re.findall(r'"([^"\n]*)"', path.read_text(encoding='utf-8')):
        assert label in old_logs or 'NModeManager' in label or 'NModeListener' in label or not other_car.search(label), (path.name, label)
print('PASS: no text about another car.')
