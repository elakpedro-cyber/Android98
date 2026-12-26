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

#if defined(__ANDROID__) && defined(__aarch64__)
alignas(64) thread_local volatile int bionic_tls_alignment;
#endif
int main(){
#if defined(__ANDROID__) && defined(__aarch64__)
    bionic_tls_alignment=1;
#endif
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
