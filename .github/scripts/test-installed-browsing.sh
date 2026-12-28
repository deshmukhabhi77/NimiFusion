#!/usr/bin/env bash
# Synthetic APKs execute only inside an ephemeral CI emulator, never on a user's phone.
set -euo pipefail
mkdir -p build
test -e /dev/kvm
sudo chmod 666 /dev/kvm
printf 'no\n' | avdmanager create avd --force --name nimifusion-browse --package 'system-images;android-35;default;x86_64'
"$ANDROID_HOME/emulator/emulator" -avd nimifusion-browse -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect > build/browsing-emulator.log 2>&1 &
emulator_pid=$!
cleanup() {
  adb logcat -d > build/browsing-logcat.txt 2>&1 || true
  adb emu kill || true
  kill "$emulator_pid" 2>/dev/null || true
}
trap cleanup EXIT
timeout 300 adb wait-for-device
booted=false
for attempt in $(seq 1 120); do
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then booted=true; break; fi
  sleep 2
done
[[ "$booted" == true ]]
adb shell input keyevent 82
for level in 14 16 17; do
  adb install -r -t "nimivue-fixtures/build/outputs/apk/api${level}/debug/nimivue-fixtures-api${level}-debug.apk"
done
bash .github/scripts/nimiflow-gradle.sh :nimivue-runtime:connectedDebugAndroidTest --console=plain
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
PY
