# Changelog

## GenDash 0.5.9 · Android build 59

- Graphs show the last minute by default instead of the last 20 seconds. A length you chose yourself stays.
- **Custom Look** colors each part on its own. An accent or panel color no longer removes the factory background, and a background color no longer recolors the panels.
- The custom icons, backgrounds and menu pictures are now part of the source and every build. **General**, **Engine & Shift** and **Units & Graphs** have new pictures.
- The G-force tile no longer says **1 g ring**. Tapping the tile still opens the graphs.

## GenDash 0.5.8 · Android build 58

- The app for the car has all its factory pictures again, and leaves out the ones it does not use.
- **Logs** has a new icon.

## GenDash 0.5.7 · Android build 57

- Removed what belonged to the Hyundai Elantra N: N Mode names, N drive modes, the **Octane Learning** page and tile, and the 6-speed manual test.
- Drive modes use the G70's names: **Comfort**, **Eco**, **Sport**, **Sport+** and **Custom**.
- **Signal check** lists only what the G70 sends. The RPM, boost and G-force rows that said N Mode are gone. The working ones are under **Factory poll**.
- Everything about logs is under **Logs**, including **Advanced Logs**.
- The Garage menu is gone. **Garage profiles** and **Share a Look** are under **Customization**.
- **RPM & Shift** is now **Engine & Shift**, because it also has the warm-up page.
- The settings pages no longer repeat the menu on the left. **Back** returns to **GenDash Settings**.
- **Dashboard Pages** has arrows to move a page, **Default** for the page that opens first, and **Hide** at the far right.
- The default redline is 6,200 rpm.
- The Easter egg is gone. It could never appear on a G70.

## GenDash 0.5.6 · Android build 56

- The gear now shows while you shift with the paddles, such as **M3**. It showed a dash before.
- The last drive mode stays on screen, also after you restart GenDash.
- The top bar shows the last drive mode on the left, the clock in the middle and the page buttons halfway between them. The logo is gone, and so is **Clock & Top Bar** in the settings.
- Nothing needs Park anymore. A passenger can start the signal recorder, edit My Dash, share a look or export files while the car is moving.
- Each setting has one place in the menus. **Signal recorder** is under Logs, **Octane Learning monitor** under Diagnostics and **Steering graphic** under My Dash. Passenger view is gone, because its parts are in Logs and Diagnostics.
- GenDash moved to github.com/Lunar-Beam/GenDash.

## GenDash 0.5.5 · Android build 55

- Power and torque are hidden for now. The G70 sends torque only as a percentage, so they had no real values to show. They are gone from Street, My Dash, Live peaks, units and Signal check.
- Saved Street layouts keep the place of both tiles for when they return. A saved My Dash page loses them.
- The other tiles in the bottom row of Street take the space of an empty one.
- The My Dash presets show G-force, steering or oil and coolant difference instead.

## GenDash 0.5.4 · Android build 54

- Turbo boost now works on the G70. It comes from the car's own messages, found in a recording from a 2022+ G70.
- G-force is the car's own measurement. The estimate from speed and steering is gone.
- The gear shows which one is engaged in D, such as **D3**.
- GenDash listens for these messages only while it is on screen, and never sends anything.
- Boost under load and the direction of the G-force dot still need a check on a drive. Power and torque are still blank on the G70.

## GenDash 0.5.3 · Android build 53

- **Signal recorder** also saves the car's own messages, as the radio receives them. They should hold the real G-force, torque, boost and gear. It only listens, disconnects when the recording stops, and never sends anything. It still needs a check in the car.
- The recorder screen shows how much has arrived. No KB means the radio did not share its messages.
- A recording can now last 20 minutes, and **Save to USB** writes one ZIP file.

## GenDash 0.5.2 · Android build 52

- Live graphs now move while you watch them. Touching or zooming the graph holds it still, and **Live** starts it again.
- The gear shows D, R and N on the G70, not only P. The factory gear call always returns zero on gas cars, so GenDash now listens for the position the radio announces. Nothing is sent to the car.
- G-force works on cars that send no G-force data. It is estimated from speed and steering, and labeled as an estimate.
- **Signal recorder** keeps the result of **Save to USB** on screen, including the folder the file went to.
- Renamed the DCT gauge to **Gear**.
- Turbo boost, power and torque are still blank on the G70.

## GenDash 0.5.1 · Android build 51

- RPM now works from the G70's own engine reading when the car sends no N Mode data. This also covers the shift light, peaks, graphs and logs. It was found in the G70's software and still needs a check in the car.
- **Signal recorder** under **Settings → Diagnostics** saves raw factory readings to a CSV file, with buttons to mark what you were doing. It only calls readings that were traced in the G70's software and send nothing to the car.
- `python scripts/run-pc.py g70` simulates only the signals a real G70 has sent so far.

