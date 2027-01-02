# Car messages on a 2022+ G70

The radio's `hscand` service copies every car message it receives to each program that connects to the local socket `hscan_mux`. GenDash only reads from it.

Keep reading while connected. The service waits for its listeners, so one that stops reading holds up car data for the whole radio.

Messages come in bundles of 264 bytes, about 70 a second:

| Bytes | Meaning |
| --- | --- |
| 0 | `FF` |
| 6–7 | Length, always 256 |
| 8 | `C7` |
| 9–10 | Number of messages, low byte first |
| 11… | The messages: number, size, data |
| 263 | All other bytes combined with XOR |

Each message arrives about 11 times a second. Bits count from the lowest bit of the first data byte.

| Number | Message | Used for |
| --- | --- | --- |
| `20` | EMS11 | RPM: bits 16–31 × 0.25 |
| `22` | EMS14 | Outside air: bits 3–7 × 10.73 + 458.98 mmHg |
| `26` | EMS19 | Boost, absolute: bits 20–31 × 1.322 hPa |
| `30` | ESP12 | Side G: bits 0–10. Forward G: bits 13–23. Both × 0.01 − 10.23 m/s² |
| `5E` | TCU11 | Lever: bits 8–11. 0 P, 5 D, 6 N, 7 R, 12 D while shifting with the paddles. Gearbox oil: bits 32–39 − 40 °C |
| `5F` | TCU12 | Engaged gear: bits 8–11. 14 is reverse |

RPM, brake pressure and every lever position matched the factory readings in a recording made at a standstill. A recorded drive confirmed gears 1 to 6 with the paddles, and the driver confirmed them in D. Side G is positive in a left turn, and forward G is positive when speeding up. EMS11 also has engine torque, but only as a percentage. The message with its scale in N·m does not reach the radio.

The numbers are specific to this car. The layout of each message comes from [opendbc](https://github.com/commaai/opendbc) (`hyundai_2015_ccan.dbc`).

To see which messages change with cornering, run `python scripts/cornering.py GenDash-signals.zip` on an Advanced Logs recording of a drive. A gentle drive can miss a weak or noisy reading.
