// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/** PC build only. Carries the one announcement GenDash uses. */
public interface ISystemListener extends IInterface {
    void onGearStatus(int code);

    abstract class Stub extends Binder {
        static final int TRANSACTION_onGearStatus = IBinder.FIRST_CALL_TRANSACTION + 12;

        public static ISystemListener asInterface(IBinder binder) {
            return new ISystemListener() {
                @Override public IBinder asBinder() { return binder; }
                @Override public void onGearStatus(int code) {
                    Parcel data = Parcel.obtain(), reply = Parcel.obtain();
                    try {
                        data.writeInterfaceToken("com.hkmc.micom.ISystemListener");
                        data.writeInt(code);
                        binder.transact(TRANSACTION_onGearStatus, data, reply, 0);
                        reply.readException();
                    } catch (RemoteException dead) {
                        throw new IllegalStateException(dead);
                    } finally {
                        data.recycle();
                        reply.recycle();
                    }
                }
            };
        }
    }
}
