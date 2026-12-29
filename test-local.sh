#!/bin/sh
# Локальный прогон юнит-тестов под Arch ARM + proot.
# Robolectric 4.x требует Linux x86_64, поэтому здесь гоняются быстрые JVM-тесты;
# полный набор (включая Robolectric) прогоняется в GitHub Actions.
set -e
cd "$(dirname "$0")"
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
OVERRIDE=""
if [ -x ./aapt2-qemu/aapt2 ]; then
  OVERRIDE="-Pandroid.aapt2FromMavenOverride=$(pwd)/aapt2-qemu/aapt2"
fi
./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon $OVERRIDE "$@"
