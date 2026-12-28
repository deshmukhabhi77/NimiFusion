#!/usr/bin/env bash
# Synthetic APKs execute only inside an ephemeral CI emulator, never on a user's phone.
set -euo pipefail
mkdir -p build
test -e /dev/kvm
sudo chmod 666 /dev/kvm
# avdmanager and emulator must use the same directory across SDK tool versions.
export ANDROID_AVD_HOME="${RUNNER_TEMP:-/tmp}/nimifusion-avd"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd --force --name nimifusion-browse --path "$ANDROID_AVD_HOME/nimifusion-browse.avd" --package 'system-images;android-35;default;x86_64'
test -s "$ANDROID_AVD_HOME/nimifusion-browse.ini"
"$ANDROID_HOME/emulator/emulator" -avd nimifusion-browse -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect > build/browsing-emulator.log 2>&1 &
emulator_pid=$!
cleanup() {
  timeout 15 adb logcat -d > build/browsing-logcat.txt 2>&1 || true
  timeout 10 adb emu kill || true
  kill "$emulator_pid" 2>/dev/null || true
}
trap cleanup EXIT
sleep 2
if ! kill -0 "$emulator_pid" 2>/dev/null; then tail -80 build/browsing-emulator.log; exit 1; fi
timeout 300 adb wait-for-device
booted=false
for attempt in $(seq 1 120); do
  if ! kill -0 "$emulator_pid" 2>/dev/null; then tail -80 build/browsing-emulator.log; exit 1; fi
  if [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then booted=true; break; fi
  sleep 2
done
[[ "$booted" == true ]]
echo 'AOSP boot completed; installing synthetic fixtures.'
timeout 30 adb shell input keyevent 82
for level in 14 16 17; do
  timeout 90 adb install -r -t "nimivue-fixtures/build/outputs/apk/api${level}/debug/nimivue-fixtures-api${level}-debug.apk"
done
timeout 900 bash .github/scripts/nimiflow-gradle.sh :nimivue-runtime:connectedDebugAndroidTest --console=plain
timeout 900 bash .github/scripts/nimiflow-gradle.sh :nimivue-playback:connectedDebugAndroidTest --console=plain
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
expected = {'installedApi14', 'installedApi16', 'installedApi17'}
passed = set()
for path in Path('nimivue-runtime/build/outputs/androidTest-results').rglob('TEST-*.xml'):
    for case in ET.parse(path).getroot().iter('testcase'):
        if case.get('classname') == 'com.dhiyugata.nimifusion.runtime.InstalledBrowsingTest':
            assert all(case.find(kind) is None for kind in ('failure', 'error', 'skipped')), ET.tostring(case)
            passed.add(case.get('name'))
assert expected <= passed, f'Installed APK tests missing: {expected - passed}'
print('Installed API 14, 16, 17 fixture browsing and trust checks passed.')
expected_playback = {'api14Mp4WithSubtitlesAudioCookiesAndSeek', 'api16HlsWithHeadersCookiesAndSeek', 'api17DashWithHeadersCookiesAndSeek', 'redirectedRequestsDoNotLeakExplicitCredentials'}
passed = set()
for path in Path('nimivue-playback/build/outputs/androidTest-results').rglob('TEST-*.xml'):
    for case in ET.parse(path).getroot().iter('testcase'):
        if case.get('classname') == 'com.dhiyugata.nimifusion.playback.MediaPlaybackTest':
            assert all(case.find(kind) is None for kind in ('failure', 'error', 'skipped')), ET.tostring(case)
            passed.add(case.get('name'))
assert expected_playback <= passed, f'Media playback tests missing: {expected_playback - passed}'
print('MP4/HLS/DASH decoding, seek, sidecars, cookies, headers and redirect checks passed.')
PY
