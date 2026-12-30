// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import one.gendash.PcApp;

/** PC build only. Simulated Park and handbrake. */
public interface ISystemService extends IInterface {
    int getGearPStatus();
    int getParkingBrakeStatus();

    class Stub extends Binder implements ISystemService {
        public Stub() { attachInterface(this, "com.hkmc.micom.ISystemService"); }
        public static ISystemService asInterface(IBinder binder) { return (ISystemService) binder; }
        @Override public IBinder asBinder() { return this; }
        @Override public int getGearPStatus() { return PcApp.now().park ? 1 : 0; }
        @Override public int getParkingBrakeStatus() { return PcApp.now().handbrake ? 1 : 0; }
    }
}
