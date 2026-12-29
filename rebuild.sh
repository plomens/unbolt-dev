#!/data/data/com.termux/files/usr/bin/bash
set -e
cd ~/unbolt-dev
./gradlew assembleDebug
su -c 'cp /data/data/com.termux/files/home/unbolt-dev/app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/unbolt-dev.apk && pm install -r /data/local/tmp/unbolt-dev.apk && rm -f /data/local/tmp/unbolt-dev.apk && am force-stop com.unbolt.dev && am start -n com.unbolt.dev/.MainActivity'