## GenDash 0.5.0 · Android build 50

- Renamed the app from NDash to GenDash, with its own app ID, `one.gendash`. It installs beside NDash and does not share its data or settings.
- `.ndashlook` and `.ndashdash` files keep their names, so presets still work between the two apps.
- One theme, **Dark**. It follows the 2022+ G70: the same colors, text sizes and page layout as the factory menus, and chrome dials with copper needles. The NDash themes are gone.
- Custom Look still lets you choose your own colors. Saved setups and shared looks that used an NDash theme open as Dark and keep their own colors and layout.
- Removed Drive Mode Themes, since there is only one theme left. The drive mode badge stays.
- The winged emblem replaces the N logo in the app, and the launcher has a new icon.
- Settings now look like the factory menus: status bar, title bar, sections on the left, a list in the middle and a picture on the right. The clock and date sit in the middle of the bar. Turn that off under **Clock & Top Bar**.
- Graph pages fit on one screen. The readings sit beside the graph, so nothing needs scrolling. This covers single graphs, run comparisons, the boost check, warm-up and the peaks page. Graph scales no longer show negative speeds or repeat the same number.
- Removed instruction and explainer text from the screens. **My Dash** settings now has an **Edit My Dash** row, so you no longer need to know about holding the page for 3 seconds. Holding still works.
- **General** no longer shows the radio backup. **About & credits** links to GenDash on GitHub as well as to the NDash author.
- The dashboard page buttons (Street, Track, Drag) are on by default and sit between the date and the settings button. Hide them under **Clock & Top Bar**.
- New defaults: imperial units (mph and °F) and a 6,000 RPM redline. Units and redlines you already saved stay as they are.
- Clearer US English throughout. On a graph page, the note about an earlier peak now sits under the peak instead of the low.
- Removed the manual gearbox features: 6MT gear, 6MT editing and the 6MT log option. The gear selector and automatic targets are unchanged.

Everything below is the original NDash changelog.

## 0.4.12 · Android build 49

- **Settings → RPM & Shift → 6MT gear (beta)** no longer needs a firmware match to opt in. Enable it only while safely parked on a clutch-pedal car with a fresh stopped speed reading.
- Street and Track keep the existing tentative **6MT beta** on the known N Mode layouts. On other firmware, a stock Elantra N 6MT on 245/35R19 tires can show a separately labeled **6MT estimate** such as `3?`. It requires fresh speed and RPM that agree with a forward gear. `—` is unavailable, not neutral. This is not a gear sensor or confirmation that the clutch is engaged.
- The beta is off by default. It adds no vehicle reads or writes, does not start or populate logs, and does not change ordinary selector, DCT or parked-action checks.

## 0.4.11 · Android build 48

Upgrading from the previous public version, 0.4.6? This update also includes My Dash 2.0, Advanced Logs, DCT paddle targets and the opt-in 6MT gear trial described in the field builds below.

- **12V charge:** When the usual factory reading is missing, NDash checks two alternatives in the body control module. See the selected source under **Settings → Diagnostics → Signal check → Selector & 12V details**. This is estimated state of charge, not voltage. Access depends on the radio. Missing and expired readings show a dash.

- **Drive mode:** The last recognized mode can now survive a brief exit and a second app switch while NDash reconnects. If the first factory read misses, NDash can check once more with fresh RPM. A new recognized factory mode takes priority over the remembered one. If Android refuses to close NDash, the app tries to go into the background instead of crashing and losing the mode.
- A red parking-brake symbol beside the clock now shows when the mechanical handbrake is set. It works on all four dashboards on compatible DCT and 6MT cars, independently of 6MT editing.
- Added **60–130 mph** to Drag. You can arm all five targets while moving on a closed course. The rolling timer waits for the next upward crossing of 60 mph and saves completed runs separately. Standing starts wait for a stop and the next launch.
- My Dash editing now requires exactly zero speed and **P** on DCT, or exactly zero speed and the **handbrake set** with 6MT editing enabled. Completed edits and Undo still survive a brief signal interruption in the app.

## 0.4.10 · Android build 44 · Private field test

- Added an opt-in 6MT gear trial to Street and Track on selected Elantra N builds. N Mode numbers carry a question mark. No RPM, logging or DCT change is required.
- Removed calibration captions from dashboards, My Dash accessibility descriptions, the Octane monitor, Signal check and the boost graph comparison. Gauge values, units and freshness checks are unchanged.
- Advanced Logs uses a shorter explanation for raw values. Reviewing an older report changes only the displayed note, not the saved or exported file.

