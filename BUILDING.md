# Build GenDash 0.5.10

This is the source for the read-only GenDash app (`one.gendash`). See the [README](README.md#status) for vehicle compatibility and test status. You don't need a signing key or any files from a car to build it.

## Where things are

| Folder | What is in it |
| --- | --- |
| `gendash/src/main/` | The app: Java code, manifest and launcher icons |
| `gendash/src/pc/` | The simulated car for running the app on a PC |
| `gendash/src/compile-stubs/` | Declarations of the head unit's own classes, only for compiling |
| `gendash/images/` | Backgrounds, icons and menu pictures |
| `gendash/fonts/` | Optional `Mobis-Bold.ttf` from your own car, for the PC version. Git ignores it. |
| `gendash/packaging/` | The NEMESIS installer text and icon |
| `settings-app/` | The optional GenDash Settings app |
| `scripts/` | Build, test, run and release |
| `tests/` | Tests that run on a PC |
| `docs/` | Screenshots and the car's message format |

## Run it on a PC

```sh
python scripts/run-pc.py         # build, start the Android emulator and open the app
python scripts/run-pc.py pull    # switch scene: parked, drive, pull, lost or g70
```

## Run the tests and build without a signing key

Use Bash and a full **JDK 17**. Building the APK also needs **Android SDK Platform 19**, **Build Tools 35.0.0**, and `zip`. Install the SDK packages with the Android SDK Manager. Set `JAVA_HOME` if JDK 17 is not on `PATH`, and `ANDROID_HOME` if your SDK is outside the default location. The scripts also accept `ANDROID_SDK_ROOT`, `BUILD_TOOLS_DIR`, and an absolute `ANDROID_JAR` path for a separately installed Platform 19 JAR.

```sh
./scripts/test.sh
./scripts/build.sh
```

The tests run on a PC, without an Android device or a car. Use Linux or macOS: the USB tests make symbolic links and rename files over each other, which Windows does not allow.

The last command builds `build/GenDash-0.5.10-unsigned.apk`; it does not sign or install it. The hand-written OEM declarations in `gendash/src/compile-stubs/` are compile-time only. The real optional interfaces are supplied by the head unit at runtime, not bundled into the APK.

Check the six compiled launcher icons with `python3 tests/test_launcher_icons.py /path/to/build-tools/35.0.0/aapt build/GenDash-0.5.10-unsigned.apk`. The PNGs are included; building the APK does not need image tools. To change the icon, replace `gendash/packaging/icon.png` (256x256) and run `scripts/render-icons.py`, which needs Pillow.

## Make a release

```sh
python scripts/release.py          # raise the last digit
python scripts/release.py 0.6.0    # or choose the version
```

This sets the version in every file, raises the Android build number by one, then builds, signs and packages the app into `release/`. It asks for your key's password and does not store it. Give the current version to build again without changing the numbers. First edit `changelog=` in `gendash/packaging/NEMESIS.data` and add the changes to [CHANGELOG.md](CHANGELOG.md) under `## GenDash · Unreleased`.

## Package an already signed APK

```sh
./scripts/package.sh /path/to/signed/GenDash-0.5.10.apk
python3 tests/test_package_compat.py build/bundles/one.gendash-0.5.10-nemesis-package.zip
python3 tests/test_package_outputs.py /path/to/signed/GenDash-0.5.10.apk
```

The packager checks the app ID, version, launch activity, API 19 signature, and embedded icon. It writes the inner NEMESIS package, USB bundle, APK, and SHA-256 manifest under `build/bundles/`; it does not access a signing key. This packages the app for an already configured NEMESIS head unit and does not install or modify firmware.

### Optional settings app

```sh
./scripts/build-settings-app.sh
./scripts/package-settings-app.sh /path/to/signed/GenDash-Settings-1.0.0.apk
```

GenDash Settings (`one.gendash.settings`) keeps your GenDash settings when the app is reinstalled. Sign both apps with the same key.

## License and reporting

See [GPLv3](LICENSE) and the [copyright notice](NOTICE). For a bug, use the [report form](https://github.com/Lunar-Beam/GenDash/issues/new?template=bug-report.yml). Keep VINs, full logs, personal drive traces, and signing material out of public issues and pull requests.
