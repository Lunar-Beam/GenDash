# GenDash

<img src="gendash/packaging/icon.png" width="96" alt="GenDash icon">

Dash gauges for the Genesis G70.

![Street page](docs/screenshots/street.png)

GenDash shows live gauges on the factory head unit. It only reads from the car and never sends it commands. It is an unofficial project based on [NDash](https://github.com/MDVibeCode7/NDash) by TheStarLordz (MDVibeCode7) and NDash contributors.

## Status

**Early work. There is no GenDash download yet.**

GenDash runs on a 2022+ G70. Speed, RPM, steering, accelerator, brake and oil and coolant temperature have been read with the engine running. Turbo boost, G-force and the engaged gear come from the [car's own messages](docs/car-messages.md). Boost and G-force show live in the car, but the direction of the G-force dot and the gear still need a check on a drive. Drive mode is blank for now. Power and torque are hidden until their real values are found.

NDash was made for the Hyundai Elantra N. Some gauges use that car's N Mode data, so they may stay blank on a G70 until another source is found.

GenDash needs a Standard Gen5W head unit that already runs NEMESIS 1.17 or newer.

## Screenshots

These use a simulated car on a PC, without the Genesis factory pictures or font.

| | |
| --- | --- |
| ![Track page](docs/screenshots/track.png) | ![Drag page](docs/screenshots/drag.png) |
| ![Turbo boost graph](docs/screenshots/graph.png) | ![Settings](docs/screenshots/settings.png) |

## Run it on a PC

This builds GenDash, starts the Android emulator and opens the app with a simulated car. The first run takes about a minute.

```
python scripts/run-pc.py
```

Run it again after changing code. To switch what the simulated car is doing:

```
python scripts/run-pc.py pull
```

| Scene | What happens |
| --- | --- |
| `drive` | A relaxed drive on a loop. This is the default. |
| `pull` | Full throttle from a stop to about 135 mph, then braking |
| `parked` | Idling in P with the parking brake on |
| `lost` | A drive where the readings drop out and come back |
| `g70` | A drive with only the signals a real G70 has sent so far |

You need Python 3, a JDK (17 or newer), and Android Studio with an SDK platform, build tools, the emulator and one system image. The simulated readings are made up, not taken from a G70. That code is in `gendash/src/pc` and never goes in the car build.

The emulator uses the same screen size and density as a 2022+ G70. To see the factory pictures and font too, add them from your own car. See [Factory art](BUILDING.md#factory-art).

## Build it for the car

One command sets the version, then builds, signs and packages the app:

```
python scripts/release.py
```

It needs Android SDK Platform 19 and your own signing key, which it creates the first time. See [BUILDING.md](BUILDING.md).

## Guides

These came with NDash 0.4.12, the version GenDash started from. They still use the NDash name, and their test results are for NDash, not GenDash.

- [Compatibility](COMPATIBILITY.md)
- [Recording logs](FIELD-LOG-GUIDE.md)
- [When a gauge stops updating](FEED-RECOVERY.md)
- [First checks on a head unit](TESTER-NOTES.md)
- [Verifying an official NDash download](VERIFY.md)
- [Changelog](CHANGELOG.md)

## Report a bug

[Open an issue](https://github.com/christian45410/GenDash/issues/new?template=bug-report.yml) with your car's year, model and market, the head unit's software version, and the steps that led to the problem. Issues are public, so leave out your VIN and personal drive logs.

## Changes from NDash

GenDash was changed from NDash 0.4.12 starting on 2026-12-29. The first change is the new name and app ID, `one.gendash`. The rest are in the [changelog](CHANGELOG.md).

## Copyright and forks

Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.

You can copy, modify and redistribute NDash, including commercially, under [GPL-3.0-only](LICENSE). See the [project notice](NOTICE) for the original credits and scope. If you distribute a copy:

- Preserve the required copyright, licence and no-warranty notices. Include the GPLv3 licence.
- For a modified version, clearly state that you changed it, give a relevant date and keep the covered work as a whole under GPLv3.
- For an APK or NEMESIS ZIP, provide the matching **Corresponding Source** under section 6. For a download, one option is to offer the complete source and build scripts alongside it at no extra charge. A link to unmodified upstream code doesn't cover your changes.

**Please label independent builds as unofficial.** Use a distinct name and icon so people can tell who published a build. A simple credit works: “Based on NDash by TheStarLordz (MDVibeCode7) and NDash contributors. This is an unofficial fork.” These branding requests are not extra licence conditions. The [licence](LICENSE), especially sections 4–6, governs redistribution.

## Credits

NDash by **TheStarLordz** ([MDVibeCode7](https://github.com/MDVibeCode7)). The optional palettes are inspired by [N Performance Dash](https://github.com/L3V3L-Z3R0/N-Performance-Dash); NDash draws its own instruments. Independent community software, not affiliated with Hyundai or Mobis.

NDash is free and open source. If you’d like to support testing and updates, you can [buy me a coffee](https://buymeacoffee.com/mdvibecode7).

[NEMESIS Store handoff](docs/store-submission.md)