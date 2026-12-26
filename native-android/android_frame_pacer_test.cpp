/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_frame_pacer.h"
#include <cassert>
#include <cstdio>

// Static AArch64 bionic executables require a 64-byte-aligned TLS segment.
#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main() {
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
    using namespace AndroidFrame;
    const Clock::time_point start{};
    const auto period=Pacer::interval;
    Pacer pace(start);
    assert(pace.Due(start));
    assert(pace.Complete(start+Ns{2000000})==0);
    assert(!pace.Due(start+period-Ns{1}));
    assert(pace.Due(start+period));
    assert(pace.Lateness(start+period+Ns{100})==Ns{100});
    // 45ms work after the second slot misses precisely two 60Hz slots.
    assert(pace.Complete(start+period+Ns{45000000})==2);
    assert(!pace.Due(start+period*4-Ns{1}));
    assert(pace.Due(start+period*4));
    assert(pace.Complete(start+period*4)==0);
    // No cumulative drift from variable work durations.
    for(int i=5;i<6005;++i) {
        const auto at=start+period*i;
        assert(!pace.Due(at-Ns{1}));
        assert(pace.Due(at));
        assert(pace.Complete(at+Ns{1000000+(i%10)*1000000})==0);
    }
    Timing timing;
    timing.Add(Ns{2000000});
    timing.Add(Ns{4000000});
    assert(timing.count==2 && timing.total==6000000 && timing.MeanMs()==3 && timing.MaxMs()==4);
    std::puts("Android frame pacing: 6000 phase-locked slots, overrun skip, timing PASS");
}
