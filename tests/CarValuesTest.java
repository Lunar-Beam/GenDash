// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;

import static one.gendash.GenDashSettingsTest.require;

final class CarValuesTest {
    // Read from a G70 at idle: engine, outside air, turbo and stability messages.
    private static final String IDLE = "2008051cec091c1b006d 2208e8b50081000000ab 260800fe1f309e807370 3008f1e37e000000103b";

    public static void main(String[] args) {
        CarValues car = new CarValues();
        require(!car.readings(10).hasReadings() && car.lever(10) == -1 && car.gear(10) == 0, "nothing before the first message");

        byte[] park = bundle(IDLE + " 5e08004080ff6298098c 5f08fff00000ff9c0900");
        car.accept(park, park.length, 100);
        Frame idle = car.readings(100);
        require(idle.get(Metric.BOOST) == 0, "outside air pressure is no boost");
        near(idle.get(Metric.G_LATERAL), -.014, .001, "lateral at rest");
        near(idle.get(Metric.G_LONGITUDINAL), -.008, .001, "longitudinal at rest");
        require(idle.get(Metric.GEARBOX_TEMP) == 58, "gearbox oil in °C");
        require(car.lever(100) == 0 && car.gear(100) == 0, "Park");
        require(!car.readings(1100).hasReadings() && car.lever(1100) == -1, "old messages must not stay on the gauges");

        // 2,026 hPa is 1 bar over outside air. 0.5 g of acceleration, 1 g to the left.
        long turbo = (long) Math.round((1026.65 + 1000) / 1.322) << 20;
        long force = Math.round((9.80665 + 10.23) * 100) | (long) Math.round((4.903 + 10.23) * 100) << 13;
        byte[] pull = bundle("2008051cec091c1b006d 2208e8b50081000000ab 2608" + hex(turbo) + " 3008" + hex(force)
                + " 5e08004580ff6298098c 5f08fff30000ff9c0900");
        // Joined to noise and split in two, as a socket may deliver it.
        byte[] stream = new byte[7 + pull.length];
        stream[0] = stream[3] = (byte) 0xff;
        System.arraycopy(pull, 0, stream, 7, pull.length);
        car.accept(stream, 100, 2000);
        require(car.gear(2000) == 0, "half a bundle is not a reading");
        byte[] rest = java.util.Arrays.copyOfRange(stream, 100, stream.length);
        car.accept(rest, rest.length, 2001);
        Frame boosted = car.readings(2001);
        near(boosted.get(Metric.BOOST), 14.5, .05, "boost");
        near(boosted.get(Metric.G_LATERAL), 1, .001, "left turn");
        near(boosted.get(Metric.G_LONGITUDINAL), .5, .001, "acceleration");
        require(car.lever(2001) == 5 && car.gear(2001) == 3, "third gear in Drive");
        require(ConfirmedSelector.Readout.DRIVE.inGear(3, false).label.equals("D3")
                && ConfirmedSelector.Readout.DRIVE.inGear(0, false).label.equals("D")
                && ConfirmedSelector.Readout.PARK.inGear(3, false).label.equals("P"), "the gear joins D only");

        require(!car.manual(2001), "Drive shifts by itself");

        // Recorded on a drive while shifting with the paddles.
        byte[] paddles = bundle("5e08004c80ff60482105 5f08ff943f00ff4c2170");
        car.accept(paddles, paddles.length, 2002);
        require(car.lever(2002) == 5 && car.manual(2002) && car.gear(2002) == 4, "the paddles keep the lever in Drive");
        require(ConfirmedSelector.Readout.DRIVE.inGear(4, true).label.equals("M4"), "a paddle gear");
        require(!car.manual(3002), "an old message is not a paddle shift");

        byte[] reverse = bundle("5e08004780ff6298098c 5f08fffe0000ff9c0900");
        car.accept(reverse, reverse.length, 2002);
        require(car.lever(2002) == 7 && car.gear(2002) == 0, "Reverse has no forward gear");

        byte[] broken = bundle("5f08fff50000ff9c0900");
        broken[20] ^= 1;
        car.accept(broken, broken.length, 2003);
        require(car.gear(2003) == 0, "a damaged bundle is ignored");
        byte[] faulty = bundle("3008ff" + "f77e0100000000");
        car.accept(faulty, faulty.length, 2004);
        Frame blank = car.readings(2004);
        require(Float.isNaN(blank.get(Metric.G_LATERAL)) && Float.isNaN(blank.get(Metric.G_LONGITUDINAL)), "a sensor fault stays blank");

        byte[] unknown = bundle("5e08004080ffff98098c");
        car.accept(unknown, unknown.length, 2005);
        require(Float.isNaN(car.readings(2005).get(Metric.GEARBOX_TEMP)) && car.lever(2005) == 0, "an unknown gearbox temperature stays blank");

        require(PerformanceTelemetry.selectorCode(0, 0, 5) == 5, "a gas G70 getter is always zero, use the announcement");
        require(PerformanceTelemetry.selectorCode(0, 1, 5) == 0, "a confirmed Park wins over an old announcement");
        require(PerformanceTelemetry.selectorCode(6, Float.NaN, 5) == 6, "a working getter wins");
        require(PerformanceTelemetry.selectorCode(0, 0, 0) == 0, "an announced zero is not a position");
        System.out.println("PASS: car message and announced gear checks");
    }

    private static byte[] bundle(String messages) {
        String data = messages.replace(" ", "");
        byte[] bundle = new byte[264];
        byte[] header = {(byte) 0xff, 0x0b, (byte) 0x8e, 1, (byte) 0x8b, (byte) 0xc7, 1, 0, (byte) 0xc7, (byte) (data.length() / 20), 0};
        System.arraycopy(header, 0, bundle, 0, header.length);
        for (int i = 0; i < data.length() / 2; i++) bundle[header.length + i] = (byte) Integer.parseInt(data.substring(i * 2, i * 2 + 2), 16);
        for (int i = 0; i < 263; i++) bundle[263] ^= bundle[i];
        return bundle;
    }

    private static String hex(long value) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 8; i++) text.append(String.format("%02x", value >> i * 8 & 255));
        return text.toString();
    }

    private static void near(double actual, double expected, double limit, String what) {
        require(Math.abs(actual - expected) <= limit, what + ": " + actual + " not " + expected);
    }
}
