#!/usr/bin/env bash
# Runs inside the emulator (android-emulator-runner). Installs the debug app + test APK,
# runs the screenshot tour, and pulls the PNGs into ../shots/$DEVICE.
set -u
cd android
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant com.recallai.app.debug android.permission.RECORD_AUDIO || true
adb shell am instrument -w -e class com.recallai.app.ScreenshotTour \
  com.recallai.app.debug.test/androidx.test.runner.AndroidJUnitRunner | tee ../instrument.txt
mkdir -p "../shots/$DEVICE"
adb pull /sdcard/Android/data/com.recallai.app.debug/files/screenshots/. "../shots/$DEVICE/" || true
adb logcat -d -t 400 '*:E' > "../shots/$DEVICE/logcat-errors.txt" || true
cp ../instrument.txt "../shots/$DEVICE/instrument.txt"
ls -la "../shots/$DEVICE"
