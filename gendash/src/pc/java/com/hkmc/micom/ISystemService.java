// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import one.gendash.PcApp;

/** PC build only. Simulated Park and handbrake. */
public interface ISystemService extends IInterface {
    int getGearPStatus();
    int getParkingBrakeStatus();
    void addListener(ISystemListener listener);

    class Stub extends Binder implements ISystemService {
        public Stub() { attachInterface(this, "com.hkmc.micom.ISystemService"); }
        public static ISystemService asInterface(IBinder binder) { return (ISystemService) binder; }
        @Override public IBinder asBinder() { return this; }
        @Override public int getGearPStatus() { return PcApp.now().park ? 1 : 0; }
        @Override public int getParkingBrakeStatus() { return PcApp.now().handbrake ? 1 : 0; }
        @Override public void addListener(ISystemListener listener) {
            Handler main = new Handler(Looper.getMainLooper());
            main.post(new Runnable() {
                private int last = -1;
                @Override public void run() {
                    int gear = PcApp.now().selector();
                    if (gear != last) listener.onGearStatus(last = gear);
                    main.postDelayed(this, 200);
                }
            });
        }
    }
}
