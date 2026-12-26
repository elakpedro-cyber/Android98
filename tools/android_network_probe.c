/* SPDX-License-Identifier: GPL-2.0-or-later */
/* User-invoked Neo98 network check. No credentials, uploads or port listeners.
   A local UDP datagram round trip, then DNS and one public HTTP GET over TCP. */
#include <winsock2.h>
#include <windows.h>
#include "android_graphics_common.h"

static int ready(SOCKET s,int writing,int ms){
    fd_set read_set,write_set,error_set;
    struct timeval t;
    FD_ZERO(&read_set);FD_ZERO(&write_set);FD_ZERO(&error_set);
    if(writing)FD_SET(s,&write_set);else FD_SET(s,&read_set);
    FD_SET(s,&error_set);
    t.tv_sec=ms/1000;t.tv_usec=(ms%1000)*1000;
    return select(0,writing?NULL:&read_set,writing?&write_set:NULL,&error_set,&t)>0;
}
static int udp_loopback(void){
    SOCKET rx=INVALID_SOCKET,tx=INVALID_SOCKET;
    struct sockaddr_in a={0};
    int len=sizeof(a),ok=0;
    char data[32];
    static const char probe[]="NEO98 UDP";
    rx=socket(AF_INET,SOCK_DGRAM,IPPROTO_UDP);
    tx=socket(AF_INET,SOCK_DGRAM,IPPROTO_UDP);
    if(rx==INVALID_SOCKET||tx==INVALID_SOCKET)goto out;
    a.sin_family=AF_INET;a.sin_addr.s_addr=htonl(INADDR_LOOPBACK);
    if(bind(rx,(struct sockaddr*)&a,sizeof(a))||getsockname(rx,(struct sockaddr*)&a,&len))goto out;
    if(sendto(tx,probe,sizeof(probe),0,(struct sockaddr*)&a,sizeof(a))!=sizeof(probe))goto out;
    if(!ready(rx,0,2000))goto out;
    if(recv(rx,data,sizeof(data),0)!=sizeof(probe))goto out;
    for(int i=0;i<sizeof(probe);i++)if(data[i]!=probe[i])goto out;
    ok=1;
out:
    if(!ok)result("udp_error",WSAGetLastError());
    if(tx!=INVALID_SOCKET)closesocket(tx);
    if(rx!=INVALID_SOCKET)closesocket(rx);
    return ok;
}
static int public_http(unsigned long ip){
    SOCKET s=socket(AF_INET,SOCK_STREAM,IPPROTO_TCP);
    struct sockaddr_in a={0};
    unsigned long nonblocking=1;
    int err=0,len=sizeof(err),ok=0,n;
    char data[256];
    static const char request[]="GET / HTTP/1.0\r\nHost: example.com\r\nConnection: close\r\n\r\n";
    if(s==INVALID_SOCKET)return 0;
    a.sin_family=AF_INET;a.sin_port=htons(80);a.sin_addr.s_addr=ip;
    if(ioctlsocket(s,FIONBIO,&nonblocking))goto out;
    if(connect(s,(struct sockaddr*)&a,sizeof(a))==SOCKET_ERROR){
        err=WSAGetLastError();
        if(err!=WSAEWOULDBLOCK&&err!=WSAEINPROGRESS)goto out;
        if(!ready(s,1,7000))goto out;
        if(getsockopt(s,SOL_SOCKET,SO_ERROR,(char*)&err,&len)||err)goto out;
    }
    result("tcp_connected",1);
    if(send(s,request,sizeof(request)-1,0)!=sizeof(request)-1)goto out;
    if(!ready(s,0,7000))goto out;
    n=recv(s,data,sizeof(data),0);
    if(n>=12&&data[0]=='H'&&data[1]=='T'&&data[2]=='T'&&data[3]=='P'&&data[4]=='/'&&
       data[8]==' '&&data[9]>='1'&&data[9]<='5'&&data[10]>='0'&&data[10]<='9'&&data[11]>='0'&&data[11]<='9'){
        result("http_status",(data[9]-'0')*100+(data[10]-'0')*10+data[11]-'0');ok=1;
    }
out:
    if(!ok)result("tcp_error",err?err:WSAGetLastError());
    closesocket(s);
    return ok;
}
void mainCRTStartup(void){
    WSADATA wsa;
    int started,udp=0,dns=0,http=0;
    char text[256];
    struct hostent *host;
    probe_name="ANDROID_NET";
    started=WSAStartup(MAKEWORD(1,1),&wsa)==0;
    result("winsock",started);
    if(started){
        udp=udp_loopback();result("udp_loopback",udp);
        host=gethostbyname("example.com");
        dns=host&&host->h_addrtype==AF_INET&&host->h_length==4&&host->h_addr_list&&host->h_addr_list[0];
        result("dns",dns);
        if(dns){
            unsigned long ip=0;
            char *p=host->h_addr_list[0];
            for(int i=0;i<4;i++)ip|=((unsigned long)(unsigned char)p[i])<<(8*i);
            http=public_http(ip);
        }else result("dns_error",WSAGetLastError());
        result("http",http);WSACleanup();
    }
    wsprintfA(text,"Winsock: %s\nLocal UDP: %s\nDNS (example.com): %s\nTCP/HTTP: %s\n\nLocal UDP is not a remote-game test.",
              started?"PASS":"FAIL",udp?"PASS":"FAIL",dns?"PASS":"FAIL",http?"PASS":"FAIL");
    MessageBoxA(NULL,text,"Neo98 Network Test",MB_OK|MB_ICONINFORMATION);
    ExitProcess(started&&udp&&dns&&http?0:1);
}
