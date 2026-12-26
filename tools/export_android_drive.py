#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Pack a user's already-prepared Neo98 drive locally for Android import.
Never downloads Windows, accepts a product key, or uploads the drive."""
import argparse
import hashlib
import os
from pathlib import Path
import zipfile

def export(root: Path, output: Path):
    root = root.resolve(strict=True)
    if not (root / ".neo98-setup.json").is_file():
        raise RuntimeError("Neo98 setup has not completed for this drive")
    files = {}
    dirs = set()
    for path in sorted(root.rglob("*")):
        relative = path.relative_to(root).as_posix()
        if path.is_symlink():
            raise RuntimeError("Symbolic links are not supported in a Windows drive ZIP")
        normalized = relative.casefold()
        if path.is_dir():
            if normalized in dirs or normalized in files:
                raise RuntimeError("Conflicting case-insensitive directory name")
            dirs.add(normalized)
        elif path.is_file():
            if normalized in files or normalized in dirs:
                raise RuntimeError("Conflicting case-insensitive file name")
            files[normalized] = path
        else:
            raise RuntimeError("Non-regular entry in drive")
    for required in ("windows/system/kernel32.dll", "windows/explorer.exe", "windows/notepad.exe",
                     "windows/system.dat", "windows/user.dat"):
        if required not in files:
            raise RuntimeError("Prepared Windows drive missing " + required)
    if len(files) > 159000 or sum(path.stat().st_size for path in files.values()) > 12 * 1024**3:
        raise RuntimeError("Drive exceeds application import limits")
    # Neo98 prepares a registry journal beside C:, not inside it. The Android
    # importer recognizes this ZIP member and promotes it beside the drive.
    journal = root.parent / (root.name + ".registry")
    if not journal.is_file() or journal.is_symlink():
        raise RuntimeError("Prepared drive is missing its private registry journal")
    if "drive_c.registry" in files:
        raise RuntimeError("Drive contains conflicting archive journal name")
    output = output.resolve()
    if output.exists():
        raise FileExistsError("Refusing to replace existing drive archive")
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_suffix(output.suffix + ".part")
    if temporary.exists():
        raise FileExistsError("Unfinished export exists; preserve it for inspection")
    try:
        with zipfile.ZipFile(temporary, "x", compression=zipfile.ZIP_DEFLATED,
                             compresslevel=3, allowZip64=True, strict_timestamps=False) as archive:
            for path in files.values():
                archive.write(path, path.relative_to(root).as_posix())
            archive.write(journal, "drive_c.registry")
        with zipfile.ZipFile(temporary) as archive:
            if archive.testzip() is not None or len(archive.infolist()) != len(files) + 1:
                raise RuntimeError("Archive validation failed")
        os.replace(temporary, output)
    except Exception:
        if temporary.exists():
            temporary.unlink()
        raise
    digest = hashlib.sha256()
    with output.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    print(f"Private drive export: {len(files)} files, {output.stat().st_size} bytes, SHA256 {digest.hexdigest()}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("drive", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    export(args.drive, args.output)
