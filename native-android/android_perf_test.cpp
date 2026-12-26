/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_frame.h"
#include <cassert>
#include <cstdio>
#include <thread>

#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main(){
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
    using namespace AndroidPerf;
    FrameIntervals interval;
    assert(interval.MeanUs()==0);
    interval.Complete(1000);
    assert(interval.MeanUs()==0);
    interval.Complete(10001000);
    assert(interval.MeanUs()==10000);
    interval.Complete(30001000);
    assert(interval.MeanUs()==15000);
    auto t=30001000ull;
    for(unsigned i=0;i<FrameIntervals::Window;++i){t+=6000000;interval.Complete(t);}
    assert(interval.count==32&&interval.MeanUs()==6000);
    interval.Complete(t-1); // impossible on a correct monotonic clock
    assert(interval.count==0&&interval.MeanUs()==0);
    interval.Complete(t+9999999);
    assert(interval.MeanUs()==10000);
    interval={};
    assert(interval.count==0&&interval.MeanUs()==0);

    // Driver parser accepts only a complete valid interval or a named
    // percentage value with its actual '%' suffix.
    assert(ParseKgslBusy("  12   100\n")==1200);
    assert(ParseKgslBusy("0 100")==0);
    assert(ParseKgslBusy("100 100")==10000);
    assert(ParseKgslBusy("1 3")==3333);
    assert(ParseKgslBusy("18446744073709551615 18446744073709551615")==10000);
    for(auto text:{"","0 0","11 10","-1 100","+1 100","1","1x 100","1 100 4","1 100%","18446744073709551616 100"})
        assert(ParseKgslBusy(text)==-1);
    assert(ParseKgslPercent("0 %\n")==0);
    assert(ParseKgslPercent("42%")==4200);
    assert(ParseKgslPercent(" 100 % \n")==10000);
    for(auto text:{"","-1 %","101 %","100","1.5 %","1 % x","18446744073709551616 %"})
        assert(ParseKgslPercent(text)==-1);

    // Exercise the real Publish() called by the guest owner. Repeated
    // identical images count as valid producer frames, not new guest pixels.
    AndroidFrame::Reset();
    assert(AndroidFrame::Snapshot().valid==0);
    std::uint32_t pixels[]={0xff000000,0xff000000,0xff000000,0xff000000};
    auto *bytes=reinterpret_cast<const unsigned char*>(pixels);
    assert(AndroidFrame::Publish(bytes,2,2));
    auto c=AndroidFrame::Snapshot();
    assert(c.valid==1&&c.changed==1&&c.intervals.MeanUs()==0);
    std::this_thread::sleep_for(std::chrono::milliseconds(2));
    assert(AndroidFrame::Publish(bytes,2,2));
    c=AndroidFrame::Snapshot();
    assert(c.valid==2&&c.changed==1&&c.intervals.count==1&&c.intervals.MeanUs()>0);
    pixels[2]=0xffffffff;
    assert(AndroidFrame::Publish(bytes,2,2));
    c=AndroidFrame::Snapshot();
    assert(c.valid==3&&c.changed==2);
    assert(AndroidFrame::Publish(bytes,4,1)); // same area, different size
    assert(AndroidFrame::Snapshot().changed==3);
    assert(!AndroidFrame::Publish(bytes,0,1));
    assert(!AndroidFrame::Publish(nullptr,4,1));
    assert(AndroidFrame::Snapshot().valid==4);
    assert(AndroidFrame::Retain(4,1));
    c=AndroidFrame::Snapshot();
    assert(c.valid==5&&c.changed==3&&c.reused==1);
    assert(!AndroidFrame::Retain(2,2));
    AndroidFrame::Reset();
    c=AndroidFrame::Snapshot();
    assert(c.valid==0&&c.changed==0&&c.reused==0&&c.intervals.MeanUs()==0);
    assert(!AndroidFrame::Retain(4,1));

    const auto cpu=ClockNs(CLOCK_PROCESS_CPUTIME_ID),wall=ClockNs(CLOCK_MONOTONIC);
    assert(cpu>=0&&wall>=0);
    volatile std::uint64_t busy=0;
    for(unsigned i=0;i<100000;++i)busy+=i;
    assert(busy==4999950000ull);
    assert(ClockNs(CLOCK_PROCESS_CPUTIME_ID)>cpu&&ClockNs(CLOCK_MONOTONIC)>wall);
    const auto gpu=DeviceGpuBusy();
    assert(gpu==-1||(gpu>=0&&gpu<=10000));
    printf("PASS: frame publication, rolling intervals, monotonic/process clocks, strict KGSL parser (GPU sample=%lld)\n",(long long)gpu);
}
