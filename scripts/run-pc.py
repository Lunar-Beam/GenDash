#!/usr/bin/env python3
"""Build GenDash with a simulated car and open it in the Android emulator.

  python scripts/run-pc.py          build, start the emulator, install and open
  python scripts/run-pc.py pull     switch the running app to another scene
"""
import os
import re
import shutil
import subprocess
import sys
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN, WORK = ROOT / "gendash/src/main", ROOT / "build/pc"
SCENES = ("parked", "drive", "pull", "lost", "g70")
AVD, APP = "GenDash", "one.gendash.pc"
WIDTH, HEIGHT, DENSITY = 1920, 720, 240  # Read from a 2022+ G70.
OEM = ROOT / "gendash/oem"  # Optional art and font from your own car. Never committed.
WINDOWS = os.name == "nt"
HOME = Path.home() / ".android"


def newest(paths):
    return max(paths, key=lambda p: [int(n) for n in re.findall(r"\d+", p.name)], default=None)


def need(path, what):
    if not path or not Path(path).exists():
        sys.exit(f"Missing {what}. Install it with Android Studio's SDK Manager.")
    return Path(path)


def find_sdk():
    default = {"nt": Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk"}.get(
        os.name, Path.home() / ("Library/Android/sdk" if sys.platform == "darwin" else "Android/Sdk"))
    return need(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or default, "the Android SDK")


def java_tool(name):
    home = os.environ.get("JAVA_HOME")
    found = shutil.which(name, path=str(Path(home) / "bin")) if home else shutil.which(name)
    return found or sys.exit(f"Missing {name}. Install a JDK, 17 or newer.")


SDK = find_sdk()
ADB = SDK / "platform-tools" / ("adb.exe" if WINDOWS else "adb")


