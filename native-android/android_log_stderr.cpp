// SPDX-License-Identifier: GPL-2.0-or-later
// Only the standalone Linux/QEMU validation harness uses this host log adapter.
// The APK links Android's real liblog and never includes this file.
#include <android/log.h>
#include <cstdarg>
#include <cstdio>
extern "C" int __android_log_write(int, const char *tag, const char *text)
{
    return fprintf(stderr, "%s: %s\n", tag, text);
}
extern "C" int __android_log_print(int, const char *tag, const char *format, ...)
{
    fprintf(stderr, "%s: ", tag);
    va_list args; va_start(args, format);
    int count = vfprintf(stderr, format, args);
    va_end(args);
    fputc('\n', stderr);
    return count;
}
