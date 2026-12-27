"""Preserve legacy repository deep-link destinations while adding the two-system settings chooser."""
from pathlib import Path
import xml.etree.ElementTree as ET

root = ET.parse("app/src/main/res/navigation/mobile_navigation.xml").getroot()
android = "{http://schemas.android.com/apk/res/android}"
app = "{http://schemas.android.com/apk/res-auto}"
nodes = {node.get(android + "id", "").split("/")[-1]: node for node in root.iter() if node.get(android + "id")}
assert nodes["navigation_settings_extensions"].get(android + "name").endswith("extensions.ExtensionsFragment2")
assert nodes["action_navigation_global_to_navigation_settings_extensions"].get(app + "destination") == "@id/navigation_settings_extensions"
assert nodes["navigation_settings_extensions_to_navigation_settings_plugins"].get(app + "destination") == "@id/navigation_settings_plugins"
assert nodes["action_navigation_global_to_navigation_settings_extension_systems"].get(app + "destination") == "@id/navigation_settings_extension_systems"
assert nodes["navigation_settings_extension_systems"].get(android + "name").endswith("nimivue.ExtensionSystemsFragment")
assert nodes["navigation_settings_nimivue_stores"].get(android + "name").endswith("nimivue.NimivueStoresFragment")
print("Extension-system chooser and legacy Nimiflow repository routes verified.")