def run(*command):
    result = subprocess.run([str(c) for c in command], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if result.returncode:
        sys.exit(f"{Path(str(command[0])).name} failed:\n{(result.stdout + result.stderr).strip()[-4000:]}")
    return result.stdout


def adb(serial, *command):
    return run(ADB, "-s", serial, *command).strip()


def build():
    tools = need(newest((SDK / "build-tools").glob("*")), "Android Build Tools")
    platform = need(newest((SDK / "platforms").glob("android-*")), "an Android SDK Platform") / "android.jar"
    exe, bat = (".exe", ".bat") if WINDOWS else ("", "")
    shutil.rmtree(WORK, ignore_errors=True)
    for folder in ("gen", "classes", "dex"):
        (WORK / folder).mkdir(parents=True)

    manifest = (MAIN / "AndroidManifest.xml").read_text(encoding="utf-8")
    changed = manifest.replace('<application android:label="GenDash"',
                               '<application android:name="one.gendash.PcApp" android:label="GenDash PC" android:debuggable="true"')
    if changed == manifest:
        sys.exit("run-pc.py no longer recognizes the application line in AndroidManifest.xml.")
    (WORK / "AndroidManifest.xml").write_text(changed, encoding="utf-8")

    apk = WORK / "GenDash-pc.apk"
    run(tools / f"aapt2{exe}", "compile", "--dir", MAIN / "res", "-o", WORK / "res.zip")
    extra = []
    if (OEM / "res").is_dir():
        staged = WORK / "oemres"  # aapt2 skips subfolders; flatten the car art first.
        run(sys.executable, ROOT / "scripts/stage_oem.py", OEM / "res", staged)
        run(tools / f"aapt2{exe}", "compile", "--dir", staged, "-o", WORK / "oem.zip")
        extra.append(WORK / "oem.zip")
    if (OEM / "assets").is_dir():
        extra += ["-A", OEM / "assets"]
    run(tools / f"aapt2{exe}", "link", "-I", platform, "--manifest", WORK / "AndroidManifest.xml",
        "--rename-manifest-package", APP, "--java", WORK / "gen", "-o", WORK / "raw.apk", WORK / "res.zip", *extra)
    sources = [p for folder in (MAIN / "java", ROOT / "gendash/src/pc/java", WORK / "gen") for p in folder.rglob("*.java")]
    (WORK / "sources").write_text("\n".join(f'"{p.as_posix()}"' for p in sources), encoding="utf-8")
    run(java_tool("javac"), "-nowarn", "-encoding", "UTF-8", "-source", "8", "-target", "8",
        "-cp", platform, "-d", WORK / "classes", f"@{WORK / 'sources'}")
    run(java_tool("jar"), "cf", WORK / "classes.jar", "-C", WORK / "classes", ".")
    run(tools / f"d8{bat}", "--debug", "--min-api", "19", "--lib", platform, "--output", WORK / "dex", WORK / "classes.jar")
    with zipfile.ZipFile(WORK / "raw.apk", "a", zipfile.ZIP_DEFLATED) as archive:
        archive.write(WORK / "dex/classes.dex", "classes.dex")
    run(tools / f"zipalign{exe}", "-f", "4", WORK / "raw.apk", apk)

    key = HOME / "debug.keystore"  # Android's standard throwaway key, never a release key.
    if not key.exists():
        key.parent.mkdir(exist_ok=True)
        run(java_tool("keytool"), "-genkeypair", "-keystore", key, "-storepass", "android", "-keypass", "android",
            "-alias", "androiddebugkey", "-keyalg", "RSA", "-validity", "10000", "-dname", "CN=Android Debug,O=Android,C=US")
    run(tools / f"apksigner{bat}", "sign", "--ks", key, "--ks-pass", "pass:android", apk)
    return apk


def running():
    for line in run(ADB, "devices").splitlines():
        serial = line.split("\t")[0]
        if serial.startswith("emulator-") and line.endswith("\tdevice"):
            name = subprocess.run([str(ADB), "-s", serial, "emu", "avd", "name"], capture_output=True, text=True).stdout
            if name.split("\n")[0].strip() == AVD:
                return serial
    return None


def create_avd():
    folder = HOME / "avd" / f"{AVD}.avd"
    if folder.exists():
        return
    image = need(newest(p.parents[2] for p in (SDK / "system-images").glob("*/*/*/system.img")), "an Android system image")
    image = next(image.glob("*/*/system.img")).parent
    tag, abi = image.parent.name, image.name
    folder.mkdir(parents=True)
    settings = {
        "avd.ini.encoding": "UTF-8", "avd.ini.displayname": AVD, "AvdId": AVD, "abi.type": abi,
        "hw.cpu.arch": "arm64" if abi.startswith("arm64") else abi, "hw.cpu.ncore": 4, "hw.ramSize": 2048,
        "image.sysdir.1": f"{image.relative_to(SDK).as_posix()}/", "tag.id": tag, "disk.dataPartition.size": "4G",
        "hw.lcd.width": WIDTH, "hw.lcd.height": HEIGHT, "hw.lcd.density": DENSITY, "hw.initialOrientation": "landscape",
        "skin.name": f"{WIDTH}x{HEIGHT}", "skin.path": "_no_skin", "showDeviceFrame": "no", "skin.dynamic": "yes",
        "hw.gpu.enabled": "yes", "hw.gpu.mode": "auto", "hw.keyboard": "yes", "hw.mainKeys": "no", "hw.accelerometer": "no",
    }
    (folder / "config.ini").write_text("".join(f"{k}={v}\n" for k, v in settings.items()), encoding="utf-8")
    (HOME / "avd" / f"{AVD}.ini").write_text(
        f"avd.ini.encoding=UTF-8\npath={folder}\npath.rel=avd/{AVD}.avd\ntarget={image.parents[1].name}\n", encoding="utf-8")


def start_emulator():
    serial = running()
    if not serial:
        create_avd()
        program = need(SDK / "emulator" / ("emulator.exe" if WINDOWS else "emulator"), "the Android Emulator")
        with open(WORK.parent / "emulator.txt", "w") as log:
            process = subprocess.Popen([str(program), "-avd", AVD, "-no-audio"], stdin=subprocess.DEVNULL, stdout=log, stderr=log,
                                       **({"creationflags": subprocess.CREATE_NEW_PROCESS_GROUP} if WINDOWS else {"start_new_session": True}))
        deadline = time.time() + 300
        while not serial or "1" != subprocess.run([str(ADB), "-s", serial, "shell", "getprop", "sys.boot_completed"],
                                                  capture_output=True, text=True).stdout.strip():
            if time.time() > deadline or process.poll():
                sys.exit("The emulator did not start. See build/emulator.txt.")
            time.sleep(2)
            serial = serial or running()
    return serial


def set_scene(serial, scene):
    adb(serial, "shell", "setprop", "debug.gendash.scene", scene)


def main():
    if len(sys.argv) > 2 or (len(sys.argv) == 2 and sys.argv[1] not in SCENES):
        sys.exit(f"{__doc__}\nScenes: {', '.join(SCENES)}")
    if len(sys.argv) == 2:
        serial = running()
        if not serial or not adb(serial, "shell", f"pidof {APP} || true"):
            sys.exit("GenDash is not running. Run python scripts/run-pc.py first.")
        set_scene(serial, sys.argv[1])
        print(f"Scene: {sys.argv[1]}")
        return

    print("Building...", flush=True)
    apk = build()
    print("Starting the emulator (slow the first time)...", flush=True)
    serial = start_emulator()
    # The app targets Android 4.4. Newer Android blocks that and shows first-run notices unless told otherwise.
    old = [] if int(adb(serial, "shell", "getprop", "ro.build.version.sdk")) < 34 else ["--bypass-low-target-sdk-block"]
    adb(serial, "install", "-r", "-g", *old, apk)
    adb(serial, "shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    adb(serial, "shell", "svc", "power", "stayon", "true")
    adb(serial, "shell", "wm", "density", str(DENSITY))
    set_scene(serial, "drive")
    adb(serial, "shell", "am", "start", "-W", "-S", "-n", f"{APP}/one.gendash.GenDashActivity")
    time.sleep(2)
    if "DeprecatedTargetSdkVersionDialog" in adb(serial, "shell", "dumpsys", "window"):
        adb(serial, "shell", "input", "keyevent", "BACK")
    if not adb(serial, "shell", f"pidof {APP} || true"):
        sys.exit("GenDash crashed:\n" + adb(serial, "logcat", "-d", "-b", "crash")[-4000:])
    print(f"GenDash is running. Switch scene with: python scripts/run-pc.py <{'|'.join(SCENES)}>")


if __name__ == "__main__":
    main()
