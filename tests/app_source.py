"""The Activity and its page classes as one text, without the references between them, for tests that read the source."""
from pathlib import Path
import re

JAVA = Path(__file__).resolve().parents[1] / 'gendash/src/main/java/one/gendash'
CLASSES = ('GenDashActivity', 'HeaderBar', 'SettingsPages', 'LookPages', 'MyDashPages', 'RunPages', 'LogPages', 'GraphPages', 'AdvancedLogPage')
PAGE = r'\b(?:(?:settings|look|myDash|run|log|graph)Pages|headerBar|advancedPage)'

text = '\n'.join((JAVA / (name + '.java')).read_text(encoding='utf-8') for name in CLASSES)
text = re.sub(PAGE + '::', 'this::', re.sub(r'\bapp\.(?=\w)', '', text))
APP = re.sub(PAGE + r'\.', '', text).replace('    private ', '    ')
