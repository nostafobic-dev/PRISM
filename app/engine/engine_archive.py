"""Shared helpers for prepare_engine.py: read the libraries an ELF file asks for, and the engine's zipped folders.

youtubedl-android ships FFmpeg and Python as zips (`libffmpeg.zip.so`, `libpython.zip.so`) that it unzips into
`packages/ffmpeg` and `packages/python`, and runs FFmpeg, ffprobe, Python and QuickJS with
LD_LIBRARY_PATH = python/usr/lib:ffmpeg/usr/lib. So a library one program needs may come from either folder.
"""
from io import BytesIO
from pathlib import PurePosixPath
import re
import stat
import struct
from zipfile import ZipFile

SECTION_DYNAMIC = 6
TAG_NEEDED = 1


def is_elf(data):
    return data[:4] == b"\x7fELF"


def needed(data):
    """The DT_NEEDED names of an ELF file: the libraries the dynamic linker loads with it."""
    if not is_elf(data):
        return []
    wide = data[4] == 2
    if data[5] != 1:
        raise ValueError("big-endian ELF")
    if wide:
        section_offset, = struct.unpack_from("<Q", data, 0x28)
        entry_size, count = struct.unpack_from("<HH", data, 0x3A)
    else:
        section_offset, = struct.unpack_from("<I", data, 0x20)
        entry_size, count = struct.unpack_from("<HH", data, 0x2E)
    if section_offset == 0 or count == 0:
        raise ValueError("ELF without section headers")

    def section(index):
        base = section_offset + index * entry_size
        if wide:
            _, kind, _, _, offset, size, link, _, _, item = struct.unpack_from("<IIQQQQIIQQ", data, base)
        else:
            _, kind, _, _, offset, size, link, _, _, item = struct.unpack_from("<IIIIIIIIII", data, base)
        return kind, offset, size, link, item

    names = []
    for index in range(count):
        kind, offset, size, link, item = section(index)
        if kind != SECTION_DYNAMIC:
            continue
        _, strings_offset, strings_size, _, _ = section(link)
        strings = data[strings_offset:strings_offset + strings_size]
        step = item or (16 if wide else 8)
        for position in range(offset, offset + size, step):
            tag, value = struct.unpack_from("<qQ" if wide else "<iI", data, position)
            if tag == 0:
                break
            if tag == TAG_NEEDED:
                names.append(strings[value:strings.index(b"\0", value)].decode())
    return names


_LIBRARY_NAME = re.compile(rb"(?<![A-Za-z0-9_+\-.])lib[A-Za-z0-9_+\-.]*\.so(?:\.[0-9.]+)?(?=\0)")


def named_libraries(data):
    """Library file names written as strings inside an ELF file (what it may dlopen by name)."""
    return {match.group().decode() for match in _LIBRARY_NAME.finditer(data)}


class Folder:
    """One unzipped engine folder (`usr/...`), read from its zip without unpacking it."""

    def __init__(self, zip_bytes):
        self.zip = ZipFile(BytesIO(zip_bytes))
        self.entries = {entry.filename: entry for entry in self.zip.infolist()}
        self._data = {}

    def data(self, name):
        if name not in self._data:
            self._data[name] = self.zip.read(self.entries[name])
        return self._data[name]

    def put(self, name, data):
        """Replace an entry's contents (written by [write_folder])."""
        self._data[name] = data

    def only(self, names):
        """The same folder with only the entries in [names], without writing it out."""
        view = Folder.__new__(Folder)
        view.zip, view._data = self.zip, self._data
        view.entries = {name: entry for name, entry in self.entries.items() if name in names}
        return view

    def is_link(self, name):
        return stat.S_ISLNK(self.entries[name].external_attr >> 16)

    def library(self, file_name):
        """The entry `usr/lib/<file_name>` if this folder has it."""
        name = f"usr/lib/{file_name}"
        return name if name in self.entries else None

    def resolve(self, name):
        """[name, …, the real file] following symlinks inside the folder."""
        chain = [name]
        while self.is_link(chain[-1]):
            target = str(PurePosixPath(chain[-1]).parent / self.data(chain[-1]).decode())
            if target not in self.entries or target in chain:
                raise ValueError(f"broken link {chain[-1]} -> {target}")
            chain.append(target)
        return chain


def load_closure(folders, roots, dlopened=False):
    """Every entry the dynamic linker loads, starting from the ELF files [roots] (bytes).

    [folders] are searched in LD_LIBRARY_PATH order; a name no folder has is a system library. With [dlopened],
    library names written inside a loaded file count as loaded too. Returns {folder index: set of entry names}.
    """
    used = {index: set() for index in range(len(folders))}
    queue = []

    def ask(data):
        names = needed(data)
        if dlopened:
            names += sorted(named_libraries(data))
        queue.extend(names)

    for root in roots:
        ask(root)
    seen = set()
    while queue:
        file_name = queue.pop()
        if file_name in seen:
            continue
        seen.add(file_name)
        for index, folder in enumerate(folders):
            entry = folder.library(file_name)
            if entry is None:
                continue
            chain = folder.resolve(entry)
            used[index].update(chain)
            ask(folder.data(chain[-1]))
            break
    return used


def write_folder(folder):
    """The folder as a zip again, each entry stored as it was (contents replaced by [Folder.put] included)."""
    output = BytesIO()
    with ZipFile(output, "w") as patched:
        for name, entry in folder.entries.items():
            patched.writestr(entry, folder.data(name))
    return output.getvalue()
