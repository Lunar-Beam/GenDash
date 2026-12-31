package one.gendash;

public final class DriveModeLinkTest {
    private static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }

    public static void main(String[] args) {
        DriveModeLink startup = new DriveModeLink(1_000_000L);
        check(startup.current() == null && startup.needsRead(), "startup is unknown, not Normal");
        startup.snapshot(1, 2_000_000L, 502);
        startup.snapshot(0, 600_000_000L, 599);
        startup.snapshot(15, 601_000_000L, 601);
        check(startup.current() == null, "reject delayed, future and unknown startup values");
        startup.snapshot(3, 605_000_000L, 610);
        check(startup.current() == DriveModeLink.Mode.SPORT_PLUS && !startup.needsRead(), "valid manager reading initializes the badge");
        startup.report(2, 604_000_000L);
        startup.snapshot(1, 612_000_000L, 612);
        check(startup.current() == DriveModeLink.Mode.ECO, "concurrent real event beats startup query");

        DriveModeLink link = new DriveModeLink(50_000_000L);
        link.report(1, 49_999_999L);
        link.report(0, 50_000_000L);
        check(link.current() == null, "events from before this session do not count");
        int[] raw = {0, 1, 2, 3, 4, 5, 7};
        String[] titles = {"Comfort", "Sport", "Eco", "Sport+", "Custom", "Smart", "Snow"};
        for (int i = 0; i < raw.length; i++) {
            link.report(raw[i], (100 + i) * 1_000_000L);
            check(link.current().title.equals(titles[i]), titles[i]);
        }
        link.report(6, 105_999_999L);
        check(link.current() == DriveModeLink.Mode.SNOW, "delayed receipt cannot roll back");
        link.report(1, 106_000_001L);
        check(link.current() == DriveModeLink.Mode.SPORT, "same millisecond, newer receipt");
        // The G70 reports one change, then only placeholders or nothing at all.
        for (long s = 1; s <= 7200; s++) link.report(s % 2 == 0 ? 15 : -1, s * 1_000_000_000L);
        check(link.current() == DriveModeLink.Mode.SPORT, "two hours without a change keep the last mode");
        link.report(0, 7200_000_000_000L);
        check(link.current() == DriveModeLink.Mode.SPORT, "an event must be newer than the last placeholder");
        link.report(0, 7201_000_000_000L);
        check(link.current() == DriveModeLink.Mode.NORMAL, "a real change replaces it at once");

        for (int i = -1; i <= 255; i++) {
            boolean known = false;
            for (int code : raw) known |= i == code;
            check((DriveModeLink.Mode.decode(i) != null) == known, "unknown code " + i);
        }
        for (DriveModeLink.Mode mode : DriveModeLink.Mode.values()) check(DriveModeLink.Mode.restore(mode.name()) == mode, "saved mode");
        check(DriveModeLink.Mode.restore(null) == null && DriveModeLink.Mode.restore("CUSTOM_2") == null, "nothing saved, or a mode this car does not have");
        System.out.println("PASS: exact factory mode map, startup, receipt ordering, and the last mode stays.");
    }
}
