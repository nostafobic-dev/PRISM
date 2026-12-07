# PRISM logo pipeline (N-38)

`prism-logo.png` is the owner's artwork (white mark on a `#171A1E` rounded tile). The scripts turn it into the vector outlines the app and the web pages use, so every copy matches:

```sh
cd "$(mktemp -d)"
python3 /path/to/PRISM/tools/logo/trace.py /path/to/PRISM/tools/logo/prism-logo.png 0.45   # -> glyph.json, outline.json (4 outlines, 0-100 box)
python3 /path/to/PRISM/tools/logo/geometry.py outline.json . # -> mark.json (clean geometry, centroids), brand.png
cp /path/to/PRISM/tools/logo/PrismMark.kt.in .
python3 /path/to/PRISM/tools/logo/emit.py . /path/to/PRISM   # writes PrismMark.kt, ic_prism_launcher.xml, ic_prism_monochrome.xml, assets/hub/brand.png
```

Needs Python 3 with Pillow. Don't hand-edit the generated files; change the scripts and run them again.

beta66: `geometry.py` replaced `gen.py` in the pipeline. The traced outlines followed the scanned artwork's pixels (lumpy corners, slightly bent edges, soft at the opening's size); `geometry.py` fits each piece as four straight sides with circular corners, within 0.24 units of the artwork (under a pixel at the opening's size). `gen.py` is kept for comparison. `PrismMark.kt.in` is the whole current `PrismMark.kt` with two placeholders; keep it in step when that file changes.

beta85: `icons.py` writes the theme app icons (`mipmap-anydpi/ic_prism_<theme>.xml`, `drawable/ic_prism_launcher_<theme>.xml`, `values/app_icons.xml`) from the launcher foreground `emit.py` wrote, in the colours each theme's intro ends on: `python3 tools/logo/icons.py .`. Light's icon is the default (`ic_prism`).