## 0.4.9 · Android build 43 · Private field test

- **My Dash** keeps completed edits and Undo history in memory if Park or stopped speed drops out. Tap **Resume** once NDash confirms both again. Your saved layout stays unchanged until you tap **Save My Dash**.
- Street, Track and the My Dash DCT tile can show **D1–D8** during a paddle override in Drive. When the factory reports ordinary Drive again, the display returns to **D** automatically. Manual mode still shows **M1–M8**. Numbers are factory targets, not measured engagement.
- NDash must see a fresh **D** before the override. The number requires matching targets in a continuous stream of compatible packets and expires after 500 ms without a fresh reading.
- Opt-in **Advanced Logs** can record a visible target such as **D3** in the existing display columns. Data sources, raw diagnostic limits, permissions, 6MT and Park checks are unchanged.

## 0.4.8 · Android build 42 · Private USB field test

- **My Dash 2.0** has a finer 12 × 8 grid for up to 16 gauges. Start with Daily, Track or Pit Wall. Hold for three seconds while parked, then drag, resize or tap a gauge to customize it. Undo changes before saving. Legacy layouts still load in their original positions.
- Mix live values, session highs, live + peak and low/high ranges. Customize the face, digit size, accent and label independently. Automatic faces adapt as you resize. My Dash peaks can be cleared separately. They do not replace drive logs or saved timed runs.
- Add the qualified DCT selector or target, combined G, oil minus coolant, and recent or best archived runs. These are existing signals, calculations and saved results, not additional ECU sensors. A dash means unavailable, not zero.
- **Advanced Logs** compares stopped and moving coverage with listener and callback activity, including changes in 41-byte gear messages. This helps compare missing RPM and boost against a working car without assuming a declaration or changing byte is a reading. Private, opt-in, no new vehicle requests. No N-Line gauge fix is claimed.
- Previous reports remain readable in their original formats. New reports export as `NDash-advanced-v9-*.txt`. Before updating, export the drives, reports, runs and looks you want to keep. NEMESIS Manager can remove app data during updates.

## 0.4.7 · Android build 41 · USB field test

- **Advanced Logs V8** adds Deep signal discovery to the existing consented report. Check which factory signal names and listener signatures the radio exposes without calling unfamiliar methods or reading constant values.
- Review **RPM and estimated boost separately**. See whether the regular app received its power feed, which readings it accepted, their local rate, changes and age at stop. Changing packet positions are recorded by source and length, never as whole payloads.
- Keep earlier private reports readable and exportable in their original format. A new report exports as `NDash-advanced-v8-*.txt`.
- No change to live gauges, polling, selector qualification or vehicle permissions. This build investigates missing N-Line readings; it does not add an unverified RPM or boost fallback.

## 0.4.6 · Android build 40

Includes the 0.4.2–0.4.5 work below for users coming from 0.4.1.

- Speed, steering, pedal and brake inputs can refresh sooner on the active dashboard. After four responsive rounds with valid speed, NDash waits 64 ms instead of 125 ms before asking for the next round. It backs off when the radio is busy, speed is unavailable or the dashboard loses focus. One read at a time, no catch-up bursts.
- RPM, boost, gear, chassis and temperatures still depend on factory callbacks. No invented intermediate readings, extra temperature retries or change to recording intervals, Park checks or freshness limits.
- Advanced Logs V7 review shows the mean gap between accepted HSCAN rounds and their mean local delivery age when available. Exports also separate zero from out-of-range charge results and distinguish listener retries already used at the session snapshot from retries during recording. Earlier V7 reports remain readable.

## 0.4.5 · Android build 39

- My Dash adds 12 gauge styles and a scrolling visual picker. Compact tiles get LED digits, Rally chevrons, HUD ruler, Dot matrix, Rising wedge and Twin stacks. Larger tiles get Halo ring, Club needle, Turbine dial, Vertical column, Hex frame and Side pod.
- Existing layouts keep their styles. Unavailable sizes show what they need, without resizing or moving other gauges. Styles saved in a new preset require a version that supports them.
- Advanced Logs V7 expands the single opt-in capture. It checks public signal names on eight known factory interfaces without calling the discovered methods or assuming Elantra N, N Mode or DCT.
- Separated possible fuel rail pressure names from targets, warning flags, generic fuel pressure and ambiguous aliases. Engine, mixture, exhaust, drivetrain, chassis, body, electrical, hybrid and EV searches are included. No new gauge is inferred from a name.
- Added HSCAN delivery counts, timing and per-channel results to complement the sampled history. No extra vehicle queries, permissions or uploads.
- Review shows visible interfaces, named leads, omissions and delivered rounds. Older reports keep their original format. Saved drives and runs remain optional additions to one USB file. The parking checks still apply. See 0.4.4 below for the change to temperature display after Home.

