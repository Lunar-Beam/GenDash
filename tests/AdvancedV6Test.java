package one.gendash;

import one.gendash.PerformanceTelemetry.Frame;
import one.gendash.PerformanceTelemetry.Metric;
import static one.gendash.GenDashSettingsTest.require;

public final class AdvancedV6Test {
    private static final String CA = "wp_daudioplus_cn7npe_ca", US = "wp_daudioplus_cn7npe_us";
    private static final String BUILD = "eng.vmadmin.20260507.105519";
    private static final Frame FRAME = Frame.fromValues(new Metric[]{Metric.SPEED, Metric.PEDAL_INPUT},new float[]{30,25});
    private static final Frame POWER = Frame.fromValues(new Metric[]{Metric.RPM, Metric.BOOST},new float[]{1500,3});
    private static void has(String text, String line) { require(text.contains("\n"+line+"\n"), "missing: " + line); }
    private static byte[] gear(int shape) {
        byte[] p = new byte[shape]; p[4] = 77;
        if (shape==41) { p[19] = 5; p[13] = p[14] = 3; p[38] = 8; p[39] = 1; }
        return p;
    }
    private static String capture(String product, String build) {
        GearFeedback feedback = new GearFeedback();
        AdvancedLog log = feedback.startAdvanced(LogNotes.Phase.AFTER_REFUEL, LogNotes.CalibrationNote.STOCK,
                product, build, 100, "one.gendash", 37);
        require(log != null, "capture without opening gear-specific UI");
        log.gear(101, gear(41)); log.power(103, POWER, new byte[8]);
        log.poll(110, FRAME, 108, 0, Float.NaN);
        feedback.stop(900, GearFeedback.End.USER);
        return feedback.text();
    }
    private static void checkOutputAndSoftwareIdentity() {
        GearFeedback feedback = new GearFeedback();
        AdvancedLog log = feedback.startAdvanced(LogNotes.Phase.UNMARKED, LogNotes.DriveModeNote.UNKNOWN,
                LogNotes.CalibrationNote.UNKNOWN, CA, BUILD, 100, "one.gendash", 37,
                GearFeedback.Transmission.AUTOMATIC, new UnifiedEvidence.Device("Test Gen5W", "malformed\nvin=12345", "4.4.2", 19));
        byte[] ref = {(byte) 180,31,64,0,3,0,11,0};
        byte[] ordinary = {(byte) 180,31,64,0,0,0,0,0};
        log.power(100, POWER, ref); // A reference from before consent cannot make an estimate.
        log.chassis(102, FRAME, 8, new byte[8]);
        log.power(105, POWER, ordinary);
        log.poll(111, FRAME, 105, 0, 1);
        log.chassis(350, FRAME, 8, new byte[8]);
        log.powerNs(360_000_000L, POWER, ordinary, true, 360);
        log.powerNs(359_900_000L, POWER, ref, false, 360);
        log.mode(355, 6, 14, false);
        log.poll(375, FRAME, 372, 0, 1);
        log.poll(2901, FRAME, 2900, 0, 1);
        feedback.stop(2950, GearFeedback.End.USER);
        String text = feedback.text();
        has(text, "head_unit_model=Test Gen5W"); has(text, "head_unit_device="); has(text, "android_release=4.4.2");
        has(text, "android_sdk=19"); require(!text.contains("12345"), "unsafe software metadata stripped");
        has(text, "indexed_poll,11,NOT_REPORTED,,,,,,");
        has(text, "output_estimate_rows=1");
        require(text.matches("(?s).*\nindexed_poll,275,NOT_REPORTED,,,14,20,[0-9]+,[0-9]+\n.*"), "in-session output using a reordered reference and age-stamped profile data");
    }

    private static void checkNoFutureEstimate() {
        GearFeedback feedback = new GearFeedback();
        AdvancedLog log = AdvancedLogTest.start(feedback, CA, 100);
        log.chassis(102, FRAME, 8, new byte[8]);
        log.power(106, POWER, new byte[]{(byte) 180,31,64,0,3,0,11,0});
        log.poll(105, FRAME, 104, 0, 1); // Poll clock was taken before the receive lock.
        log.poll(360, FRAME, 350, 0, 1);
        feedback.stop(400, GearFeedback.End.USER);
        has(feedback.text(), "indexed_poll,5,NOT_REPORTED,,,,,,");
        has(feedback.text(), "output_estimate_rows=1");
    }

