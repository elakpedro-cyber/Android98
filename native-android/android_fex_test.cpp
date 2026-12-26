// SPDX-License-Identifier: GPL-2.0-or-later
#include "x86_cpu.h"
#include "linux_shared_memory.h"
#include <cstdio>
#include <cstring>
#include <memory>
#include <chrono>
#include <cstdlib>
using namespace X86;
static void require(bool ok,const char *why){if(!ok){std::fprintf(stderr,"FAIL %s\n",why);std::exit(1);}}
static void ck(unsigned code){if(code){std::fprintf(stderr,"CPU error %u %s\n",code,CpuErrorText(code));std::exit(1);}}
int main(int argc,char **argv){
 const auto backend=argc>1&&std::strcmp(argv[1],"unicorn")==0?CpuBackend::Unicorn:CpuBackend::Fex;
 Cpu *p=nullptr;ck(CreateCpu(backend,p,"Android FEX validation"));std::unique_ptr<Cpu> cpu(p);
 require(cpu->Backend()==backend,"engine identity");
 constexpr unsigned code=0x10000,data=0x20000,share=0x30000;
 ck(cpu->Map(code,4096,Prot::All));ck(cpu->Map(data,4096,Prot::Read|Prot::Write));
 // Repeated x86 integer arithmetic: 1,000,000 * (eax += 3).
 const unsigned char loop[]={0x31,0xc0,0xb9,0x40,0x42,0x0f,0x00,0x83,0xc0,0x03,0x49,0x75,0xfa,0xa3,0x00,0x00,0x02,0x00};
 ck(cpu->Write(code,loop,sizeof loop));ck(cpu->InvalidateCode(code,4096));
 for(int i=0;i<6;++i){
  const auto begin=std::chrono::steady_clock::now();ck(cpu->Run(code,code+sizeof loop,0));
  const auto ms=std::chrono::duration<double,std::milli>(std::chrono::steady_clock::now()-begin).count();
  unsigned v=0;ck(cpu->Read(data,&v,4));require(v==3000000,"integer loop result");
  std::printf("engine=%s run=%d loop_ms=%.3f result=%u\n",backend==CpuBackend::Fex?"FEX":"Unicorn",i,ms,v);
 }
 // DirectX 9 reads CPUID extended brand leaves. The virtual core index must
 // be independent of migration between physical Android CPU cores.
 for(unsigned leaf=0x80000002;leaf<=0x80000004;++leaf){
  unsigned char cpuid[]={0xb8,0,0,0,0,0x0f,0xa2};
  std::memcpy(cpuid+1,&leaf,4);
  ck(cpu->Write(code,cpuid,sizeof cpuid));ck(cpu->InvalidateCode(code,4096));ck(cpu->Run(code,code+sizeof cpuid,0));
  unsigned word=0;ck(cpu->Get(Reg::Eax,word));if(leaf==0x80000002)require(word!=0,"CPUID brand");
 }
 puts("PASS: CPUID brand leaves");
 // Two guest views alias exactly the same host bytes, no reconciliation.
 auto *shared=static_cast<unsigned*>(LinuxSharedMemory::Allocate(4096));require(shared,"memfd allocation");
 ck(cpu->MapHost(share,4096,Prot::Read|Prot::Write,shared));
 ck(cpu->MapHost(share+4096,4096,Prot::Read|Prot::Write,shared));
 const unsigned char write[]={0xc7,0x05,0x00,0x00,0x03,0x00,0x78,0x56,0x34,0x12,0xa1,0x00,0x10,0x03,0x00};
 ck(cpu->Write(code,write,sizeof write));ck(cpu->InvalidateCode(code,4096));ck(cpu->Run(code,code+sizeof write,0));
 unsigned v=0;ck(cpu->Get(Reg::Eax,v));require(v==0x12345678&&*shared==v,"shared alias");
 ck(cpu->Protect(data,4096,Prot::Read));
 const unsigned char fault[]={0xc7,0x05,0x00,0x00,0x02,0x00,0xef,0xbe,0xad,0xde};
 ck(cpu->Write(code,fault,sizeof fault));ck(cpu->InvalidateCode(code,4096));
 unsigned status=cpu->Run(code,code+sizeof fault,0);require(status==CpuError::WriteProtected,"write fault semantics");
 ck(cpu->Read(data,&v,4));require(v==3000000,"protected bytes unchanged");
 ck(cpu->Unmap(share,8192));LinuxSharedMemory::Free(shared);
 ck(cpu->Unmap(data,4096));ck(cpu->Map(data,4096,Prot::Read|Prot::Write));ck(cpu->Read(data,&v,4));require(v==0,"private remap zero");
 puts("PASS: arithmetic, code invalidation, shared aliases, page protection, fresh pages");
 return 0;
}