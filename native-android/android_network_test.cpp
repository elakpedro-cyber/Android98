/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "../tools/host_net.h"
#include <cassert>
#include <cstdio>
#include <thread>
#include <chrono>
#include <cstring>
using HostNet::PosixSockets;
using NetHost::U;
static constexpr U Loop=0x7f000001;
static sockaddr_in endpoint(U address,U port=0){
    sockaddr_in in{};in.sin_family=AF_INET;in.sin_addr.s_addr=htonl(address);in.sin_port=htons(port);return in;
}
static U rawPort(int fd){
    sockaddr_in in{};socklen_t n=sizeof in;assert(!getsockname(fd,(sockaddr*)&in,&n));return ntohs(in.sin_port);
}
static bool ready(int fd,short events){
    pollfd p{fd,events,0};return poll(&p,1,1500)==1&&(p.revents&events);
}
static bool waitNet(PosixSockets &net,int id,U flag){
    const auto deadline=std::chrono::steady_clock::now()+std::chrono::milliseconds(1500);
    do {if(net.Poll(id)&flag)return true;std::this_thread::sleep_for(std::chrono::milliseconds(1));}
    while(std::chrono::steady_clock::now()<deadline);
    return false;
}
static void udpRoundTrip(PosixSockets &net,U address){
    int raw=socket(AF_INET,SOCK_DGRAM,0);assert(raw>=0);
    auto ep=endpoint(address);assert(!bind(raw,(sockaddr*)&ep,sizeof ep));
    int id=net.Open(false);assert(id>=0);
    // A fixed-port guest UDP client may widen its initial loopback bind
    // before sending to a network address. Here we directly use the host
    // wildcard binding which Widen creates for that socket.
    assert(!net.Bind(id,0,0));
    const U port=rawPort(raw);char data[16]={};
    assert(net.SendTo(id,"pong",4,0,address,port)==4);
    assert(ready(raw,POLLIN));
    sockaddr_in peer{};socklen_t len=sizeof peer;
    assert(recvfrom(raw,data,sizeof data,0,(sockaddr*)&peer,&len)==4);
    assert(!memcmp(data,"pong",4));assert(sendto(raw,data,4,0,(sockaddr*)&peer,len)==4);
    assert(waitNet(net,id,NetHost::Readable));U reply=0,replyPort=0;
    memset(data,0,sizeof data);assert(net.Receive(id,data,sizeof data,0,&reply,&replyPort)==4);
    assert(!memcmp(data,"pong",4)&&reply==address&&replyPort==port);
    net.Close(id);close(raw);
}
static void outboundTcp(PosixSockets &net,U address){
    int raw=socket(AF_INET,SOCK_STREAM,0);assert(raw>=0);
    auto ep=endpoint(address);assert(!bind(raw,(sockaddr*)&ep,sizeof ep));assert(!listen(raw,1));
    int id=net.Open(true);assert(id>=0);
    int r=net.Connect(id,address,rawPort(raw));assert(r==0||r==-NetHost::InProgress);
    assert(ready(raw,POLLIN));int peer=accept(raw,nullptr,nullptr);assert(peer>=0);
    assert(waitNet(net,id,NetHost::Writable));int error=-1;assert(!net.GetOption(id,NetHost::PendingError,error)&&!error);
    assert(net.Send(id,"ping",4,0)==4);assert(ready(peer,POLLIN));char data[8]={};
    assert(recv(peer,data,sizeof data,0)==4&&!memcmp(data,"ping",4));
    assert(send(peer,data,4,0)==4&&waitNet(net,id,NetHost::Readable));
    memset(data,0,sizeof data);assert(net.Receive(id,data,sizeof data,0,nullptr,nullptr)==4&&!memcmp(data,"ping",4));
    net.Close(id);close(peer);close(raw);
}

