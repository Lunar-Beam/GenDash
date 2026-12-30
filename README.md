# GenDash

Dash gauges for the Genesis G70.

GenDash shows live gauges on the factory head unit. It only reads from the car and never sends it commands. It is an unofficial project based on [NDash](https://github.com/MDVibeCode7/NDash) by TheStarLordz (MDVibeCode7) and NDash contributors.

## Status

**Early work. There is no GenDash release to install yet, and it has not been tested on a G70.**

NDash was made for the Hyundai Elantra N. Some gauges use that car's N Mode data, so they may stay blank on a G70 until another source is found.

GenDash needs a Standard Gen5W head unit that already runs NEMESIS 1.17 or newer.

## Build it

See [BUILDING.md](BUILDING.md).

## Guides

These came with NDash 0.4.12, the version GenDash started from. They still use the NDash name, and their test results are for NDash, not GenDash.

- [Compatibility](COMPATIBILITY.md)
- [Recording logs](FIELD-LOG-GUIDE.md)
- [When a gauge stops updating](FEED-RECOVERY.md)
- [First checks on a head unit](TESTER-NOTES.md)
- [Verifying an official NDash download](VERIFY.md)
- [Changelog](CHANGELOG.md)

The files in `downloads/` are old official NDash builds, not GenDash.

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