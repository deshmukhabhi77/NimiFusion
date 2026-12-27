"""Verify the built app's identity/isolation and unchanged native payload."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument("apk", type=Path)
parser.add_argument("--debug", action="store_true")
parser.add_argument("--output", type=Path, required=True)
args = parser.parse_args()
tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"

def run(*cmd):
    return subprocess.check_output([str(c) for c in cmd], text=True)

package = "com.dhiyugata.nimifusion" + (".debug" if args.debug else "")
label = "NimiFusion Debug" if args.debug else "NimiFusion"
badging = run(tools / "aapt", "dump", "badging", args.apk)
identity = next(line for line in badging.splitlines() if line.startswith("package:"))
assert f"name='{package}'" in identity, identity
assert "versionCode='1'" in identity and "versionName='0.1.0-alpha01'" in identity
assert f"application-label:'{label}'" in badging
manifest = run(tools / "aapt", "dump", "xmltree", args.apk, "AndroidManifest.xml")
authorities = re.findall(r'android:authorities\([^)]*\)="([^"]+)"', manifest)
assert package + ".provider" in authorities, authorities
assert all(a.startswith(package + ".") for a in authorities), authorities
assert f'"{package}.downloadedplayer"' in manifest
assert "com.lagradost.cloudstream3.MainActivity" in manifest
run(tools / "zipalign", "-c", "-P", "16", "4", args.apk)
signature = subprocess.run([str(tools / "apksigner"), "verify", str(args.apk)], capture_output=True)
if args.debug:
    assert signature.returncode == 0, "Debug candidate must be signed"
else:
    assert signature.returncode != 0, "CI must not sign release APKs"
baseline = json.loads(Path("docs/nimifusion/baseline-native-libraries.json").read_text())
expected = {item["path"]: item["sha256"] for item in baseline}
with zipfile.ZipFile(args.apk) as archive:
    actual = {name: hashlib.sha256(archive.read(name)).hexdigest()
              for name in archive.namelist() if name.startswith("lib/") and name.endswith(".so")}
assert actual == expected, "Native entries differ from the reviewed baseline"
result = {"package": package, "label": label, "version_code": 1,
          "version_name": "0.1.0-alpha01", "debug": args.debug,
          "size_bytes": args.apk.stat().st_size,
          "sha256": hashlib.sha256(args.apk.read_bytes()).hexdigest(),
          "provider_authorities": authorities, "native_entries_unchanged": len(actual),
          "zip_alignment_16k_passed": True}
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text(json.dumps(result, indent=2) + "\n")
print(json.dumps(result, indent=2))
