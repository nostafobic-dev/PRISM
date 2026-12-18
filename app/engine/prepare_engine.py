"""Prepare youtubedl-android's FFmpeg and library AARs for QEFTO.

Usage: prepare_engine.py <ffmpeg.aar> <library.aar> <ffmpeg out> <library out> <abi,abi,...>

Both: keep only the requested ABIs.
FFmpeg (`libffmpeg.zip.so`): swap in 16 KB-aligned ARM64 WebP libraries, then (rc36, N-310) keep only the files FFmpeg
and ffprobe load, worked out per ABI from the ELF files (their DT_NEEDED closure), so the GObject/girepository stack,
extra FFTW precisions, HarfBuzz add-ons, static archives, headers and typelibs nothing loads are left out.
Python (`libpython.zip.so`, rc36, N-310): leave out QuickJS's static library and the parts of Python yt-dlp never
imports (test modules, lib2to3, curses, readline, venv, xmlrpc, wsgiref, dbm), with the libraries only they used.

youtubedl-android runs everything with LD_LIBRARY_PATH = python/usr/lib:ffmpeg/usr/lib, and FFmpeg needs a few
libraries only Python's folder has (libc++_shared, libcrypto, libexpat, …), so both folders are worked out together;
the build stops if anything kept would miss a library it needs. youtubedl-android unzips a folder again when its
zip's size changes, so an update replaces what an older QEFTO unzipped.
"""
from io import BytesIO
from pathlib import Path, PurePosixPath
import sys
from zipfile import ZipFile, ZIP_DEFLATED

sys.path.insert(0, str(Path(__file__).parent))
from engine_archive import Folder, is_elf, load_closure, needed, write_folder  # noqa: E402

PYTHON_LIB = "usr/lib/python3.12/"
# Parts of Python and QuickJS nothing QEFTO runs needs (checked against yt-dlp's imports, also lazy ones).
PYTHON_DROP_PREFIXES = [
    "usr/lib/quickjs/libquickjs.a",
    *(PYTHON_LIB + package + "/" for package in
      ("lib2to3", "curses", "venv", "xmlrpc", "wsgiref", "dbm", "__phello__")),
    *(PYTHON_LIB + "lib-dynload/" + module for module in
      ("_test", "xx", "_ctypes_test.", "_curses.", "_curses_panel.", "readline.", "_dbm.", "_gdbm.")),
]
# Kept although no FFmpeg library asks for them by DT_NEEDED: FFmpeg's build names them (V4L2, Theora). Tiny.
FFMPEG_ALSO_KEEP = ["libv4l2.so", "libv4lconvert.so", "libtheora.so"]
WEBP_ARM64 = Path(__file__).with_name("webp-arm64")


def swap_webp(folder):
    for name in folder.entries:
        replacement = WEBP_ARM64 / PurePosixPath(name).name
        if name.startswith("usr/lib/") and not folder.is_link(name) and replacement.is_file():
            folder.put(name, replacement.read_bytes())


def complete(folder, files):
    """[files] with the links that lead to them, without links to left-out files, and the folders they sit in."""
    files = {name for name in files if not name.endswith("/")}
    links = {name for name in folder.entries if not name.endswith("/") and folder.is_link(name)}
    files |= {name for name in links if folder.resolve(name)[-1] in files}
    files = {name for name in files if name not in links or folder.resolve(name)[-1] in files}
    folders = {f"{parent}/" for name in files for parent in PurePosixPath(name).parents if str(parent) != "."}
    return files | (folders & folder.entries.keys())


def loaded_by_path(folder, leave_out=frozenset()):
    """ELF files outside usr/lib itself (Python's extension modules, OpenSSL's modules): loaded by their path."""
    return [folder.data(name) for name in folder.entries
            if name not in leave_out and not name.endswith("/") and not folder.is_link(name)
            and PurePosixPath(name).parent != PurePosixPath("usr/lib") and is_elf(folder.data(name))]


