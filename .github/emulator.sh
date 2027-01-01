#!/usr/bin/env bash
set -e
mkdir -p screens
# APK release (diperkecil R8) harus bisa dipasang dan dibuka tanpa crash.
adb install IslandX-Neo-1.6.0.apk
adb logcat -c || true
adb shell am start -W -n com.notchly.dynamicisland/com.notchly.dynamicisland.app.MainActivity
sleep 8
adb shell pidof com.notchly.dynamicisland || { adb logcat -d | grep -A30 'FATAL EXCEPTION'; exit 1; }
adb uninstall com.notchly.dynamicisland
status=0
gradle :app:connectedDebugAndroidTest --no-daemon --stacktrace || status=$?
adb shell 'ls /data/local/tmp/notchly-*.png' | tr -d '\r' | while read -r f; do adb pull "$f" screens/ < /dev/null; done
[ $status -eq 0 ] || adb logcat -d | grep -E -A30 'FATAL EXCEPTION|TestRunner' | tail -150
adb logcat -d -s NOTCHLYGFX | tail -40
# Lembar ringkas tangkapan layar, dicetak ke log agar bisa diperiksa tanpa mengunduh artefak.
if command -v montage >/dev/null && ls screens/*.png >/dev/null 2>&1; then
  # Hanya tangkapan island: bagian atas layar, ukuran setengah.
  mkdir -p top
  for f in screens/*-0[4-9]*.png screens/*-1[0-9]-*.png screens/*-20-*.png; do [ -f "$f" ] && convert "$f" -crop 100%x30%+0+0 +repage "top/$(basename "$f")"; done
  montage -label %t top/*.png -tile 2x -geometry 420x+4+4 -quality 75 sheet.jpg
  echo SHEET_BEGIN; base64 -w 200 sheet.jpg; echo SHEET_END
  montage -label %t screens/*-0[23]-*.png -tile 4x -geometry 270x+4+4 -quality 70 pages.jpg
  echo PAGES_BEGIN; base64 -w 200 pages.jpg; echo PAGES_END
fi
exit $status
