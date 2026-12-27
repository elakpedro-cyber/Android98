# Neo98 Android application (experimental)

This Android ARM64 app embeds Neo98's native runtime; it is not a Termux wrapper, and it is not a hardware-level PC emulator.

## On the phone

- Android 9.0 or newer on AArch64 (arm64-v8a).
- Install the APK built with the development signer.
- **Language**: System default, English or Russian (Android per-app language); this affects the launcher, not the installed guest Windows.
- **Appearance**: System default, Light or Dark. Your choice is saved locally and changes only the Android launcher, never the Windows guest.
- Optionally use **Test x86 runtime** to verify a small native x86 CPU instruction sequence before importing Windows; this is not a Windows guest test.
- Select **Choose Windows 98 SE ISO**, supply your own compatible setup image and genuine product key, and choose **Install Windows 98** when this native build supports setup. Progress and cancellation are available. The Java UI does not save the key, and a failed or canceled installation does not replace the existing drive.
- **Advanced: import prepared Neo98 ZIP** is a fallback for existing Neo98 installations. The ZIP must include both the root .neo98-index sidecar and WINDOWS directory at its root (or inside one enclosing directory). A plain Windows folder or ISO is not a prepared drive tree.
- No Windows files, valid product keys, or activation tools are supplied by this app.
- Use **Start Windows 98** for the original Explorer shell in immersive landscape mode. Alternatively choose **Select guest EXE**, search for the program, then **Run guest EXE**.
- Desktop: tap once for left-click, drag to move a window, or touch with a second finger for right-click at the first contact. The per-EXE **Input profile** selects desktop gestures, direct touch, or fullscreen WASD/arrow game controls. Game controls have held keyboard/mouse buttons and a relative-mouse drag area. **Android Back gesture/button** toggles the fullscreen controls while running. **Touch: Scroll** switches setup page gestures; **Android Back** reveals controls in full-screen desktop mode; no floating Menu button covers the guest. Guest program compatibility is experimental. A library load, a returned success code, or a rendered frame alone are not proof that all functions of a guest program work.

The Android Storage Access Framework supplies a stream; a selected ISO is copied with a 2 GiB size limit and ISO9660 descriptor validation; a prepared ZIP tree is extracted into private internal app storage, with a 12 GiB uncompressed / 4 GiB per-file / 160,000-entry limit and a 256 MiB storage reserve. The import protects against relative traversal, absolute paths, duplicate and case-conflicting names. It replaces a prior drive only after a new tree has been extracted and checked. Game/app-created output can be written inside private storage by Neo98. Uninstalling the Android app deletes this data.

## Package from Windows

Prerequisites: JDK, Gradle 9.8.2, Android SDK platform 35, build-tools 35.0.0 and 36.0.0. The official Material Components Android 1.13.0 dependency and AndroidX are resolved with AGP 9.4.0 from Google Maven and Maven Central. First compile Neo98's actual Android native runtime according to the native build instructions.

```powershell
$env:ANDROID_HOME = (Resolve-Path ./build/android-sdk).Path
gradle -p android :app:assembleStandardRelease
./android/package.ps1 -UiApk ./android/app/build/outputs/apk/standard/release/app-standard-release-unsigned.apk -NativeLibDir path/to/arm64/shared/libs
```

If Gradle incorrectly reports official Google Maven artifacts as missing, the optional tools/android_maven_bridge.py starts a loopback-only cache of Google Maven and Maven Central. Set NEO98_MAVEN_BRIDGE=http://127.0.0.1:18765 and run the tool with the Gradle executable and arguments.

The Gradle UI APK is unsigned; the packaging script appends the existing native payload and optional setup toolkit before signing. QA builds use :app:assembleQaRelease with an independent application ID. The script checks the ELF architecture and rejects missing libneo98_android.so. Supply required native dependencies alongside it, such as libc++_shared.so if your native build uses the shared C++ runtime. An unsigned intermediate is not an installable deliverable. The script aligns the actual APK with 16 KiB native library alignment and verifies its project-local development signature. Do not use the development signer as a production release credential.

Optional `-GraphicsProbeAsset` packages the locally built open-source Direct3D 6 diagnostic for the GPU test button. The Vulkan backend build includes a native GPU smoke test and the upstream regression executable.

