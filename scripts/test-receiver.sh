#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
. ./scripts/toolchain.sh
require_jdk "$javac" "$java"
mkdir -p build
out="$(mktemp -d build/receiver.XXXXXX)"
trap 'rm -rf -- "$out"' EXIT
src=gendash/src/main/java/one/gendash
"$javac" -encoding UTF-8 --release 8 -d "$out" -sourcepath tests/receiver:gendash/src/main/java:gendash/src/compile-stubs/java \
  "$src/FactoryNModeFeed.java" "$src/PerformanceTelemetry.java" tests/receiver/RecoveryTest.java \
  tests/receiver/ModeResumeTest.java tests/receiver/BatteryChargeTest.java tests/receiver/ManualGearEstimateOrderTest.java
"$java" -cp "$out" one.gendash.RecoveryTest
"$java" -cp "$out" one.gendash.ModeResumeTest
"$java" -cp "$out" one.gendash.BatteryChargeTest
"$java" -cp "$out" one.gendash.ManualGearEstimateOrderTest
