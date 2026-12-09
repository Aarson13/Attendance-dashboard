"""add-dex.py - put classes.dex at the root of a linked APK.

aapt2 writes the resources; d8 writes classes.dex; an APK needs a zip that holds both, with
classes.dex at the top level, which is exactly what this appends (an APK is a plain zip).

Run: python scripts/add-dex.py path/to/base.apk path/to/classes.dex
"""
import sys
import zipfile

apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
print("added classes.dex to", apk)
