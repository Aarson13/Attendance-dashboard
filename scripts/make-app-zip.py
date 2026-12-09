"""make-app-zip.py - the one file to download: apk/attendance-dashboard-apk.zip

Contents:
  attendance-dashboard.apk   install this on the phone (Android 10 or newer)
  INSTALL.txt                how to install it, on the phone and on a laptop

Run: python scripts/make-app-zip.py   (scripts/build-apk.sh calls it as its last step)
"""
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(ROOT, "apk", "attendance-dashboard.apk")
NOTES = os.path.join(ROOT, "android", "INSTALL.txt")
OUT = os.path.join(ROOT, "apk", "attendance-dashboard-apk.zip")

for path in (APK, NOTES):
    if not os.path.exists(path):
        sys.exit("missing " + path)

with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    z.write(APK, "attendance-dashboard.apk")
    z.write(NOTES, "INSTALL.txt")

size = os.path.getsize(OUT) / (1024 * 1024)
print(f"wrote {OUT} ({size:.1f} MB: the APK and INSTALL.txt)")