## 0.4.4 · Android build 37 · local candidate

- After Home, Street, Track and My Dash can show recent oil and coolant as **LAST** while reconnecting. Each clears or refreshes independently. The 30-second limit still runs from the original reading.
- Reject misplaced telemetry rows in V6 reports, even after a blank line or a comment. Existing V1–V5 reports keep their original rules.
- **Advanced Logs V6** replaces the separate Gear & volunteer, 6MT and Octane recorders with one consented capture. Gear evidence is automatic. Includes platform firmware/OS identifiers, qualified gear details, existing drive readings, estimated output, selector and feed diagnostics, and optional baseline notes. Unsupported layouts remain length/timing only; ECU learning and faults are not read.
- One reviewed USB text file can include selected saved drives and runs. No automatic history, uploads or changes to existing archives, report bytes, dashboard decoding or installer filters.

## 0.4.3 · Android build 36 · local candidate

- Advanced Logger V5 adds per-signal receipt counts and freshness, packet shapes, factory getter outcomes and an independent health timeline. Start and stop controls, foreground-only capture and manual USB export are unchanged.
- A selector diagnosis distinguishes stale, unknown, unsupported and conflicting readings. On the known Canadian packet layout, code 12 can earn a **report-only** D1–D8 candidate after an observed transition from D. The dashboard still shows only its existing validated labels; a target is not a measured gear.
- Temperature reports distinguish unchanged readings, independent oil/coolant changes and silence while RPM and gear data still arrive. Reconnect attempts and later valid returns remain separate.
- Exact declaration checks cover engine runtime, range, fuel/economy, oil status, auxiliary battery and per-wheel tire status leads. No new vehicle reads, sensor units, fault scan or ECU-learning claims. Older private reports keep their original bytes.

## 0.4.2 · Android build 35 · local candidate

- Foreground auto-recovery after missing or interrupted factory temperature callbacks, capped retries and session-safe listener replacement.
- Signal check reports retries. Advanced reports include consent-scoped registration and return events. Independent temperature expiry is unchanged.
- Keeps the Advanced V3 format. Advanced V4 is a separate Lab test. The optional Settings companion has not changed.

## 0.4.1

- The redesigned top bar pairs the N mark, drive mode and local clock. Page buttons are hidden by default.
- Swipe between dashboards, reorder or hide pages and choose a start page. Build a custom My Dash with movable, resizable gauges. Page buttons remain available in Clock & Top Bar.
- Save setups in Garage, assign them to pages, and share a look or just the gauge layout. Shift Lab adds configurable cues and a parked preview. Drive mode can select a theme without changing vehicle settings.
- Settings now has six sections. Passenger view brings drive logs, recent events from an active volunteer capture and quick display choices together. Cold oil reminder is optional and off by default.
- Street and Track recognize compatible DCT messages without requiring a shift sequence. Missing and conflicting inputs stay unavailable. M numbers are targets, not measured gear engagement.
- Advanced Logger V3 records timed engine, gear, temperature, mode and signal observations with consent. New compatibility statistics distinguish missing boost data from a zero estimate and record changes in gear messages without assuming a transmission mapping. Local review and manual USB export only.
- Optional NDash Settings 1.0.0 stores selected preferences on this radio across reinstalls. It is a separate install; it does not back up drive logs or reports and cannot rescue settings from 0.4.0.

## 0.4.0

- **Custom Look** adds a saved palette with editable RGB background, accent, and panel colors, a live sample preview, contrast adjustment, and reset. The seven built-in presets remain available.
- **RPM redline** sets the visible red band on Street and Track from 5,000 to 7,800 RPM in 100 RPM steps (default 6,700). Custom Look keeps the boundary visible when the accent and high-RPM fill match. It does not change the ECU limiter, the RPM scale, or the separate on-screen shift cue.
- Matching Android launcher and NEMESIS Package Store icons. The package uses descriptor 1.2; no changes to vehicle data or app permissions.
- **N Inspired** adds the dark Slate Blue preview design with a split blue tach rim, red high-RPM band and red supported selector positions. The previous cyan theme is now **N Circuit**, with its saved theme ID and instruments unchanged. N Carbon remains the default among seven themes.
- **6MT volunteer recorder** adds an elapsed dashboard timer, speed/RPM with independent sample ages, and a pre-export summary of callbacks and raw B4 coverage. V2 reports identify the Android build. The raw byte is still collected only on two exact U.S. revisions with the expected packet shape. No manual gear numbers are shown. Existing reports remain readable.
- **Octane Learning log** brings the opt-in lab recorder into the regular app. It requires fresh stopped speed and independent factory Park before consent and at confirmation. It saves only post-consent baseline evidence and optional tester notes for private review and USB export. It does not read or estimate ECU learning state, and the optional tile still shows **Unavailable / Source unverified**.
- **Automatic DCT detection** checks compatible factory data outside the Canadian reference profile without a toggle. It shows **DCT selector** ranges and **DCT target** M numbers after matching Park and M-mode data, and keeps the Canadian reference readout unchanged. The new display does not add data to logs or other gauges.

