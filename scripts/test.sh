#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
. ./scripts/toolchain.sh
require_jdk "$javac" "$java"
mkdir -p build
work="$(mktemp -d build/test.XXXXXX)"
trap 'rm -rf -- "$work"' EXIT
src=gendash/src/main/java/one/gendash
suites=(LivePollPaceTest PerformanceTelemetryTest GenDashSettingsTest CustomLookTest RpmRedlineTest GenDashLogTest GForceTest CarValuesTest AccelerationTimerTest
        DashboardLayoutTest RunReviewTest BoostReferenceTest SignalHealthTest FeedHealthTest VolunteerHealthTest DeepInventoryTest AdvancedV9Test AdvancedV8Test AdvancedV7Test AdvancedV6Test AdvancedV5Test AdvancedV4Test AdvancedV3Test AdvancedV2Test TemperatureSamplesTest
        FactoryGetterTest SignalRecorderTest ParkingBrakeLampTest ShiftLightTest ShiftPatternTest ConfirmedSelectorTest SelectorPreviewTest GearFeedbackTest
        GearUsbExportTest SupportAttachmentsTest LiveGraphWindowTest GraphViewportTest ShiftLabTest
        GarageProfilesTest MyDashLayoutTest MyDashDraftTest MyDashDataTest SteeringVisualTest LookCodeTest DashPresetTest AdvancedLogTest DriveModeLinkTest RadioSnapshotTest DashboardPagesTest SimCarTest)
inputs=(gendash/src/pc/java/one/gendash/SimCar.java)
for suite in "${suites[@]}"; do inputs+=("tests/$suite.java"); done
"$javac" -encoding UTF-8 --release 8 -d "$work" \
    "$src"/{LivePollPace,FeedRecovery,PerformanceTelemetry,PerformanceHistory,DashboardUnits,DashboardTheme,DashboardPalette,CustomLook,RpmRedline,Timeline,SessionLog,Recording,GForceSignal,AccelerationTimer,DashboardLayout,RunHistory,TraceAlignment,BoostReference,SignalHealth,FeedHealth,TemperatureSamples,FactoryGetter,ParkingBrakeLamp,ShiftLight,ShiftPattern,ShiftLab,ConfirmedSelector,SelectorPreview,GearFeedback,LogNotes,GearReportStore,GearUsbExport,SupportAttachments,LiveGraphWindow,GraphViewport,DashTime,GarageProfiles,MyDashLayout,MyDashDraft,MyDashData,SteeringVisual,LookCode,DashPreset,SignalInventory,VehicleDiscovery,HscanEvidence,PacketChanges,DeepInventory,SignalActivity,ComparisonEvidence,CaptureCandidates,CaptureCoverage,CaptureEvidence,UnifiedEvidence,AdvancedTrace,VolunteerHealth,AdvancedLog,DriveModeLink,RadioSnapshot,DashboardPages,CarMessages,CarValues,SignalRecorder}.java \
    "${inputs[@]}"
for suite in "${suites[@]}"; do "$java" -cp "$work" "one.gendash.$suite"; done
printf 'PASS: %s GenDash JVM suites.\n' "${#suites[@]}"
bash scripts/test-receiver.sh
for suite in battery_recording dashboard_header drag_actions mode_exit mydash_integration package_compat unified_logs; do python3 "tests/test_$suite.py"; done
