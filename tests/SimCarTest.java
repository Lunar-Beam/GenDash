// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;

/** The simulated car must decode to the readings it meant to send. */
final class SimCarTest {
    public static void main(String[] args) {
        for (SimCar.Scene scene : SimCar.Scene.values()) {
            for (int tick = 0; tick < 2600; tick++) {
                double t = tick * 0.05;
                SimCar car = SimCar.at(scene, t);
                String at = scene + " " + t;
                Frame power = PerformanceTelemetry.enginePower(car.powerPacket());
                near(power.get(Metric.RPM), car.rpm, 0.2, at + " rpm");
                // The app hides pressure below 5.5 kPa.
                near(power.get(Metric.BOOST), car.boost, car.boost < 0.85 ? 0.85 : 0.05, at + " boost");
                Frame heat = PerformanceTelemetry.engineTemperatures(car.temperaturePacket());
                near(heat.get(Metric.OIL_TEMP), car.oil, 0.4, at + " oil");
                near(heat.get(Metric.COOLANT_TEMP), car.coolant, 0.4, at + " coolant");
                GForceSignal chassis = new GForceSignal();
                chassis.accept(car.chassisPacket(), 0);
                near(chassis.readings(0).get(Metric.G_LATERAL), car.lateral, 0.001, at + " lateral");
                near(chassis.readings(0).get(Metric.G_LONGITUDINAL), car.longitudinal, 0.001, at + " longitudinal");
                PerformanceTelemetry.EngineOutput output = new PerformanceTelemetry.EngineOutput();
                output.acceptPower(car.powerPacket(), power.get(Metric.RPM), 1);
                output.acceptFriction(car.chassisPacket(), 1);
                float hp = output.readings(1).get(Metric.POWER);
                require(hp >= 0 && hp < 400, at + " power " + hp);
                CarValues messages = new CarValues();
                messages.accept(car.carMessages(), 264, 5);
                Frame own = messages.readings(5);
                near(own.get(Metric.BOOST), car.boost, car.boost < 0.85 ? 0.85 : 0.05, at + " message boost");
                near(own.get(Metric.G_LATERAL), car.lateral, 0.001, at + " message lateral");
                near(own.get(Metric.G_LONGITUDINAL), car.longitudinal, 0.001, at + " message longitudinal");
                near(own.get(Metric.GEARBOX_TEMP), car.gearbox, 0.5, at + " gearbox oil");
                require(messages.lever(5) == (car.park ? 0 : 5) && messages.manual(5) == car.manual && messages.gear(5) == (car.park ? 0 : car.gear), at + " message gear");
                require(PerformanceTelemetry.isSpeedSample((float) car.speed) && car.rpm < 6500, at + " range");
            }
        }
        require(SimCar.at(SimCar.Scene.PULL, 27).speed > 210, "a pull must pass 130 mph for the 60-130 timer");
        require(SimCar.at(SimCar.Scene.LOST, 5).signal && !SimCar.at(SimCar.Scene.LOST, 20).signal, "signal drops and returns");
        System.out.println("PASS: simulated car packets decode to the intended readings");
    }

    private static void near(double actual, double expected, double limit, String what) {
        require(Math.abs(actual - expected) <= limit, what + ": " + actual + " not " + expected);
    }

    private static void require(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
