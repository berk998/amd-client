#!/bin/sh
# aapt2 из Gradle-кэша собран под x86_64; запускаем через qemu с amd64-sysroot.
unset LD_PRELOAD
exec /usr/bin/qemu-x86_64 -L /tmp/x86root \
  /root/.gradle/caches/8.9/transforms/ab9ec63ae1d1101c47ac5981824decdc/transformed/aapt2-8.7.3-12006047-linux/aapt2 "$@"
