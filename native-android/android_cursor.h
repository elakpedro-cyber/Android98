/* SPDX-License-Identifier: GPL-2.0-or-later */
#pragma once
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>

namespace AndroidCursor {
constexpr int MaxSide=128, Capacity=MaxSide*MaxSide;
struct Point { int x=0,y=0; };
struct Bounds {
    int w=0,h=0,left=0,top=0,right=0,bottom=0;
    static Bounds Make(int w,int h,int l,int t,int r,int b) {
        Bounds out;
        if(w<=0||h<=0)return out;
        out.w=w;out.h=h;
        out.left=std::clamp(l,0,w-1);out.top=std::clamp(t,0,h-1);
        out.right=std::clamp(r,out.left+1,w);out.bottom=std::clamp(b,out.top+1,h);
        return out;
    }
    Point Clamp(std::int64_t x,std::int64_t y) const {
        if(!w||!h)return {};
        return {int(std::clamp<std::int64_t>(x,left,right-1)),
                int(std::clamp<std::int64_t>(y,top,bottom-1))};
    }
    Point Move(Point p,bool relative,int x,int y)const {
        return Clamp(relative?std::int64_t(p.x)+x:x,relative?std::int64_t(p.y)+y:y);
    }
};

// All fields belong to the runtime input mutex. Position prediction is only
// display state: guest input events retain their original scheduler semantics.
struct Model {
    Bounds bounds{};
    Point base{}, predicted{};
    std::array<std::uint32_t,Capacity> pixels{};
    int width=0,height=0,hot_x=0,hot_y=0;
    bool initialized=false,active=false,visible=false;
    std::uint64_t serial=0;
    void Reset() {
        bounds={};base=predicted={};width=height=hot_x=hot_y=0;
        initialized=active=visible=false;
        // Keep the serial monotonic across sessions.
    }
    void Actual(Point p,Bounds b) {
        bounds=b;base=predicted=b.Clamp(p.x,p.y);
    }
    void BeginReplay() {predicted=base;}
    void Move(bool relative,int x,int y) {predicted=bounds.Move(predicted,relative,x,y);}
    // A drain transfers the queued movements to an in-flight owner batch.
    // Input arriving in parallel is predicted from its projected endpoint.
    void BeginDrain() {base=predicted;}
    void SetFrame(bool separate,bool shown,int w,int h,int hx,int hy,const std::uint32_t *argb) {
        active=separate;visible=separate&&shown;
        if(!initialized){initialized=true;++serial;}
        if(!visible)return;
        if(!argb||w<=0||h<=0||w>MaxSide||h>MaxSide||hx<0||hy<0||hx>=w||hy>=h){
            active=visible=false;return;
        }
        const auto n=std::size_t(w)*h;
        if(width!=w||height!=h||hot_x!=hx||hot_y!=hy||std::memcmp(pixels.data(),argb,n*4)){
            width=w;height=h;hot_x=hx;hot_y=hy;
            std::memcpy(pixels.data(),argb,n*4);++serial;
        }
    }
    std::array<int,10> State() const {
        return {predicted.x,predicted.y,width,height,hot_x,hot_y,visible?1:0,active?1:0,bounds.w,bounds.h};
    }
};
}
