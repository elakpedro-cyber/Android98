/* SPDX-License-Identifier: GPL-2.0-or-later */
#pragma once
#include <chrono>
#include <cmath>
#include <cstdint>

namespace AndroidFrame {
using Clock = std::chrono::steady_clock;
using Ns = std::chrono::nanoseconds;
inline std::uint64_t Nanoseconds(Clock::duration d) {
    return static_cast<std::uint64_t>(std::chrono::duration_cast<Ns>(d).count());
}

// A stable monotonic target, independent of the time spent composing a frame.
// If a guest quantum, GPU fence or readback overruns a slot, discard it rather
// than producing a burst of old frames. No sleeping/throttling of runnable CPU.
inline constexpr float default_refresh_hz=60.f;
inline bool ValidRefreshRate(float hz) {
    return std::isfinite(hz) && hz>=30.f && hz<=165.f;
}

class Pacer {
public:
    explicit Pacer(Clock::time_point start,float hz=default_refresh_hz) : next(start) {
        if(ValidRefreshRate(hz)) rate=hz;
        interval=Period(rate);
    }
    static Ns Period(float hz) {
        return Ns{static_cast<Ns::rep>(std::llround(1.e9/double(hz)))};
    }
    float Rate() const {return rate;}
    // Switch epochs, not periods of a pending old epoch. Wait one new period
    // before the next composition, so a rate change cannot create a burst.
    bool SetRate(float hz,Clock::time_point now) {
        if(!ValidRefreshRate(hz) || hz==rate)return false;
        rate=hz;
        interval=Period(rate);
        next=now+interval;
        return true;
    }
    bool Due(Clock::time_point now) const { return now >= next; }
    Clock::duration Lateness(Clock::time_point now) const { return now - next; }
    std::uint64_t Complete(Clock::time_point now) {
        next += interval;
        if (now < next) return 0;
        const auto skipped = (now - next) / interval + 1;
        next += interval * skipped;
        return static_cast<std::uint64_t>(skipped);
    }
private:
    Clock::time_point next;
    float rate=default_refresh_hz;
    Ns interval{};
};
struct Timing {
    std::uint64_t total=0, max=0, count=0;
    void Add(Clock::duration elapsed) {
        const auto ns=Nanoseconds(elapsed);
        total+=ns;
        if(ns>max) max=ns;
        ++count;
    }
    double MeanMs() const {return count?double(total)/count/1e6:0;}
    double MaxMs() const {return double(max)/1e6;}
};
}
