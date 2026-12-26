/* SPDX-License-Identifier: GPL-2.0-or-later */
#pragma once
#include <array>
#include <charconv>
#include <cstdint>
#include <ctime>
#include <string_view>
#include <fcntl.h>
#include <unistd.h>

namespace AndroidPerf {
// This is the interval between successful compositor publications (not
// GPU execution time or the game's own Present-to-Present interval).
struct FrameIntervals {
    static constexpr unsigned Window=32;
    std::array<std::uint64_t,Window> samples{};
    std::uint64_t last=0,total=0;
    unsigned count=0,next=0;
    bool initialized=false;
    void Complete(std::uint64_t now) {
        if(initialized&&now>=last){
            const auto interval=now-last;
            if(count==Window)total-=samples[next];else ++count;
            samples[next]=interval;total+=interval;
            next=(next+1)%Window;
        }else if(initialized){
            // Monotonic clocks should not go backwards; discard old samples
            // rather than report a huge interval if a platform violates it.
            *this={};
        }
        last=now;initialized=true;
    }
    std::uint64_t MeanUs() const {return count?total/count/1000:0;}
};
inline std::int64_t ClockNs(clockid_t clock) {
    timespec ts{};
    if(clock_gettime(clock,&ts)!=0||ts.tv_sec<0||ts.tv_nsec<0||ts.tv_nsec>=1000000000)return -1;
    constexpr auto max=INT64_MAX;
    if(ts.tv_sec>(max-ts.tv_nsec)/1000000000)return -1;
    return static_cast<std::int64_t>(ts.tv_sec)*1000000000+ts.tv_nsec;
}

// Qualcomm KGSL's documented gpubusy file emits the two time counters of
// its latest driver interval, busy_old and total_old. This is device-wide
// busy time (not the Neo98 process or Vulkan queue). See gpubusy_show and
// kgsl_pwrctrl_busy_time in the Android kernel's msm/kgsl_pwrctrl.c.
// Missing/denied files and samples with no valid interval remain unavailable.
inline bool Space(char c){return c==' '||c=='\t'||c=='\r'||c=='\n';}
inline std::int64_t ParseKgslBusy(std::string_view text) {
    std::uint64_t busy=0,total=0;
    const char *p=text.data(),*end=p+text.size();
    while(p!=end&&Space(*p))++p;
    if(p==end)return -1;
    auto r=std::from_chars(p,end,busy);
    if(r.ec!=std::errc{}||r.ptr==end||!Space(*r.ptr))return -1;
    p=r.ptr;while(p!=end&&Space(*p))++p;
    if(p==end)return -1;
    r=std::from_chars(p,end,total);
    if(r.ec!=std::errc{})return -1;
    p=r.ptr;while(p!=end&&Space(*p))++p;
    if(p!=end||!total||busy>total)return -1;
    return static_cast<std::int64_t>((static_cast<unsigned __int128>(busy)*10000)/total);
}
inline std::int64_t ParseKgslPercent(std::string_view text) {
    std::uint64_t percent=0;
    const char *p=text.data(),*end=p+text.size();
    while(p!=end&&Space(*p))++p;
    if(p==end)return -1;
    const auto r=std::from_chars(p,end,percent);
    if(r.ec!=std::errc{}||percent>100)return -1;
    p=r.ptr;while(p!=end&&Space(*p))++p;
    if(p==end||*p++!='%')return -1;
    while(p!=end&&Space(*p))++p;
    return p==end?static_cast<std::int64_t>(percent*100):-1;
}
inline std::int64_t DeviceGpuBusy() {
#ifdef __ANDROID__
    // No elevated access, devfreq guessing, or software utilization proxy.
    const int fd=open("/sys/class/kgsl/kgsl-3d0/gpubusy",O_RDONLY|O_CLOEXEC);
    char value[128];
    if(fd>=0){
        const auto n=read(fd,value,sizeof value);
        close(fd);
        if(n<=0||n>=static_cast<ssize_t>(sizeof value))return -1;
        // If the precise interval exists but its denominator is zero, do
        // not reinterpret that unknown interval as a valid 0% measurement.
        return ParseKgslBusy({value,static_cast<std::size_t>(n)});
    }
    // Some kernels expose only the precomputed device-wide percentage to
    // applications. Its value is a driver-reported whole percent.
    const int percent=open("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",O_RDONLY|O_CLOEXEC);
    if(percent<0)return -1;
    const auto n=read(percent,value,sizeof value);
    close(percent);
    if(n<=0||n>=static_cast<ssize_t>(sizeof value))return -1;
    return ParseKgslPercent({value,static_cast<std::size_t>(n)});
#else
    return -1;
#endif
}
}
