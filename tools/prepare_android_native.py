#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Prepare the public runtime sources and exact pinned Unicorn fork for Android."""
import ast
from pathlib import Path
import shutil
from unicorn_dependencies import ensure
from build_unicorn_host import patched_sources
from arm64_sdk import generate_table

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "build/android-native-deps"

def main():
    ensure("unicorn")
    ensure("stb")
    generate_table()
    OUT.mkdir(parents=True, exist_ok=True)
    unicorn = OUT / "unicorn"
    shutil.copytree(ROOT / "third_party/unicorn", unicorn, dirs_exist_ok=True)
    for relative, contents in patched_sources().items():
        (unicorn / relative).write_text(contents, encoding="utf-8")
    mod = ast.parse((ROOT / "tools/native_app.py").read_text(encoding="utf-8"))
    source_list = next(ast.literal_eval(i.value) for i in mod.body if isinstance(i, ast.Assign)
                       and any(isinstance(t, ast.Name) and t.id == "sources" for t in i.targets))
    (OUT / "runtime-sources.cmake").write_text(
        'set(NEO98_RUNTIME_SOURCES\n' + ''.join('  "${ROOT}/src/' + s + '.cpp"\n' for s in source_list) + ')\n',
        encoding="utf-8")

if __name__ == "__main__":
    main()
