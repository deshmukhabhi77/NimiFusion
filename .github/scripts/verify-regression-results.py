"""Fail closed if any required regression class did not actually run."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

expected = {
    "com.dhiyugata.nimifusion.playback.PlaybackResolverTest": 16,
    "com.dhiyugata.nimifusion.playback.StreamHeaderPolicyTest": 6,
    "com.dhiyugata.nimifusion.runtime.NimivueBrowserTest": 12,
    "com.dhiyugata.nimifusion.stores.StoreIndexTest": 12,
    "com.dhiyugata.nimifusion.stores.StoreCatalogTest": 7,
    "com.dhiyugata.nimifusion.stores.StorePolicyTest": 9,
    "com.dhiyugata.nimifusion.stores.StoreHttpTest": 5,
    "com.dhiyugata.nimifusion.stores.ArtifactStagerTest": 10,
    "com.dhiyugata.nimifusion.sourceapi.SourceCompatibilityTest": 8,
    "com.dhiyugata.nimifusion.sourceapi.VideoBinaryCompatibilityTest": 3,
    "com.dhiyugata.nimifusion.sourceapi.NetworkBridgeTest": 3,
    "com.dhiyugata.nimifusion.runtime.ExtensionPolicyTest": 8,
    "com.dhiyugata.nimifusion.runtime.SourceFactoryTest": 3,
    "com.lagradost.cloudstream3.utils.NimiFusionFoundationTest": 3,
    "com.lagradost.cloudstream3.ui.player.DecoderRecoveryPolicyTest": 5,
    "com.lagradost.cloudstream3.ui.ExtensionHealthTest": 6,
    "com.lagradost.cloudstream3.utils.NimiEnginePolicyTest": 5,
    "com.lagradost.cloudstream3.utils.NimiflowUpdateSecurityTest": 11,
    "com.lagradost.cloudstream3.ui.APIRepositoryObserverTest": 3,
    "com.lagradost.cloudstream3.ui.settings.SettingsDashboardLayoutTest": 3,
    "com.lagradost.cloudstream3.ui.NimiflowOrbNavigationTest": 3,
    "com.lagradost.cloudstream3.ui.home.OrbCinemaGeometryTest": 4,
}
observed = {name: set() for name in expected}
bad = []
paths = [path for module in ("app", "nimivue-source-api", "nimivue-runtime", "nimivue-stores", "nimivue-playback")
         for path in Path(module, "build/test-results").rglob("TEST-*.xml")]
for path in paths:
    root = ET.parse(path).getroot()
    for case in root.iter("testcase"):
        cls = case.get("classname", "")
        if cls not in expected:
            continue
        name = case.get("name", "")
        if any(case.find(kind) is not None for kind in ("failure", "error", "skipped")):
            bad.append(f"{cls}.{name}")
        else:
            observed[cls].add(name)
for cls, minimum in expected.items():
    print(f"{cls}: {len(observed[cls])} passed, required at least {minimum}")
    if len(observed[cls]) < minimum:
        bad.append(f"{cls}: required tests absent")
if bad:
    print("Regression gate failed: " + "; ".join(bad), file=sys.stderr)
    sys.exit(1)
print("All required regression classes executed successfully.")

