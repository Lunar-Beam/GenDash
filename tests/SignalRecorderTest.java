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

        java.io.File file = java.io.File.createTempFile("signals", ".zip");
        boolean[] saved = new boolean[1];
        SignalRecorder[] recorder = new SignalRecorder[1];
        byte[] sent = new byte[10_000];
        new java.util.Random(1).nextBytes(sent);
        java.io.PipedOutputStream radio = new java.io.PipedOutputStream();
        java.io.PipedInputStream heard = new java.io.PipedInputStream(radio, 20_000);
        radio.write(sent);
        recorder[0] = new SignalRecorder(() -> { recorder[0].mark = "Idle"; return source; }, link(heard), new java.io.File(file.getPath() + "2"),
                "test", ok -> saved[0] = ok);
        Thread thread = new Thread(recorder[0]);
        thread.start();
        Thread.sleep(350);
        recorder[0].stop();
        thread.join(2000);
        java.io.File result = new java.io.File(file.getPath() + "2");
        require(saved[0] && result.length() > 100, "stopping saves the recording");
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(result)) {
            java.io.ByteArrayOutputStream joined = new java.io.ByteArrayOutputStream();
            try (java.io.DataInputStream in = new java.io.DataInputStream(zip.getInputStream(zip.getEntry("messages.bin")))) {
                for (int ms; (ms = nextTime(in)) >= 0;) {
                    require(ms < 2000, "each part keeps its time");
                    byte[] part = new byte[in.readUnsignedShort()];
                    in.readFully(part);
                    joined.write(part);
                }
            }
            require(java.util.Arrays.equals(joined.toByteArray(), sent), "every message byte is kept in order");
            String csv = new java.util.Scanner(zip.getInputStream(zip.getEntry("signals.csv")), "UTF-8").useDelimiter("\\A").next();
            require(csv.contains("message_bytes=10000 dropped=0") && csv.contains(",Idle,"), "the readings are saved beside the messages");
        }
        require(!new java.io.File(file.getPath() + "2.part").exists(), "no half-made file stays behind");

        recorder[0] = new SignalRecorder(() -> source, new CarMessages.Link() {
            @Override public java.io.InputStream open() throws java.io.IOException { throw new java.io.IOException("refused"); }
            @Override public void close() { }
        }, result, "test", ok -> saved[0] = ok);
        saved[0] = false;
        result.delete(); // Windows cannot rename over a file. Android can.
        thread = new Thread(recorder[0]);
        thread.start();
        Thread.sleep(250);
        recorder[0].stop();
        thread.join(2000);
        require(saved[0], "the readings are still saved when the car messages are not available");
        result.delete();
        file.delete();

        // Nobody empties the queue here. The listener must still read everything, or it would hold up the whole radio.
        int[] left = {50_000};
        CarMessages flood = new CarMessages(link(new java.io.InputStream() {
            @Override public int read() { throw new AssertionError(); }
            @Override public int read(byte[] into) { return left[0]-- > 0 ? 264 : -1; }
        }), System.nanoTime());
        thread = new Thread(flood);
        thread.start();
        thread.join(5000);
        require(!thread.isAlive() && flood.received == 50_000L * 264 && flood.dropped > 0, "a full queue drops messages and never waits");

        java.io.PipedInputStream silent = new java.io.PipedInputStream(new java.io.PipedOutputStream());
        boolean[] hungUp = new boolean[1];
        CarMessages idle = new CarMessages(new CarMessages.Link() {
            @Override public java.io.InputStream open() { return silent; }
            @Override public void close() { hungUp[0] = true; }
        }, System.nanoTime());
        idle.close();
        thread = new Thread(idle);
        thread.start();
        thread.join(2000);
        require(!thread.isAlive() && hungUp[0], "a recorder that stopped early never starts listening");
        System.out.println("GenDash signal recorder columns, marks, blanks, car messages and saving passed.");
    }

    private static CarMessages.Link link(java.io.InputStream in) {
        return new CarMessages.Link() {
            @Override public java.io.InputStream open() { return in; }
            @Override public void close() throws java.io.IOException { in.close(); }
        };
    }

    private static int nextTime(java.io.DataInputStream in) throws java.io.IOException {
        try { return in.readInt(); }
        catch (java.io.EOFException end) { return -1; }
    }
}
