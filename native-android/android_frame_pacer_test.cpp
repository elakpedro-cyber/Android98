/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_frame_pacer.h"
#include <cassert>
#include <cstdio>
#include <limits>
#include <initializer_list>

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
    const auto period=Pacer::Period(60);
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
    // No cumulative drift from variable work durations at each supported rate.
    for(float hz : {60.f,120.f,165.f}) {
        const auto interval=Pacer::Period(hz);
        Pacer stable(start,hz);
        assert(stable.Rate()==hz);
        for(int i=0;i<6000;++i) {
            const auto at=start+interval*i;
            assert(!stable.Due(at-Ns{1}));
            assert(stable.Due(at));
            assert(stable.Complete(at+interval*(i%10)/11)==0);
        }
        // Verify an in-flight overrun drops slots at each rate.
        const auto at=start+interval*6000;
        assert(stable.Complete(at+interval*2+Ns{1})==2);
        assert(!stable.Due(at+interval*3-Ns{1}));
        assert(stable.Due(at+interval*3));
    }
    assert(Pacer::Period(60)==Ns{16666667});
    assert(Pacer::Period(120)==Ns{8333333});
    assert(Pacer::Period(165)==Ns{6060606});

    Pacer changing(start,60);
    assert(changing.Complete(start)==0);
    auto switch_at=start+Ns{1000000};
    for(float hz : {165.f,120.f,60.f,30.f,165.f}) {
        const auto interval=Pacer::Period(hz);
        assert(changing.SetRate(hz,switch_at));
        assert(changing.Rate()==hz);
        assert(!changing.Due(switch_at));
        assert(!changing.Due(switch_at+interval-Ns{1}));
        assert(changing.Due(switch_at+interval));
        // Repeating the same refresh report must not postpone a frame.
        assert(!changing.SetRate(hz,switch_at+interval));
        assert(changing.Due(switch_at+interval));
        assert(changing.Complete(switch_at+interval+Ns{1000})==0);
        switch_at+=interval+Ns{2000};
    }
    for(float invalid : {0.f,29.f,166.f,std::numeric_limits<float>::infinity(),
                         std::numeric_limits<float>::quiet_NaN()}) {
        assert(!ValidRefreshRate(invalid));
        assert(!changing.SetRate(invalid,switch_at));
        assert(changing.Rate()==165.f);
    }
    assert(Pacer(start,0.f).Rate()==60.f);
    Timing timing;
    timing.Add(Ns{2000000});
    timing.Add(Ns{4000000});
    assert(timing.count==2 && timing.total==6000000 && timing.MeanMs()==3 && timing.MaxMs()==4);
    std::puts("Android frame pacing: 18000 phase-locked 60/120/165Hz slots, overruns, live rate switches, validation, timing PASS");
}
