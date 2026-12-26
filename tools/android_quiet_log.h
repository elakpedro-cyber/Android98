// SPDX-License-Identifier: GPL-2.0-or-later
#pragma once
#include <cstring>

namespace AndroidQuietLog {
template <std::size_t N> inline bool Starts(const char *line,const char (&prefix)[N]) {
    return !std::strncmp(line,prefix,N-1);
}
// This is only used for routine operation on Android, never for verbose
// developer tracing or by Linux/macOS test hosts. Keep all other results,
// guest OutputDebugString, errors, startup/exit and diagnostics.
inline bool Routine(const char *line){
    if (!line) return false;
    if (!strcmp(line,"WSOCK2 ioctl 109 -> 2733") ||
        !strcmp(line,"WSOCK2 ioctl 109 -> 0")) return true; // WSAEWOULDBLOCK/success
    if (Starts(line,"DDRAW16 index=39 InquireVisRgn ")) {
        const char *r=strstr(line," result=");
        // InquireVisRgn returns a valid GDI region handle (not an HRESULT).
        if (r && strlen(r+8)==8 && strncmp(r+8,"00000000",8) && r[8]=='0') return true;
    }
    if (Starts(line,"DDRAW16 index=3 primary surface access bracket ") ||
        Starts(line,"DDRAW16 index=4 surface access release ")) {
        const char *r=strstr(line," result=");
        if (r && !strcmp(r+8,"00000000")) return true;
    }
    if (Starts(line,"DDRAWDRIVER DCIBEGINACCESS ") ||
        Starts(line,"DDRAWDRIVER DCIENDACCESS ")) return true;
    return false;
}
}
