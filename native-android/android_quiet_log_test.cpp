// SPDX-License-Identifier: GPL-2.0-or-later
#include "../tools/android_quiet_log.h"
#include <cassert>
#include <cstdio>
int main() {
 using AndroidQuietLog::Routine;
 assert(Routine("WSOCK2 ioctl 109 -> 2733"));
 assert(Routine("WSOCK2 ioctl 109 -> 0"));
 assert(Routine("DDRAW16 index=39 InquireVisRgn 3:046e: visible region result=0000805e"));
 assert(Routine("DDRAW16 index=3 primary surface access bracket 4:02ec: open result=00000000"));
 assert(Routine("DDRAW16 index=4 surface access release 4:017e: closed result=00000000"));
 assert(Routine("DDRAWDRIVER DCIBEGINACCESS 0x00040018"));
 assert(Routine("DDRAWDRIVER DCIENDACCESS 0x00040018"));
 assert(!Routine("WSOCK2 ioctl 109 -> 274c"));
 assert(!Routine("WSOCK2 ioctl 101 -> 0"));
 assert(!Routine("DDRAW16 index=39 InquireVisRgn 3:046e: failure result=88760000"));
 assert(!Routine("DDRAW16 index=39 InquireVisRgn 3:046e: no region result=00000000"));
 assert(!Routine("DDRAW16 index=3 primary surface access bracket 4:02ec: failure result=88760000"));
 assert(!Routine("DDRAWDRIVER display mode 0x00040018"));
 assert(!Routine("OutputDebugString ANDROID_LAN udp_lan=00000001"));
 assert(!Routine("Guest startup failed: missing DLL"));
 assert(!Routine(nullptr));
 std::puts("16 quiet log preservation/suppression checks PASS");
}
