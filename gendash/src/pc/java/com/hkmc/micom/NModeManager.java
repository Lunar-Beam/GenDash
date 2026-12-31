// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

import android.content.Context;
import android.os.SystemClock;
import one.gendash.PcApp;
import one.gendash.SimCar;

/** PC build only. Sends simulated engine readings 20 times a second while a listener is registered. */
public class NModeManager {
    private volatile NModeListener listener;

    public NModeManager(Context context) {}

    public DriveMode getIndividualDriveMode() {
        int mode = PcApp.now().mode;
        return mode < 0 ? null : new DriveMode(mode);
    }

    public void registerNModeListener(NModeListener next) {
        listener = next;
        Thread sender = new Thread(() -> send(next), "Simulated car");
        sender.setDaemon(true);
        sender.start();
    }

    public void unregisterNModeListener(NModeListener old) { if (listener == old) listener = null; }

    private void send(NModeListener target) {
        int mode = -1;
        for (int tick = 0; listener == target; tick++) {
            SimCar car = PcApp.now();
            if (car.signal) {
                if (car.performance) {
                    target.onPowerTorqueTurboBoostReceived(car.powerPacket());
                    target.onGForceDataReceived(car.chassisPacket());
                }
                if (tick % 20 == 0) target.onOilCoolantTemperature(car.temperaturePacket());
                if (car.mode >= 0 && car.mode != mode) target.onIndividualDriveModeChanged(new DriveMode(mode = car.mode));
            }
            SystemClock.sleep(50);
        }
    }
}