The final APK is written to build/android-apk/Neo98-arm64.apk by default.

## JVM-side checks

The pure Java test classes in android/tests cover ZIP import and touch/key mapping. They require no Android device, no Windows installation and no licensed guest files; they are not guest execution tests.



## 0.3.8 private beta
- Home screen separates Windows setup, games/applications and expandable diagnostics; Windows setup stays open on first launch and collapses once a desktop is installed.
- New Neo98 launcher icon and explicit version. CPU choices, Vulkan rendering and input profiles remain unchanged from 0.3.7.
- Fresh Android installation tested with a separate application ID on the physical phone: native library loaded, embedded QEMU BIOS and toolkit preflight passed. No Windows image or key is bundled.
- All seven JVM regression suites passed (89 assertions plus toolkit asset extraction and required-file checks). APK signature and 16 KiB package alignment verified.

## 0.3.9 Material 3
- Google Material Components 1.13.0 with Theme.Material3.DayNight, MaterialButton, MaterialCardView, MaterialToolbar, MaterialAlertDialogBuilder, TextInputLayout and LinearProgressIndicator. Persisted system/light/dark modes; theme switches do not alter the Windows drive.
- UI resources are built by AGP before native payload insertion; FEX, Vulkan, the installer ZIP and probes remain byte-identical to 0.3.8.
- Physical-device QA confirmed first launch, light/dark/system selection, persisted dark mode after process restart and corrected outlined key input. The verified native installer is reused within the same process on theme-only recreation.

## 0.4.0 Russian translation
- 189 paired English/Russian resources and standard Android per-app locale support, including automatic system language and manual selection. Includes launcher controls, setup/import instructions, messages, profiles, dialogs and common native/installer status prefixes. Raw diagnostic details and guest Windows remain unchanged.
- Resource references and APK localeConfig verified; all native payload and installer/probe assets are byte-identical to 0.3.9 (Gradle baseline profiles differ).

## 0.4.1 phone display and Back
- Landscape guest desktop matches device aspect ratio using a maximum 1280-pixel width and 600-pixel height (minimum supported mode 640x480). On a 2800x1272 panel this selects 1280x581, not native 2K; the compositor scales proportionally. Guest apps can still select their own fixed graphics modes.
- Fullscreen controls are toggled by Android Back via AndroidX OnBackPressedDispatcher, including system navigation gestures. No floating Menu button; the system navigation area remains available.
- 8 display/pointer tests and 21 existing key/pointer tests passed; the ARM64 runtime and Material 3 APK built and signed.

## 0.4.2 cursor, scrolling and shared Downloads folder
- Cursor profile: relative single-finger movement, one-finger tap for left click, two-finger tap for right click, and two-finger vertical swipe for mouse wheel. Direct touch and desktop profiles also recognize two-finger scrolling. The chosen profile is saved per executable, including Explorer.
- Frame presentation targets 60 Hz with phase-locked native and Android scheduling. A dynamic FEX probe on a physical ARM64 phone measured 59.99 native-to-Java transfers per second; this is not a guarantee of 60 FPS in every game.
- Select a folder inside Android Downloads using the system folder picker. A read-only local mirror appears as D: in Windows, including nested files and executable selection. Refresh updates the mirror and disconnect removes it; source files are never modified. The Android Downloads root itself is restricted by the system picker.
- Gesture unit tests and native frame-pacing tests passed; the physical-device FEX probe confirmed nested file access, denied writes, and left/right/wheel events.

## 0.4.3 guest cursor
- Enable native Windows cursor compositing for interactive Android sessions. Uses the original guest shape and hotspot and honors SetCursor/ShowCursor, instead of drawing a separate Android cursor. Headless screenshots remain cursor-free.

## 0.4.4 adaptive display cadence
- Automatic frame pacing up to 165 Hz. The device's active display refresh and sustained Android VSync callback cadence govern the target, rather than the list of supported modes. No forced display mode or external app setting changes.
- Native composition and the Android preview adapt while running; the Back controls show reported, observed and effective frequencies. The measured target is a scheduling limit, not a guarantee of application or GPU FPS.

