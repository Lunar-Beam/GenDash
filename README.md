# GenDash

[![Downloads](https://img.shields.io/github/downloads/Lunar-Beam/GenDash/total)](https://github.com/Lunar-Beam/GenDash/releases)
[![Latest release](https://img.shields.io/github/v/release/Lunar-Beam/GenDash)](https://github.com/Lunar-Beam/GenDash/releases/latest)

Dash gauges for the Genesis G70.

![Street page](docs/screenshots/street.png)

GenDash shows live gauges on the factory head unit. It only reads from the car and never sends it commands. It is an unofficial project based on [NDash](https://github.com/MDVibeCode7/NDash) by TheStarLordz (MDVibeCode7) and NDash contributors.

## Status

**Early work.** Get it from the [releases page](https://github.com/Lunar-Beam/GenDash/releases).

GenDash runs on a 2022+ G70. Speed, RPM, steering, accelerator, brake and oil and coolant temperature have been read with the engine running. Turbo boost, G-force, the engaged gear and gearbox oil temperature come from the [car's own messages](docs/car-messages.md). Boost, G-force and the gear have been checked on a drive, in gears 1 to 6. Gearbox oil has only been checked against a recording. The drive mode appears after its first change. Power and torque are hidden until their real values are found.

GenDash needs a Standard Gen5W head unit that already runs NEMESIS 1.17 or newer.

## Install

Do this while parked. Your head unit must already have NEMESIS.

1. Download `one.gendash-<version>-nemesis-usb.zip` from the [latest release](https://github.com/Lunar-Beam/GenDash/releases/latest).
2. Extract it to the top folder of a USB drive. You should see `NEMESIS.data` and a `packages` folder. Leave the ZIP inside `packages` as it is.
3. Plug the drive into the car and confirm GenDash in NEMESIS Manager.
4. Open **GenDash** from Android Apps.

To update, save any logs you want to keep to USB, then do the same with the newer version. To remove GenDash, use My Packages in NEMESIS Manager.

**Use at your own risk.** Keep your eyes on the road and let a passenger change settings.

## Screenshots

Screenshots are simulated values using Android SDK

| | |
| --- | --- |
| ![Track page](docs/screenshots/track.png) | ![Drag page](docs/screenshots/drag.png) |
| ![Turbo boost graph](docs/screenshots/graph.png) | ![Settings](docs/screenshots/settings.png) |

## Build it yourself

See [BUILDING.md](BUILDING.md). You can also run GenDash on a PC with a simulated car.

## Report a bug

[Open an issue](https://github.com/Lunar-Beam/GenDash/issues/new?template=bug-report.yml) with your car's year, model and market, the head unit's software version, and the steps that led to the problem. Issues are public, so leave out your VIN and personal drive logs.

## Changes from NDash

GenDash was changed from NDash 0.4.12 starting on 2026-12-29. The [changelog](CHANGELOG.md) lists them from the first change, the new name and app ID `one.gendash`. For the history before that, see [NDash](https://github.com/MDVibeCode7/NDash).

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
