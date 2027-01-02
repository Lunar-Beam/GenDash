// Copyright (C) 2026 TheStarLordz (MDVibeCode7) and NDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Looks up names in the known factory interfaces for Engine signal check. Never binds, subscribes or calls anything. */
final class SignalInventory {
    static final String HSCAN_INTERFACE = "com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService";
    static final String BCM_INTERFACE = "com.hkmc.bcm.IBCMService";
    private static final String[][] SURFACES = {
        {"HSCAN", HSCAN_INTERFACE},
        {"NModeListener", "com.hkmc.micom.NModeListener"},
        {"NModeManager", "com.hkmc.micom.NModeManager"},
        {"VehicleInfo", "com.hkmc.VehicleInfoManager"},
        {"System", "com.hkmc.micom.ISystemService"},
        {"Cluster", "com.hkmc.cluster.IClusterService"},
        {"BCM", BCM_INTERFACE},
        {"BCMListener", "com.hkmc.bcm.IBCMListener"}
    };
    private static final String READ = "^(?:get|is|has|on|read)";
    private static final Pattern NAME = Pattern.compile(READ + "[A-Za-z0-9_]{1,60}");
    private static final Pattern OMIT = Pattern.compile("(?:clear|reset|request|write|erase|send|command|delete|setdata|"
            + READ + "defaultcode|" // It contains 'faultcode'.
            + "(?:^get|^on|^is|^has|and|obd(?:ii|2)?|pid)set|"
            + "pidcontrol|pidgain|pidloop|security|unlock|auth|key|seed|secret|credential|passcode|password|token|"
            + "serial|deviceid|gps|latitude|longitude|location|address|phone|vehicleid|account|contact|odometer|^getvin|^onvin|vin(?!g))");
    private static final Pattern EXCLUDE = Pattern.compile("(?:activate|disable|enable|actuat|control|adjust|calibrat|coding|reprogram|"
            + "register|subscribe|command|trigger|toggle|reboot|erase|remove|override|injecttest|diagnosticsession|testmode|"
            + "bluetooth|wifi|wlan|macaddr|ssid|imei|imsi|positionhistory|triplog|route|destination|coordinate|user|owner|"
            + "license|registration|identifier|uuid|guid|photo|camera|microphone|password|pin[cC]ode|email|message|calllog|"
            + "debug|file|binder|cookie|fingerprint|certificate|pairing|nonce|provision|private|policy|signature|remote)");
    // Whole names only: a bare PID can be a process ID or a controller, and AppId also contains 'pid'.
    private static final String OBD_SOURCE = "(?:obd(?:ii|2)?(?:(?:mode|service)0?1)?|(?:mode|service)01)";
    private static final Pattern OBD = Pattern.compile(READ + "(?:"
            + OBD_SOURCE + "(?:(?:current|live)?data(?:access|bypid)?|access|pids?|pidlist|pidresponse)"
            + "|" + OBD_SOURCE + "?(?:supportedpid(?:s|list)|pid(?:data|value|0[67f](?:data|value)?))"
            + "|(?:obd(?:ii|2)?)?(?:mode|service)01response)(?:changed|received|updated|available|supported)?$");
    private static final Pattern LTFT = channel("ltft|longft|longterm(?:fuel)?trim|longfueltrim");
    private static final Pattern STFT = channel("stft|sho?rtft|shortterm(?:fuel)?trim|shortfueltrim");
    private static final Pattern IAT = channel("(?:(?:intake|inlet)(?:air)?|airintake)temp(?:erature)?|iat(?:temp|sensor)?");

    private static Pattern channel(String aliases) {
        return Pattern.compile(READ + OBD_SOURCE + "?(?:engine|ecu|current)?(?:bank[12])?(?:" + aliases + ")"
                + "(?:(?:bank|b)?[12])?(?:val(?:ue)?|data|percent|pct|c)?(?:changed|updated|received)?$");
    }

    // Limit signatures to existing telemetry interfaces, no vendor types, values or calls.
    private static final String[][] EXTRA = {
        {"HSCAN", "getFuelLevel", "getFuelDispLvl"},
        {"HSCAN", "getCurrentFuelEconomy", "get10sFuelEconomy", "getAvgFuel"},
        {"HSCAN", "getEngineRunningTime"}, {"HSCAN", "getEngineOilStatus"},
        {"BCM", "getBatSoc_M", "getBatSocSegment", "getSocStatus"}
    };
    private static String declaration(Method m) {
        int args = m.getParameterTypes().length;
        Class<?> type = m.getReturnType();
        return m.getName() + (args == 0 ? "()" : "(args:" + args + ")") + ":"
                + (type.isPrimitive() ? type.getName() : "other");
    }

    // Metadata only. Match a literal channel name, never a warning lamp, fuel level or outside temperature.
    static final class EngineNames {
        private static final Pattern[] MATCH = {
            LTFT, STFT, IAT,
            Pattern.compile("^(?:get|is|has|on).*(?:dtc|troublecode|faultcode)"),
            OBD
        };
        private final java.util.List<TreeSet<String>> names = new java.util.ArrayList<>();
        EngineNames() {
            for (int i = 0; i < MATCH.length + EXTRA.length; i++) names.add(new TreeSet<String>());
        }
        private void shape(int row, String signature) {
            names.get(MATCH.length + row).add(EXTRA[row][0] + "." + signature);
        }
        int visible;

        private void accept(String api, String key, String candidate) {
            for (int i = 0; i < MATCH.length; i++) {
                if (!MATCH[i].matcher(key).find()) continue;
                names.get(i).add(api + "." + candidate);
            }
        }

        String result(int i) {
            if (visible == 0) return "No interface visible";
            if (names.get(i).isEmpty()) return "No matching name";
            StringBuilder result = new StringBuilder("Candidate: ");
            int n = 0;
            for (String name : names.get(i)) {
                if (n == 3) { result.append(" …"); break; }
                if (n++ > 0) result.append(", ");
                result.append(name);
            }
            return result.toString();
        }

        String summary() { return visible + " of " + SURFACES.length + " interfaces visible"; }
    }

    static EngineNames engineNames(ClassLoader loader) {
        EngineNames result = new EngineNames();
        for (String[] api : SURFACES) inspect(loader, api[1], result, api[0]);
        return result;
    }

    static void inspect(ClassLoader loader, String name, EngineNames engine, String api) {
        try {
            Method[] methods = Class.forName(name, false, loader).getMethods();
            engine.visible++;
            for (Method method : methods) {
                String candidate = method.getName();
                if (!NAME.matcher(candidate).matches()) continue;
                String key = candidate.replace("_", "").toLowerCase(Locale.ROOT);
                if (excluded(method, key)) continue;
                for (int row = 0; row < EXTRA.length; row++) {
                    if (!EXTRA[row][0].equals(api)) continue;
                    for (int j = 1; j < EXTRA[row].length; j++) {
                        if (candidate.equals(EXTRA[row][j])) engine.shape(row, declaration(method));
                    }
                }
                engine.accept(api, key, candidate);
            }
        } catch (ClassNotFoundException | RuntimeException | LinkageError unavailable) {
            // Not on this radio, or not open to apps.
        }
    }

    private static boolean excluded(Method method, String key) {
        return method.getDeclaringClass() == Object.class || Modifier.isStatic(method.getModifiers()) || method.isSynthetic()
                || OMIT.matcher(key).find() || EXCLUDE.matcher(key).find();
    }
}
