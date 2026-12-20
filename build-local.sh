#!/bin/sh
# Локальная сборка под Arch ARM + proot.
# aapt2 из Gradle-кэша x86_64 — запускаем через qemu с sysroot /tmp/x86root
# (см. README, раздел «Локальная сборка под proot»).
set -e
cd "$(dirname "$0")"
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
OVERRIDE=""
if [ -x ./aapt2-qemu/aapt2 ]; then
  OVERRIDE="-Pandroid.aapt2FromMavenOverride=$(pwd)/aapt2-qemu/aapt2"
fi
./gradlew assembleDebug --no-daemon $OVERRIDE "$@"
echo "APK: $(pwd)/app/build/outputs/apk/debug/app-debug.apk"
