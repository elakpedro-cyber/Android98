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
static void flush_probe(Cpu *cpu){
 // FlushInstructionCache is a whole-address-space operation. Probe pages
 // across a 1MiB group boundary, sparse low/high code, and an empty flush.
 {
  constexpr unsigned sparse[]={0x000ff000,0x00100000,0x12345000,0xf0000000};
  constexpr unsigned char mov[]={0xb8,0,0,0,0};
  for(unsigned at:sparse)ck(cpu->Map(at,4096,Prot::All));
  auto install=[&](unsigned at,unsigned value){
   unsigned char bytes[sizeof mov];std::memcpy(bytes,mov,sizeof mov);
   std::memcpy(bytes+1,&value,4);ck(cpu->Write(at,bytes,sizeof bytes));
  };
  auto verify=[&](unsigned at,unsigned value){
   ck(cpu->Run(at,at+sizeof mov,0));unsigned got=0;ck(cpu->Get(Reg::Eax,got));
   require(got==value,"sparse translated code value");
  };
  for(unsigned i=0;i<4;++i){install(sparse[i],100+i);verify(sparse[i],100+i);}
  // HostPointer writes bypass the Write() invalidation hook by design. An
  // explicit FlushCode must discard those translations.
  for(unsigned i=0;i<4;++i){
   auto *ptr=static_cast<unsigned char*>(cpu->HostPointer(sparse[i],sizeof mov));
   require(ptr,"sparse host pointer");unsigned value=200+i;std::memcpy(ptr+1,&value,4);
  }
  ck(cpu->FlushCode());
  for(unsigned i=0;i<4;++i)verify(sparse[i],200+i);
  ck(cpu->Unmap(sparse[1],4096));ck(cpu->Map(sparse[1],4096,Prot::All));
  install(sparse[1],333);verify(sparse[1],333);
  ck(cpu->FlushCode());
  constexpr int iterations=1000;
  const auto start=std::chrono::steady_clock::now();
  for(int i=0;i<iterations;++i)ck(cpu->FlushCode());
  const auto elapsed=std::chrono::duration<double,std::milli>(std::chrono::steady_clock::now()-start).count();
  std::printf("FEX empty whole-space flush: %d iterations, %.3f ms total, %.3f us/call\n",iterations,elapsed,elapsed*1000/iterations);
  for(unsigned at:sparse)ck(cpu->Unmap(at,4096));
  puts("PASS: sparse code flush, direct writes, remap and repeated flush");
 }
}
static void bulk_probe(Cpu *cpu){
 // Cross-page host bulk transfer. On a 16KiB host this private page
 // becomes a side page next to a shared 4KiB page; it must retain its own
 // bytes rather than reading the unrelated contiguous direct view.
 constexpr unsigned bulk=0x40000;
 auto *block=static_cast<unsigned char*>(LinuxSharedMemory::Allocate(16384));
 require(block,"bulk memfd allocation");
 ck(cpu->Map(bulk+4096,4096,Prot::Read|Prot::Write));
 ck(cpu->MapHost(bulk,4096,Prot::Read|Prot::Write,block));
 unsigned char bytes[32],readback[32];
 for(unsigned i=0;i<32;++i)bytes[i]=static_cast<unsigned char>(i+1);
 ck(cpu->Write(bulk+4080,bytes,sizeof bytes));
 ck(cpu->Read(bulk+4080,readback,sizeof readback));
 require(!std::memcmp(bytes,readback,sizeof bytes),"cross-page host bulk transfer");
 require(!std::memcmp(block+4080,bytes,16),"cross-page shared view");
 require(cpu->Write(bulk+8190,bytes,sizeof bytes)==CpuError::WriteUnmapped,"unmapped bulk write");
 require(cpu->Read(bulk+8190,readback,sizeof readback)==CpuError::ReadUnmapped,"unmapped bulk read");
 ck(cpu->Unmap(bulk,8192));LinuxSharedMemory::Free(block);
 puts("PASS: cross-page host transfer, shared/private boundary, unmapped range rejection");
}
int main(int argc,char **argv){
 const auto backend=argc>1&&std::strcmp(argv[1],"unicorn")==0?CpuBackend::Unicorn:CpuBackend::Fex;
 Cpu *p=nullptr;ck(CreateCpu(backend,p,"Android FEX validation"));std::unique_ptr<Cpu> cpu(p);
 require(cpu->Backend()==backend,"engine identity");
 if(argc>1&&std::strcmp(argv[1],"flush-only")==0){flush_probe(cpu.get());return 0;}
 if(argc>1&&std::strcmp(argv[1],"bulk-only")==0){bulk_probe(cpu.get());return 0;}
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
 bulk_probe(cpu.get());
 ck(cpu->Unmap(data,4096));ck(cpu->Map(data,4096,Prot::Read|Prot::Write));ck(cpu->Read(data,&v,4));require(v==0,"private remap zero");
 puts("PASS: arithmetic, code invalidation, shared aliases, page protection, fresh pages");
 if(backend==CpuBackend::Fex)flush_probe(cpu.get());
 return 0;
}