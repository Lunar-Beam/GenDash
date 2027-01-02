# Changelog

## GenDash 0.5.10 · Android build 60

- New reading: **Gearbox oil temperature**. It works as a Street tile, a My Dash gauge and a graph, and is saved in drive logs. Older drive logs still open.
- Street shows gearbox oil between coolant and peak RPM. Steering angle moved down, to the right of G-force. A layout you changed yourself stays.
- The signal recorder is now **Advanced Logs**, and replaces the old page with that name. It records the car's messages and the radio's readings to one ZIP file for USB.
- A gear report saved by the old Advanced Logs page can no longer be opened. Save it to USB before you update.
- The app no longer has a **Volunteer drive capture** label.
- For developers: the main screen's code is split into one file per group of pages, and the installer text is in one place.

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
