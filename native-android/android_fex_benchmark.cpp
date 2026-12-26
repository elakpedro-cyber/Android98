/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "x86_cpu.h"
#include "fex_bench_guest.h"
#include <algorithm>
#include <array>
#include <chrono>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <vector>
using namespace X86;
using Clock=std::chrono::steady_clock;
constexpr unsigned Code=0x100000, Data=0x600000, Gate=0x800000, Stack=0x900000;
static void check(unsigned error,const char *where){if(error){std::fprintf(stderr,"FAIL %s: %u %s\n",where,error,CpuErrorText(error));std::exit(1);}}
static void require(bool v,const char *where){if(!v){std::fprintf(stderr,"FAIL %s\n",where);std::exit(1);}}
static double ms(Clock::time_point start){return std::chrono::duration<double,std::milli>(Clock::now()-start).count();}
template<class F> static void measure(const char *name,F work,int rounds=5) {
    std::vector<double> warm;
    double cold=0.;
    for(int i=0;i<=rounds;++i){
        const auto start=Clock::now();work();const double elapsed=ms(start);
        if(!i)cold=elapsed;else warm.push_back(elapsed);
    }
    std::sort(warm.begin(),warm.end());
    std::printf("BENCH %-17s cold_ms=%9.3f warm_p50_ms=%9.3f warm_min_ms=%9.3f warm_max_ms=%9.3f\n",
               name,cold,warm[warm.size()/2],warm.front(),warm.back());
    std::fflush(stdout);
}
static void gate_hook(Cpu &cpu,unsigned,void *context) {
    auto &count=*static_cast<unsigned*>(context); ++count;
    unsigned eax=0;check(cpu.Get(Reg::Eax,eax),"gate get");check(cpu.Set(Reg::Eax,eax+1),"gate set");
}
static const char *setting(const char *key,const char *fallback) {const auto *p=std::getenv(key);return p?p:fallback;}