## 0.4.5 cursor long-hold drag
- In Cursor mode, hold one finger stationary for 1 second and move; relative mouse motion is sent with LMB held at the existing cursor. Release, cancel, or a second finger releases LMB. Ordinary taps, motion, and two-finger scroll remain unchanged.

## 0.4.6 folder enumeration and FEX invalidation
- Directory population uses transient folded name/alias and free-slot indices; host directory reconciliation also indexes names. Stable node IDs, entry order, tombstones, pins and read-only D: semantics are preserved.
- FEX tracks translated guest pages per 1 MiB region, skipping empty groups during full address-space code invalidation instead of scanning all million guest pages. Self-modifying code, mapping and protection regression tests passed on a physical ARM64 phone.
- Physical-device synthetic cold directory enumeration (median of 3): 1,000 entries 111.0 to 40.7 ms; 2,000 entries 307.8 to 124.5 ms. These are storage enumeration timings, not guaranteed end-to-end Explorer speed.

## 0.4.7 independent cursor presentation
- Cursor profile draws the actual Windows pointer shape and hotspot as an Android-side overlay, independently of guest frame production. Input positions update promptly while the guest processes queued messages; real guest position and visibility are reconciled on the native thread. Other profiles and unsupported cursor modes retain guest compositing.
- This improves pointer responsiveness when Explorer is busy, not the execution speed of the underlying guest application.

## 0.4.8 generic ARM64 FEX and host performance
- Android runtime uses generic ARM64 -O2 (previously -O1); FEX itself was already optimized. No Snapdragon-only ISA tuning; hardware feature detection and exact x87, memory protection and SMC semantics are retained.
- FEX coalesces validated contiguous guest memory reads/writes; aliased side pages retain the conservative page walk. Context restoration avoids redundant FPCR writes. Physical phone median of 3 runs: 64 KiB transfer workload 1.766 to 1.540 ms, 100,000 context restores 2.727 to 2.513 ms. FEX JIT 300 instructions/multiblock remain default after variant measurements; no aggressive precision or memory checks disabled.
- Generic -O2 host physical comparison, 12 samples per workload: Win32 API 7.329 to 6.550 ms, GDI 11.762 to 11.649 ms, integer/floating point essentially unchanged, D3D9 small/nondeterministic difference within run variation. Cold 1,000-entry directory enumeration 41.3 to 31.0 ms; 2,000 entries 109.2 to 102.6 ms. These are narrowly scoped synthetic workloads, not guaranteed game FPS increases.
- Cortex-A76/A55 QEMU CPU feature-profile compatibility checks passed; these are not measurements on a real Helio phone.

## 0.4.9 shorter drag and guest keyboard
- Cursor long-hold drag now activates after 500 ms; stationary holds at the threshold do not generate false clicks.
- The Windows keyboard button opens a translucent keyboard over the live guest framebuffer, with real Win32 key-down/up events, letter and numeric/symbol layouts, and dedicated navigation keys. It does not open Android's IME or resize the guest desktop.

## 0.4.10 performance overlay
- Optional translucent non-interactive performance OSD, toggled in guest controls and persisted. The overlay samples about every 750 ms only while active.
- Guest visual FPS counts changed sampled pictures, not every game Present. Compositor FPS includes repeated pictures and the interval is the rolling mean between valid compositor publications. Android view draws, successful new-frame transfers, measured callbacks and active display Hz are separate metrics.
- CPU measures process CPU time per wall time (100% = one core); GPU reports a validated device-wide KGSL driver busy sample when readable and otherwise N/A. No root, driver or SELinux changes.

## 0.4.11 custom game-control editor
- Editable per-executable overlay layouts containing key/mouse buttons and digital four-direction sticks. Positions and sizes are relative to the guest surface; opacity, key assignments and labels are customizable.
- Editor is separate from runtime input; only saved changes affect the active profile. Runtime pads support simultaneous presses and release held inputs when editing, hiding, cancelling or stopping.

## 0.4.12 keyboard binding picker
- 106 named keys grouped into letters, numbers/symbols, navigation/control, F1-F12 and numeric keypad. Raw/reserved virtual key codes are not listed by default; advanced explicit decimal/hex entry preserves legacy bindings.

