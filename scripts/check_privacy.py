#!/usr/bin/env python3
"""Verify source or merged Android manifest permission and component allowlist."""
import sys
from pathlib import Path
from xml.etree import ElementTree as ET
path=Path(sys.argv[1] if len(sys.argv)>1 else "app/src/main/AndroidManifest.xml")
root=ET.parse(path).getroot()
a="{http://schemas.android.com/apk/res/android}"
allowed={"android.permission.READ_EXTERNAL_STORAGE","android.permission.WRITE_EXTERNAL_STORAGE","android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VISUAL_USER_SELECTED","android.permission.USE_BIOMETRIC","android.permission.USE_FINGERPRINT"}
perms={x.get(a+"name") for x in root if x.tag.startswith("uses-permission")}
assert not (perms-allowed-{p for p in perms if p and p.endswith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")}), perms
assert "android.permission.INTERNET" not in perms
assert "android.permission.ACCESS_NETWORK_STATE" not in perms
app=root.find("application")
assert app.get(a+"allowBackup")=="false"
assert app.get(a+"usesCleartextTraffic")=="false"
for p in app.findall("provider"):
    assert p.get(a+"exported")=="false", p.attrib
for p in app.findall("service")+app.findall("receiver"):
    assert p.get(a+"exported")!="true", p.attrib
print(f"PASS: {path}; permissions: {', '.join(sorted(perms))}; backups disabled; providers private.")
