#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Combine Android NDK's shaderc archives, including the Windows MRI fix."""
import argparse
from pathlib import Path
import shutil
import subprocess

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--ndk", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    llvm = args.ndk / "toolchains/llvm/prebuilt/windows-x86_64/bin"
    obj = args.out / "obj/local/arm64-v8a"
    names = ["libglslang.a", "libOGLCompiler.a", "libOSDependent.a", "libshaderc.a",
             "libshaderc_util.a", "libSPIRV.a", "libHLSL.a", "libSPIRV-Tools.a", "libSPIRV-Tools-opt.a"]
    for name in names:
        if not (obj / name).is_file():
            raise RuntimeError(f"Missing compiled NDK archive {name}")
    # NDK's Windows makefile writes literal quotation marks into combine.ar;
    # llvm-ar -M rejects '"create ...' despite all source objects compiling.
    script = "create libshaderc_combined.a\n" + "".join("addlib " + name + "\n" for name in names) + "save\nend\n"
    subprocess.run([str(llvm / "llvm-ar.exe"), "-M"], cwd=obj, input=script.encode("ascii"), check=True)
    archive = obj / "libshaderc_combined.a"
    subprocess.run([str(llvm / "llvm-strip.exe"), "--strip-debug", str(archive)], check=True)
    dest = args.out / "libs/c++_static/arm64-v8a/libshaderc.a"
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(archive, dest)
    print(f"Combined NDK ARM64 shaderc: {dest} ({dest.stat().st_size} bytes)")

if __name__ == "__main__":
    main()
