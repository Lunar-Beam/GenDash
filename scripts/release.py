#!/usr/bin/env python3
"""Set the version, then build, sign and package GenDash for the car.

  python scripts/release.py          raise the last digit, 0.5.0 to 0.5.1
  python scripts/release.py 0.6.0    use this version

Add --public to leave out factory art. That version goes in release/public.

Give the current version to build it again without changing any numbers.
The key tools ask for your password. This script never sees or stores it.
"""
import importlib
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

pc = importlib.import_module("run-pc")
ROOT, MAIN, SDK, need, run, java_tool = pc.ROOT, pc.MAIN, pc.SDK, pc.need, pc.run, pc.java_tool
WORK = ROOT / "build/car"
RELEASE = ROOT / "release"
CONTENT = RELEASE / "package content"
KEY = Path.home() / "gendash-release.jks"
MANIFEST = MAIN / "AndroidManifest.xml"
VERSIONED = (MANIFEST, MAIN / "java/one/gendash/GearFeedback.java", ROOT / "gendash/packaging/NEMESIS.data",
             CONTENT / "NEMESIS.data", ROOT / "BUILDING.md", ROOT / ".github/ISSUE_TEMPLATE/bug-report.yml")


def current():
    found = re.search(r'versionCode="(\d+)" android:versionName="([\d.]+)"', MANIFEST.read_text(encoding="utf-8"))
    return found[2], int(found[1])


def parts(version):
    return [int(n) for n in version.split(".")]


def set_version(new):
    old, code = current()
    if new == old:
        return old, code
    if parts(new) < parts(old):
        sys.exit(f"{new} is older than the current version, {old}.")
    number = re.compile(rf"(?<![\d.]){re.escape(old)}(?!\d)")
    texts = {path: path.read_bytes().decode("utf-8") for path in VERSIONED}
    for path, text in texts.items():  # Check every file before changing any.
        if not number.search(text):
            sys.exit(f"{path} does not mention {old}. Fix it, then run this again.")
    for path, text in texts.items():
        text = number.sub(new, text).replace(f'versionCode="{code}"', f'versionCode="{code + 1}"')
        path.write_bytes(text.replace(f"(build {code})", f"(build {code + 1})").encode("utf-8"))
    log = ROOT / "CHANGELOG.md"
    log.write_bytes(log.read_bytes().replace("## GenDash · Unreleased".encode(),
                                             f"## GenDash {new} · Android build {code + 1}".encode(), 1))
    return new, code + 1


def sources(name, *folders):
    files = WORK / name
    files.write_text("\n".join(f'"{p.as_posix()}"' for f in folders for p in sorted(f.rglob("*.java"))), encoding="utf-8")
    return f"@{files}"


