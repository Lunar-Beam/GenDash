#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
. ./scripts/toolchain.sh
require_jdk "$javac" "$java"
mkdir -p build
out="$(mktemp -d build/receiver.XXXXXX)"
trap 'rm -rf -- "$out"' EXIT
src=gendash/src/main/java/one/gendash
case "$(uname -s)" in MINGW*|MSYS*) s=";" ;; *) s=: ;; esac # Java separates paths with ; on Windows.
"$javac" -encoding UTF-8 --release 8 -d "$out" -sourcepath "tests/receiver${s}gendash/src/main/java${s}gendash/src/compile-stubs/java" \
  "$src/FactoryEngineFeed.java" "$src/PerformanceTelemetry.java" tests/receiver/RecoveryTest.java \
  tests/receiver/ModeResumeTest.java tests/receiver/BatteryChargeTest.java
"$java" -cp "$out" one.gendash.RecoveryTest
"$java" -cp "$out" one.gendash.ModeResumeTest
"$java" -cp "$out" one.gendash.BatteryChargeTest