    private static void checkOutsideTable(String text, String row) {
        String footer = "# end advanced v9\n";
        require(GearReportStore.complete(text) && text.endsWith(footer), "valid V9 control");
        String name = row.substring(0, row.indexOf(','));
        int section = text.indexOf("# " + name + ",");
        int after = text.length() - footer.length();
        require(section > 0 && after > section, "fixture has " + name);
        for (String separator : new String[]{"\n", "# extra comment\n", ""}) {
            require(!GearReportStore.complete(text.substring(0, after) + separator + row + footer),
                    "undeclared " + name + " row before footer (separator length " + separator.length() + ")");
        }
        require(!GearReportStore.complete(text.substring(0, section) + row + text.substring(section)),
                "undeclared " + name + " row before table");
        require(!GearReportStore.complete(AdvancedLog.HEADER + row + text.substring(AdvancedLog.HEADER.length())),
                "undeclared " + name + " row before metadata");
    }

    private static void checkRowIntegrity() {
        String text = capture(CA, BUILD);
        for (String name : new String[]{"indexed_poll", "poll", "gear_detail", "selector_check", "health", "engine", "shift", "signal", "cadence", "hscan_read"}) {
            int start = text.indexOf("\n" + name + ",") + 1;
            require(start > 0, "control row for " + name);
            String row = text.substring(start, text.indexOf('\n', start) + 1);
            checkOutsideTable(text, row);
            require(!GearReportStore.complete(text.substring(0, start) + row + text.substring(start)),
                    "adjacent extra " + name + " row");
        }
        for (String name : new String[]{"shape", "getter", "thermal_delta", "candidate", "capability"}) {
            checkOutsideTable(text, name + ",unexpected,1\n");
        }
        // Zero-count tables must not accept a stray first reading either.
        checkOutsideTable(text, "discovery,HSCAN,fuel_rail_pressure,getFuelRailPressure,(),float\n");
        checkOutsideTable(text, "manual_b4,1,41,77\n");
        checkOutsideTable(text, "mode,1,0,NORMAL\n");
        checkOutsideTable(text, "thermal,3,8000,8700\n");
        require(!AdvancedLog.complete(text.replaceAll("(?m)^indexed_poll,.*\\n", "")), "missing indexed poll must invalidate report");
        require(!AdvancedLog.complete(text.replace("indexed_poll,10,", "indexed_poll,8,")), "indexed poll must match the primary elapsed clock");
        require(!AdvancedLog.complete(text.replace("\ngear_detail_rows=1\n", "\ngear_detail_rows=2\n")), "wrong declared gear count");
        require(!AdvancedLog.complete(text.replace("\nmanual_b4_rows=0\n", "\nmanual_b4_rows=1\n")), "wrong declared manual count");
    }

    public static void main(String[] args) {
        if (args.length > 0) {
            switch (args[0]) {
                case "clock": checkNoFutureEstimate(); break;
                case "manual_receipt": break;
                case "rows": checkRowIntegrity(); break;
                default: throw new IllegalArgumentException(args[0]);
            }
            System.out.println("PASS: V6 regression " + args[0]);
            return;
        }
        String ca = capture(CA, BUILD);
        require(ca.startsWith("GenDash Advanced Log v9\n") && ca.endsWith("# end advanced v9\n"), "one versioned V9 report");
        has(ca, "firmware="+BUILD); has(ca,"product="+CA); has(ca,"app_build=37");
        has(ca,"gear_evidence=matched_legacy_layout");
        require(ca.contains("\ngear_detail,1,41,5,") && ca.contains("\nshift,1,5,3,3,8,1\n"),"expanded gear always records beside core V5 traces");
        has(ca,"refuel_context=after_refuel"); has(ca,"ecu_learning_status=unavailable"); has(ca,"dtc_status=not_checked");
        require(AdvancedLog.complete(ca) && !AdvancedLog.complete(ca.replace("# gear_detail,", "# removed,")), "V6 requires gear section");
        String foreign = capture("other", BUILD);
        has(foreign,"gear_evidence=length_only");
        require(foreign.contains("\ngear_detail,1,41,") && !foreign.contains("\nshift,"), "every available gear callback gives shape without foreign raw decode");
        String us = capture(US, BUILD);
        require(!us.contains("\nmanual_b4,"), "a matching product must not infer manual drivetrain or raw eligibility");
        checkOutputAndSoftwareIdentity();
        checkNoFutureEstimate();
        checkRowIntegrity();
        System.out.println("PASS: automatic V6 gear, bounded 6MT, capture-scoped estimates and profile data, safe firmware fallback and software identity.");
    }
}
