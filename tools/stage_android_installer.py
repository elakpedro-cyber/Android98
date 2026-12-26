#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Stage standalone installer programs as APK-native read-only ELFs.

Run under Linux/WSL where patchelf is available. This script only uses
already downloaded, checksum-verified official Termux Android packages.
No package manager scripts run in the app. No Termux app or writable
executable ELF paths are required.
"""
import argparse, json, os, re, shutil, struct, subprocess, zipfile
from pathlib import Path, PurePosixPath
from concurrent.futures import ThreadPoolExecutor
from prepare_android_installer import extract_deb

ROOT=Path(__file__).resolve().parents[1]
BASE=ROOT/'build/android-installer-deps'
PREFIX=BASE/'prefix'
OUT=BASE/'staged'
SYSTEM={'libc.so','libm.so','libdl.so','liblog.so','libandroid.so','libstdc++.so',
        'libEGL.so','libGLESv1_CM.so','libGLESv2.so','libOpenSLES.so','libaaudio.so',
        'libmediandk.so','libnativewindow.so','libvulkan.so','libz.so','libjnigraphics.so'}

def elf(path):
    data=path.read_bytes()
    if len(data)<64 or data[:6]!=b'\x7fELF\x02\x01': return None
    typ,machine,_,_,phoff,_,_,_,phentsize,phnum,_,_,_=struct.unpack_from('<HHIQQQIHHHHHH',data,16)
    if typ!=3 or machine!=183: raise RuntimeError(f'Not AArch64 ELF64 ET_DYN: {path}')
    loads=[]; dynamic=None; interp=None
    for i in range(phnum):
        kind,flags,off,addr,_,size,memsize,align=struct.unpack_from('<IIQQQQQQ',data,phoff+i*phentsize)
        if kind==1: loads.append((off,addr,size,align))
        elif kind==2: dynamic=(off,size)
        elif kind==3: interp=data[off:off+size].rstrip(b'\0').decode()
    if not loads or any(align<16384 or (off-addr)%16384 for off,addr,size,align in loads):
        raise RuntimeError(f'ELF is not 16 KiB compatible: {path}')
    if not dynamic: raise RuntimeError(f'No dynamic segment {path}')
    tags={}
    for at in range(dynamic[0],dynamic[0]+dynamic[1],16):
        tag,val=struct.unpack_from('<QQ',data,at)
        if tag==0:break
        tags.setdefault(tag,[]).append(val)
    straddr=tags[5][0]
    off=next((o+straddr-a for o,a,n,_ in loads if a<=straddr<a+n),None)
    if off is None: raise RuntimeError(f'No dynamic strings {path}')
    def string(index):
        start=off+index; return data[start:data.index(0,start)].decode()
    return {'needs':[string(x) for x in tags.get(1,[])],
            'soname':string(tags[14][0]) if 14 in tags else None,
            'interp':interp,'align':min(x[3] for x in loads)}

def main():
    links=json.loads((BASE/'links.json').read_text())
    def resolve(path):
        seen=set()
        while path in links and not (PREFIX/path).is_file():
            if path in seen: raise RuntimeError('Link loop '+path)
            seen.add(path)
            target=links[path]
            if target.startswith('/data/data/com.termux/files/usr/'):
                path=target.removeprefix('/data/data/com.termux/files/usr/')
            elif target.startswith('/'): raise RuntimeError('Unknown absolute link '+target)
            else: path=os.path.normpath(os.path.join(os.path.dirname(path),target))
        if not (PREFIX/path).is_file() or path.startswith('../'):raise RuntimeError('Missing package file '+path)
        return path
    programs=['qemu-system-i386','python3','python3.14','mtools','mcopy','mdel','mmd','mdir','mformat','cabextract','tesseract']
    program_paths={f'bin/{p}':resolve(f'bin/{p}') for p in programs}
    extensions=sorted(str(p.relative_to(PREFIX)) for p in (PREFIX/'lib/python3.14/lib-dynload').glob('*.so'))
    mapping={}; info={}; todo=list(program_paths.values())+extensions
    def name(path,prefix):
        base=PurePosixPath(path).name
        return prefix+re.sub(r'[^a-zA-Z0-9_.-]','_',base).replace('.so','_so')+'.so'
    for requested,path in program_paths.items(): mapping[path]=name(path,'libneo98tool_')
    for path in extensions: mapping[path]=name(path,'libneo98py_')
    depmap={}
    while todo:
        path=todo.pop()
        if path in info:continue
        info[path]=e=elf(PREFIX/path)
        if not e:raise RuntimeError('Not ELF '+path)
        for needed in e['needs']:
            if needed in SYSTEM:continue
            dep=resolve('lib/'+needed)
            if dep not in mapping: mapping[dep]=name(dep,'libneo98dep_')
            depmap[needed]=dep
            todo.append(dep)
    if len(set(mapping.values()))!=len(mapping): raise RuntimeError('Native library name collision')
    libdir=OUT/'native'; libdir.mkdir(parents=True,exist_ok=True)
    data=OUT/'data'; data.mkdir(exist_ok=True)
    def stage(path):
        target=libdir/mapping[path]
        shutil.copyfile(PREFIX/path,target); target.chmod(0o755)
        e=info[path]
        args=['patchelf','--page-size','16384','--remove-rpath']
        if e['soname']:args+=['--set-soname',mapping[path]]
        for needed in e['needs']:
            if needed not in SYSTEM:args+=['--replace-needed',needed,mapping[depmap[needed]]]
        subprocess.run([*args,str(target)],check=True)
        checked=elf(target)
        if checked['interp']!=e['interp']:raise RuntimeError('Interpreter changed '+path)
        return {'source':path,'original_soname':e['soname'],**checked}
    with ThreadPoolExecutor(max_workers=6) as pool:
        staged=dict(zip(mapping.values(),pool.map(stage,mapping.keys())))
    print(f'{len(staged)} real ELF files, {sum((libdir/n).stat().st_size for n in staged)/1e6:.1f} MB',flush=True)
    # Native library files remain in nativeLibraryDir. All program names and
    # standard Python extension paths are symlinks created from this manifest.
    symlinks={p:mapping[a] for p,a in program_paths.items()}
    symlinks.update({p:mapping[p] for p in extensions})
    (data/'installer-links.tsv').write_text(''.join(f'{p}\t{s}\n' for p,s in symlinks.items()))
    (data/'installer-native.json').write_text(json.dumps(staged,indent=2))
    # Whole standard library and QEMU firmware resources, but no executables.
    roots=['lib/python3.14','share/qemu','share/tessdata']
    for sub in roots:
        for p in (PREFIX/sub).rglob('*'):
            if not p.is_file():continue
            rel=p.relative_to(PREFIX)
            if str(rel) in mapping or p.read_bytes()[:4]==b'\x7fELF':continue
            target=data/rel; target.parent.mkdir(parents=True,exist_ok=True); shutil.copyfile(p,target)
    # ctypes deliberately dlopens the configured Python SONAME by name. This
    # must agree with the relocated ELF used by the same Python process.
    python_soname=mapping[resolve("lib/libpython3.14.so")]
    for p in (data/"lib/python3.14").glob("_sysconfigdata*.py"):
        contents=p.read_text(encoding="utf-8")
        contents=contents.replace("'LDLIBRARY': 'libpython3.14.so'", f"'LDLIBRARY': '{python_soname}'")
        contents=contents.replace("'INSTSONAME': 'libpython3.14.so'", f"'INSTSONAME': '{python_soname}'")
        p.write_text(contents,encoding="utf-8")
    # All public Python helper sources and data are included, not Windows data.
    (data/'neo98/tools').mkdir(parents=True,exist_ok=True)
    for p in (ROOT/'tools').iterdir():
        if p.is_file() and p.suffix in ('.py','.json'):
            shutil.copyfile(p,data/'neo98/tools'/p.name)
    (data/'neo98/build').mkdir(exist_ok=True)
    # Include package metadata and all packaged license/copyright notices.
    notices=data/'licenses'; notices.mkdir(exist_ok=True)
    shutil.copyfile(BASE/'packages.json',notices/'termux-package-index.json')
    for package in (BASE/'packages').glob('*.deb'):
        with extract_deb(package.read_bytes()) as tar:
            for member in tar:
                if not member.isfile():continue
                path=PurePosixPath(member.name)
                if re.search(r'(copyright|licen[cs]e|copying|notice)',path.name,re.I) and member.size<=2*1024*1024:
                    safe=re.sub(r'[^a-zA-Z0-9_.-]','_',str(path))
                    target=notices/package.stem/safe
                    target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(tar.extractfile(member).read())
    for p in (ROOT/'LICENSES').glob('*'):
        if p.is_file(): shutil.copyfile(p,notices/p.name)
    shutil.copyfile(ROOT/'COPYING',notices/'Neo98-COPYING')
    asset=OUT/'neo98-installer.zip'
    with zipfile.ZipFile(asset,'w',zipfile.ZIP_DEFLATED,compresslevel=3) as z:
        for p in data.rglob('*'):
            if p.is_file():
                rel=str(p.relative_to(data))
                # This installer is x86 BIOS-only; huge non-x86 EFI flash
                # images aren't needed and inflate extracted device storage.
                if re.match(r"share/qemu/edk2-(aarch64|arm|riscv|loongarch)",rel): continue
                z.write(p,rel)
    print('Installer asset:',asset,asset.stat().st_size,flush=True)
    print('Native libraries:',libdir,flush=True)
if __name__=='__main__':main()
