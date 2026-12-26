#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Inspect and stage official Android ARM64 packages for a standalone installer.

No package installation scripts execute. Payloads are checked against the
HTTPS repository index's SHA256 values and kept under ignored build/.
This stage does not claim the installer has been integrated or works.
"""
import argparse
import concurrent.futures
import gzip
import hashlib
import io
import json
import re
import tarfile
from pathlib import Path, PurePosixPath
import urllib.request
import os

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "build/android-installer-deps"
BASE = "https://packages.termux.dev/apt/termux-main/"
PREFIX = PurePosixPath("data/data/com.termux/files/usr")

def read(url):
    with urllib.request.urlopen(url, timeout=90) as f:
        return f.read()

def package_index():
    raw = read(BASE + "dists/stable/main/binary-aarch64/Packages.gz")
    (OUT / "Packages.gz").write_bytes(raw)
    records = {}
    for para in gzip.decompress(raw).decode().split("\n\n"):
        fields = dict(line.split(": ", 1) for line in para.splitlines() if ": " in line and not line.startswith(" "))
        if "Package" in fields:
            records[fields["Package"]] = fields
    return records

def closure(index, requested):
    done = {}
    todo = list(requested)
    while todo:
        name = todo.pop()
        if name in done:
            continue
        if name not in index:
            providers = [i for i in index.values() if name in re.findall(r"[\w+.-]+", i.get("Provides", ""))]
            if not providers:
                raise RuntimeError("Missing dependency " + name)
            name = providers[0]["Package"]
        p = index[name]
        done[name] = p
        for dep in p.get("Depends", "").split(","):
            alts = [re.match(r"\s*([\w.+-]+)", i).group(1)
                    for i in dep.split("|") if re.match(r"\s*([\w.+-]+)", i)]
            if alts:
                todo.append(next((i for i in alts if i in index), alts[0]))
    return done

def extract_deb(data):
    if not data.startswith(b"!<arch>\n"):
        raise RuntimeError("Invalid ar archive")
    p = 8
    while p + 60 <= len(data):
        h = data[p:p+60]
        name = h[:16].decode().strip().rstrip("/")
        size = int(h[48:58])
        p += 60
        if name.startswith("data.tar"):
            return tarfile.open(fileobj=io.BytesIO(data[p:p+size]), mode="r:*")
        p += size + (size & 1)
    raise RuntimeError("Missing package data")

def fetch(package):
    name = package["Package"]
    path = OUT / "packages" / (name + ".deb")
    if not path.exists() or hashlib.sha256(path.read_bytes()).hexdigest() != package["SHA256"]:
        data = read(BASE + package["Filename"])
        if hashlib.sha256(data).hexdigest() != package["SHA256"]:
            raise RuntimeError(name + " checksum mismatch")
        path.write_bytes(data)
    print(name, package["Version"], len(path.read_bytes()), flush=True)
    return path

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--qemu-only", action="store_true")
    parser.add_argument("--refresh", action="store_true", help="explicitly update package pins from the current repository")
    args = parser.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "packages").mkdir(exist_ok=True)
    pins=ROOT/"tools/android_installer_packages.json"
    if pins.exists() and not args.refresh:
        pinned=json.loads(pins.read_text(encoding="utf-8"))
        if pinned["repository"]!=BASE: raise RuntimeError("Unexpected package repository")
        index=pinned["packages"]
    else:
        index=package_index()
    names = ["qemu-system-i386-headless"] if args.qemu_only else ["qemu-system-i386-headless", "python", "mtools", "cabextract", "tesseract"]
    packages = closure(index, names)
    print(f"{len(packages)} packages, {sum(int(x['Size']) for x in packages.values()) / 1e6:.1f} MB compressed", flush=True)
    (OUT / "packages.json").write_text(json.dumps(packages,indent=2),encoding="utf-8")
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        files = list(pool.map(fetch, packages.values()))
    payload = OUT / "prefix"
    payload.mkdir(exist_ok=True)
    links = {}
    for filename in files:
        with extract_deb(filename.read_bytes()) as tar:
            for member in tar:
                parts = PurePosixPath(member.name).parts
                if parts[:len(PREFIX.parts)] != PREFIX.parts:
                    continue
                rest = PurePosixPath(*parts[len(PREFIX.parts):])
                if not rest.parts or rest.parts[0] not in ("bin","lib","share","etc") or ".." in rest.parts:
                    continue
                if rest.parts[:2] in (("share","man"),("share","doc"),("share","info"),("lib","pkgconfig")):
                    continue
                target = payload.joinpath(*rest.parts)
                if member.isfile():
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(tar.extractfile(member).read())
                elif member.issym() or member.islnk():
                    links[str(rest)] = member.linkname
    (OUT / "links.json").write_text(json.dumps(links,indent=2),encoding="utf-8")
    print("Extracted files; link names recorded separately:", payload, flush=True)
if __name__ == "__main__":
    main()
