// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import com.hkmc.micom.ISystemService;
import com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** PC build only. Offers the simulated car under the factory names, in this process alone. */
public final class PcApp extends Application {
    private static final String LIBRARY = "com.hkmc.ext.hcan";
    private static SimCar.Scene scene;
    private static long startedAt;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Made-up readings must never appear in a car.
        if (!"ranchu".equals(Build.HARDWARE) && !"goldfish".equals(Build.HARDWARE))
            throw new IllegalStateException("The PC build only runs in the Android emulator.");
        try {
            addLibrary(getPackageManager());
            Field cache = Class.forName("android.os.ServiceManager").getDeclaredField("sCache");
            cache.setAccessible(true);
            @SuppressWarnings("unchecked") Map<String, IBinder> services = (Map<String, IBinder>) cache.get(null);
            services.put("tm_hscan_service", new ITM_HSCANService.Stub());
            services.put("com.hkmc.micom.system", new ISystemService.Stub());
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException("This Android version needs a new way to add the simulated car.", changed);
        }
    }

    /** The scene comes from scripts/run-pc.py through a system property. Changing it restarts the clock. */
    public static synchronized SimCar now() {
        SimCar.Scene next = SimCar.Scene.DRIVE;
        try {
            String name = (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class)
                    .invoke(null, "debug.gendash.scene");
            for (SimCar.Scene choice : SimCar.Scene.values()) if (choice.name().equalsIgnoreCase(name)) next = choice;
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException(unavailable);
        }
        long now = SystemClock.elapsedRealtime();
        if (next != scene) {
            scene = next;
            startedAt = now;
        }
        return SimCar.at(scene, (now - startedAt) / 1000.0);
    }

    private static void addLibrary(PackageManager packages) throws ReflectiveOperationException {
        Field remote = packages.getClass().getDeclaredField("mPM");
        remote.setAccessible(true);
        Object real = remote.get(packages);
        remote.set(packages, Proxy.newProxyInstance(PcApp.class.getClassLoader(), new Class<?>[] {remote.getType()},
                (proxy, method, args) -> {
                    try {
                        Object result = method.invoke(real, args);
                        return method.getName().startsWith("getSystemSharedLibraryNames") ? withLibrary(result) : result;
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                }));
    }

    // The return type depends on the Android version.
    @SuppressWarnings("unchecked") private static Object withLibrary(Object names) {
        if (names instanceof String[]) {
            String[] longer = Arrays.copyOf((String[]) names, ((String[]) names).length + 1);
            longer[longer.length - 1] = LIBRARY;
            return longer;
        }
        if (names instanceof Map) {
            Map<String, String> longer = new HashMap<>((Map<String, String>) names);
            longer.put(LIBRARY, "");
            return longer;
        }
        List<String> longer = new ArrayList<>((List<String>) names);
        longer.add(LIBRARY);
        return longer;
    }
}
