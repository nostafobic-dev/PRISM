"""Writes the traced QEFTO mark into the app: Kotlin paths, launcher vectors, web brand.png."""
import json, shutil, sys

here, repo = sys.argv[1], sys.argv[2]
mark = json.load(open(f"{here}/mark.json"))
main = f"{repo}/app/src/main"

kt = open(f"{here}/QeftoMark.kt.in").read()
kt = kt.replace("@@PATHS@@", ",\n".join(f'        "{p}"' for p in mark["paths"]))
kt = kt.replace("@@CENTROIDS@@", ", ".join(f"Offset({x:.1f}f, {y:.1f}f)" for x, y in mark["centroids"]))
open(f"{main}/java/dev/nostafobic/qefto/design/QeftoMark.kt", "w").write(kt)

# Adaptive icon layers are 108 dp; launchers show roughly the inner 72 dp. The glyph is 42 dp wide (58% of 72),
# the same share of the tile as in the owner's artwork.
side, offset = 42, (108 - 42) / 2
def vector(comment, color):
    paths = "\n".join(f'        <path android:fillColor="{color}" android:pathData="{p}" />' for p in mark["paths"])
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {comment} Generated from the owner's logo by tools/logo/emit.py; edit there, not here. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="{offset:g}" android:translateY="{offset:g}" android:scaleX="{side/100:g}" android:scaleY="{side/100:g}">
{paths}
    </group>
</vector>
'''
open(f"{main}/res/drawable/ic_qefto_launcher.xml", "w").write(
    vector("Launcher foreground: the white QEFTO mark on the dark tile (ic_qefto background).", "#FFFFFFFF"))
open(f"{main}/res/drawable/ic_qefto_monochrome.xml", "w").write(
    vector("Themed-icon layer: the launcher tints it to the wallpaper colours.", "#FFFFFFFF"))
shutil.copy(f"{here}/brand.png", f"{main}/assets/hub/brand.png")
print("written")
