/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_cursor.h"
#include <cassert>
#include <cstdio>
#include <climits>

#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main() {
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
    using namespace AndroidCursor;
    Model cursor;
    assert(!cursor.initialized&&!cursor.active);
    auto bounds=Bounds::Make(800,600,10,20,790,580);
    cursor.Actual({50,60},bounds);
    std::uint32_t shape[4]={0,0xff000000,0xffffffff,0xff010203};
    cursor.SetFrame(true,true,2,2,1,1,shape);
    const auto serial=cursor.serial;
    assert(serial>0&&cursor.initialized&&cursor.active&&cursor.visible);
    assert((cursor.State()==std::array<int,10>{50,60,2,2,1,1,1,1,800,600}));
    cursor.Move(false,1000,-20); // absolute motion then clipping
    assert(cursor.predicted.x==789&&cursor.predicted.y==20);
    cursor.BeginReplay(); // coalesced movement replay from actual
    cursor.Move(true,30,50);
    assert(cursor.predicted.x==80&&cursor.predicted.y==110);
    cursor.BeginDrain(); // in-flight end, new queued movement follows
    cursor.Move(true,4,5);
    assert(cursor.predicted.x==84&&cursor.predicted.y==115);
    cursor.Actual({71,102},bounds); // guest accepted a clipped/warped endpoint
    cursor.Move(true,4,5); // replay new movement, never lose it
    assert(cursor.predicted.x==75&&cursor.predicted.y==107);
    cursor.Move(true,INT_MAX,INT_MIN);
    assert(cursor.predicted.x==789&&cursor.predicted.y==20);
    cursor.SetFrame(true,true,2,2,1,1,shape);
    assert(cursor.serial==serial); // position and repeated shape don't recopy
    cursor.SetFrame(true,false,0,0,0,0,nullptr);
    assert(cursor.active&&!cursor.visible&&cursor.serial==serial);
    cursor.SetFrame(false,false,0,0,0,0,nullptr);
    assert(!cursor.active&&!cursor.visible);
    shape[3]^=1;
    cursor.SetFrame(true,true,2,2,1,1,shape);
    assert(cursor.serial>serial&&cursor.pixels[3]==shape[3]);
    const auto changed=cursor.serial;
    cursor.SetFrame(true,true,2,2,0,0,shape);
    assert(cursor.serial>changed);
    cursor.Actual({100,100},Bounds::Make(40,20,0,0,40,20));
    assert(cursor.predicted.x==39&&cursor.predicted.y==19);
    cursor.SetFrame(true,true,129,1,0,0,shape);
    assert(!cursor.active&&!cursor.visible);
    const auto old=cursor.serial;
    cursor.Reset();
    assert(!cursor.initialized&&!cursor.active&&cursor.State()[8]==0);
    cursor.SetFrame(true,false,0,0,0,0,nullptr);
    assert(cursor.serial>old&&cursor.active&&!cursor.visible);
    std::puts("Android fast cursor: prediction, clipping, queued replay, warp, shape serial, hidden/fallback/reset PASS");
}
