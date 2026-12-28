<p align="center"><img src="docs/images/android98-icon.png" width="128" alt="Android98 icon"></p>

<h1 align="center">Android98</h1>

<p align="center">Windows 98 SE applications and games on Android ARM64.</p>

<p align="center"><a href="https://github.com/elakpedro-cyber/Android98/releases/latest"><b>Download</b></a> · <a href="#getting-started">Getting started</a> · <a href="#build-from-source">Build from source</a></p>

Android98 is an independent, experimental Android port of [Neo98](https://github.com/horvath456/neo98) by horvath456. It brings the original Neo98 runtime to phones and tablets, with a touch-friendly launcher, native ARM64 CPU translation and Vulkan-backed graphics.

## Features

- Run the original Windows 98 Explorer desktop and Win32 applications from your own Windows 98 SE installation.
- Select the experimental FEX x86-to-ARM64 JIT or the Unicorn compatibility backend. QEMU is used for Windows installation, not normal guest application execution.
- Vulkan-backed legacy graphics: DirectDraw, Direct3D 5–9 and OpenGL, with experimental application compatibility.
- Fullscreen landscape desktop, adaptive framebuffer resolution, and display-aware presentation up to 165 Hz when supported by Android.
- Desktop touch gestures, two-finger right-click and scrolling, long-press dragging, a translucent guest keyboard, and editable per-game touch control profiles.
- Material 3 launcher with light/dark themes and English/Russian localization.
- Local multiplayer over trusted Wi-Fi/hotspot LAN; optional WAN connectivity is disabled by default.
- Windows safe mode (under Advanced / diagnostics), with networking disabled for that session; updated setup validation for Spanish Windows 98 SE.
- Import EXE/ZIP packages and optionally expose an authorized Downloads folder to the guest.

## Getting started

The current Android beta is **0.5.1**. You need:

- An ARM64 Android device running Android 9 (API 28) or later.
- Sufficient free internal storage for your guest files.
- Your own Windows 98 Second Edition installation media and product key, or an authorized prepared Neo98 drive archive.

Install a development APK built from this repository, then use **Choose Windows 98 SE ISO** to install Windows, or **Import prepared Neo98 ZIP** if you already have a compatible drive. Choose **Start Windows 98** to open the desktop or select a guest EXE to launch it directly. The Android Back gesture/button opens the guest control menu.

**Windows, product keys, proprietary game files and private drive archives are not included.** The app does not require root or the Termux app. Installation can take considerably longer than native application startup, particularly on slower phones.

## Build from source

The development build uses Python, JDK, Gradle, Android SDK 35, NDK r27c and CMake/Ninja. See the [Android build and packaging guide](android/README.md) for the tooling and APK signing process. The native runtime can be built with `tools/build_android_native.ps1`; FEX can be prepared with `tools/build_android_fex.ps1`. Installer preparation and guest graphics diagnostic sources are also included. Generated dependencies and private Windows data remain in ignored build directories.

- [Android port notes](ANDROID-PORT.md)
- [Graphics validation and compatibility notes](docs/ANDROID-GAME-TESTS.md)
- [Upstream architecture](ARCHITECTURE.md)
- [Original Neo98 project](https://github.com/horvath456/neo98)

## Status

This is experimental software, not a complete native Windows kernel or a universal PC emulator. The guest programs execute through Neo98's Win32 compatibility runtime; not every API or application works yet. Display refresh is not the same as game FPS. Compatibility and performance vary by device and application.

The 0.4.20 beta was tested on physical Snapdragon and MediaTek ARM64 Android phones, including Explorer, graphics diagnostics and legacy LAN gameplay. The 0.5.0 update integrates Neo98 0.2.38 and subsequent upstream fixes, with Android FEX, Vulkan, GDI and installer regression checks. Root is not required for normal use.

## License and credits

Android98 is a fork of [Neo98](https://github.com/horvath456/neo98), originally developed by horvath456. The original source and attribution are preserved in Git history. This project remains licensed under the [GNU GPL v2 or later](COPYING), subject to the licenses of included third-party components. See [THIRD_PARTY.md](THIRD_PARTY.md) and [LICENSES](LICENSES) for details.

Android98 is independent and is not affiliated with Microsoft or Google.
