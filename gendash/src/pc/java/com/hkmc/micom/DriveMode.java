// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package com.hkmc.micom;

/** PC build only. Field names match the factory class, including its spelling. */
public class DriveMode {
    public byte mCurrentDrviceMode;
    public byte mIsValid = 1;
    public volatile byte[] mDeviceOnStatus = new byte[16];

    DriveMode(int mode) { mCurrentDrviceMode = (byte) mode; }
}
