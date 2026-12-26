# Neo98 Android ARM64 — local development port

Base: horvath456/neo98, commit a41cdd472ec55d9c5522304a6d5c8287799d3f75.
GPL-2.0-or-later; see COPYING and upstream THIRD_PARTY.md.
This is an independent experimental Android port.

## Initial ISO installer (0.2.3)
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
- Genuine on-device setup completed; 216 original EXEs were indexed. Original Notepad and Explorer rendered on the ARM64 phone, with the Windows Start menu and taskbar.
- Java tests passed (60); no simulated success for missing backend.

## Known limits
Unicorn is the CPU backend. Native FEX optimization, audio, DOSBox host provider and save states remain future work. Direct3D/OpenGL/Glide GPU backend regression tests now pass on the phone; individual guest application compatibility is still experimental. Keep visible app open during installation; no background wakelock. Development-signed APK only, not a production release.

See android/README.md for packaging; tools/build_android_native.ps1 builds the native target; tools/prepare_android_installer.py and tools/stage_android_installer.py prepare the standalone installer. tools/export_android_drive.py is private local prepared-drive fallback, not an ISO installation substitute.

## 0.3.1 Vulkan graphics bring-up
- The original Neo98 offscreen Vulkan rasterizer is compiled for Android NDK r27c, with desktop WSI isolated by Android guards and static NDK shaderc for programmable shaders.
- Tested on physical Adreno (TM) 829 (Vulkan 1.4.295); upstream `test_vulkan.cpp` exits 0, including programmable shader, topology and clipped geometry, RGB565, depth/stencil, texturing, DXT1, blending, fog, lighting, indices and Glide state tests.
- CPU-side guest windows remain the original Neo98 compositor. Android UI receives deduplicated frames via JNI Bitmap transfer, using a 33 ms scheduling target rather than saving/reloading PNG every 200 ms. Final PNG remains available for diagnostics. This is GPU-backed rendering with readback, not direct Vulkan swapchain presentation.
- `tools/android_d3d6_probe.c` is an independent x86 Win32 Direct3D 6 HAL diagnostic; it checks hardware device creation, triangle drawing, pixel readback and DirectDraw display without adding Microsoft files.
- Initial baseline on the software-only ARM64 build failed at DirectDraw video-memory render-target creation (HRESULT 0x88760233).
- The app's separate **Test Vulkan GPU** and **Test Direct3D 6 hardware** buttons distinguish native device tests from the original guest runtime test.
- Physical Android integration test PASS: direct GPU test (triangle/readback and programmable pixel shader); original Windows 98 Direct3D 6 HAL application passed every API call, read back center=00FF0000 and corner=00000080, PASS=1, and presented through DirectDraw. User-visible fullscreen screenshot confirmed the red triangle on dark blue. Closing the Win32 window by touch yielded exit code 0. The original Explorer shell restarted with the user's saved wallpaper and taskbar.
- The user-installed drive marker and registry journal hashes were unchanged by the 0.3.1 APK replacement. All 60 Java import/recovery/input/ISO assertions passed.
- Tested APK SHA-256: FA6E5DB93CB7505262FE8403C8C183480A5362E02B445F6D0C83F21FCED74B4A.
## 0.3.4 hybrid GDI acceleration
- Android GDI now routes large (at least 32,768 pixels) 32-bit ROP3 operations with an 8x8 pattern to a Vulkan compute shader. Source/destination clipping and Win98 raster semantics are retained, including all 32 bits of each pixel. Overlapping same-surface operations, other formats, solid fills and small rectangles stay on the native ARM path. Readback is synchronous so the guest sees correct GDI/DIB bytes immediately.
- On physical Adreno 829, all 256 ROP3 operations matched CPU reference pixels including untouched borders, using an odd stride-width and nonzero source and destination offsets. Original guest Win32 GDI32 calls (CreateDIBPatternBrushPt, PatBlt, GetPixel) executed GPU ROP F0 at 320x240 and reported PASS=1 with correct red/blue pixels.
- Measured on the phone at 800x600, mean of 20 operations after 5 warmups, including staging, dispatch, synchronization and readback: PATCOPY 2750.8 -> 304.7 us (9.0x); PATINVERT 2895.5 -> 889.9 us (3.3x); ROP CA 4323.3 -> 1252.2 us (3.5x). These are per-operation benchmarks, not a global Windows performance multiplier.
- Hot native USER/GDI/dibeng/text drawing translation units are built with -O3. The Android frame conversion reuses its allocation. Text, most small UI primitives, solid copies, and the x86 CPU remain native software; this is partial GDI acceleration, not a GPU implementation of the whole OS or a direct Vulkan swapchain.
- User-facing test: Graphics tests > GDI acceleration (pattern ROP3). Native test target: neo98_android_gdi_tests.