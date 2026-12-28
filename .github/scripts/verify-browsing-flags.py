"""Verify opt-in preview execution cannot enable the release backend or updater."""
from pathlib import Path
import re

for variant, expected in (("debug", "true"), ("release", "false")):
    path = Path(f"app/build/generated/source/buildConfig/stable/{variant}/com/lagradost/cloudstream3/BuildConfig.java")
    source = path.read_text()
    assert re.search(rf"boolean NIMIVUE_EXTENSIONS_ENABLED = {expected};", source), path
    assert "boolean APP_UPDATES_ENABLED = false;" in source, path
print("Experimental debug browsing enabled; release browsing and all OTA channels remain disabled.")
