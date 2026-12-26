// SPDX-License-Identifier: GPL-2.0-or-later
#include <cstdio>
#include <cstring>
extern "C" int neo98_android_run(const char *, const char *, const char *);
extern "C" const char *neo98_android_status();
extern "C" int neo98_android_cpu_smoke();
int main(int argc, char **argv)
{
    int result;
    if (argc == 2 && !strcmp(argv[1], "--cpu"))
        result = neo98_android_cpu_smoke();
    else if (argc == 4)
        result = neo98_android_run(argv[1], argv[2], argv[3]);
    else {
        fprintf(stderr, "usage: neo98_android_smoke --cpu | drive-c C:\\guest.exe output-dir\n");
        return 2;
    }
    puts(neo98_android_status());
    return result;
}