def prepare(abi, ffmpeg_aar, library_aar):
    ffmpeg = Folder(ffmpeg_aar.read(f"jni/{abi}/libffmpeg.zip.so"))
    if abi == "arm64-v8a":
        swap_webp(ffmpeg)
    python = Folder(library_aar.read(f"jni/{abi}/libpython.zip.so"))
    ffmpeg_programs = [ffmpeg_aar.read(f"jni/{abi}/libffmpeg.so"), ffmpeg_aar.read(f"jni/{abi}/libffprobe.so")]
    python_programs = [library_aar.read(f"jni/{abi}/libpython.so"), library_aar.read(f"jni/{abi}/libqjs.so")]

    # Python: the named parts, then the libraries only they loaded.
    named = {name for name in python.entries if any(name.startswith(prefix) for prefix in PYTHON_DROP_PREFIXES)}
    python_roots = python_programs + loaded_by_path(python, leave_out=named)
    before = load_closure([python, ffmpeg], python_programs + loaded_by_path(python) + ffmpeg_programs)[0]
    after = load_closure([python, ffmpeg], python_roots + ffmpeg_programs)[0]
    python_keep = complete(python, set(python.entries) - named - (before - after))
    kept_python = python.only(python_keep)

    # FFmpeg: what its programs load, searched both ways (Python's folder first, as youtubedl-android and
    # MediaEngine.tool do, or FFmpeg's alone), with library names written inside them (dlopen).
    extra = [ffmpeg.resolve(ffmpeg.library(name)) for name in FFMPEG_ALSO_KEEP if ffmpeg.library(name)]
    ffmpeg_roots = ffmpeg_programs + [ffmpeg.data(chain[-1]) for chain in extra]
    chosen = load_closure([ffmpeg], ffmpeg_roots, dlopened=True)[0]
    chosen |= load_closure([kept_python, ffmpeg], ffmpeg_roots + python_roots, dlopened=True)[1]
    chosen |= {name for chain in extra for name in chain}
    ffmpeg_keep = complete(ffmpeg, chosen)
    kept_ffmpeg = ffmpeg.only(ffmpeg_keep)

    check(abi, [python, ffmpeg], [kept_python, kept_ffmpeg], python_roots + ffmpeg_roots)
    for label, folder, kept in (("python", python, kept_python), ("ffmpeg", ffmpeg, kept_ffmpeg)):
        left_out = [name for name in folder.entries if name not in kept.entries and not name.endswith("/")]
        size = sum(folder.entries[name].file_size for name in left_out)
        print(f"{abi} {label}: {len(left_out)} entries left out, {size / 1e6:.1f} MB unzipped")
    return write_folder(kept_ffmpeg), write_folder(kept_python)


def check(abi, originals, kept, roots):
    """Stop the build if a kept program or library asks for a library that was left out."""
    shipped = {PurePosixPath(n).name for folder in originals for n in folder.entries if n.startswith("usr/lib/lib")}
    available = {PurePosixPath(n).name for folder in kept for n in folder.entries}
    used = load_closure(kept, roots)
    missing = set()
    files = [folder.data(n) for index, folder in enumerate(kept) for n in used[index] if not folder.is_link(n)]
    for data in roots + files:
        missing |= {name for name in needed(data) if name in shipped and name not in available}
    if missing:
        raise SystemExit(f"{abi}: kept files need left-out libraries: {sorted(missing)}")


def copy_aar(source, target, abis, replacements):
    with ZipFile(target, "w", ZIP_DEFLATED) as patched:
        for entry in source.infolist():
            name = entry.filename
            if name.startswith("jni/") and name != "jni/" and not any(name.startswith(f"jni/{abi}/") for abi in abis):
                continue
            patched.writestr(entry, replacements.get(name) or source.read(entry))


def main():
    ffmpeg_source, library_source, ffmpeg_target, library_target, abi_list = sys.argv[1:]
    abis = [abi for abi in abi_list.split(",") if abi]
    for target in (ffmpeg_target, library_target):
        Path(target).parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(ffmpeg_source) as ffmpeg_aar, ZipFile(library_source) as library_aar:
        ffmpeg_zips, python_zips = {}, {}
        for abi in abis:
            ffmpeg_zips[f"jni/{abi}/libffmpeg.zip.so"], python_zips[f"jni/{abi}/libpython.zip.so"] = \
                prepare(abi, ffmpeg_aar, library_aar)
        copy_aar(ffmpeg_aar, ffmpeg_target, abis, ffmpeg_zips)
        copy_aar(library_aar, library_target, abis, python_zips)


if __name__ == "__main__":
    main()