static NetHost::Interface nic(const char *name,U address,U mask,bool loop=false){
    NetHost::Interface i{};i.address=address;i.mask=mask;i.loopback=loop;
    std::strncpy(i.name,name,sizeof i.name-1);return i;
}
static void selection(){
    const auto wlan=nic("wlan0",0xc0a80042,0xffffff00); // 192.168.0.66/24
    const auto vgate=nic("vgate0",0xac1ecb9b,0xffffffff);
    const auto tun=nic("tun0",0xac100002,0xffffffff);
    NetHost::Interface phones[]={vgate,tun,wlan};
    auto selected=HostNet::SelectLan(phones,3);
    assert(selected&&selected.Info()=="192.168.0.66/24 (wlan0)");
    assert(selected.Contains(0xc0a80001)&&!selected.Contains(0xc0a80101)&&!selected.Contains(0xac100002));
    const auto ap=nic("ap_br_wlan1",0xc0a82b01,0xffffff00);
    const auto w2=nic("wlan2",0x0a000002,0xffffff00);
    NetHost::Interface hotspot[]={wlan,w2,ap};
    assert(HostNet::SelectLan(hotspot,3).name=="ap_br_wlan1");
    for(const char *name:{"ap0","ap_br0","ap_br_ap0","ap_br_wlan0","ap_br_wlan1","softap0","swlan0","wlan2","eth0"})
        assert(HostNet::LanCandidate(nic(name,0xc0a82b01,0xffffff00)));
    for(const char *name:{"lo","tun0","vgate0","rmnet_data0","ccmni0","br0","wlanX","ap_bridge","veth0","vpn0"})
        assert(!HostNet::LanCandidate(nic(name,0xc0a82b01,0xffffff00)));
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b01,0xffffffff)));
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b01,0xfffffffe)));
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b01,0xfffe0000))); // supernet includes public
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b01,0xff00ff00))); // noncontiguous
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b00,0xffffff00))); // network
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82bff,0xffffff00))); // broadcast
    assert(!HostNet::LanCandidate(nic("wlan0",0x64400001,0xffffff00))); // CGNAT
    assert(!HostNet::LanCandidate(nic("wlan0",0x08080808,0xffffff00)));
    assert(!HostNet::LanCandidate(nic("wlan0",0xa9fe0101,0xffffff00)));
    assert(!HostNet::LanCandidate(nic("wlan0",0xc0a82b01,0xffffff00,true)));
    assert(!HostNet::SelectLan(phones,2));
    puts("PASS: strict RFC1918 masks, Wi-Fi/hotspot priority and VPN/cellular rejection");
}
static void lanRoundTrip(const HostNet::LanEndpoint &lan){
    PosixSockets net;net.RestrictAndroidLan(lan);
    assert(net.ConfigureListen("any")&&!net.SetListen("0.0.0.0"));
    assert(net.LanInfo()==lan.Info()&&net.ListenAddress(0)==lan.address);
    net.SetOnline(false);
    assert(!net.Online()&&!net.MayWidenUdp()&&net.Query("disabled.invalid",0)==-1);
    int listener=net.Open(true);assert(listener>=0);
    assert(!net.Bind(listener,net.ListenAddress(0),0)&&!net.Listen(listener,1));
    U local=0,port=0;assert(!net.Name(listener,false,local,port)&&local==lan.address&&port);
    auto ep=endpoint(lan.address,port);int client=socket(AF_INET,SOCK_STREAM,0);
    assert(client>=0&&!connect(client,(sockaddr*)&ep,sizeof ep));
    assert(waitNet(net,listener,NetHost::Readable));U remote=0,remotePort=0;
    int accepted=net.Accept(listener,remote,remotePort);assert(accepted>=0&&lan.Contains(remote));
    assert(send(client,"ok",2,0)==2&&waitNet(net,accepted,NetHost::Readable));
    char data[8]={};assert(net.Receive(accepted,data,sizeof data,0,nullptr,nullptr)==2&&!memcmp(data,"ok",2));
    net.Close(accepted);net.Close(listener);close(client);
    // A fixed-port LAN-only UDP host receives actual datagrams without ever
    // widening away from the chosen interface.
    int udp=net.Open(false);assert(udp>=0);
    assert(!net.Bind(udp,net.ListenAddress(0),0));
    assert(!net.Name(udp,false,local,port)&&local==lan.address&&port);
    int sender=socket(AF_INET,SOCK_DGRAM,0);assert(sender>=0);
    ep=endpoint(lan.address,port);
    assert(sendto(sender,"lan",3,0,(sockaddr*)&ep,sizeof ep)==3);
    assert(waitNet(net,udp,NetHost::Readable));
    assert(net.Receive(udp,data,sizeof data,0,&remote,&remotePort)==3&&!memcmp(data,"lan",3)&&lan.Contains(remote));
    assert(net.SendTo(udp,"ok",2,0,remote,remotePort)==2&&ready(sender,POLLIN));
    assert(recv(sender,data,sizeof data,0)==2&&!memcmp(data,"ok",2));
    net.Close(udp);close(sender);
    outboundTcp(net,lan.address);udpRoundTrip(net,lan.address);
    int blocked=net.Open(true);assert(blocked>=0);
    assert(net.Connect(blocked,0xc0000201,9)==-NetHost::InProgress&&net.Poll(blocked)==0);
    net.Close(blocked);
    blocked=net.Open(false);assert(blocked>=0);
    assert(net.Bind(blocked,0x0aeeff01,0)==-NetHost::AddressNotAvailable);
    assert(net.SendTo(blocked,"drop",4,0,0xc0000201,9)==4);
    assert(!net.Name(blocked,false,local,port)&&!local&&!port);net.Close(blocked);
    net.SetOnline(true);assert(net.MayWidenUdp());
    int wide=net.Open(true);assert(wide>=0&&!net.Bind(wide,0,0)&&net.Listen(wide,1)==-NetHost::Access);
    net.Close(wide);
    puts("PASS: Internet OFF real LAN TCP listener/client, UDP fixed-port host/client, WAN blocks, WAN-on widening restored");
}