- **Settings → Live graph window** adds presets from 20 seconds (default) to 30 minutes. Gauge graphs and Live peaks use that choice. Pinch or use the on-screen controls to zoom, pan, and reset. Scrubbing selects an actual sample and shows its timestamp to the millisecond, including a cursor over a missing reading. Dashboard sparklines and the two-hour saved Drive Log limit are unchanged.
- **Export CSV to USB** writes saved drives and runs directly, without the Android file picker. If the USB root is protected, NDash can use its own Android-provided folder on the same USB drive. It does not save a failed export to internal storage or change the original.
- The header displays the head unit's local time in its 12/24-hour format without hiding the disconnected-data status.
- **Octane Learning (preview)** is an optional Street tile. It displays **Unavailable / Source unverified**, not a fuel grade or a learned state. It never writes to the ECU or infers learning from boost.
- **Gear & volunteer report** distinguishes received factory data, no fresh data, and a closed interface. Existing firmware-specific DCT qualification remains; no new numbered gear mappings or factory drive-mode badge.

## 0.3.7 — prerelease

- Street and Track show M1–M8 automatically in DCT M mode on the qualified reference Canadian firmware. The two fresh target fields must agree. The factory cluster matched the eight displayed targets in 0.3.5; a target is not measured engagement. Normal D stays D, and 6MT gear numbers are not yet supported.
- A change in drive-program availability no longer erases independent Park corroboration within the current receive session. Fresh Park and valid M data that disagree show `—`; a cached selector zero cannot suppress a fresh M target once independent Park expires. The exact 0.3.7 drive-program behavior still needs an on-car check.
- An optional **Expanded** volunteer report can sample raw mode, callback ages, qualification, and readout on supported firmware. A raw mode code is recorded only in the active capture that authorized the read, never carried forward from a discarded capture.
- Saved drives and runs export directly to USB in the existing CSV format. Volunteer reports use USB only and keep a private copy once the report has been saved locally. Export does not require the Android file picker and does not replace the original.
- Verified a signed 0.3.6 → 0.3.7 APK upgrade, automatic display under synthetic changes, and USB exports on the emulator. NEMESIS Manager can remove app data during its update path; export any logs you want to keep.

## 0.3.2 — prerelease

- Added opt-in volunteer drive reports with up to 20 minutes of foreground capture, review, and direct USB export where the head unit permits it. Reports are separate from normal drive logs and are never uploaded automatically.
- Added automatic P/R/N/D on the reference Canadian firmware when factory evidence qualifies the transmission. Numbered gears remain unverified.
- Set both NEMESIS installer filters to `any`. App ID, signer, dependencies, and runtime firmware checks stay unchanged. An installer match is not a vehicle test.
- Verified the signed upgrade from 0.3.0 and the report workflow off-car. Automatic detection and physical USB export still need head-unit testing.

## 0.3.0

- Added standing-start 1/8- and 1/4-mile estimates to Drag. Distance runs include a 60 ft split, estimated finish speed, and an eighth-mile split for the quarter mile. A finish followed by a stop still counts when the speed samples bracket the line. Completed results are saved to Run history.
- Removed the top-right 0–60 shortcut. Open Drag for all timing targets. An existing Street tile set to Acceleration timer opens Drag.
- Made short, deliberate horizontal flicks change pages and shortened the slide animation. Vertical scrolling and graph scrubbing are unchanged.
- Removed the factory ambient strip experiment from the app and installer. The configurable on-screen shift cue remains. If you installed the retired helper, remove it before installing this package.
- Kept the `one.ndash` app ID and signing identity for updates. Back up runs and logs before updating through NEMESIS Manager, which may remove the old APK during the update.

The new distance figures are factory-speed estimates for closed-course use, not calibrated GPS or track times.