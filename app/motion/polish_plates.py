"""Denoise the Blender plates with the CPU build of the Open Image Denoise CLI."""

import argparse
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import numpy as np
from PIL import Image


def denoise(src, dst, executable):
    with TemporaryDirectory() as tmp:
        raw = Path(tmp) / "in.pfm"
        clean = Path(tmp) / "out.pfm"
        px = np.asarray(Image.open(src).convert("RGB"), dtype=np.float32) / 255
        h, w = px.shape[:2]
        with raw.open("wb") as f:
            f.write(f"PF\n{w} {h}\n-1.0\n".encode())
            np.flipud(px).astype("<f4").tofile(f)
        subprocess.run(
            [
                executable,
                "--device",
                "cpu",
                "--threads",
                "2",
                "--affinity",
                "0",
                "--ldr",
                str(raw),
                "--srgb",
                "--output",
                str(clean),
            ],
            check=True,
            stdout=subprocess.DEVNULL,
        )
        with clean.open("rb") as f:
            assert f.readline().strip() == b"PF" and f.readline().strip() == f"{w} {h}".encode()
            scale = float(f.readline())
            arr = np.fromfile(f, dtype="<f4" if scale < 0 else ">f4").reshape((h, w, 3))[::-1]
        # Enforce a pure black stage outside the geometry.
        from scipy.ndimage import maximum_filter

        area = maximum_filter(px.max(2), size=3) > 0.02
        arr = np.where(area[:, :, None], arr, 0.0)
        Image.fromarray(np.uint8(np.clip(arr * 255 + 0.5, 0, 255))).save(dst, compress_level=2)


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("source", type=Path)
    p.add_argument("output", type=Path)
    p.add_argument("--oidn", default="oidnDenoise")
    args = p.parse_args()
    args.output.mkdir(exist_ok=True, parents=True)
    for f in sorted(args.source.glob("glass-*.png")):
        denoise(f, args.output / f.name, args.oidn)
