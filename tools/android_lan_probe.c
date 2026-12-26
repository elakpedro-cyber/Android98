/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Explicit diagnostic: one short-lived TCP and UDP echo on a high LAN port.
   No commands, credentials, file transfer, or external traffic. */
#include <winsock2.h>
#include <windows.h>
#include "android_graphics_common.h"
#define CHECK_PORT 39743
static const char challenge[]="NEO98-LAN-0414";
static const char response[]="NEO98-LAN-PASS";
static const char acknowledgement[]="NEO98-LAN-ACK";
static int wait_read(SOCKET s,int ms){
    fd_set fd;struct timeval t;
    FD_ZERO(&fd);FD_SET(s,&fd);t.tv_sec=ms/1000;t.tv_usec=(ms%1000)*1000;
    return select(0,&fd,NULL,NULL,&t)>0;
}
static int match_text(const char *data,int n,const char *expected,int length){
    if(n!=length)return 0;
    for(int i=0;i<n;++i)if(data[i]!=expected[i])return 0;
    return 1;
}
static int match(const char *data,int n){return match_text(data,n,challenge,sizeof(challenge)-1);}
void mainCRTStartup(void){
    WSADATA wsa;int started=WSAStartup(MAKEWORD(1,1),&wsa)==0;
    SOCKET tcp=INVALID_SOCKET,udp=INVALID_SOCKET,peer=INVALID_SOCKET;
    int tcp_ok=0,udp_ok=0,bound=0,n,len;
    struct sockaddr_in local={0},from={0};
    char buf[64],text[256];
    probe_name="ANDROID_LAN";
    result("winsock",started);
    if(started){
        tcp=socket(AF_INET,SOCK_STREAM,IPPROTO_TCP);
        udp=socket(AF_INET,SOCK_DGRAM,IPPROTO_UDP);
        local.sin_family=AF_INET;local.sin_addr.s_addr=htonl(INADDR_ANY);local.sin_port=htons(CHECK_PORT);
        if(tcp!=INVALID_SOCKET&&udp!=INVALID_SOCKET&&!bind(tcp,(struct sockaddr*)&local,sizeof(local))&&
            !listen(tcp,1)&&!bind(udp,(struct sockaddr*)&local,sizeof(local))){
            bound=1;result("ready",CHECK_PORT);
            if(wait_read(tcp,15000)){
                len=sizeof(from);peer=accept(tcp,(struct sockaddr*)&from,&len);
                if(peer!=INVALID_SOCKET&&wait_read(peer,3000)){
                    n=recv(peer,buf,sizeof(buf),0);
                    if(match(buf,n)&&send(peer,response,sizeof(response)-1,0)==sizeof(response)-1)tcp_ok=1;
                }
            }
            if(wait_read(udp,10000)){
                len=sizeof(from);n=recvfrom(udp,buf,sizeof(buf),0,(struct sockaddr*)&from,&len);
                result("udp_peer_addr",ntohl(from.sin_addr.s_addr));result("udp_peer_port",ntohs(from.sin_port));result("udp_peer_len",len);if(match(buf,n)){
                    result("udp_received",1);
                    if(sendto(udp,response,sizeof(response)-1,0,(struct sockaddr*)&from,len)==sizeof(response)-1){
                        result("udp_reply_sent",1);
                        if(wait_read(udp,3000)){
                            struct sockaddr_in ack_peer={0};int ack_len=sizeof(ack_peer);
                            int ack_n=recvfrom(udp,buf,sizeof(buf),0,(struct sockaddr*)&ack_peer,&ack_len);
                            udp_ok=ack_peer.sin_addr.s_addr==from.sin_addr.s_addr&&ack_peer.sin_port==from.sin_port&&
                              match_text(buf,ack_n,acknowledgement,sizeof(acknowledgement)-1);
                        }
                    }
                }
            }
        }else result("bind_error",WSAGetLastError());
        if(peer!=INVALID_SOCKET)closesocket(peer);
        if(tcp!=INVALID_SOCKET)closesocket(tcp);
        if(udp!=INVALID_SOCKET)closesocket(udp);
        result("tcp_lan",tcp_ok);result("udp_lan",udp_ok);WSACleanup();
    }
    wsprintfA(text,"Winsock: %s\nLAN bind: %s\nTCP peer: %s\nUDP peer: %s\n\nTest listeners are now closed.",
      started?"PASS":"FAIL",bound?"PASS":"FAIL",tcp_ok?"PASS":"FAIL",udp_ok?"PASS":"FAIL");
    MessageBoxA(NULL,text,"Neo98 LAN Test",MB_OK|MB_ICONINFORMATION);
    ExitProcess(started&&bound&&tcp_ok&&udp_ok?0:1);
}
