// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

/** PC build only. Same callbacks as the compile-only declaration in compile-stubs. */
public class NModeListener {
    public void onPowerTorqueTurboBoostReceived(byte[] packet) {}
    public void onGForceDataReceived(byte[] packet) {}
    public void onOilCoolantTemperature(byte[] packet) {}
    public void onNAddInfoReceived(byte[] packet) {}
    public void onIndividualDriveModeChanged(DriveMode mode) {}
}