def build(tools, version, code):
    """The same steps as build.sh, without needing Bash."""
    exe = ".exe" if pc.WINDOWS else ""
    platform = SDK / "platforms/android-19/android.jar"
    if not platform.exists():
        platform = ROOT / "build/android-19.jar"
    need(platform, "Android SDK Platform 19")
    javac, jar, java = java_tool("javac"), java_tool("jar"), java_tool("java")
    settings = subprocess.run([javac, "-J-XshowSettings:properties", "-version"], capture_output=True, text=True).stderr
    modules = need(Path(re.search(r"java\.home = (.+)", settings)[1].strip()) / "lib/modules", "a full JDK")
    shutil.rmtree(WORK, ignore_errors=True)
    for folder in ("gen", "classes", "stubs", "dex", "lambda"):
        (WORK / folder).mkdir(parents=True)

    resources = []
    for name, folder in (("res", MAIN / "res"), ("oem", pc.OEM / "res")):
        if folder.is_dir():
            if name == "oem":  # Only the pictures the app uses, out of their subfolders.
                run(sys.executable, ROOT / "scripts/stage_oem.py", folder, WORK / "oemres")
                folder = WORK / "oemres"
            resources.append(WORK / f"{name}.zip")
            run(tools / f"aapt2{exe}", "compile", "--dir", folder, "-o", resources[-1])
    raw = WORK / "raw.apk"
    run(tools / f"aapt2{exe}", "link", "-I", platform, "--manifest", MANIFEST, "--java", WORK / "gen", "-o", raw, *resources)

    options = ["-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:-options"]
    run(javac, *options, "-bootclasspath", platform, "-classpath", platform, "-d", WORK / "stubs",
        sources("stub-sources", ROOT / "gendash/src/compile-stubs/java"))
    run(jar, "cf", WORK / "stubs.jar", "-C", WORK / "stubs", ".")
    # Platform 19 lacks the classes javac needs for lambdas. See build.sh.
    run(java_tool("jimage"), "extract", "--dir", WORK / "lambda", "--include", "regex:/java.base/java/lang/invoke/.*", modules)
    run(jar, "cf", WORK / "lambda.jar", "-C", WORK / "lambda/java.base", "java/lang/invoke")
    run(javac, *options, "-bootclasspath", os.pathsep.join((str(platform), str(WORK / "lambda.jar"))),
        "-classpath", os.pathsep.join((str(platform), str(WORK / "stubs.jar"))), "-d", WORK / "classes",
        sources("sources", MAIN / "java", WORK / "gen"))
    run(jar, "cf", WORK / "classes.jar", "-C", WORK / "classes", ".")
    run(java, "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--release", "--min-api", "19", "--lib", platform,
        "--classpath", WORK / "stubs.jar", "--output", WORK / "dex", WORK / "classes.jar")
    with zipfile.ZipFile(raw, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(WORK / "dex/classes.dex", "classes.dex")
    apk = ROOT / f"build/GenDash-{version}-unsigned.apk"
    run(tools / f"zipalign{exe}", "-f", "4", raw, apk)

    # Android reads the first version. The app shows the second one.
    if f"name='one.gendash' versionCode='{code}' versionName='{version}'" not in run(tools / f"aapt{exe}", "dump", "badging", apk):
        sys.exit("The APK's Android version is wrong.")
    if version.encode() not in (WORK / "dex/classes.dex").read_bytes():
        sys.exit("The version shown in the app is wrong.")
    return apk


def sign(tools, unsigned):
    signer = [java_tool("java"), "--enable-native-access=ALL-UNNAMED", "-jar", tools / "lib/apksigner.jar"]
    apk = CONTENT / "app/GenDash.apk"
    apk.parent.mkdir(exist_ok=True)
    if not KEY.exists():
        print(f"Creating your signing key: {KEY}", flush=True)
        subprocess.run([java_tool("keytool"), "-genkeypair", "-keystore", KEY, "-alias", "gendash", "-keyalg", "RSA",
                        "-keysize", "2048", "-sigalg", "SHA256withRSA", "-validity", "10000", "-dname", "CN=GenDash"], check=True)
    if subprocess.run([*signer, "sign", "--ks", KEY, "--min-sdk-version", "19", "--out", apk, unsigned]).returncode:
        sys.exit("Not signed. Run this again with the same version number.")
    run(*signer, "verify", "--min-sdk-version", "19", "--max-sdk-version", "19", apk)


def package(version, folder):
    folder.mkdir(exist_ok=True)
    inner = folder / f"one.gendash-{version}-nemesis-package.zip"
    with zipfile.ZipFile(inner, "w", zipfile.ZIP_DEFLATED) as z:
        for name in ("NEMESIS.data", "app/GenDash.apk", "icon.png"):
            z.write(CONTENT / name, name)
    usb = folder / f"one.gendash-{version}-nemesis-usb.zip"
    with zipfile.ZipFile(usb, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("NEMESIS.data", f"[nemesis]\nversion=1.0\ntype=install\npath=packages/{inner.name}\n")
        z.write(inner, f"packages/{inner.name}")
    return inner, usb


def main():
    old = current()[0]
    args = [arg for arg in sys.argv[1:] if arg != "--public"]
    public = len(args) < len(sys.argv) - 1
    new = args[0] if len(args) == 1 else ".".join(map(str, parts(old)[:-1] + [parts(old)[-1] + 1]))
    if len(args) > 1 or not re.fullmatch(r"\d+\.\d+\.\d+", new):
        sys.exit(__doc__)
    if not CONTENT.exists():
        shutil.copytree(ROOT / "gendash/packaging", CONTENT)
    tools = need(pc.newest((SDK / "build-tools").glob("*")), "Android Build Tools")
    version, code = set_version(new)
    print(f"Building GenDash {version}, build {code}", flush=True)
    if public:
        pc.OEM = WORK / "no-oem"
    unsigned = build(tools, version, code)
    print(f"Built {unsigned}", flush=True)
    sign(tools, unsigned)
    print("Done:", *package(version, RELEASE / "public" if public else RELEASE), sep="\n  ")


if __name__ == "__main__":
    main()
