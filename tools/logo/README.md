# PRISM logo pipeline (N-38)

`prism-logo.png` is the owner's artwork (white mark on a `#171A1E` rounded tile). The scripts turn it into the vector outlines the app and the web pages use, so every copy matches:

```sh
cd "$(mktemp -d)"
python3 /path/to/PRISM/tools/logo/trace.py /path/to/PRISM/tools/logo/prism-logo.png 0.45   # -> glyph.json (4 outlines, 0-100 box)
python3 /path/to/PRISM/tools/logo/gen.py glyph.json .        # -> mark.json (smooth paths, centroids), brand.png
cp /path/to/PRISM/tools/logo/PrismMark.kt.in .
python3 /path/to/PRISM/tools/logo/emit.py . /path/to/PRISM   # writes PrismMark.kt, ic_prism_launcher.xml, ic_prism_monochrome.xml, assets/hub/brand.png
```

Needs Python 3 with Pillow. Don't hand-edit the generated files; change the scripts and run them again.
