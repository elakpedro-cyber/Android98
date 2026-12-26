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
## 0.3.6 FEX CPU engine (experimental) for Android
- Original pinned FEXCore revision e2f973fe931e6dc2ce523795e51ca1ac3ca85816 with Neo98 patches is cross-compiled for ARM64 Android using NDK r27c. The embedded host adapter uses sparse memfd aliases for guest private/shared pages, Android ARM64 ESR/FPSIMD signal records, and hardware capability bits. No FEX Linux distribution, QEMU runtime, Windows files, or key are bundled. QEMU remains the ISO installer only.
- Build dependencies verified by exact SHA-256 pins. Run tools/build_android_fex.ps1, then configure the existing Android native CMake with -DNEO98_ANDROID_FEX=ON, then build neo98_android and optionally neo98_android_fex_tests. The Windows-host shim handles Python generators; NDK's missing atomic_ref is supplied via the checked Clang builtins compatibility header.
- Both FEX and Unicorn verified on physical ARM64: million-iteration arithmetic loop with exact result 3000000, code invalidation, shared memory aliases, page protection fault, fresh page zero, and CPUID brand leaves. Upstream BOUND exception test passed on FEX. Warm loop timings on first test: FEX ~2.77–2.86 ms versus Unicorn ~5.01–7.78 ms. The post-CPUID-fix retest also passed (~3.10–4.23 ms vs ~5.75–10.05 ms). These are microbenchmarks, not guaranteed game FPS.
- On a separate copy of the user's licensed Windows drive, original Notepad rendered and original Explorer loaded its wallpaper, icons and taskbar; same-host comparison created Shell_TrayWnd and Progman in 472 ms (FEX) versus 1,387 ms (Unicorn), one observational sample, not a complete OS boot benchmark.
- Neo98 0.3.5 initially crashed in DirectX 9 querying the processor brand: Linux getcpu() returned a physical CPU index outside FEX's single virtual CPU table. 0.3.6 patches that CPUID query to return virtual CPU zero, adds regression test of leaves 80000002–80000004, and passes the actual original Direct3D 9 HAL triangle/readback probe with FEX plus Adreno Vulkan (exit code 0, 1994 guest calls). Fullscreen Explorer and Start menu were observed on device with FEX. Other existing GPU APIs are retained; all games and uncommon x86 operations still have experimental compatibility.
- The CPU button selects FEX (experimental) or Unicorn (compatibility); choice persists. Changing it after a guest starts requires a process restart to avoid mixing memory allocators. Updated using normal APK replacement; installation marker and registry hash matched before/after 0.3.5 replacement. 0.3.6 is installed and FEX selected.
- Tested final APK SHA-256: 91787C66C1328A3CC484EEC48FA78E51844A96EEF07BFA2F80E129F23C9FB75C.
## 0.3.7 touch mouse and game input profiles
- Desktop uses one-finger tap for LMB; moving beyond touch slop before lift begins an ordinary held-button drag. Touching a second finger invokes RMB exactly at the first contact, without an extra left click when the chord is made before a drag. Either finger can lift first without another click. Cancel/pause/menu transitions release held buttons.
- Each guest EXE has its own persistent Input profile: Desktop gestures, Direct touch (immediate left down/drag/up), WASD game controls, or Arrow game controls. Overlay profiles use fullscreen and transparent touch-through pads with independent key-down/key-up, including movement, Shift, Ctrl, Space, E, Esc, Enter, Tab, LMB and RMB. Dragging the free screen area moves the mouse by native relative deltas, including DirectInput motion. Multiple controls can be held together. These are presets, not yet a freely editable Winlator-style control-layout editor.
- Native relative pointer events use the existing MouseButtons motion argument; queue coalescing sums relative deltas rather than losing motion and preserves button transitions. Extended arrows are sent with the extended scan flag.
- Verified on the physical Android phone with FEX: 18 pure Java gesture/profile cases +21 GuestInput checks; injected actual two-finger touch at (1400,600) and (1650,680), Windows context menu opened at exactly (1400,600). Actual Win32 input diagnostic received W and Space simultaneously, both releases, mouse movement, LMB/RMB down/up, PASS=1 and exited 0 (246 calls). Visible overlay screenshot shows Multi-touch: PASS. Original desktop restored.
- 0.3.7 APK installed in place, pre/post install marker and registry hashes matched. SHA256 873AE744C0D135CA865053CFA64BD2815ACB6C42FA86030F351FB4D0A4AB83A3.