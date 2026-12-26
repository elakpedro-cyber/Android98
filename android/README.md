# Neo98 Android application (experimental)

This Android ARM64 app embeds Neo98's native runtime; it is not a Termux wrapper, and it is not a hardware-level PC emulator.

## On the phone

- Android 9.0 or newer on AArch64 (arm64-v8a).
- Install the APK built with the development signer.
- Optionally use **Test x86 runtime** to verify a small native x86 CPU instruction sequence before importing Windows; this is not a Windows guest test.
- Select **Choose Windows 98 SE ISO**, supply your own compatible setup image and genuine product key, and choose **Install Windows 98** when this native build supports setup. Progress and cancellation are available. The Java UI does not save the key, and a failed or canceled installation does not replace the existing drive.
- **Advanced: import prepared Neo98 ZIP** is a fallback for existing Neo98 installations. The ZIP must include both the root .neo98-index sidecar and WINDOWS directory at its root (or inside one enclosing directory). A plain Windows folder or ISO is not a prepared drive tree.
- No Windows files, valid product keys, or activation tools are supplied by this app.
- Use **Start Windows 98** for the original Explorer shell in immersive landscape mode. Alternatively choose **Select guest EXE**, search for the program, then **Run guest EXE**.
- Desktop: tap once for left-click, drag to move a window, or touch with a second finger for right-click at the first contact. The per-EXE **Input profile** selects desktop gestures, direct touch, or fullscreen WASD/arrow game controls. Game controls have held keyboard/mouse buttons and a relative-mouse drag area. **Menu** opens controls while running. **Touch: Scroll** switches setup page gestures; **Menu** reveals controls in full-screen desktop mode. Guest program compatibility is experimental. A library load, a returned success code, or a rendered frame alone are not proof that all functions of a guest program work.

The Android Storage Access Framework supplies a stream; a selected ISO is copied with a 2 GiB size limit and ISO9660 descriptor validation; a prepared ZIP tree is extracted into private internal app storage, with a 12 GiB uncompressed / 4 GiB per-file / 160,000-entry limit and a 256 MiB storage reserve. The import protects against relative traversal, absolute paths, duplicate and case-conflicting names. It replaces a prior drive only after a new tree has been extracted and checked. Game/app-created output can be written inside private storage by Neo98. Uninstalling the Android app deletes this data.

## Package from Windows

Prerequisites: JDK, Android SDK platform 35 and build-tools 35.0.0. First compile Neo98's actual Android native runtime according to the native build instructions.

```powershell
./android/package.ps1 -NativeLibDir path/to/arm64/shared/libs
```

The script checks the ELF architecture and rejects missing libneo98_android.so. Supply required native dependencies alongside it, such as libc++_shared.so if your native build uses the shared C++ runtime. An unsigned intermediate is not an installable deliverable. The script aligns the actual APK with 16 KiB native library alignment and verifies its project-local development signature. Do not use the development signer as a production release credential.

Optional `-GraphicsProbeAsset` packages the locally built open-source Direct3D 6 diagnostic for the GPU test button. The Vulkan backend build includes a native GPU smoke test and the upstream regression executable.

The final APK is written to build/android-apk/Neo98-arm64.apk by default.

## JVM-side checks

The pure Java test classes in android/tests cover ZIP import and touch/key mapping. They require no Android device, no Windows installation and no licensed guest files; they are not guest execution tests.



## 0.3.8 private beta
- Home screen separates Windows setup, games/applications and expandable diagnostics; Windows setup stays open on first launch and collapses once a desktop is installed.
- New Neo98 launcher icon and explicit version. CPU choices, Vulkan rendering and input profiles remain unchanged from 0.3.7.
- Fresh Android installation tested with a separate application ID on the physical phone: native library loaded, embedded QEMU BIOS and toolkit preflight passed. No Windows image or key is bundled.
- All seven JVM regression suites passed (89 assertions plus toolkit asset extraction and required-file checks). APK signature and 16 KiB package alignment verified.
