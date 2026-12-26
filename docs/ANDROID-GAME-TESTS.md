# Android graphics validation and Win98 game candidates

Neo98 0.3.2/0.3.3 (Android ARM64) uses the original project's Vulkan HAL, Shaderc
and the Windows 98 guest libraries from the user's installation. Vulkan
backend and direct guest pixel readbacks are distinct tests. No protected
games or Microsoft files are bundled in the APK.

## Guest runtime probes on PLR110 / Adreno 829

| Test | Status |
|---|---|
| DirectDraw video memory Lock/Unlock/Blt | PASS on original DX6.1 |
| Direct3D 5 IDirect3D2/Device2 HAL | PASS, center 00FF0000 and corner 00000080 |
| Direct3D 6 IDirect3D3 HAL | PASS on 0.3.1, actual triangle and DirectDraw presentation |
| OpenGL 1.1 ICD | PASS, renderer NEO98 ICD on Vulkan: Adreno (TM) 829, GL error 0, SwapBuffers success |
| Direct3D 7 HAL | PASS after official DX9 install: exact red/blue readback, actual triangle, exit 0 |
| Direct3D 8 HAL | PASS after official DX9 install: native D3D8 device and readback check, exit 0 |
| Direct3D 9 HAL | PASS after official DX9 install: actual red/blue image, pixel readback check, exit 0 |

The signed Microsoft DirectX 9.0c October 2006 redistributable was retrieved
from the archived [original Microsoft endpoint](https://web.archive.org/web/20200803205238if_/https://download.microsoft.com/download/d/4/6/d46cc24d-33df-4727-aa89-9512513c67d3/directx_oct2006_redist.exe).
Its Authenticode signature was verified as Microsoft Corporation and
SHA256 matched the upstream Neo98 test pin in tools/dx9_tree.py:
daa0c3e48b44356a58ec7639d0b646e0f9fc476ad680d0a92ccd771b5be76891.
Do not bundle it with the app. Original installed Win98 files remain private.
A verified local backup of Drive C and registry was made before DXSETUP.
The user accepted the license and original DXSETUP logged installation success (restart required), then exited 0. On Neo98 restart WININIT was processed. D3D7, 8 and 9 all passed their guest checks; they were closed normally with exit code 0.

Direct3D 9 HAL upstream advertises shader model 2, not model 3; OpenGL is
the original Win98 OpenGL legacy API with selected extensions, not modern GL.

## Public shareware/demo candidates (not yet tested on the phone)

| API | Game | Public demo/freeware |
|---|---|---|
| DirectDraw 2 | [DX-Ball 1.09](https://classic.blitwise.com/Scorched_Reality/DXBall19.EXE) | Author's official freeware, 820 KB |
| Direct3D 5 | [Tomb Raider II Great Wall Demo](https://classicdosgames.com/files/games/eidos/tr2demo1.exe) | Preserved original public demo, 3.6 MB |
| Direct3D 6 | [GTA 2 1999 Demo](https://archive.org/download/gta2-1999/Files/Demo/gta2demo.exe) | Original public demo, 12 MB |
| Direct3D 7 | [Unreal Tournament v348 Demo](https://archive.org/download/unreal-tournament-demo-version-348/UTDEMO348.EXE) | Preserved public demo, 53 MB |
| Direct3D 8.1 | [Asteroids 3D](https://asteroids3d.sourceforge.net/) | Developer's free game, 5.5 MB |
| Direct3D 9 | [Far Cry Demo](https://www.moddb.com/games/far-cry/downloads/far-cry-demo-1) | Public demo mirror, 497 MB |
| OpenGL | [Quake II 3.14 Demo](https://deponie.yamagi.org/quake2/idstuff/q2-314-demo-x86.exe) | Preserved official demo with documented checksum, 37 MB |

[Official UL legacy benchmarks](https://aws.futuremark.com/en/legacy-benchmarks)
provide 3DMark99/2000/2001/03 for additional Direct3D 6–9 tests.
No game downloads were installed by the port. Use only genuine public demos,
freeware or authorized copies.

Android 0.3.2 provides Import game EXE / ZIP into a unique subdirectory of
C:/GAMES, safe case-insensitive extraction, and executable basename search.
Games start in their own guest working directory, including relative assets.
