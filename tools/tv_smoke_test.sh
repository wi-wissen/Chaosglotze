#!/usr/bin/env bash
# Runs on an Android TV emulator: starts the app, plays the first tile and a talk, takes pictures into build/tv.
set -u
OUT=build/tv
mkdir -p "$OUT"
adb logcat -c
adb install -r app/build/outputs/apk/release/app-release.apk
shot() {
  adb exec-out screencap -p > "$OUT/$1.png"
  # Every picture must show the app, otherwise the test would press keys somewhere else and still pass.
  adb shell dumpsys window | grep mCurrentFocus | grep -q net.wi7.chaosglotze || { echo "$1: the app is not in front"; exit 1; }
}
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.6; done; }
playing() { adb shell dumpsys media.audio_flinger 2>/dev/null | grep -c "Standby: no" || true; }

adb shell am start -W -n net.wi7.chaosglotze/.MainActivity
sleep 15; shot 01_home
key DPAD_CENTER; sleep 15; shot 02_first_tile
key DPAD_DOWN; sleep 1; shot 03_first_tile_controls
key BACK BACK; sleep 2; shot 04_back
key DPAD_DOWN DPAD_CENTER; sleep 20; shot 04_second_row
key DPAD_DOWN; shot 04_second_row_controls
# What the second row holds (ReLive or a talk) depends on the time of the year, so start over instead of going back.
adb shell am force-stop net.wi7.chaosglotze; adb shell am start -W -n net.wi7.chaosglotze/.MainActivity; sleep 8
# Rail -> conferences -> newest congress -> first talk -> play
key BACK DPAD_DOWN DPAD_DOWN DPAD_CENTER; sleep 6; shot 05_conferences
key DPAD_CENTER; sleep 6; shot 06_congress
key DPAD_CENTER; sleep 6; shot 07_talk
key DPAD_CENTER; sleep 20; shot 08_talk_playing
key DPAD_RIGHT DPAD_RIGHT; shot 09_seek
sleep 2; adb shell input keyevent --longpress DPAD_RIGHT; shot 09_seek_long
sleep 8; key DPAD_CENTER; shot 10_paused
key DPAD_DOWN DPAD_RIGHT DPAD_RIGHT DPAD_CENTER; sleep 1; shot 11_audio
echo "audio outputs running: $(playing)"
# Only the lines about this app; the pictures end up in a public branch.
adb logcat -d --pid="$(adb shell pidof net.wi7.chaosglotze)" > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
grep -A 25 "net.wi7.chaosglotze" "$OUT/crash.txt" && exit 1
adb shell pidof net.wi7.chaosglotze
