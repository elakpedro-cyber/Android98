#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Adapt the pinned Neo98-patched FEXCore source for Android NDK r27.
Run build_fex_host.prepare_source() under WSL first to verify the pinned tarballs.
"""
from pathlib import Path
from build_fex_host import ROOT, SOURCE
import shutil

def change(path, pairs):
    p=SOURCE/path
    text=p.read_text(encoding="utf-8")
    for old,new in pairs:
        text=text.replace(old,new)
    p.write_bytes(text.encode("utf-8"))

def main():
    if not (SOURCE/"FEXCore/Source/Interface/Context/Context.h").is_file():
        raise RuntimeError("Run build_fex_host.prepare_source() first")
    change("CMakeLists.txt", [
        ('OR CMAKE_SYSTEM_NAME STREQUAL "Darwin"))','OR CMAKE_SYSTEM_NAME STREQUAL "Darwin" OR ANDROID))'),
        ('AND NOT APPLE)','AND NOT APPLE AND NOT ANDROID)'),
        ('if (NOT APPLE)','if (NOT APPLE AND NOT ANDROID)')
    ])
    change("FEXCore/Source/Utils/AllocatorHooks.cpp", [
        ("return ::valloc(size);", "void *answer = nullptr; return ::posix_memalign(&answer, (size_t)::getpagesize(), size) ? nullptr : answer;")
    ])
    change("FEXCore/Source/Interface/Core/Interpreter/Fallbacks/F80Fallbacks.h", [
        ("__sincos(src, &sin, &cos);", "::sincos(src, &sin, &cos);")
    ])
    # The embedded engine presents one virtual CPU. Linux getcpu() reports
    # a physical scheduler index, which is invalid for that single entry.
    change("FEXCore/Source/Interface/Core/CPUID.cpp", [
        ("static uint32_t GetCPUID_Syscall() {\n  uint32_t CPU {};", "static uint32_t GetCPUID_Syscall() {\n#ifdef __ANDROID__\n  return 0;\n#else\n  uint32_t CPU {};"),
        ("FHU::Syscalls::getcpu(&CPU, nullptr);\n  return CPU;\n}", "FHU::Syscalls::getcpu(&CPU, nullptr);\n  return CPU;\n#endif\n}")
    ])
    shutil.copyfile(ROOT/"fex/android-compat/Neo98AtomicRef.h", SOURCE/"FEXCore/include/FEXCore/Utils/Neo98AtomicRef.h")
    for folder in ("FEXCore", "FEXHeaderUtils"):
        for p in (SOURCE/folder).rglob("*"):
            if p.suffix not in (".h",".cpp") or not p.is_file(): continue
            text=p.read_text(encoding="utf-8")
            if "std::atomic_ref" in text:
                p.write_bytes(('#include <FEXCore/Utils/Neo98AtomicRef.h>\n'+text.replace("std::atomic_ref","Neo98Compat::AtomicRef")).encode("utf-8"))

if __name__=="__main__":
    main()