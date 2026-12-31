// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Records raw factory readings and the car's own messages next to what the driver was doing, to find out which reading is which. */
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
    static final long INTERVAL_MS = 100, LIMIT_MS = 20 * 60 * 1000, KEEP_FREE_BYTES = 100L << 20;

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
    private final CarMessages messages;
    private volatile boolean stopped;
    volatile String mark = "";

    SignalRecorder(Opener opener, CarMessages.Link link, File file, String details, Done done) {
        this.opener = opener;
        messages = new CarMessages(link, started);
        this.file = file;
        this.details = details;
        this.done = done;
    }

    long elapsedMs() { return (System.nanoTime() - started) / 1_000_000L; }

    long messageBytes() { return messages.received; }

    void stop() { stopped = true; }

    @Override public void run() {
        boolean saved = false;
        File part = new File(file.getPath() + ".part");
        try {
            Source source = opener.open();
            Thread listener = new Thread(messages, "GenDash car messages");
            listener.setPriority(Thread.MAX_PRIORITY);
            listener.start();
            try (FileOutputStream disk = new FileOutputStream(part);
                 ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(disk))) {
                out.setLevel(Deflater.BEST_SPEED);
                out.putNextEntry(new ZipEntry("messages.bin"));
                StringBuilder rows = new StringBuilder();
                for (long now; !stopped && (now = elapsedMs()) < LIMIT_MS && part.getUsableSpace() > KEEP_FREE_BYTES;) {
                    row(rows, source, now, mark);
                    messages.drainTo(out);
                    Thread.sleep(Math.max(10, INTERVAL_MS - (elapsedMs() - now)));
                }
                messages.close();
                listener.join(1000);
                messages.drainTo(out);
                out.putNextEntry(new ZipEntry("signals.csv"));
                out.write(header(source, details + " message_bytes=" + messages.received + " dropped=" + messages.dropped
                        + " messages=" + messages.end.replace('\n', ' ')).getBytes(StandardCharsets.UTF_8));
                out.write(rows.toString().getBytes(StandardCharsets.UTF_8));
                out.finish();
                out.flush();
                disk.getFD().sync();
                saved = rows.length() > 0;
            }
            saved = saved && part.renameTo(file);
        } catch (Exception | LinkageError | OutOfMemoryError failed) {
            // Reported through done. The previous recording is still there.
            saved = false;
        } finally {
            messages.close();
            part.delete();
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
}
