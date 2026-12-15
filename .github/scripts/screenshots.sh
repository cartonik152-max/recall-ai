#!/usr/bin/env bash
# Runs inside the emulator (android-emulator-runner). Installs the debug app + test APK,
# runs the screenshot tour, and pulls the PNGs into ../shots/$DEVICE.
set -u
cd android
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant app.recallai.study.debug android.permission.RECORD_AUDIO || true
# Hide flaky emulator "isn't responding" dialogs so they do not swallow test input.
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global anr_show_background 0 || true
adb shell am instrument -w -e class com.recallai.app.ScreenshotTour \
  app.recallai.study.debug.test/androidx.test.runner.AndroidJUnitRunner | tee ../instrument.txt
mkdir -p "../shots/$DEVICE"
adb pull /sdcard/Android/data/app.recallai.study.debug/files/screenshots/. "../shots/$DEVICE/" || true
adb logcat -d -t 400 '*:E' > "../shots/$DEVICE/logcat-errors.txt" || true
cp ../instrument.txt "../shots/$DEVICE/instrument.txt"
ls -la "../shots/$DEVICE"