## 0.4.13 optional Windows networking
- Explicit opt-in before a Windows session, default off. Uses Neo98's native Winsock/host POSIX IPv4 network provider and Android INTERNET permission; no QEMU or root is required. Existing sessions keep their launch-time policy.
- The network check explicitly runs original NETCHECK.EXE: Winsock startup, a local UDP round trip, public example.com DNS and TCP/HTTP. A local UDP test does not prove remote co-op compatibility. Modern HTTPS and legacy DOS/IPX networking are not promised.
- Do not use the legacy Internet Explorer for sensitive browsing. No router port or firewall changes; inbound TCP listeners remain local on Android.

## 0.4.14 LAN and connection IP
- LAN is automatic for a trusted private IPv4 Wi-Fi/hotspot/Ethernet interface, independent of the existing WAN opt-in. The IP button shows the selected IPv4 address and interface; copy the plain address to a peer on the same subnet. Restart the guest after changing Wi-Fi/hotspot.
- LAN connections remain limited to the selected private subnet when WAN is off; inbound TCP listeners bind only the selected LAN address or loopback, and peers are checked against the selected subnet. No router/firewall or tethering settings are modified. Graphics probes remain isolated.
- LANCHECK.EXE is an explicitly launched, short-lived test listener (TCP and UDP port 39743). Run tools/test_android_lan_client.py <phone-ip> on another machine in the same LAN; both sockets close after the test. This is not a public server or a Doom compatibility claim.

## 0.4.15 LAN routing and VPN coexistence
- When Android exposes a matching Wi-Fi/Ethernet Network, bind individual LAN sockets to that network (not the process). WAN traffic continues through the default Android route; VPN settings are not changed. A hotspot that exposes no matching handle uses normal LAN routing; Android/VPN policies may still prevent access.
- Updated manual LAN diagnostic LANCHK15.EXE reports the UDP sender address/port. Existing LANCHECK.EXE is not overwritten.

## 0.4.16 system network policy fallback
- If Android rejects binding a previously unmarked socket to the matched local network (for example via VPN policy), retain the normal system route for allowed local destinations only. Never bypass Android's denial; a failed unbind of a LAN-marked socket for WAN remains blocked.
- LANCHK16 diagnostic requires peer acknowledgement before reporting UDP PASS, rather than considering a successful sendto proof of delivery.

## 0.4.17 independent game touch routing
- Each finger is assigned on touch-down to either its individual overlay control or the relative mouse. Holding a control first no longer steals a subsequent camera gesture, and moving a camera first does not suppress later button presses.
- Ownership stays stable while dragging. Releasing the active free finger rebases to another already-held free finger without a jump; cancellation, focus loss and menu transitions release controls. Desktop/direct-touch profiles and native CPU runtime are unchanged.
- Regression: GameTouchRouterTest checks both touch orders, two held controls plus camera, pointer handoff, duplicate events and cancel. Existing touch/profile, layout and control reference-count tests pass.

## 0.4.18 Android energy efficiency
- Retain the last complete USER frame when the authoritative generation and dimensions are unchanged; still check new frames at the detected 30–165 Hz cadence and periodically revalidate pixels. Console/blackout always use the full publication path. No new FPS cap.
- When the root and every guest child are blocked, wait for input/stop/rate changes or the next frame deadline, bounded to 1 ms for timed/network waits and 4 ms for pure input waits. Never intentionally sleep a runnable guest.
- Filter only repeated successful DirectDraw frame-access and routine nonblocking Winsock receive logs on the quiet Android route, preserving actual errors, guest diagnostics and verbose desktop logging.
- OnePlus ZDoom 1.22 host waiting for second player, identical 165 Hz setting: 8 process CPU samples mean approximately 109% to 22%; 1552 of 1626 producer slots retained the frame. Full-game battery temperature requires a longer controlled comparison. ARM64 publication test and 16 log-filter checks pass; 165 Hz timing tests preserve all 35 changing samples in a simulated second.

