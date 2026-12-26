# Neo98 Android ARM64 — local development port

Base: horvath456/neo98, commit a41cdd472ec55d9c5522304a6d5c8287799d3f75.
GPL-2.0-or-later; see COPYING and upstream THIRD_PARTY.md.
This is an independent experimental Android port.

## Current build (0.2.3)
- APK: build/android-apk/Neo98-arm64-installer-0.2.3.apk
- SHA-256: 272A82A86B57B65C8425D0B2B8DDBE4FDC220557B4CBA307A642C3C4BDA656CE
- Android ARM64, compiled with NDK r27c API 28; test device Android 16.
- Code compilation: original Neo98 runtime, pinned Unicorn x86, native JNI input, software framebuffer output.
- ISO setup is genuine upstream setup_win98.py with a packaged standalone Android ARM64 QEMU/Python/FAT/CAB/OCR toolkit. No Termux app or root required.
- 117 official package hashes pinned; 168 native ELF alignment checks; APK v2/v3 signed and 16 KiB aligned.
- No Microsoft binaries, installation ISO, or product key are included in the APK. The user's own ISO is imported with Android SAF, key entered into masked field and sent only through stdin during setup.
- Sources include package preparation, native cross-build, APK packaging and offline drive export scripts. Generated dependencies, binaries and private Windows data stay in ignored build/.

## Verified 2026-12-26
- Actual Android device running original 0.1 APK: x86 smoke passed, EAX 0x5555.
- ARM64 static harness tested in WSL QEMU user mode, same CPU result.
- Full native harness reports exact missing-Windows-file error on empty drive.
- Android installer 0.2.3: Python 3.14.11, QEMU 11.1.4, FAT/OCR, real TCG BIOS framebuffer preflight passed on the phone.
- User ISO was selected and genuine Windows Setup on the phone reached DOS boot.
- Full setup completion and launching Explorer/Notepad still pending at time of commit.
- Java tests passed (60); no simulated success for missing backend.

## Known limits
Unicorn is the initial CPU backend. Native FEX optimization, accelerated Vulkan/Direct3D, audio, DOSBox host provider, save states and fast framebuffer sharing remain future work. Keep visible app open during installation; no background wakelock. Development-signed APK only, not a production release.

See android/README.md for packaging; tools/build_android_native.ps1 builds the native target; tools/prepare_android_installer.py and tools/stage_android_installer.py prepare the standalone installer. tools/export_android_drive.py is private local prepared-drive fallback, not an ISO installation substitute.