#ifdef NEO98_NETWORK_TEST_HOOK
// Test the exact route decision points on real sockets without pretending
// that QEMU has Android's netd or a real Android Network handle.
static constexpr std::uint64_t FakeHandle=0x123456789abcdef0ull;
static std::vector<std::uint64_t> routeCalls;
static bool failBind=false,failClear=false;
static int fakeBinding(std::uint64_t handle,int fd){
    assert(fd>=0);
    routeCalls.push_back(handle);
    if((handle&&failBind)||(!handle&&failClear)){errno=EACCES;return -1;}
    return 0;
}
static void networkHandleTests(const HostNet::LanEndpoint &lan){
    PosixSockets net;net.RestrictAndroidLan(lan,FakeHandle);net.SetNetworkBindingTestHook(fakeBinding);
    net.SetOnline(false);routeCalls.clear();
    int udp=net.Open(false);assert(udp>=0);
    assert(!net.Bind(udp,0,0)&&routeCalls==std::vector<std::uint64_t>{FakeHandle});
    // A forbidden Internet address must never cause a network bind/clear or
    // a real send syscall, even with a valid LAN handle.
    assert(net.SendTo(udp,"drop",4,0,0xc0000201,9)==4);
    assert(routeCalls.size()==1);net.Close(udp);
    routeCalls.clear();outboundTcp(net,lan.address);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    routeCalls.clear();udpRoundTrip(net,lan.address);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    // An unmarked socket refused by Android retains the normal OS route.
    // The route callback is not retried for each packet, and the WAN-off
    // destination guard still discards non-LAN traffic before any send.
    failBind=true;routeCalls.clear();udp=net.Open(false);assert(udp>=0);
    assert(!net.Bind(udp,0,0)&&routeCalls==std::vector<std::uint64_t>{FakeHandle});
    U host=1,port=1;assert(!net.Name(udp,false,host,port)&&host==lan.address&&port);
    int local=socket(AF_INET,SOCK_DGRAM,0);assert(local>=0);
    auto dest=endpoint(lan.address);assert(!bind(local,(sockaddr*)&dest,sizeof dest));
    assert(net.SendTo(udp,"lan",3,0,lan.address,rawPort(local))==3&&ready(local,POLLIN));
    char data[8]={};assert(recv(local,data,sizeof data,0)==3&&!memcmp(data,"lan",3));
    assert(net.SendTo(udp,"drop",4,0,0xc0000201,9)==4);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    net.Close(udp);close(local);
    routeCalls.clear();outboundTcp(net,lan.address);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    failBind=false;

    net.SetOnline(true);
    assert(!net.MayWidenUdp(lan.address)&&net.MayWidenUdp(0xc0000201));
    routeCalls.clear();outboundTcp(net,Loop);assert(routeCalls.empty());
    routeCalls.clear();outboundTcp(net,lan.address);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    // An unbound TCP listener on LAN must be pinned BEFORE listen;
    // accepted sockets keep the mark without trying a post-connect bind.
    routeCalls.clear();int listener=net.Open(true);assert(listener>=0&&!net.Listen(listener,1));
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    assert(!net.Name(listener,false,host,port)&&host==lan.address&&port);
    int client=socket(AF_INET,SOCK_STREAM,0);assert(client>=0);auto ep=endpoint(lan.address,port);
    assert(!connect(client,(sockaddr*)&ep,sizeof ep)&&waitNet(net,listener,NetHost::Readable));
    U peer=0,peerPort=0;int accepted=net.Accept(listener,peer,peerPort);assert(accepted>=0&&lan.Contains(peer));
    assert(net.Send(accepted,"ok",2,0)==2&&routeCalls.size()==1);
    net.Close(accepted);net.Close(listener);close(client);

    // Mixed unconnected UDP destinations: switch to selected LAN for LAN,
    // clear the socket-specific mark before a destination outside the CIDR.
    // Use loopback instead of any real external WAN for this regression.
    int localReceiver=socket(AF_INET,SOCK_DGRAM,0),lanReceiver=socket(AF_INET,SOCK_DGRAM,0);
    assert(localReceiver>=0&&lanReceiver>=0);
    ep=endpoint(Loop);assert(!bind(localReceiver,(sockaddr*)&ep,sizeof ep));
    ep=endpoint(lan.address);assert(!bind(lanReceiver,(sockaddr*)&ep,sizeof ep));
    udp=net.Open(false);assert(udp>=0&&!net.Bind(udp,0,0));
    routeCalls.clear();
    assert(net.SendTo(udp,"lan",3,0,lan.address,rawPort(lanReceiver))==3&&ready(lanReceiver,POLLIN));
    char bytes[8]={};assert(recv(lanReceiver,bytes,sizeof bytes,0)==3);
    assert(routeCalls==std::vector<std::uint64_t>{FakeHandle});
    failClear=true;
    assert(net.SendTo(udp,"no",2,0,Loop,rawPort(localReceiver))==-NetHost::NetworkUnreachable);
    pollfd probe{localReceiver,POLLIN,0};assert(poll(&probe,1,50)==0);
    failClear=false;
    assert(net.SendTo(udp,"local",5,0,Loop,rawPort(localReceiver))==5&&ready(localReceiver,POLLIN));
    assert(recv(localReceiver,bytes,sizeof bytes,0)==5);
    assert((routeCalls==std::vector<std::uint64_t>{FakeHandle,0,0}));
    assert(net.SendTo(udp,"lan",3,0,lan.address,rawPort(lanReceiver))==3&&ready(lanReceiver,POLLIN));
    assert(routeCalls.back()==FakeHandle);
    net.Close(udp);close(localReceiver);close(lanReceiver);
    // Handle zero means ordinary route, including hotspot configurations
    // without a published Android Network.
    PosixSockets fallback;fallback.RestrictAndroidLan(lan,0);fallback.SetNetworkBindingTestHook(fakeBinding);
    fallback.SetOnline(false);routeCalls.clear();udpRoundTrip(fallback,lan.address);assert(routeCalls.empty());
    puts("PASS: matched LAN network handle binding, inherited TCP listener mark, WAN-default reset, denied-LAN system-route fallback, failed-clear rejection, handle-zero fallback");
}
#endif