## 0.4.19 FEX profile-guided optimization
- FEXCore is built with ThinLTO and Clang instrumentation PGO using eight arithmetic/mixed JIT workload profiles collected on Snapdragon and Helio devices. The generic ARM64 CPU target, MAXINST=300, multiblock and existing SMC checks are unchanged. The native API bridge remains O2 because its O3/LTO trial gave no consistent improvement.
- Five interleaved benchmark samples per configuration: cold compilation of 512 functions, OnePlus 89.175 -> 58.331 ms, Redmi 135.659 -> 96.739 ms; full-precision x87 OnePlus 22.106 -> 14.043 ms, Redmi 41.479 -> 28.491 ms. Warm integer/SSE and API transitions showed no material gain. These are isolated workload timings, not game FPS.
- The local reproducibility artifacts are under build/fex-jit-20261226 (merged.profdata, training/compare scripts and JSON results). Build with tools/build_android_fex.ps1 -Output build/fex-jit-20261226/fex-pgo -EnableLto -ProfileUse build/fex-jit-20261226/merged.profdata, then configure the native Android CMake build with FEX_BUILD set to that output's absolute path, NEO98_ANDROID_FEX_LTO=ON, NEO98_ANDROID_FEX_BRIDGE_LTO=OFF and NEO98_ANDROID_FEX_BRIDGE_OPT_LEVEL=2. Standalone ARM64 FEX memory, arithmetic and code invalidation regression tests pass on both phones.

## 0.4.20 full-bleed guest display
- Android 11+ fullscreen guest opts out of automatic decor fitting and permits display cutouts on all edges. The navigation gesture remains available, its bar stays transparent, and the guest menu respects navigation/cutout insets. Launcher decor fitting is restored on return. No framebuffer pixel budget or CPU backend changes.
- Redmi 1080x2400 has a 93-pixel landscape cutout inset; first desktop launch also executes Windows installation-time tasks before Explorer appears. The guest still uses its measured aspect and at most 1280x600 pixels.

## 0.5.0 upstream synchronization
- Merged Neo98 upstream through `9d49fe5ec50d43585ea0795fe3db52a4ad9776e5` (the 0.2.38 release and later refresh-rate/alignment fixes), preserving the Android-only runtime, GPU integration, FEX LTO/PGO, cursor, controls, network policy and frame reuse.
- The original runtime now includes event/thread wake and priority corrections, the .NET Framework 2.0 helper VxD, the Shrinker decoder, graphics fixes, short-name generation improvements, and safe-mode startup. The Android launcher exposes **Start Windows in safe mode** under Advanced / diagnostics. That session uses 640x480 with no LAN or WAN, and the next ordinary start restores the normal mode. Guest refresh remains 60 Hz for legacy game timing; Android presentation still follows available display refresh.
- The installer asset now contains the new upstream public installer helpers and ISO profiles (English, German, Spanish) while retaining the existing pinned native dependency payload. Setup and ISO synthetic checks pass; a full Spanish installation and Microsoft .NET applications have not been retested on Android.
- Android CMake now reconfigures when the shared native source list changes, so new runtime translation units are linked in incremental builds.
- Validation: 31 ISO and 9 setup tests, 3384 Shrinker streams, 20289 host-volume checks, physical OnePlus FEX, Vulkan and GDI regressions, installation pre/post file hashes, and original Explorer at 1280x581 with adaptive 165 Hz presentation. The original safe-mode dialog and four corner labels appeared at 640x480 with LAN/WAN unavailable; stopping and starting normally restored the desktop and trusted LAN in the same Android process. Redmi was not connected during this update.

## 0.5.1 slow Windows Setup confirmation
- A genuine x86 QEMU PC installation with the previous version reached the product-key page, required one automatic Enter retry, and advanced through Start Wizard into hardware detection. The separate test was stopped there. On a slow ARM64 phone this interaction may take longer.
- Product-key and Start Wizard Finish confirmations hold Enter for 400 ms. Up to 10 attempts per page, each retry only if a fresh OCR observation still identifies the same page after at least 30 seconds; ordinary page changes never wait for the retry timer. Other dialogs retain the previous policy, and a rejected key still fails immediately. OCR whitespace is normalized to tolerate wrapped page titles.
- Verified all three supported languages, retry intervals and limit, instant next-page handling and rejected keys with 12 setup tests and 31 ISO tests. A real QEMU BIOS diagnostic received Enter using the new 400 ms HMP command. A complete mobile reinstallation with the new policy has not yet been performed.
