package one.gendash;

import android.content.Context;
import android.os.Handler;
import com.hkmc.micom.NModeListener;
import one.gendash.ConfirmedSelector.Readout;
import one.gendash.SelectorPreview.Sample;
import one.gendash.PerformanceTelemetry.Frame;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import static android.os.SystemClock.ms;
import static com.hkmc.micom.NModeManager.*;
import static one.gendash.PerformanceTelemetry.Metric.*;
import static one.gendash.SignalHealth.State.*;

/** Replay the real listener and worker on a controlled monotonic clock. */
public class RecoveryTest {
    static final class Radio extends Context {
        boolean absent;
        int pauseOnLookup;
        @Override public ClassLoader getClassLoader() {
            if (pauseOnLookup > 0 && --pauseOnLookup == 0) pauseEntry();
            return absent ? null : super.getClassLoader();
        }
    }
    static final Radio radio = new Radio();
    static final FactoryEngineFeed feed = new FactoryEngineFeed(radio, new Handler(), () -> {});
    static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    static void begin() {
        feed.stop(); Handler.drain(); calls = 0; ms += 1000;
        feed.start(); Handler.drain();
    }
    static void rpm() { current.onPowerTorqueTurboBoostReceived(new byte[]{0,20,0,0,0,0,0,0}); }
    static void temp() { current.onOilCoolantTemperature(new byte[]{(byte)160,(byte)180}); }
    static void tick(long dt, boolean power, boolean moving) {
        ms += dt;
        if (power) rpm();
        feed.maintain(ms, moving ? ms : -1);
        Handler.drain();
    }
    static void motionAfterDelay(long age, long delay, int expectedCalls) {
        begin(); ms += 10000;
        long observed = ms - age;
        feed.maintain(ms, observed);
        ms += delay; Handler.drain();
        require(calls == expectedCalls, "motion age " + age + " + worker delay " + delay + ": calls=" + calls);
    }
    static void pauseEntry() {
        feed.suspendRecovery();
    }
    static void awaitBlocked(Thread worker) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (worker.getState()!=Thread.State.BLOCKED && System.nanoTime()<deadline) Thread.yield();
        require(worker.getState()==Thread.State.BLOCKED,"worker reached listener event");
    }
    static void pauseRaces() throws Exception {
        begin(); NModeListener old = current;
        ms += 10000; rpm(); feed.maintain(ms,-1); pauseEntry(); Handler.drain();
        tick(20000,true,false);
        require(calls==1 && current==old,"queued refresh ran between pause entry and teardown");
        feed.pause(); Handler.drain(); require(current==null,"pause still tears down");

        calls=0; feed.start(); pauseEntry(); Handler.drain();
        require(calls==0,"initial worker registered after pause entry");
        radio.pauseOnLookup=2; begin();
        require(calls==0 && radio.pauseOnLookup==0,"suspended during listener construction");
        begin(); failures=1; radio.pauseOnLookup=3; tick(10000,true,false);
        require(calls==2 && current==null && radio.pauseOnLookup==0,"suspended during fallback construction");

        begin(); old=current;
        ms += 10000; rpm(); feed.maintain(ms,-1);
        FutureTask<Void> work = new FutureTask<>(Handler::drain,null);
        Thread worker = new Thread(work);
        synchronized (session()) {
            // Refresh is waiting for Session. Pause must not need that lock.
            worker.start();
            awaitBlocked(worker);
            FutureTask<Void> pause = new FutureTask<>(RecoveryTest::pauseEntry,null);
            new Thread(pause).start();
            pause.get(3,TimeUnit.SECONDS);
        }
        work.get(3,TimeUnit.SECONDS);
        require(calls==1 && current==old,"suspended worker must not unregister or replace listener");
        feed.pause(); Handler.drain(); begin(); tick(10000,true,false);
        require(calls==2 && current!=null,"new foreground session can recover");
    }
    static void manualBoundary() {
        begin();
        ms+=100; temp(); rpm(); NModeListener old=current;
        ms+=100; feed.restart(true);
        // The old listener is already inert, even in the same millisecond.
        old.onOilCoolantTemperature(new byte[]{100,100});
        require(feed.temperatureSamples().oil.state(ms)==UNSEEN,"old listener still active after a manual reconnect");
        Handler.drain();
        require(current!=null && current!=old,"replacement opened");
        ms+=500; temp();
        require(feed.temperatureSamples().oil.state(ms)==LIVE,"new temperature after a manual reconnect");
    }
    static void homeTemperatures() {
        begin(); temp(); rpm();
        final long at = ms;
        NModeListener previous = current;
        feed.pause();
        Handler.drain();
        require(current == null && feed.temperatureSamples() == TemperatureSamples.EMPTY, "Home stops listening");
        ms += 2000;
        feed.restart(false);
        TemperatureSamples shown = feed.temperatureSamples();
        require(shown.oil.state(ms) == HELD && shown.oil.display(ms) == 80
                && shown.coolant.state(ms) == HELD && shown.coolant.display(ms) == 87,
                "quick Home should show LAST before worker: oil=" + shown.oil.state(ms) + ", coolant=" + shown.coolant.state(ms));
        Handler.drain();
        require(calls == 2 && current != previous, "resume subscribes immediately");
        previous.onOilCoolantTemperature(new byte[]{100,100});
        require(feed.temperatureSamples().oil.seenAt == at && feed.temperatureSamples().coolant.seenAt == at,
                "retired callbacks cannot renew either value");
        require(Float.isNaN(feed.readings(ms).get(OIL_TEMP)) && Float.isNaN(feed.readings(ms).get(COOLANT_TEMP))
                && Float.isNaN(feed.readings(ms).get(RPM)), "display fallback is not a live frame");
        tick(10000,true,false);
        require(calls == 3 && feed.temperatureSamples().oil.state(ms) == HELD, "retry despite LAST");
        ms++;
        current.onOilCoolantTemperature(new byte[]{(byte)255,(byte)180});
        shown = feed.temperatureSamples();
        require(shown.coolant.state(ms) == LIVE && shown.oil.state(ms) == HELD && shown.oil.seenAt == at,
                "same-value fresh coolant alone clears its tag");
        feed.pause(); ms = at + 29999; feed.restart(false); Handler.drain();
        shown = feed.temperatureSamples();
        require(shown.coolant.state(ms) == HELD && shown.oil.state(ms) == HELD, "second Home keeps original ages");
        ms++;
        require(Float.isNaN(shown.oil.display(ms)) && shown.coolant.display(ms) == 87, "independent 30s limit");
        temp();
        require(feed.temperatureSamples().oil.state(ms) == LIVE && feed.temperatureSamples().coolant.state(ms) == LIVE,
                "first valid packet overrides both tags");
        feed.pause(); ms += 30000; feed.restart(false); Handler.drain();
        require(Float.isNaN(feed.temperatureSamples().oil.display(ms)) && Float.isNaN(feed.temperatureSamples().coolant.display(ms)),
                "no stale resume after long Home");
        temp(); feed.pause(); ms++; feed.restart(true); Handler.drain();
        require(feed.temperatureSamples().oil.state(ms) == UNSEEN, "manual reconnect starts clean");
        temp(); feed.pause(); feed.stop(); ms++; feed.restart(false); Handler.drain();
        require(feed.temperatureSamples().coolant.state(ms) == UNSEEN, "stop drops paused readings");
        System.out.println("PASS: Home LAST, immediate subscription, silent retry, split refresh and fixed expiry");
    }
    static void homeSnapshot() {
        begin();
        current.onOilCoolantTemperature(new byte[]{(byte) 133, (byte) 255});
        require(feed.readings(ms).hasColdOil(), "cold live control");
        feed.pause();
        ms += 500;
        feed.restart(false);
        Handler.drain();
        ShiftPattern pattern = new ShiftPattern(6000, 0);
        FactoryEngineFeed.DashboardFrame held = feed.dashboard(false, pattern, Float.NaN, -1);
        require(!held.readings.hasReadings() && !held.readings.hasColdOil(), "no fresh evidence or cold oil reminder on resume");
        require(feed.feeds().snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 0, "held oil is not a receipt");
        ms++;
        temp();  // Callback arrives between the frame read and the view update.
        require(feed.feeds().snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 1, "first fresh temperature receipt");
        TemperatureSamples snapshot = held.temperatures;
        require(snapshot.oil.state(held.at) == HELD && snapshot.oil.display(held.at) == 59.75f
                && snapshot.coolant.state(held.at) == UNSEEN, "late packet must not blank or rewrite pending draw");
        require(feed.dashboard(false, pattern, Float.NaN, -1).readings.get(OIL_TEMP) == 80, "next draw has new sample");
    }

    static void homeDuringTeardown() {
        begin(); temp();
        final long last = ms;
        FeedHealth before = feed.feeds();
        require(before.snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 1, "valid receipt before pause");
        pauseEntry(); ms += 45;
        current.onOilCoolantTemperature(new byte[]{(byte) 164, (byte) 184});
        feed.pause(); ms += 1000; feed.restart(false); Handler.drain();
        TemperatureSamples t = feed.temperatureSamples();
        require(t.oil.seenAt == last && t.coolant.seenAt == last && t.oil.display(ms) == 80 && t.coolant.display(ms) == 87
                && t.oil.state(ms) == HELD && t.coolant.state(ms) == HELD && before.snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 1,
                "post-foreground packet changed LAST: oil=" + t.oil.display(ms) + " coolant=" + t.coolant.display(ms)
                + " timestamp shift=" + (t.oil.seenAt - last) + " count=" + before.snapshot(FeedHealth.Feed.TEMPERATURE, ms).count);
        require(feed.feeds().snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 0, "LAST is not a receipt");
        ms++; temp();
        require(feed.feeds().snapshot(FeedHealth.Feed.TEMPERATURE, ms).count == 1, "new-session control");
    }

    private static byte[] selector(int code, int target) {
        byte[] packet = new byte[41];
        packet[19] = (byte) code; packet[13] = packet[14] = (byte) target;
        packet[38] = 8; packet[39] = 1;
        return packet;
    }

    private static final String PRODUCT = "wp_daudioplus_cn7npe_ca", BUILD = "eng.vmadmin.20260507.105519";

    private static Object session() throws Exception {
        java.lang.reflect.Field field = FactoryEngineFeed.class.getDeclaredField("session");
        field.setAccessible(true);
        return field.get(feed);
    }

    private static FutureTask<Void> queueSelector(byte[] packet) {
        NModeListener source = current;
        FutureTask<Void> pending = new FutureTask<>(() -> source.onNAddInfoReceived(packet), null);
        Thread worker = new Thread(pending);
        worker.start(); awaitBlocked(worker);
        return pending;
    }

    private static void selectorArrivalOrder() throws Exception {
        PerformanceTelemetry.Frame empty = PerformanceTelemetry.vehicleUnavailable();
        for (boolean priorDrive : new boolean[]{false, true}) {
            begin();
            ms += 100;
            if (priorDrive) { current.onNAddInfoReceived(selector(5, 1)); ms += 100; }
            FutureTask<Void> earlier;
            synchronized (session()) {
                earlier = queueSelector(selector(12, 2));
                current.onNAddInfoReceived(selector(5, 3)); // Both clocks tie; the later callback wins Session.
                require(feed.selectorPreview(ms, 3) == Sample.DRIVE, "ordinary Drive before release");
            }
            earlier.get(3, TimeUnit.SECONDS);
            Sample shown = feed.selectorPreview(ms, 3);
            // Genuinely subsequent callbacks in the very same tick must still advance both paths.
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, 3) == Sample.D2, "ordered same-tick D2");
            current.onNAddInfoReceived(selector(12, 3));
            Sample next = feed.selectorPreview(ms, 3);
            require(next == Sample.D3, "ordered same-tick D3");
            require(shown == Sample.DRIVE, "overtaken paddle (prior Drive=" + priorDrive + "): live=" + shown);
        }
        System.out.println("PASS: tied selector arrivals with and without prior Drive, ordered same-tick D2/D3");
    }

    private enum Renewal { NONE, BEFORE_QUEUE, WHILE_QUEUED }

    private static void overtakenSelector(byte[] packet, boolean compatible, boolean blocked, int delay,
                                          Renewal renewal) throws Exception {
        begin(); long start = ms;
        NModeListener original = current;
        ms++; temp();
        ms = start + 9680; current.onNAddInfoReceived(selector(5, 1));
        ms = start + 9700; current.onNAddInfoReceived(selector(12, 3));
        require(feed.selectorPreview(ms, Float.NaN) == Sample.D3, "original D3");
        if (renewal == Renewal.BEFORE_QUEUE) tick(301, true, false);
        ms += 10;
        FutureTask<Void> pending = null;
        Sample before;
        synchronized (session()) {
            if (blocked) pending = queueSelector(packet);
            else current.onNAddInfoReceived(packet);
            if (renewal == Renewal.WHILE_QUEUED) tick(start + 10001 - ms, true, false);
            if (renewal != Renewal.NONE) {
                require(current != original && calls == 2, "replacement listener");
                original.onNAddInfoReceived(selector(7, 0)); // Retired sources cannot interrupt a good run.
            }
            ms += delay;
            current.onNAddInfoReceived(selector(12, 2));
            before = feed.selectorPreview(ms, Float.NaN);
        }
        if (pending != null) pending.get(3, TimeUnit.SECONDS);
        Sample after = feed.selectorPreview(ms, Float.NaN);
        require(before == (compatible ? Sample.D2 : Sample.UNAVAILABLE) && after == before,
                "intervening code=" + ConfirmedSelector.primaryCode(packet) + " blocked=" + blocked + " delay=" + delay
                + " renewal=" + renewal + " live=" + before + "/" + after);
    }

    private static void multipleOvertakes() throws Exception {
        begin();
        ms++; current.onNAddInfoReceived(selector(5, 1));
        current.onNAddInfoReceived(selector(12, 3));
        FutureTask<Void> first, second, third;
        synchronized (session()) {
            first = queueSelector(selector(5, 1));
            second = queueSelector(selector(6, 0));
            third = queueSelector(selector(12, 4));
            current.onNAddInfoReceived(selector(12, 2));
            current.onNAddInfoReceived(selector(12, 1));
            require(feed.selectorPreview(ms, 3) == Sample.UNAVAILABLE, "lost intervening Neutral");
            current.onNAddInfoReceived(selector(5, 1));
            current.onNAddInfoReceived(selector(12, 5));
        }
        first.get(3, TimeUnit.SECONDS); second.get(3, TimeUnit.SECONDS); third.get(3, TimeUnit.SECONDS);
        require(feed.selectorPreview(ms, 3) == Sample.D5, "overtaken events rewrote new Drive");
        ms += 250;
    }

    private static void selectorInterruptions() throws Exception {
        for (int delay : new int[]{0, 1}) for (Renewal renewal : Renewal.values()) {
            for (int code : new int[]{5, 6, 7, 8}) for (boolean blocked : new boolean[]{false, true}) {
                overtakenSelector(selector(code, 4), code == 5, blocked, delay, renewal);
            }
        }
        byte[] wrongType = selector(5, 1), unconfirmed = selector(12, 4);
        wrongType[38] = 7; unconfirmed[39] = 0;
        for (byte[] stop : new byte[][]{null, new byte[19], new byte[42], wrongType, unconfirmed,
                selector(0, 0), selector(255, 0)}) {
            overtakenSelector(stop, false, true, 0, Renewal.NONE);
            overtakenSelector(stop, false, true, 0, Renewal.WHILE_QUEUED);
        }
        overtakenSelector(selector(12, 4), true, true, 0, Renewal.NONE);
        byte[] disagreement = selector(12, 4); disagreement[13] = 2;
        overtakenSelector(disagreement, true, true, 0, Renewal.NONE);
        overtakenSelector(disagreement, false, true, 0, Renewal.WHILE_QUEUED);
        multipleOvertakes();
        System.out.println("PASS: interruption order, tied/+1 ms, before/during/after TEMP_GAP and multiple overtakes");
    }

    private static void queuedDrive() throws Exception {
        for (int code : new int[]{6, 7}) {
            begin();
            ms++;
            FutureTask<Void> pending;
            synchronized (session()) {
                pending = queueSelector(selector(5, 1));
                current.onNAddInfoReceived(selector(code, 0));
            }
            pending.get(3, TimeUnit.SECONDS);
            require(feed.selectorPreview(ms, Float.NaN) == (code == 6 ? Sample.NEUTRAL : Sample.REVERSE),
                    "queued Drive replaced newer code " + code);
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, 3) == Sample.UNAVAILABLE, "queued Drive enabled a paddle");
        }
    }

    private static void paddleRenewal() {
        for (int gap : new int[]{499, 500}) {
            begin(); temp();
            NModeListener retired = current;
            ms += 9400; current.onNAddInfoReceived(selector(5, 5));
            ms += 400; current.onNAddInfoReceived(selector(12, 4));
            require(feed.selectorPreview(ms, 3) == Sample.D4, "pre-renewal D4");
            tick(200, true, false);
            require(current != retired && calls == 2 && feed.temperatureSamples().oil.state(ms) == HELD,
                    "real TEMP_GAP renewal");
            retired.onNAddInfoReceived(selector(12, 8));
            Sample after = feed.selectorPreview(ms, 3);
            require(after == Sample.UNAVAILABLE, "TEMP_GAP retained " + after);
            ms += gap - 200;
            current.onNAddInfoReceived(selector(12, 3));
            Sample resumed = feed.selectorPreview(ms, 3);
            require(resumed == (gap == 499 ? Sample.D3 : Sample.UNAVAILABLE), "original gap " + gap + ": " + resumed);
            feed.restart(true); Handler.drain();
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, 3) == Sample.OFF, "manual reconnect must require new D");
        }
        for (boolean power : new boolean[]{false, true}) {
            begin(); ms += 9800;
            current.onNAddInfoReceived(selector(5, 3));
            current.onNAddInfoReceived(selector(12, 3));
            tick(200, power, true); // SILENT or FIRST_TEMP, not TEMP_GAP.
            require(calls == 2 && feed.selectorPreview(ms, 3) == Sample.UNAVAILABLE, "other renewal retained target");
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, 3) == Sample.UNAVAILABLE, "other renewal carried Drive context");
            current.onNAddInfoReceived(selector(5, 2));
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, 3) == Sample.D2, "fresh Drive restores qualification");
        }
        System.out.println("PASS: paddle renewal, original 499/500 ms gap, retired listener, non-thermal and manual reset");
    }

    private static void queuedPaddle() throws Exception {
        begin();
        ms++;
        NModeListener source = current;
        source.onNAddInfoReceived(selector(5, 3));
        source.onNAddInfoReceived(selector(12, 3));
        long original = ms;
        FutureTask<Void> pending;
        synchronized (session()) {
            ms += 100;
            pending = queueSelector(selector(12, 2));
            deliverRange(3);
            feed.retireSelectorPreviewConflict(Float.NaN); // Both polls before the queued callback acquires Session.
        }
        pending.get(3, TimeUnit.SECONDS);
        require(feed.selectorPreview(ms, 3) == Sample.D3,
                "matching poll must supersede the queued target without renewing the old one");
        ms = original + 500;
        require(feed.selectorPreview(ms, 3) == Sample.UNAVAILABLE, "queued target extended expiry");
    }

    private static void deliverRange(int range) {
        observe(ms, range);
        feed.updateSelectorPreviewPark(range == 0 ? ms : -1);
        feed.retireSelectorPreviewConflict(range);
    }

    private static void observe(long at, int range) {
        feed.factoryObservation.begin(at, Frame.fromValues(
                new PerformanceTelemetry.Metric[]{SPEED, GEAR_SELECTOR}, new float[]{0, range}));
    }

    private static void betweenPolls(int range, boolean newDrive, boolean matched) {
        begin(); long start = ms;
        ms++; temp();
        ms = start + 9750; current.onNAddInfoReceived(selector(5, 3));
        ms = start + 9870; current.onNAddInfoReceived(selector(12, 3));
        ms = start + 9876; deliverRange(3);
        require(feed.selectorPreview(ms, 3) == Sample.D3, "pre-conflict D3");
        ms = start + 9950; deliverRange(range);
        ms = start + 10001; rpm(); feed.maintain(ms, -1);
        Handler.drain();
        ms = start + 10030; deliverRange(3);
        if (newDrive) { ms = start + 10040; current.onNAddInfoReceived(selector(5, 2)); }
        ms = start + 10050; current.onNAddInfoReceived(selector(12, 2));
        ms = start + 10060; Sample shown = feed.selectorPreview(ms, 3);
        require(calls == 2, "one retry");
        require(shown == (range == 3 || newDrive ? Sample.D2 : Sample.UNAVAILABLE),
                "between polls: range=" + range + " newDrive=" + newDrive + " live=" + shown);
    }

    private static void deliveredConflict() throws Exception {
        betweenPolls(3, false, true);
        betweenPolls(3, false, false);
        for (int range = 0; range <= 2; range++) {
            betweenPolls(range, false, true);
            betweenPolls(range, true, true);

            begin();
            ms++; current.onNAddInfoReceived(selector(5, 4));
            ms++; FutureTask<Void> pending;
            synchronized (session()) {
                pending = queueSelector(selector(5, 3));
                deliverRange(range);
                feed.updateSelectorPreviewPark(-1);
                feed.retireSelectorPreviewConflict(Float.NaN);
            }
            pending.get(3, TimeUnit.SECONDS);
            current.onNAddInfoReceived(selector(12, 3));
            require(feed.selectorPreview(ms, Float.NaN) == Sample.UNAVAILABLE, "queued Drive survived range " + range);
            current.onNAddInfoReceived(selector(5, 2)); // Same tick, but genuinely after the conflict.
            current.onNAddInfoReceived(selector(12, 2));
            require(feed.selectorPreview(ms, Float.NaN) == Sample.D2, "new Drive after range " + range);
            ms += 250;
        }
        System.out.println("PASS: between-poll P/R/N before TEMP_GAP, queued vs new same-tick Drive");
    }

    private static void queuedDriveAtExpiry() throws Exception {
        for (int range = 0; range <= 2; range++) for (int age : new int[]{499, 500}) {
            begin(); long start = ms;
            ms++; current.onNAddInfoReceived(selector(5, 1));
            ms++; deliverRange(range);
            FutureTask<Void> pending;
            synchronized (session()) {
                ms += age; pending = queueSelector(selector(5, 2));
                ms = start + 502; // The contrary observation has expired by processing time.
                feed.updateSelectorPreviewPark(-1); feed.retireSelectorPreviewConflict(Float.NaN);
            }
            pending.get(3, TimeUnit.SECONDS);
            current.onNAddInfoReceived(selector(12, 2));
            Sample shown = feed.selectorPreview(ms, Float.NaN);
            ms += 250;
            require(shown == (age == 500 ? Sample.D2 : Sample.UNAVAILABLE),
                    "queued Drive age=" + age + " range=" + range + " live=" + shown);
        }
    }

    private static void opposedBetweenDraws() {
        for (int range = 0; range <= 2; range++) for (boolean renew : new boolean[]{false, true}) {
            begin(); long start = ms;
            ms++; temp();
            ms = start + 9700; current.onNAddInfoReceived(selector(5, 3));
            current.onNAddInfoReceived(selector(12, 3));
            require(feed.selectorPreview(ms, 3) == Sample.D3, "qualified before opposing round");
            ms = start + 9800; deliverRange(range);
            ms++; current.onNAddInfoReceived(selector(5, 3));
            ms++; current.onNAddInfoReceived(selector(12, 4));
            if (renew) tick(start + 10001 - ms, true, false);
            // No frame observed the opposed D4. HSCAN D cannot validate it.
            ms = start + 10030; deliverRange(3);
            current.onNAddInfoReceived(selector(12, 2));
            Sample after = feed.selectorPreview(ms, 3);
            current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 1));
            Sample fresh = feed.selectorPreview(ms, 3);
            require(after == Sample.UNAVAILABLE, "unseen opposition=" + range + " renew=" + renew + " live=" + after);
            require(fresh == Sample.D1 && calls == (renew ? 2 : 1), "fresh Drive after unseen opposition");
        }
        System.out.println("PASS: P/R/N oppose new Drive between frames, with and without renewal");
    }

    private static void expect(Sample expected) {
        Sample shown = feed.selectorPreview(ms, Float.NaN);
        require(shown == expected, "live: expected " + expected + " but got " + shown);
    }

    private static void parkVeto() {
        for (int park : new int[]{-1, 0, 1}) for (boolean rescue : new boolean[]{false, true}) {
            begin();
            feed.updateSelectorPreviewPark(ms);
            current.onNAddInfoReceived(selector(0, 0));
            ms += 150;
            if (park <= 0) { // Late delivery, observed earlier than it arrives.
                long at = ms + park;
                ms += 5;
                observe(at, 0);
                feed.updateSelectorPreviewPark(at);
            }
            ms += 10; current.onNAddInfoReceived(selector(5, 3)); current.onNAddInfoReceived(selector(12, 4));
            require(feed.selectorPreview(ms, 0) == Sample.UNAVAILABLE, "Park veto");
            ms += 100; deliverRange(3);
            if (rescue) { current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 2)); }
            expect(rescue ? Sample.D2 : Sample.UNAVAILABLE);
        }
    }

    private static void delayedRange() {
        for (int range : new int[]{1, 2}) for (boolean matched : new boolean[]{false, true}) {
            begin();
            ms += 100; long at = ms;
            ms += 1200; observe(at, range);
            feed.updateSelectorPreviewPark(-1);
            feed.retireSelectorPreviewConflict(range);
            ms = at + 1500; current.onNAddInfoReceived(selector(5, 1));
            ms++; current.onNAddInfoReceived(selector(12, 2));
            expect(Sample.D2);
        }
    }

    private static void factoryDelivery(long at, int range) {
        observe(at, range);
        feed.updateSelectorPreview(ms, range == 0 ? at : -1, range);
    }

    private static void timestampedRange() {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            for (boolean matched : new boolean[]{false, true})
                    for (int range : new int[]{1, 2}) for (int age : new int[]{499, 500, 1500}) {
                android.os.Build.PRODUCT = matched ? PRODUCT : "other";
                android.os.Build.VERSION.INCREMENTAL = BUILD;
                begin();
                ms++; current.onNAddInfoReceived(selector(5, 1));
                ms++; long observed = ms;
                ms += age == 1500 ? 1200 : 250;
                factoryDelivery(observed, range);
                ms = observed + age; current.onNAddInfoReceived(selector(5, 2));
                ms++; current.onNAddInfoReceived(selector(12, 2));
                if (age < 1500) {
                    require(feed.selectorPreview(ms, range) == Sample.UNAVAILABLE,
                            "still visible legacy conflict");
                    ms++; factoryDelivery(ms, 3);
                }
                expect(age < 500 ? Sample.UNAVAILABLE : Sample.D2);
            }
        } finally {
            android.os.Build.PRODUCT = product;
            android.os.Build.VERSION.INCREMENTAL = build;
        }
    }

    private static void lateOpposition() {
        for (int range = 0; range <= 2; range++) for (boolean anotherPaddle : new boolean[]{false, true}) {
            begin();
            long start = ms;
            ms++; current.onNAddInfoReceived(selector(5, 3)); current.onNAddInfoReceived(selector(12, 3));
            ms++; factoryDelivery(start, range); // Published after D3, observed before it.
            ms++; factoryDelivery(ms, 3);
            if (anotherPaddle) current.onNAddInfoReceived(selector(12, 2));
            expect(Sample.UNAVAILABLE);
        }
    }

    private static void splitDelivery() {
        for (int range : new int[]{1, 2}) for (int age : new int[]{499, 500}) {
            begin();
            ms++; current.onNAddInfoReceived(selector(5, 1));
            ms++; long at = ms;
            ms += 100; observe(at, range);
            ms++; feed.updateSelectorPreviewPark(-1);
            ms++; feed.retireSelectorPreviewConflict(range); // A clock tick isn't a new observation.
            ms = at + age; current.onNAddInfoReceived(selector(5, 2));
            ms++; current.onNAddInfoReceived(selector(12, 2));
            ms++; deliverRange(3);
            expect(age < 500 ? Sample.UNAVAILABLE : Sample.D2);
        }
    }

    private static void directConflict() {
        for (boolean further : new boolean[]{false, true}) {
            begin();
            ms++; current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 2));
            ms++;
            require(feed.selectorPreview(ms, 2) == Sample.UNAVAILABLE,
                    "first contrary reading supplied at presentation");
            ms++; deliverRange(3);
            if (further) current.onNAddInfoReceived(selector(12, 1));
            expect(Sample.UNAVAILABLE);
        }
    }

    private static void supersededSequence() throws Exception {
        for (boolean bad : new boolean[]{false, true}) {
            begin(); long start = ms;
            ms++; temp();
            ms = start + 9700; current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 3));
            byte[] first = selector(12, 3);
            if (bad) first[13] = 2;
            FutureTask<Void> earlier, later;
            synchronized (session()) {
                ms += 50; earlier = queueSelector(first);
                ms++; later = queueSelector(selector(12, 3));
                ms++; deliverRange(3); // Both superseded, regardless of which acquires Session first.
            }
            earlier.get(3, TimeUnit.SECONDS); later.get(3, TimeUnit.SECONDS);
            tick(start + 10001 - ms, true, false);
            ms++; current.onNAddInfoReceived(selector(12, 2));
            expect(bad ? Sample.UNAVAILABLE : Sample.D2);
        }
    }

    private static void missingRound() {
        for (int range = 0; range <= 2; range++) for (boolean restart : new boolean[]{false, true}) {
            begin();
            ms += 100; deliverRange(range);
            ms += 50;
            if (restart) { feed.restart(true); Handler.drain(); }
            feed.updateSelectorPreviewPark(-1); // Failed read, not a successful round with a timestamp.
            ms++; current.onNAddInfoReceived(selector(5, 2)); current.onNAddInfoReceived(selector(12, 2));
            ms += 200;
            expect(Sample.D2);
        }
    }

    private static void supersededDisagreement() throws Exception {
        for (boolean retry : new boolean[]{false, true}) for (boolean rebase : new boolean[]{false, true}) {
            begin(); long start = ms;
            ms++; temp();
            ms = start + 9650; current.onNAddInfoReceived(selector(5, 1));
            ms = start + 9700; current.onNAddInfoReceived(selector(12, 3));
            byte[] bad = selector(12, 3); bad[13] = 2;
            FutureTask<Void> pending;
            synchronized (session()) {
                ms = start + 9860; pending = queueSelector(bad);
                ms += 10; deliverRange(3);
            }
            pending.get(3, TimeUnit.SECONDS);
            if (rebase) { ms += 10; current.onNAddInfoReceived(selector(5, 1)); }
            if (retry) tick(start + 10001 - ms, true, false);
            ms = start + 10199; current.onNAddInfoReceived(selector(12, 2));
            boolean eligible = !retry || rebase;
            expect(eligible ? Sample.D2 : Sample.UNAVAILABLE);
        }
    }

    private static Frame movingRange(int raw) {
        Frame f = PerformanceTelemetry.factoryReadings(12,
                java.util.Collections.singletonMap(PerformanceTelemetry.FactoryChannel.SELECTOR, (float) raw), Float.NaN);
        float range = f.get(GEAR_SELECTOR);
        require(raw == 0 ? Float.isNaN(range) : range == (raw == 7 ? 1 : raw == 6 ? 2 : 3), "moving raw " + raw);
        feed.factoryObservation.begin(ms, f);
        feed.updateSelectorPreview(ms, -1, range);
        return f;
    }

    private static void checkPresentation(Frame f, long at, ConfirmedSelector.Readout expected) {
        float range = f.get(GEAR_SELECTOR);
        ConfirmedSelector.Readout base = feed.displaySelector(ms, range, false);
        Sample preview = feed.selectorPreview(ms, range);
        if (base != ConfirmedSelector.Readout.UNAVAILABLE && base.label.equals(preview.label)) preview = Sample.OFF;
        ConfirmedSelector.Readout shown = MyDashData.displayedSelector(base, preview);
        require(shown == expected, "range=" + range + " expected " + expected + " but dashboard showed " + shown);
    }

    private static void opposedLabels() {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            for (boolean matched : new boolean[]{false, true})
                    for (int raw : new int[]{6, 7}) for (boolean draw : new boolean[]{false, true})
                    for (boolean first : new boolean[]{false, true}) {
                android.os.Build.PRODUCT = matched ? PRODUCT : "other";
                android.os.Build.VERSION.INCREMENTAL = BUILD;
                begin();
                if (!first) {
                    ms++; Frame drive = movingRange(5);
                    current.onNAddInfoReceived(selector(5, 1));
                    checkPresentation(drive, ms, ConfirmedSelector.Readout.DRIVE);
                }
                ms += 125; long at = ms; Frame contrary = movingRange(raw);
                ms += 15; current.onNAddInfoReceived(selector(first ? 5 : 8, 3));
                if (draw) checkPresentation(contrary, at, ConfirmedSelector.Readout.UNAVAILABLE);
                if (first) {
                    ms++; current.onNAddInfoReceived(selector(12, 3));
                    checkPresentation(contrary, at, ConfirmedSelector.Readout.UNAVAILABLE);
                }
                ms += 120; Frame released = movingRange(first ? 5 : 0);
                checkPresentation(released, ms, ConfirmedSelector.Readout.UNAVAILABLE);
                ms++; current.onNAddInfoReceived(selector(first ? 5 : 8, 4));
                checkPresentation(released, ms - 1, first ? ConfirmedSelector.Readout.DRIVE : ConfirmedSelector.Readout.M4);
            }
        } finally {
            android.os.Build.PRODUCT = product;
            android.os.Build.VERSION.INCREMENTAL = build;
        }
    }

    private static Object selectorEntry() throws Exception {
        Class<?> listener = current.getClass();
        while (!listener.getSimpleName().equals("ReadListener")) listener = listener.getSuperclass();
        java.lang.reflect.Field field = listener.getDeclaredField("selectorOrder");
        field.setAccessible(true);
        return field.get(current);
    }

    private static void selectorEntryAge() throws Exception {
        for (boolean entry : new boolean[]{true, false}) for (int gap : new int[]{499, 500})
                for (boolean reverse : new boolean[]{false, true}) {
            begin(); long start = ms;
            ms += 100; factoryDelivery(ms, reverse ? 1 : 3);
            ms = start + (reverse ? 100 + gap : 200);
            long at = ms;
            FutureTask<Void> drive;
            synchronized (entry ? selectorEntry() : session()) {
                drive = queueSelector(selector(5, 2));
                ms++; // Cross one tick before processing, not before receipt.
            }
            drive.get(3, TimeUnit.SECONDS);
            if (reverse) { ms++; factoryDelivery(ms, 3); ms++; }
            else ms = at + gap;
            current.onNAddInfoReceived(selector(12, 6));
            boolean eligible = reverse ? gap == 500 : gap == 499;
            expect(eligible ? Sample.D6 : Sample.UNAVAILABLE);
        }
    }

    private static void selectorEntryOrder() throws Exception {
        for (boolean retry : new boolean[]{false, true}) for (boolean rescue : new boolean[]{false, true})
                for (int code : new int[]{0, 6, 7, 8, 12, 255}) {
            begin(); long start = ms;
            ms++; temp();
            ms = start + 9700; current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 3));
            NModeListener original = current;
            byte[] pending = selector(code, 2);
            boolean returnToDrive = code == 12 && !retry;
            if (code == 12 && retry) pending[13] = 3; // A disagreement cannot cross a handoff.
            Sample expected = returnToDrive ? Sample.DRIVE : rescue ? Sample.D6 : Sample.UNAVAILABLE;
            FutureTask<Void> earlier;
            ms += 100;
            synchronized (selectorEntry()) {
                earlier = queueSelector(pending);
                if (returnToDrive || rescue) current.onNAddInfoReceived(selector(5, 4));
                if (retry) tick(start + 10001 - ms, true, false);
                if (!returnToDrive) current.onNAddInfoReceived(selector(12, 6));
                require(feed.selectorPreview(ms, Float.NaN) == expected,
                        "entry evidence lost before release: " + code + " retry=" + retry + " rescue=" + rescue);
            }
            earlier.get(3, TimeUnit.SECONDS);
            expect(expected);
            require((current != original) == retry, "retired callback replaced the winner");
        }
    }

    private static void retiredSelectorDelivery() throws Exception {
        for (boolean retained : new boolean[]{false, true}) {
            begin(); long start = ms;
            NModeListener old = current;
            ms++; temp();
            ms = start + 9700; current.onNAddInfoReceived(selector(5, 1));
            FutureTask<Void> pending;
            synchronized (session()) {
                try {
                    failDetach = retained;
                    tick(start + 10001 - ms, true, false);
                } finally { failDetach = false; }
                require((current == old) == retained, "registration after renewal");
                FutureTask<Void> callback = new FutureTask<>(() -> old.onNAddInfoReceived(selector(7, 0)), null);
                Thread worker = new Thread(callback); worker.start(); awaitBlocked(worker);
                pending = callback;
                current.onNAddInfoReceived(selector(12, 2));
            }
            pending.get(3, TimeUnit.SECONDS);
            expect(retained ? Sample.UNAVAILABLE : Sample.D2);
        }
    }

    private static void invertedSelectorClocks() throws Exception {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            android.os.Build.PRODUCT = PRODUCT;
            android.os.Build.VERSION.INCREMENTAL = BUILD;
            for (int next : new int[]{5, 8, 12}) for (boolean retry : new boolean[]{false, true})
                    for (int gap : new int[]{499, 500}) {
                begin(); long start = ms;
                ms++; temp();
                current.onNAddInfoReceived(selector(0, 0));
                factoryDelivery(ms, 0); feed.observePark(ms);
                ms = start + 9400; movingRange(5);
                ms += 100; current.onNAddInfoReceived(selector(5, 1));
                ms += 50; current.onNAddInfoReceived(selector(12, 3));
                checkPresentation(PerformanceTelemetry.vehicleUnavailable(), -1, ConfirmedSelector.Readout.D3);
                // Replay the samples of two overlapping callbacks in entry order. The first
                // yielded before reading its clock, the second immediately after reading it.
                long secondAt = start + 9650;
                ms = secondAt + 1; current.onNAddInfoReceived(selector(next == 8 ? 8 : 12, 2));
                byte[] later = selector(next == 12 ? 12 : 5, 4);
                if (next == 12) later[13] = 3;
                FutureTask<Void> second;
                synchronized (session()) {
                    ms = secondAt; second = queueSelector(later); ms = secondAt + 1;
                }
                second.get(3, TimeUnit.SECONDS);
                ms = secondAt + 20;
                ConfirmedSelector.Readout expected = next == 12 ? ConfirmedSelector.Readout.UNAVAILABLE
                        : ConfirmedSelector.Readout.DRIVE;
                require(feed.displaySelector(ms, Float.NaN, false) == expected,
                        "main ignored later entry with earlier stamp");
                checkPresentation(PerformanceTelemetry.vehicleUnavailable(), -1, expected);
                if (retry) tick(start + 10001 - ms, true, false);
                ms = secondAt + gap; current.onNAddInfoReceived(selector(12, 6));
                boolean valid = gap == 499 && (next != 12 || !retry);
                expect(valid ? Sample.D6 : Sample.UNAVAILABLE);
            }
        } finally {
            android.os.Build.PRODUCT = product;
            android.os.Build.VERSION.INCREMENTAL = build;
        }
        System.out.println("PASS: inverted selector clocks, original expiry, disagreement and Drive recovery across retry");
    }

    private enum ReturnFence { NONE, MATCHING_POLL, NEWER_ENTRY }

    private static void driveReturn(int first, int lag, int age, boolean retry, ReturnFence fence) throws Exception {
        begin(); long start = ms, driveAt = start + 9500;
        ms++; temp(); current.onNAddInfoReceived(selector(0, 0));
        factoryDelivery(ms, 0); feed.observePark(ms);
        ms = start + 9300; movingRange(5);
        ms += 40; current.onNAddInfoReceived(selector(5, 1));
        ms += 50; current.onNAddInfoReceived(selector(12, 3));
        checkPresentation(movingRange(0), ms, Readout.D3);

        // As in invertedSelectorClocks, replay the two receipt stamps in listener order.
        // A sampled time last. B owns the return, but waits on Session before publication.
        ms = driveAt + lag; current.onNAddInfoReceived(selector(first, 2));
        FutureTask<Void> pending;
        Sample prior;
        long frameAt = driveAt + 490;
        synchronized (session()) {
            ms = driveAt; pending = queueSelector(selector(5, 4));
            ms = driveAt + 350;
            if (fence == ReturnFence.MATCHING_POLL) movingRange(5);
            if (fence == ReturnFence.NEWER_ENTRY) {
                current.onNAddInfoReceived(selector(5, 1)); current.onNAddInfoReceived(selector(12, 8));
            }
            ms = frameAt; movingRange(0);
            Readout base = feed.displaySelector(ms, Float.NaN, false);
            prior = feed.selectorPreview(ms, Float.NaN);
            require(prior == (fence == ReturnFence.NEWER_ENTRY ? Sample.D8 : first == 8 ? Sample.M2 : Sample.D2)
                    && base == (prior == Sample.M2 ? Readout.M2 : Readout.UNAVAILABLE), "prior main/automatic target");
            ms = driveAt + age;
        }
        pending.get(3, TimeUnit.SECONDS);
        Readout afterMain = feed.displaySelector(ms, Float.NaN, false);
        Sample after = feed.selectorPreview(ms, Float.NaN);
        if (retry) tick(start + 10001 - ms, true, false);
        if (retry || age >= 500) ms++;
        current.onNAddInfoReceived(selector(12, 6));
        Sample next = feed.selectorPreview(ms, Float.NaN);
        ms += 250;
        ms += 250; current.onNAddInfoReceived(selector(5, 2)); current.onNAddInfoReceived(selector(12, 7));
        expect(Sample.D7);
        boolean kept = fence != ReturnFence.NONE, eligible = kept || (age == 499 && !retry);
        Sample expected = kept ? prior : age == 499 ? Sample.DRIVE : Sample.UNAVAILABLE;
        require(after == expected && afterMain == (expected == Sample.DRIVE ? Readout.DRIVE : Readout.UNAVAILABLE)
                && next == (eligible ? Sample.D6 : Sample.UNAVAILABLE),
                "Drive age=" + age + " lag=" + lag + " fence=" + fence + " retry=" + retry
                        + " expected=" + expected + " main/auto=" + afterMain + "/" + after + " next=" + next);
    }

    private static void expiredDriveReturns() throws Exception {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            android.os.Build.PRODUCT = PRODUCT; android.os.Build.VERSION.INCREMENTAL = BUILD;
            for (boolean retry : new boolean[]{false, true}) {
                for (ReturnFence fence : new ReturnFence[]{ReturnFence.MATCHING_POLL, ReturnFence.NEWER_ENTRY})
                    driveReturn(12, 50, 500, retry, fence);
                for (int first : new int[]{12, 8}) for (int age : new int[]{499, 500, 501})
                    driveReturn(first, 50, age, retry, ReturnFence.NONE);
                driveReturn(12, 1, 500, retry, ReturnFence.NONE);
            }
        } finally {
            android.os.Build.PRODUCT = product; android.os.Build.VERSION.INCREMENTAL = build;
        }
        System.out.println("PASS: expired Drive retires the previous target, not a newer reading");
    }

    private static void firstAutomaticAfterFallback() {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            for (boolean matched : new boolean[]{false, true}) for (int code : new int[]{5, 8, 6}) {
                android.os.Build.PRODUCT = matched ? PRODUCT : "other";
                android.os.Build.VERSION.INCREMENTAL = BUILD;
                begin();
                ms++; Frame drive = movingRange(5);
                checkPresentation(drive, ms, ConfirmedSelector.Readout.DRIVE);
                ms++; current.onNAddInfoReceived(selector(code, 3));
                ms++; current.onNAddInfoReceived(selector(5, 1)); // Not another presentation.
                ms++; Frame missing = movingRange(0);
                ms++; checkPresentation(missing, ms - 1, ConfirmedSelector.Readout.DRIVE);
            }
        } finally {
            android.os.Build.PRODUCT = product;
            android.os.Build.VERSION.INCREMENTAL = build;
        }
        System.out.println("PASS: first automatic decision can veto but cannot refresh a paired-only presentation");
    }

    private static void opposedMainFallback() throws Exception {
        String product = android.os.Build.PRODUCT, build = android.os.Build.VERSION.INCREMENTAL;
        try {
            android.os.Build.PRODUCT = PRODUCT;
            android.os.Build.VERSION.INCREMENTAL = BUILD;
            for (int raw : new int[]{0, 6, 7}) for (int code : new int[]{5, 8})
                    for (boolean queued : new boolean[]{true, false}) for (boolean releaseFirst : new boolean[]{false, true}) {
                begin(); ms++;
                current.onNAddInfoReceived(selector(0, 0));
                factoryDelivery(ms, 0); feed.observePark(ms);
                require(feed.selectorPreview(ms, 0) == Sample.OFF, "main-only independent Park");
                ms += 125; movingRange(0);
                ms += 125; FutureTask<Void> pending = null;
                synchronized (session()) {
                    if (queued) pending = queueSelector(selector(code, 3));
                    else current.onNAddInfoReceived(selector(code, 3));
                    if (raw == 0) factoryDelivery(ms, 0);
                    else movingRange(raw);
                    if (releaseFirst) movingRange(0);
                }
                if (pending != null) pending.get(3, TimeUnit.SECONDS);
                ms += 125; Frame missing = movingRange(0);
                require(feed.displaySelector(ms, Float.NaN, false) == ConfirmedSelector.Readout.UNAVAILABLE,
                        "opposed main survived range=" + raw + " code=" + code + " queued=" + queued);
                checkPresentation(missing, ms, ConfirmedSelector.Readout.UNAVAILABLE);
                current.onNAddInfoReceived(selector(code, 4));
                checkPresentation(missing, ms, code == 5 ? ConfirmedSelector.Readout.DRIVE : ConfirmedSelector.Readout.M4);
            }
        } finally {
            android.os.Build.PRODUCT = product;
            android.os.Build.VERSION.INCREMENTAL = build;
        }
        System.out.println("PASS: main-only queued and delivered ranges cannot return after opposition and moving zero");
    }

    public static void main(String[] args) throws Exception {
        expiredDriveReturns();
        invertedSelectorClocks();
        opposedMainFallback();
        firstAutomaticAfterFallback();
        retiredSelectorDelivery();
        selectorEntryOrder();
        selectorEntryAge();
        opposedLabels();
        parkVeto();
        delayedRange();
        timestampedRange();
        lateOpposition();
        splitDelivery();
        directConflict();
        supersededSequence();
        missingRound();
        supersededDisagreement();

        selectorArrivalOrder();
        selectorInterruptions();
        queuedDrive();
        deliveredConflict();
        opposedBetweenDraws();
        queuedDriveAtExpiry();
        queuedPaddle();
        paddleRenewal();
        homeDuringTeardown();
        homeTemperatures();
        homeSnapshot();
        manualBoundary();
        pauseRaces();
        motionAfterDelay(499, 2, 1);
        motionAfterDelay(499, 1, 1);
        motionAfterDelay(498, 1, 2);
        motionAfterDelay(500, 0, 1);
        motionAfterDelay(-1, 0, 1);
        begin(); temp(); NModeListener retired = current;
        feed.pause(); Handler.drain(); begin();
        retired.onOilCoolantTemperature(new byte[]{100,100});
        tick(9999,true,false); require(calls==1,"wait for first packet");
        NModeListener first = current;
        tick(1,true,false); require(calls==2 && current!=first,"missing first temperatures after resume");
        require(feed.readings(ms).get(RPM)==1280,"no reset of live RPM");
        first.onOilCoolantTemperature(new byte[]{100,100});
        require(feed.temperatureSamples().oil.state(ms)==UNSEEN,"ignore retired listener");
        tick(19999,true,false); require(calls==2,"backoff");
        tick(1,true,false); tick(40000,true,false); tick(80000,true,false);
        require(calls==4,"bound unsuccessful recovery");
        temp(); require(feed.readings(ms).get(OIL_TEMP)==80,"natural recovery after budget");
        begin(); temp(); tick(10000,true,false);
        require(calls==2 && feed.temperatureSamples().oil.state(ms)==HELD,"gap retries without losing LAST");
        require(Float.isNaN(feed.readings(ms).get(OIL_TEMP)),"held value stays out of recordings");
        tick(20000,true,false); require(feed.temperatureSamples().coolant.state(ms)==STALE,"no lease extension");
        temp(); require(feed.readings(ms).get(COOLANT_TEMP)==87,"live on return");
        begin(); temp();
        for (int i=0;i<90;i++) {
            ms+=1000; current.onOilCoolantTemperature(new byte[]{(byte)255,(byte)180}); tick(0,true,false);
        }
        require(calls==1 && feed.temperatureSamples().oil.state(ms)==STALE && feed.temperatureSamples().coolant.state(ms)==LIVE,
                "partial stream: keep working channel, don't resubscribe for a bad value");
        begin(); tick(60000,false,false); require(calls==1,"no evidence, no loop");
        tick(1,false,true); tick(60000,false,true); require(calls==2,"quiet moving profile gets just one probe");
        begin(); temp(); rpm(); tick(10001,false,true); require(calls==2,"stalled shared stream");
        begin(); ms+=10000; rpm(); feed.maintain(ms,-1); feed.maintain(ms,-1); temp(); Handler.drain();
        require(calls==1,"recheck before renewal");
        ms+=10000; rpm(); feed.maintain(ms,-1); feed.pause(); Handler.drain();
        require(calls==1 && current==null,"pause cancels queued renewal");
        failures=1; begin(); tick(10000,false,false); require(current!=null && calls==2,"transient registration failure");
        denied=true; begin(); tick(90000,false,true); require(current==null && calls==1,"do not retry permission denial");
        String denial = feed.status(feed.readings(ms));
        denied=false; radio.absent=true; begin(); tick(90000,false,true);
        String missing = feed.status(feed.readings(ms));
        require(current==null && calls==0 && denial.contains("access denied") && missing.contains("unavailable"),
                "terminal selector statuses: " + denial + " / " + missing);
        radio.absent=false; denied=true; failDetach=true; begin(); tick(90000,false,true);
        require(calls==1 && current==null,"no retry after denied registration and failed cleanup");
        String failedCleanup = feed.status(feed.readings(ms));
        require(failedCleanup.contains("connection failed"),"failed cleanup without listener: " + failedCleanup);
        denied=false; failDetach=false; begin();
        NModeListener retained = current;
        failDetach=true; tick(10000,true,false); tick(60000,true,false);
        require(calls==1 && current==retained && feed.readings(ms).get(RPM)==1280,"no duplicate on failed unregister");
        failDetach=false; begin(); failures=1;
        NModeListener replaced = current;
        tick(10000,true,false);
        replaced.onOilCoolantTemperature(new byte[]{80,80});
        require(feed.temperatureSamples().oil.state(ms)==UNSEEN,"retired listener cannot publish after fallback");
        require(current!=null && feed.readings(ms).get(RPM)==1280,"restore on failed refresh");
        begin();
        tick(10000,true,false);
        tick(1,true,false); temp();
        current.onGForceDataReceived(new byte[7]);
        current.onNAddInfoReceived(new byte[41]);
        current.onIndividualDriveModeChanged(null);
        com.hkmc.micom.DriveMode m = new com.hkmc.micom.DriveMode();
        current.onIndividualDriveModeChanged(m);
        m.mIsValid=1; m.mDeviceOnStatus=new byte[16]; m.mCurrentDrviceMode=1;
        current.onIndividualDriveModeChanged(m);
        require(calls==2 && feed.temperatureSamples().oil.state(ms)==LIVE,"bad packets do not stop the other readings");
        begin(); temp();
        for (int i=0; i<5; i++) { tick(10000,true,false); temp(); }
        require(calls == 6, "five retries already used");
        tick(12000,true,false); temp();
        require(calls==6,"no more than five retries");
        feed.close(); Handler.drain(); require(current==null,"cleanup");
        System.out.println("PASS: receiver cold start, silence, backoff, partial data, retirement, cancel, errors and no stale promotion");
    }
}
