#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Real on-device prerequisite checks. No ISO/product key used."""
import pathlib, tempfile, subprocess, time, os, sys, hashlib, zlib, socket, ctypes
def call(args, timeout=15):
    result=subprocess.run(args,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=timeout)
    if result.returncode: raise RuntimeError(f'{args[0]} failed: {result.stdout[-1000:]}')
    return result.stdout
def main():
    kit=pathlib.Path(os.environ['NEO98_TOOLKIT'])
    print('installer: Python ' + sys.version.split()[0],flush=True)
    print('installer: ' + call(['qemu-system-i386','--version']).splitlines()[0],flush=True)
    call(['cabextract','--version'])
    if 'eng' not in call(['tesseract','--list-langs']).splitlines():
        raise RuntimeError('Tesseract English language data unavailable')
    with tempfile.TemporaryDirectory(prefix='probe-',dir=kit) as temp:
        p=pathlib.Path(temp)
        image=p/'f.img'; image.write_bytes(b'\0'*(1440*1024))
        call(['mformat','-i',str(image),'-f','1440','::'])
        test=p/'check.txt'; test.write_text('Neo98 real FAT test')
        call(['mcopy','-o','-i',str(image),str(test),'::CHECK.TXT'])
        assert 'CHECK' in call(['mdir','-i',str(image),'::']).upper()
        print('installer: FAT tools and OCR model verified',flush=True)
        screen=p/'bios.ppm'
        # Actual TCG BIOS execution, no ISO/disk, and software graphics capture.
        qemu=subprocess.Popen(['qemu-system-i386','-L',str(kit/'share/qemu'),
                               '-M','pc','-accel','tcg','-cpu','pentium2','-m','128','-smp','1','-vga','cirrus',
                               '-display','none','-serial','none','-nic','none',
                               '-monitor','stdio','-no-reboot'],
                              stdin=subprocess.PIPE,stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT,text=True)
        try:
            time.sleep(3)
            output,_=qemu.communicate(f'screendump {screen}\nquit\n',timeout=20)
            if qemu.returncode or not screen.exists() or not screen.read_bytes().startswith(b'P6'):
                raise RuntimeError('QEMU BIOS screen capture failed: '+output[-1000:])
        finally:
            if qemu.poll() is None:
                qemu.terminate()
                try:qemu.wait(timeout=5)
                except subprocess.TimeoutExpired:qemu.kill();qemu.wait()
        print('installer: real QEMU TCG BIOS boot and framebuffer capture passed',flush=True)
    return 0
if __name__=='__main__':
    try:sys.exit(main())
    except Exception as e:
        print('installer: ERROR: '+str(e),flush=True);sys.exit(1)
