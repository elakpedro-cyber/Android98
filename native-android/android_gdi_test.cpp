// SPDX-License-Identifier: GPL-2.0-or-later
#include "android_gdi_gpu.h"
#include <cstdio>
int main(){bool ok=AndroidGdi::SelfTest();std::printf("GDI Vulkan ROP3: %s\n",ok?"PASS":"FAIL");return ok?0:1;}