#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main(int argc,char **argv) {
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
    const auto backend=argc>1&&std::strcmp(argv[1],"unicorn")==0?CpuBackend::Unicorn:CpuBackend::Fex;
    Cpu *raw=nullptr;check(CreateCpu(backend,raw,"FEX universal benchmark"),"create");std::unique_ptr<Cpu> cpu(raw);
    require(cpu->Backend()==backend,"engine identity");
    printf("BENCH engine=%s MAXINST=%s MULTIBLOCK=%s X87=%s SMC=%s\n",backend==CpuBackend::Fex?"FEX":"Unicorn",
           setting("NEO98_FEX_MAXINST","300"),setting("NEO98_FEX_MULTIBLOCK","1"),
           setting("NEO98_FEX_X87","auto"),setting("NEO98_FEX_SMC","default"));
    check(cpu->Map(Code,0x220000,Prot::All),"code");
    check(cpu->Map(Data,0x30000,Prot::Read|Prot::Write),"data");
    check(cpu->Map(Gate,0x1000,Prot::All),"gate");
    check(cpu->Map(Stack,0x1000,Prot::Read|Prot::Write),"stack");
    unsigned gates=0;
    check(cpu->SetGateHook(Gate,Gate,gate_hook,&gates),"gate hook");
    const unsigned char ret=0xc3;check(cpu->Write(Gate,&ret,1),"gate ret");
    check(cpu->Set(Reg::Fpcw,0x027f),"53-bit precision");

    auto install=[&](unsigned at,const auto &bytes){check(cpu->Write(at,bytes,sizeof bytes),"install");check(cpu->InvalidateCode(at,sizeof bytes),"invalidate");};
    auto run=[&](unsigned at,const auto &bytes){check(cpu->Run(at,at+sizeof bytes,0),"run");};
    auto read32=[&](unsigned at){unsigned v=0;check(cpu->Read(at,&v,4),"read32");return v;};
    unsigned a=0x12345678,b=0;for(unsigned i=0;i<1000000;++i){a^=a<<13;a^=a>>17;a^=a<<5;if(a&1)b+=a;}
    install(Code,bench_integer);
    measure("integer_branch",[&]{run(Code,bench_integer);require(read32(Data)==b,"integer result");});

    double d[4]={1.25,2.5,0.875,0};
    check(cpu->Write(Data,d,sizeof d),"x87 constants");
    install(Code+0x1000,bench_x87);
    measure("x87_dot_53bit",[&]{run(Code+0x1000,bench_x87);double out=0;check(cpu->Read(Data+24,&out,8),"x87 result read");require(out==800000.,"x87 dot product");});
    std::array<float,8> k={2,3,4,5,1,-2,3,-4};
    std::vector<float> in(4096*4),out(in.size());
    for(unsigned i=0;i<in.size();++i)in[i]=float(int(i%127)-63);
    check(cpu->Write(Data,k.data(),sizeof k),"sse constants");
    check(cpu->Write(Data+0x1000,in.data(),in.size()*4),"sse vertices");
    install(Code+0x2000,bench_sse);
    measure("sse_vertex",[&]{run(Code+0x2000,bench_sse);check(cpu->Read(Data+0x11000,out.data(),out.size()*4),"sse output");for(unsigned i=0;i<in.size();++i)require(out[i]==in[i]*k[i%4]+k[4+i%4],"sse vertex");});
    install(Code+0x3000,bench_copy);
    measure("rep_memory_copy",[&]{run(Code+0x3000,bench_copy);check(cpu->Read(Data+0x11000,out.data(),out.size()*4),"copy output");require(!std::memcmp(in.data(),out.data(),in.size()*4),"memory copy");});
    install(Code+0x4000,bench_gate);
    measure("api_gate_100k",[&]{gates=0;check(cpu->Set(Reg::Esp,Stack+0xff0),"stack reg");run(Code+0x4000,bench_gate);require(gates==100000&&read32(Data)==gates,"api gates");});

    measure("host_mem_64k",[&]{
        for(unsigned i=0;i<512;++i){
            check(cpu->Write(Data+0x11000,in.data(),in.size()*4),"host write");
            check(cpu->Read(Data+0x11000,out.data(),out.size()*4),"host read");
        }
        require(!std::memcmp(in.data(),out.data(),in.size()*4),"host transfer");
    });
    CpuContext *first=nullptr,*second=nullptr;
    check(cpu->NewContext(first),"context allocate");
    check(cpu->NewContext(second),"context allocate");
    check(cpu->Set(Reg::Eax,111),"context eax");
    check(cpu->Save(first),"context save");
    check(cpu->Set(Reg::Eax,222),"context eax");
    check(cpu->Save(second),"context save");
    measure("restore_100k",[&]{
        for(unsigned i=0;i<50000;++i){
            check(cpu->Restore(first),"context restore");check(cpu->Restore(second),"context restore");
        }
        unsigned eax=0;check(cpu->Get(Reg::Eax,eax),"context get");require(eax==222,"context state");
    });
    // Different rounding controls must still be restored exactly, including
    // a switch back to the first context.
    check(cpu->Set(Reg::Fpcw,0x067f),"round down");
    check(cpu->Save(second),"round context save");
    for(unsigned i=0;i<8;++i){
        check(cpu->Restore(first),"context nearest");unsigned cw=0;check(cpu->Get(Reg::Fpcw,cw),"round cw");require(cw==0x027f,"nearest cw");
        check(cpu->Restore(second),"context downward");check(cpu->Get(Reg::Fpcw,cw),"round cw");require(cw==0x067f,"downward cw");
    }
    check(cpu->Restore(first),"restore nearest");cpu->FreeContext(first);cpu->FreeContext(second);

    // Many distinct guest addresses and long basic blocks stress compile
    // latency and the MAXINST cap rather than just one hot loop.
    constexpr unsigned Functions=512, Stride=0x1000, Body=384;
    std::array<unsigned,Functions> expected{};
    std::array<unsigned,Functions> lengths{};
    for(unsigned i=0;i<Functions;++i){
        std::vector<unsigned char> body{0xb8};unsigned v=i+1;
        auto emit=[&](unsigned x){for(unsigned j=0;j<4;++j)body.push_back((x>>(8*j))&255);};
        emit(v);
        for(unsigned j=0;j<Body;++j){body.push_back(0x05);unsigned n=i*17+j*31+7;emit(n);v+=n;}
        const unsigned at=Code+0x10000+i*Stride;
        check(cpu->Write(at,body.data(),body.size()),"cold code");
        lengths[i]=body.size();expected[i]=v;
    }
    measure("cold_512_funcs",[&]{for(unsigned i=0;i<Functions;++i){const unsigned at=Code+0x10000+i*Stride;check(cpu->Run(at,at+lengths[i],0),"cold run");unsigned got=0;check(cpu->Get(Reg::Eax,got),"cold read");require(got==expected[i],"cold result");}},3);
    // Full x87 switches the per-process translation format and clears the
    // cache. Run it last so that a timed auto-return cannot pollute unrelated
    // JIT and SSE workload samples.
    check(cpu->Write(Data,d,sizeof d),"restore x87 constants");
    check(cpu->Set(Reg::Fpcw,0x037f),"64-bit precision");
    measure("x87_dot_64bit",[&]{run(Code+0x1000,bench_x87);double out=0;check(cpu->Read(Data+24,&out,8),"x87 result read");require(out==800000.,"x87 dot product");});
    std::puts("BENCH PASS");
}


