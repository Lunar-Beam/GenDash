package one.gendash;

import static one.gendash.GenDashSettingsTest.require;

/** Engine signal check only looks at names. The fixtures fail if anything is called or initialized. */
final class SignalInventoryTest {
    public static final class Probe {
        static { if (System.nanoTime() != 0) throw new AssertionError("initialized a vehicle class"); }
        public void getDtcList() { throw new AssertionError("called"); }
        public void getDefaultCode() { throw new AssertionError("called"); }
        public void onDiagnosticTroubleCodes() {}
        public void getKnockRetard() {}
        public void isMILOn() {}
        public void getBoostTarget() {}
        public void getTPMSPressure() {}
        public void getFuelLevel() {}
        public void getBatteryVoltage() {}
        public void getLTFT_B1() {}
        public void onStftChanged() {}
        public void getIAT() {}
        public void getInletAirTemperature() {}
        public void getAmbientAirTemp() {}
        public void onIntakeAirTemp() {}
        public void getLongTermFuelTrim() {}
        public void getShortTermFuelTrim() {}
        public void getAndClearDtc() {}
        public void getFuelTrimVIN() {}
        public void getLocationIAT() {}
        public void getTcuTemp() {}
        public void getClusterWarning() {}
        public void getGPSFuelPosition() {}
        public void getVIN() {}
        public void clearDtc() {}
        public void requestDiagnosis() {}
        public void getAndResetFault() {}
        public void onWriteDtc() {}
        public void getFuelLevel(int i) {}
    }
    public static final class ObdProbe {
        static { if (System.nanoTime() != 0) throw new AssertionError("initialized OBD fixture"); }
        public int getOBD2PidValue(int pid) { throw new AssertionError("called"); }
        public void onMode_01_Data() { throw new AssertionError("called"); }
        public void readPIDData() { throw new AssertionError("called"); }
        private void getOBDData() {}
        public void getPid() {}
        public void getRapidData() {}
        public void getAppIdValue() {}
        public void getProcessPidData() {}
        public void getPIDController() {}
        public void getMode01Control() {}
        public void getOBDDataAndSet() {}
        public void getOBDReadWriteData() {}
        public void onOBDDataRequest() {}
        public void getOBDSecurityAccess() {}
        public void getOBDDataToken() {}
        public void getOBDVINData() {}
        public void getOBDVIN_DTC() {}
        public void onSetSTFT() {}
        public void getOBDSetFaultCode() {}
    }
    public static final class PidProbe {
        static { if (System.nanoTime() != 0) throw new AssertionError("initialized PID fixture"); }
        public void getService01Pid06() {}
        public void getOBDLiveData() {}
        public void onOBDIIDataReceived() {}
        public void getSupportedPIDs() {}
        public void hasOBDDataAccess() {}
        public void getPIDValue() {}
        public void getPID_0F_Value() {}
        public void onMode01Response() {}
        public void onObdSupportedPidList() {}
        public void getMode02Data() {}
        public void getMode010Data() {}
        public void onOBDDtc() {}
        public void readFuelLevel() {}
        public void getSHRTFT1() {}
        public void getECU_STFT_B1() {}
        public void onLONGFT_1() {}
        public void readOBD_IAT() {}
        public void getShortFT_B1() {}
        public void getOBD2_LONGFT1() {}
        public void getOBDFuelLevel() {}
        public void getMode01FuelEconomy() {}
        public void getOBD2AmbientAirTemp() {}
        public void getPIDControllerVoltage() {}
        public void getAndSetSTFT() {}
        public void getLTFTSecurityAccess() {}
        public void onOBDKeySTFT() {}
        public void getOBDReadWriteFuelTrim() {}
    }

    private static SignalInventory.EngineNames names(Class<?> fixture) {
        SignalInventory.EngineNames names = new SignalInventory.EngineNames();
        SignalInventory.inspect(fixture.getClassLoader(), fixture.getName(), names, "HSCAN");
        return names;
    }

    public static void main(String[] args) {
        SignalInventory.EngineNames engine = names(Probe.class);
        require(engine.visible == 1 && engine.result(0).contains("getLTFT_B1") && engine.result(0).contains("getLongTermFuelTrim"), "long trim aliases");
        require(engine.result(1).contains("onStftChanged") && engine.result(1).contains("getShortTermFuelTrim"), "short trim aliases");
        require(engine.result(2).contains("getIAT") && engine.result(2).contains("onIntakeAirTemp") && engine.result(2).contains("getInletAirTemperature"), "intake aliases");
        require(engine.result(3).contains("getDtcList") && engine.result(3).contains("onDiagnosticTroubleCodes")
                && !engine.result(3).contains("getDefaultCode"), "fault code lists, not a default code");
        require(engine.result(5).contains("getFuelLevel"), "fuel level on its own row");
        for (int i = 0; i < 4; i++) require(!engine.result(i).matches(".*(GPS|VIN|Location|[Cc]lear|[Ww]rite|Reset|MIL|FuelLevel|Ambient|ClusterWarning).*"), "no private or control names");
        SignalInventory.EngineNames channels = names(PidProbe.class);
        require(channels.result(0).equals("Candidate: HSCAN.getOBD2_LONGFT1, HSCAN.onLONGFT_1"), "long fuel trim only");
        require(channels.result(1).equals("Candidate: HSCAN.getECU_STFT_B1, HSCAN.getSHRTFT1, HSCAN.getShortFT_B1"), "short fuel trim only");
        require(channels.result(2).equals("Candidate: HSCAN.readOBD_IAT"), "IAT only, not ambient air");
        require(channels.result(3).equals("Candidate: HSCAN.onOBDDtc"), "not a Service 01 PID");
        require(channels.result(4).endsWith("HSCAN.getPID_0F_Value …"), "a short list");
        SignalInventory.EngineNames access = names(ObdProbe.class);
        require(access.result(4).equals("Candidate: HSCAN.getOBD2PidValue, HSCAN.onMode_01_Data, HSCAN.readPIDData"), "public OBD data names");
        for (int i = 0; i < 4; i++) require(access.result(i).equals("No matching name"), "data access is not a channel or fault code");
        SignalInventory.EngineNames none = SignalInventory.engineNames(SignalInventoryTest.class.getClassLoader());
        require(none.visible == 0 && none.result(0).equals("No interface visible"), "no factory classes");
        SignalInventory.inspect(null, "java.lang.Object", none, "Object");
        require(none.visible == 1 && none.result(3).equals("No matching name"), "visible, nothing relevant");
        System.out.println("PASS: Engine signal check names, without calls.");
    }
}