#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main(){
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
    selection();
    // Existing desktop behavior remains configurable, but the opt-in Android
    // session explicitly installs the restricted policy.
    setenv("NEO98_NET_LISTEN","any",1);
    PosixSockets desktop;assert(desktop.ConfigureListen("127.0.0.1")&&desktop.ListenAddress(0)==0);
    PosixSockets net;net.RestrictListenersToLoopback();
    assert(net.ConfigureListen("any")&&net.ListenPolicy()=="127.0.0.1");
    assert(!net.SetListen("any")&&!net.SetListen("0.0.0.0"));
    assert(net.ListenAddress(0)==Loop&&net.ListenAddress(0x0a000001)==0x0a000001);
    net.SetOnline(false);assert(!net.Online());
    // No external DNS query or SYN is emitted with the cable out.
    assert(net.Query("disabled.invalid",0)==-1);
    int offline=net.Open(true);assert(offline>=0);
    assert(net.Connect(offline,0xc0000201,9)==-NetHost::InProgress);
    assert(net.Poll(offline)==0);net.Close(offline);
    offline=net.Open(false);assert(offline>=0);
    assert(net.SendTo(offline,"drop",4,0,0xc0000201,9)==4);
    assert(net.Membership(offline,true,0xef000001,0)==-NetHost::NetworkUnreachable);
    U local=1,port=1;assert(!net.Name(offline,false,local,port)&&!local&&!port);
    net.Close(offline);puts("PASS: offline socket, DNS, multicast policy");

    net.SetOnline(true);assert(net.Online());
    int wildcard=net.Open(true);assert(wildcard>=0);
    assert(!net.Bind(wildcard,0,0));assert(net.Listen(wildcard,1)==-NetHost::Access);
    net.Close(wildcard);
    int listener=net.Open(true);assert(listener>=0);
    assert(!net.Listen(listener,1));assert(!net.Name(listener,false,local,port)&&local==Loop&&port);
    int client=socket(AF_INET,SOCK_STREAM,0);assert(client>=0);auto ep=endpoint(Loop,port);
    assert(!connect(client,(sockaddr*)&ep,sizeof ep));
    assert(waitNet(net,listener,NetHost::Readable));U remote=0,remotePort=0;
    int accepted=net.Accept(listener,remote,remotePort);assert(accepted>=0&&(remote>>24)==127);
    net.Close(accepted);net.Close(listener);close(client);
    puts("PASS: TCP wildcard denied, unbound listener safely loopback, local accept");

    // Real socket roundtrips entirely within this machine, no WAN traffic.
    outboundTcp(net,Loop);udpRoundTrip(net,Loop);
    U address=0;NetHost::Interface interfaces[32]{};
    U n=net.Interfaces(interfaces,32);
    for(U i=0;i<n;++i)if(!interfaces[i].loopback&&interfaces[i].address){address=interfaces[i].address;break;}
    if(address){
        int denied=net.Open(true);assert(denied>=0);
        assert(!net.Bind(denied,address,0));assert(net.Listen(denied,1)==-NetHost::Access);net.Close(denied);
        outboundTcp(net,address);udpRoundTrip(net,address);
        puts("PASS: explicit non-loopback TCP listener denied; TCP/UDP client roundtrip via local host interface");
        // WSL eth0's actual RFC1918 endpoint is used, never an invented bind.
        const auto lan=net.DiscoverLan();
        if(lan){
            lanRoundTrip(lan);
#ifdef NEO98_NETWORK_TEST_HOOK
            networkHandleTests(lan);
#endif
        }
        else puts("SKIP: no eligible private Wi-Fi/hotspot/ethernet LAN address");
    }else puts("SKIP: no non-loopback IPv4 interface for local route test");
    // DNS uses the provider's real asynchronous path. Localhost resolves
    // locally; no external resolver/network infrastructure required.
    for(const char *query:{"localhost","127.0.0.1"}){
        const int ticket=net.Query(query,0);assert(ticket>=0);
        U ips[8]{},count=0;char name[128]={};int answer=0;
        for(int i=0;i<200&&answer==0;++i){
            answer=net.Answer(ticket,ips,8,count,name,sizeof name);
            if(!answer)std::this_thread::sleep_for(std::chrono::milliseconds(5));
        }
        assert(answer==1&&count==1&&ips[0]==Loop);
    }
    net.SetOnline(false);assert(net.Query("disabled.invalid",0)==-1);
    unsetenv("NEO98_NET_LISTEN");
    puts("PASS: online resolver and offline reset");
}
