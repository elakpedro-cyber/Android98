/* SPDX-License-Identifier: GPL-2.0-or-later */
#pragma once
#include "../src/net_host.h"
#include <cstdio>
#include <cstring>
#include <string>

namespace HostNet {
using NetHost::U;
struct LanEndpoint {
    U address=0, mask=0;
    unsigned prefix=0;
    std::string name;
    explicit operator bool() const {return address!=0;}
    bool Contains(U peer) const {return address && (peer&mask)==(address&mask);}
    std::string Info() const {
        if(!address)return {};
        char out[96];
        snprintf(out,sizeof out,"%u.%u.%u.%u/%u (%s)",address>>24,(address>>16)&255,(address>>8)&255,address&255,prefix,name.c_str());
        return out;
    }
};
inline U PrivateMask(U address) {
    if((address&0xff000000u)==0x0a000000u)return 0xff000000u;
    if((address&0xfff00000u)==0xac100000u)return 0xfff00000u;
    if((address&0xffff0000u)==0xc0a80000u)return 0xffff0000u;
    return 0;
}
inline bool Digits(const std::string &s,size_t at,bool empty=false){
    if(at==s.size())return empty;
    for(;at<s.size();++at)if(s[at]<'0'||s[at]>'9')return false;
    return true;
}
// An allowlist, not a test for any arbitrary private-address interface.
// Hotspot/AP names outrank the normal Wi-Fi client; VPN, cellular, bridges,
// virtual interfaces and loopback cannot become an Android LAN endpoint.
inline int LanRank(const std::string &name) {
    if(name=="wlan0")return 2;
    if(name.compare(0,4,"wlan")==0&&Digits(name,4))return 1;
    if(name.compare(0,10,"ap_br_wlan")==0&&Digits(name,10))return 0;
    if(name.compare(0,8,"ap_br_ap")==0&&Digits(name,8))return 0;
    if(name.compare(0,5,"ap_br")==0&&Digits(name,5,true))return 0;
    if(name.compare(0,6,"softap")==0&&Digits(name,6,true))return 0;
    if(name.compare(0,5,"swlan")==0&&Digits(name,5,true))return 0;
    if(name.compare(0,2,"ap")==0&&Digits(name,2,true))return 0;
    if(name.compare(0,3,"eth")==0&&Digits(name,3))return 3;
    return -1;
}
inline unsigned Prefix(U mask) {
    unsigned bits=0;
    while(mask&0x80000000u){++bits;mask<<=1;}
    return mask?0:bits; // reject non-contiguous masks
}
inline LanEndpoint LanCandidate(const NetHost::Interface &interface) {
    const std::string name(interface.name,strnlen(interface.name,sizeof interface.name));
    if(interface.loopback||LanRank(name)<0)return {};
    const U private_mask=PrivateMask(interface.address);
    const unsigned prefix=Prefix(interface.mask);
    // Require a usable, wholly RFC1918 subnet, not a VPN /32 or a
    // supernet that encompasses non-private addresses.
    if(!private_mask||prefix<Prefix(private_mask)||prefix>30)return {};
    const U host=interface.address&~interface.mask;
    if(!host||host==~interface.mask)return {};
    return {interface.address,interface.mask,prefix,name};
}
inline LanEndpoint SelectLan(const NetHost::Interface *interfaces,U count) {
    LanEndpoint best;
    int best_rank=100;
    for(U i=0;i<count;++i){
        const auto candidate=LanCandidate(interfaces[i]);
        if(!candidate)continue;
        const auto rank=LanRank(candidate.name);
        if(rank<best_rank||(rank==best_rank&&
           (candidate.name<best.name||(candidate.name==best.name&&candidate.address<best.address)))){
            best=candidate;best_rank=rank;
        }
    }
    return best;
}
}
