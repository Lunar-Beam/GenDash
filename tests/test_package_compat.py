#!/usr/bin/env python3
"""Check GenDash's NEMESIS package contract, not telemetry support."""
import configparser
import re
from pathlib import Path
import struct
import sys
from xml.etree import ElementTree
from zipfile import ZipFile

PACKAGING = Path(__file__).resolve().parents[1] / "gendash/packaging"
FAVICON = "icon.png"
APP = "one.gendash"
ANDROID = "{http://schemas.android.com/apk/res/android}"
MANIFEST = ElementTree.parse(PACKAGING.parent / "src/main/AndroidManifest.xml").getroot()
VERSION = MANIFEST.get(ANDROID + "versionName")


def verify_icon(data):
    assert 33 <= len(data) <= 256 * 1024, "NEMESIS icon must be at most 256 KiB"
    assert data.startswith(b"\x89PNG\r\n\x1a\n\0\0\0\rIHDR"), "NEMESIS icon must be a PNG"
    assert struct.unpack_from(">II", data, 16) == (256, 256), "Use the square 256px Store asset"


def verify(raw):
    descriptor = configparser.ConfigParser(interpolation=None, delimiters=("=",))
    descriptor.read_string(raw.decode("ascii"))
    meta = descriptor["nemesis"]
    assert meta.get("version") == "1.2" and meta.get("favicon") == FAVICON, "Declare the embedded Store icon using NEMESIS descriptor 1.2"
    assert meta["os"] == "any", "Use NEMESIS's literal os=any"
    assert meta["models"] == "any", "Use NEMESIS's literal models=any"
    assert meta["id"] == APP and meta["type"] == "application" and meta["name"] == "GenDash", "Expected regular GenDash installer"
    assert meta["package-version"] == VERSION, "NEMESIS and Android versions differ"
    assert all(s in meta["detailed-desc"] for s in ("Shift Lab", "Garage", "My Dash 2.0", "Share a Look", "Advanced Logs"))
    for key, limit in {"short-desc": 64, "changelog": 64, "detailed-desc": 256}.items():
        assert 0 < len(meta[key].encode("ascii")) <= limit, f"Invalid NEMESIS {key} length"
    assert meta["depends"] == "!one.ndash.striptrial", "Preserve the retired strip conflict check"
    assert set(descriptor.sections()) == {"nemesis", "app.0"}, "The package must remain app-only"
    assert dict(descriptor["app.0"]) == {
        "kind": "apk", "path": "app/GenDash.apk", "package": APP, "component": APP + "/.GenDashActivity",
    }
    assert not {"preinstall", "postinstall", "preuninstall", "postuninstall"}.intersection(meta)



if __name__ == "__main__":
    if len(sys.argv) == 2:
        with ZipFile(sys.argv[1]) as archive:
            verify(archive.read("NEMESIS.data"))
            assert sorted(archive.namelist()) == ["NEMESIS.data", "app/GenDash.apk", FAVICON], "Include only the descriptor, signed APK and listing icon"
            assert archive.testzip() is None, "Corrupt NEMESIS ZIP member"
            icon = archive.read(FAVICON)
            verify_icon(icon)
            assert icon == (PACKAGING / FAVICON).read_bytes(), "ZIP favicon must match the Store artwork"
    else:
        assert len(sys.argv) == 1, "Usage: test_package_compat.py [inner-nemesis-package.zip]"
        assert int(MANIFEST.get(ANDROID + "versionCode")) >= 50, "GenDash builds start at 50"
        shown = (PACKAGING.parent / "src/main/java/one/gendash/GearFeedback.java").read_text(encoding="utf-8")
        assert re.search(r'APP_VERSION = "([\d.]+)"', shown)[1] == VERSION, "The app shows a different version"
        verify((PACKAGING / "NEMESIS.data").read_bytes())
        verify_icon((PACKAGING / FAVICON).read_bytes())
    print("PASS: app-only NEMESIS descriptor 1.2, valid embedded Store icon, unchanged filters and dependency conflict.")