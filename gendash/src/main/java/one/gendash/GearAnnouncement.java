// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.lang.reflect.Field;

/**
 * The gear lever as the radio's own system service announces it: the last known position once on
 * registration, then every change. On a gas G70 getGearPosition always returns zero. Registering only
 * joins a list inside that service. Nothing is sent to the car.
 * shortcut: stays registered until the app's process ends, remove it if other announcements ever cost anything.
 */
final class GearAnnouncement extends Binder {
    private static final String LISTENER = "com.hkmc.micom.ISystemListener";
    private static final GearAnnouncement SHARED = new GearAnnouncement();
    private static IBinder registeredWith;

    private int gearCall;
    private volatile int code;

    private GearAnnouncement() {}

    /** The last announced raw position, or zero when there is none. */
    static int code() { return SHARED.code; }

    static synchronized void listen(Class<?> api, Object service, IBinder binder) {
        if (binder == registeredWith) return;
        try {
            ClassLoader loader = api.getClassLoader();
            Class<?> stub = Class.forName(LISTENER + "$Stub", false, loader);
            Field call = stub.getDeclaredField("TRANSACTION_onGearStatus");
            call.setAccessible(true);
            SHARED.gearCall = call.getInt(null);
            SHARED.code = 0;
            Object listener = stub.getMethod("asInterface", IBinder.class).invoke(null, SHARED);
            api.getMethod("addListener", Class.forName(LISTENER, false, loader)).invoke(service, listener);
            registeredWith = binder;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            // Optional. Park still comes from its own getter.
        }
    }

    @Override protected boolean onTransact(int call, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (call < FIRST_CALL_TRANSACTION || call > LAST_CALL_TRANSACTION) return super.onTransact(call, data, reply, flags);
        if (call == gearCall) {
            data.enforceInterface(LISTENER);
            code = data.readInt();
        }
        if (reply != null) reply.writeNoException();
        return true;
    }
}
