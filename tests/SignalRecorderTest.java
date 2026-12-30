package one.gendash;

import static one.gendash.GenDashSettingsTest.require;

final class SignalRecorderTest {
    public static final class Car {
        public float getCarSpeed(byte unit) { return 12.5f; }
        public float getLongAccelVal() { return -0.25f; }
        public int getFuelLevel() { return 40; }
        public boolean getVehicleMovement() { return true; }
        public int getSpeedUnit() { throw new IllegalStateException("one failed reading must not stop the rest"); }
        public int getSomethingElse() { throw new AssertionError("only call checked readings"); }
    }

    public static void main(String[] args) throws Exception {
        SignalRecorder.Source source = new SignalRecorder.Source(new Car(), Car.class,
                FactoryGetter.bindRpm(FactoryGetterTest.Can.class, FactoryGetterTest.Can.class));
        String[] names = SignalRecorder.header(source, "test").split("\n")[2].split(",", -1);
        StringBuilder out = new StringBuilder();
        SignalRecorder.row(out, source, 100, "2,000 RPM");
        String[] values = out.toString().trim().split(",", -1);
        require(names.length == values.length && names.length == SignalRecorder.GETTERS.length + 4, "every column lines up");
        require(values[0].equals("100") && values[1].equals("2000 RPM"), "a mark must not add a column");
        java.util.Map<String, String> row = new java.util.HashMap<>();
        for (int i = 0; i < names.length; i++) row.put(names[i], values[i]);
        require(row.get("speed_kmh").equals("12.5") && row.get("getLongAccelVal").equals("-0.25")
                && row.get("getFuelLevel").equals("40") && row.get("getVehicleMovement").equals("1"), "raw values are kept");
        require(row.get("rpm").isEmpty() && row.get("getSpeedUnit").isEmpty() && row.get("getTpmsType").isEmpty(),
                "a missing or failed reading stays blank, not zero");
        for (String name : SignalRecorder.GETTERS) require(!name.contains("set") && !name.contains("request"), name);

        java.io.File file = java.io.File.createTempFile("signals", ".csv");
        boolean[] saved = new boolean[1];
        SignalRecorder[] recorder = new SignalRecorder[1];
        recorder[0] = new SignalRecorder(() -> { recorder[0].mark = "Idle"; return source; }, new java.io.File(file.getPath() + "2"),
                "test", ok -> saved[0] = ok);
        Thread thread = new Thread(recorder[0]);
        thread.start();
        Thread.sleep(350);
        recorder[0].stop();
        thread.join(2000);
        java.io.File result = new java.io.File(file.getPath() + "2");
        require(saved[0] && result.length() > 100, "stopping saves the recording");
        result.delete();
        file.delete();
        System.out.println("GenDash signal recorder columns, marks, blanks and saving passed.");
    }
}
