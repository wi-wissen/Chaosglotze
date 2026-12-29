#!/usr/bin/env bash
# Measures how long the main thread needs per frame while moving around, for the last release and for this build.
set -u
OUT=build/tv; mkdir -p "$OUT"; PKG=net.wi7.chaosglotze
curl -sL -o build/last.apk https://github.com/wi-wissen/chaosglotze/releases/latest/download/chaosglotze.apk
frames() { # name keys...
  local name=$1; shift
  adb shell dumpsys gfxinfo $PKG reset > /dev/null
  adb shell "for k in $*; do input keyevent \$k; done"; sleep 1
  adb shell dumpsys gfxinfo $PKG framestats | python3 tools/framestats.py "$name"
  adb exec-out screencap -p > "$OUT/speed_${name// /_}.png"
}
for v in last new; do
  adb uninstall $PKG > /dev/null 2>&1
  [ $v = last ] && adb install build/last.apk > /dev/null || adb install app/build/outputs/apk/release/app-release.apk > /dev/null
  adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 15
  R=DPAD_RIGHT; D=DPAD_DOWN; L=DPAD_LEFT; U=DPAD_UP
  frames "$v home down" $D $D $D $D
  frames "$v home right" $R $R $R $R $R $R $R $R
  frames "$v home right again" $L $L $L $L $R $R $R $R
  adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 8
  adb shell "input keyevent BACK; input keyevent $D; input keyevent $D; input keyevent DPAD_CENTER"; sleep 5
  frames "$v conferences first" $D $D $D $D $D $D $D $D
  frames "$v conferences right" $R $R $R $R $R $R
done | tee "$OUT/speed.txt"
