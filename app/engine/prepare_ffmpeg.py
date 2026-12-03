"""Keep the requested ABIs of the upstream FFmpeg AAR and swap in 16 KB-aligned ARM64 WebP libraries."""
from io import BytesIO
from pathlib import Path
import sys
from zipfile import ZipFile, ZIP_DEFLATED

source, target, abi_list = sys.argv[1:]
abis = [a for a in abi_list.split(",") if a]
destination = Path(target)
destination.parent.mkdir(parents=True, exist_ok=True)
patched_libs = Path(__file__).with_name("webp-arm64")


def replace_webp(data):
    output = BytesIO()
    with ZipFile(BytesIO(data)) as original, ZipFile(output, "w") as patched:
        for entry in original.infolist():
            name = Path(entry.filename).name
            replacement = patched_libs / name
            contents = replacement.read_bytes() if entry.filename.startswith("usr/lib/") and replacement.is_file() else original.read(entry)
            patched.writestr(entry, contents)
    return output.getvalue()


with ZipFile(source) as original, ZipFile(destination, "w", ZIP_DEFLATED) as patched:
    for entry in original.infolist():
        if entry.filename.startswith("jni/") and entry.filename != "jni/" and not any(entry.filename.startswith(f"jni/{a}/") for a in abis):
            continue
        content = original.read(entry)
        if entry.filename == "jni/arm64-v8a/libffmpeg.zip.so":
            content = replace_webp(content)
        patched.writestr(entry, content)
