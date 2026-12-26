#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Build freestanding x86 Win32 graphics probes with the MinGW cross toolchain.

Each compact probe emits HRESULTs and validates actual pixels. Original
upstream pyramid/DirectDraw examples are also compiled, unchanged. No
protected runtime DLLs, SDK binaries or Windows installation are included.
Run with Python on Linux/WSL with gcc-mingw-w64-i686 installed.
"""
from pathlib import Path
import argparse, hashlib, json, subprocess, re
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/android-graphics-tests'
FIXTURES=[
    ('INPUTPAD.EXE','android_input_probe.c',[],False,[]),
    ('NETCHECK.EXE','android_network_probe.c',[],False,['wsock32']),
    ('LANCHK16.EXE','android_lan_probe.c',[],False,['wsock32']),
    ('GDIHAL.EXE','android_gdi_probe.c',[],False,[]),
    ('DDRAWVID.EXE','android_ddraw_d3d5_probe.c',[],False,['ddraw','dxguid']),
    ('D3D5HAL.EXE','android_ddraw_d3d5_probe.c',['TEST_D3D5'],False,['ddraw','dxguid']),
    ('D3D6CHECK.EXE','android_d3d6_probe.c',[],False,['ddraw','dxguid']),
    ('D3D7HAL.EXE','android_d3d7_probe.c',[],False,['dxguid']),
    ('D3D8HAL.EXE','android_d3d89_probe.c',[],False,[]),
    ('D3D9HAL.EXE','android_d3d89_probe.c',['TEST_DX9'],False,[]),
    ('GL11ICD.EXE','android_opengl_probe.c',[],False,['opengl32']),
    ('DDRAWOLD.EXE','ddraw_surface_fixture.c',[],True,[]),
    ('D3D7PYR.EXE','d3d_pyramid_fixture.c',['INTERACTIVE'],True,[]),
    ('D3D8PYR.EXE','d3d89_pyramid_fixture.c',['HOLD_FRAME'],True,[]),
    ('D3D9PYR.EXE','d3d89_pyramid_fixture.c',['DX9','HOLD_FRAME'],True,[]),
    ('GLPYR.EXE','gl_pyramid_fixture.c',[],True,['opengl32']),
    ('D3D8PS.EXE','d3d89_pyramid_fixture.c',['TEXTURED','SHADER=11','HOLD_FRAME'],True,[]),
    ('D3D9PS.EXE','d3d89_pyramid_fixture.c',['DX9','TEXTURED','SHADER=14','HOLD_FRAME'],True,[]),
    ('D3D8VS.EXE','d3d89_pyramid_fixture.c',['TNL','VSHADER=11','HOLD_FRAME'],True,[]),
    ('D3D9VS.EXE','d3d89_pyramid_fixture.c',['DX9','TNL','VSHADER=20','TEXTURED','HOLD_FRAME'],True,[]),
]
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cc',default='i686-w64-mingw32-gcc')
    parser.add_argument('--only',nargs='*',help='optional executable names')
    args=parser.parse_args()
    OUT.mkdir(parents=True,exist_ok=True)
    manifest=OUT/'probes.json'
    records={r['file']:r for r in json.loads(manifest.read_text())} if args.only and manifest.is_file() else {}
    for name,source,defines,stdcall,libs in FIXTURES:
        if args.only and name not in args.only:continue
        output=OUT/name
        entry='_mainCRTStartup@0' if stdcall else '_mainCRTStartup'
        cmd=[args.cc,'-Os','-s','-ffreestanding','-fno-builtin','-fno-stack-protector','-fno-ident',
             '-nostdlib','-Wl,--subsystem,windows','-Wl,--major-subsystem-version,4','-Wl,--minor-subsystem-version,0',
             '-Wl,--entry,'+entry,'-Wl,--no-insert-timestamp',*[f'-D{x}' for x in defines],
             str(ROOT/'tools'/source),str(ROOT/'tools/android_graphics_crt.c'),
             '-o',str(output),*[f'-l{x}' for x in libs],'-lkernel32','-luser32','-lgdi32','-lgcc']
        subprocess.run(cmd,check=True)
        contents=output.read_bytes()
        pe_offset=int.from_bytes(contents[0x3c:0x40],'little')
        assert contents[:2]==b'MZ' and contents[pe_offset:pe_offset+4]==b'PE\0\0' and contents[pe_offset+4:pe_offset+6]==b'\x4c\x01'
        pe=subprocess.check_output(['i686-w64-mingw32-objdump','-p',str(output)],text=True)
        imports=re.findall(r'DLL Name:\s*(\S+)',pe)
        assert not any(x.lower() in ('msvcrt.dll','ucrtbase.dll','vcruntime140.dll') for x in imports), imports
        records[name]={'file':name,'source':source,'defines':defines,'sha256':hashlib.sha256(contents).hexdigest(),'bytes':len(contents),'imports':imports}
        print(name,len(contents),', '.join(imports),flush=True)
    manifest.write_text(json.dumps(list(records.values()),indent=2)+'\n')
if __name__=='__main__':
    main()
