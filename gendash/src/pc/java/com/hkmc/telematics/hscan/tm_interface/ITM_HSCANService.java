// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.telematics.hscan.tm_interface;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import one.gendash.PcApp;
import one.gendash.SimCar;

/** PC build only. Simulated stand-in with the getters GenDash reads. */
public interface ITM_HSCANService extends IInterface {
    float getCarSpeed(byte unit);
    int getAccelPdlVal();
    int getCylPrsrVal();
    int navi_getSasAngleVal();
    int getBatSoc();
    int getGearPosition();
    float setCanSignalValue(int type, int value);

    class Stub extends Binder implements ITM_HSCANService {
        public Stub() { attachInterface(this, "com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService"); }
        public static ITM_HSCANService asInterface(IBinder binder) { return (ITM_HSCANService) binder; }
        @Override public IBinder asBinder() { return this; }

        @Override public float getCarSpeed(byte unit) {
            SimCar car = PcApp.now();
            return car.signal ? (float) car.speed : Float.NaN;
        }
        @Override public int getAccelPdlVal() { SimCar car = PcApp.now(); return car.signal ? car.pedal() : -1; }
        @Override public int getCylPrsrVal() { SimCar car = PcApp.now(); return car.signal ? car.brake() : -1; }
        @Override public int navi_getSasAngleVal() {
            SimCar car = PcApp.now();
            return car.signal ? (int) Math.round(car.steering * 10) : Integer.MIN_VALUE;
        }
        @Override public int getBatSoc() { return PcApp.now().signal ? 87 : 0; }
        @Override public int getGearPosition() { SimCar car = PcApp.now(); return !car.signal ? -1 : car.performance ? car.selector() : 0; } // Always zero on a gas G70.
        @Override public float setCanSignalValue(int type, int value) {
            if (type != TM_HSCANAdapter.CAN_SIGNAL_TYPE.CAN_GET_RPM) throw new IllegalStateException("GenDash must only read");
            SimCar car = PcApp.now();
            return car.signal ? (float) car.rpm : 0;
        }
    }
}
