// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Records raw factory readings next to what the driver was doing, to find out which reading is which. */
final class SignalRecorder implements Runnable {
    /**
     * Each of these was traced through a 2022+ G70's factory software and only returns a stored number.
     * Do not add a getter by its name alone: some factory calls named "get" send a command.
     */
    static final String[] GETTERS = {
            "getAccelPdlVal", "getCylPrsrVal", "getLongAccelVal", "navi_getSasAngleVal", "getSasAngleVal", "navi_getSasSpdVal",
            "getSasSpdVal", "getGearPosition", "getBatSoc", "getVehicleMovement", "getCarSpeedErrorValue", "getLeftStopLamp",
            "getRightStopLamp", "getEngineOilStatus", "getEngineRunningTime", "getCarInfoEnginRunTime", "getCarInfoEnginIdleTime",
            "getCarInfoEnginDriveTime", "getFuelLevel", "getFuelDispLvl", "getTemperatureC", "getTemperatureF", "getTempDisplyStatus",
            "getWasherFluidStatus", "getTpmsType", "getFrontLeftTirePressureStatus", "getFrontRightTirePressureStatus",
            "getRearLeftTirePressureStatus", "getRearRightTirePressureStatus", "getLeftLowLampStatus", "getLeftHighLampStatus",
            "getSpeedUnit",
    };
    static final String[] MARKS = {"Idle", "2,000 RPM", "3,000 RPM", "Accelerator", "Brake", "Steer left", "Steer right", "Driving"};
    static final long INTERVAL_MS = 100, LIMIT_MS = 5 * 60 * 1000;

    static final class Source {
        final Object service;
        final Map<String, FactoryGetter> getters = new LinkedHashMap<>();
        Source(Object service, Class<?> api, FactoryGetter rpm) {
            this.service = service;
            getters.put("speed_kmh", FactoryGetter.bindSpeed(api));
            getters.put("rpm", rpm);
            for (String name : GETTERS) getters.put(name, FactoryGetter.bind(api, name, true));
        }
    }

    interface Opener { Source open() throws Exception; }
    interface Done { void done(boolean saved); }

    private final Opener opener;
    private final File file;
    private final String details;
    private final Done done;
    private final long started = System.nanoTime();
    private volatile boolean stopped;
    volatile String mark = "";

    SignalRecorder(Opener opener, File file, String details, Done done) {
        this.opener = opener;
        this.file = file;
        this.details = details;
        this.done = done;
    }

    long elapsedMs() { return (System.nanoTime() - started) / 1_000_000L; }

    void stop() { stopped = true; }

    @Override public void run() {
        boolean saved = false;
        try {
            Source source = opener.open();
            StringBuilder out = new StringBuilder(header(source, details));
            boolean rows = false;
            for (long now; !stopped && (now = elapsedMs()) < LIMIT_MS;) {
                row(out, source, now, mark);
                rows = true;
                Thread.sleep(Math.max(10, INTERVAL_MS - (elapsedMs() - now)));
            }
            if (rows) save(file, out.toString());
            saved = rows;
        } catch (Exception | LinkageError failed) {
            // Reported through done. The previous recording is still there.
        }
        done.done(saved);
    }

    static String header(Source source, String details) {
        StringBuilder out = new StringBuilder("# GenDash signals v1\n# ").append(details).append("\nms,mark");
        for (String name : source.getters.keySet()) out.append(',').append(name);
        return out.append('\n').toString();
    }

    static void row(StringBuilder out, Source source, long ms, String mark) {
        out.append(ms).append(',').append(mark.replace(",", ""));
        for (FactoryGetter getter : source.getters.values()) {
            FactoryGetter.Sample sample = getter.read(source.service, ms);
            out.append(',');
            if (sample.status != FactoryGetter.Status.VALUE) continue;
            if (sample.raw == (long) sample.raw) out.append((long) sample.raw);
            else out.append(sample.raw);
        }
        out.append('\n');
    }

    private static void save(File file, String text) throws IOException {
        File part = new File(file.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if (!part.renameTo(file)) throw new IOException("Could not keep the recording");
    }
}
