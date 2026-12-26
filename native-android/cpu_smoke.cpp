// SPDX-License-Identifier: GPL-2.0-or-later
#include "x86_cpu.h"
#include <cstdio>
#include <memory>
int main()
{
    X86::Cpu *raw = nullptr;
    auto error = X86::CreateCpu(X86::CpuBackend::Unicorn, raw, "Android ARM64 static smoke");
    std::unique_ptr<X86::Cpu> cpu(raw);
    constexpr unsigned address = 0x10000;
    const unsigned char code[] = {0xb8, 0x34, 0x12, 0, 0, 0x05, 0x21, 0x43, 0, 0, 0x90};
    unsigned result = 0;
    if (!error && !cpu) error = X86::CpuError::Arch;
    if (!error) error = cpu->Map(address, 0x10000, X86::Prot::All);
    if (!error) error = cpu->Write(address, code, sizeof code);
    if (!error) error = cpu->Run(address, address + sizeof code);
    if (!error) error = cpu->Get(X86::Reg::Eax, result);
    printf("Android ARM64 / Unicorn guest x86: error=%u eax=%08x expected=00005555\n", error, result);
    return error || result != 0x5555;
}
