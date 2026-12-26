/* SPDX-License-Identifier: GPL-2.0-or-later
   Small Win32 guest verification helpers for Android hardware renderer probes.
   No modern CRT or Microsoft redistributable is linked into these programs. */
#pragma once
#include <windows.h>
static const char *probe_name;
static void result(const char *step, DWORD value)
{
    static const char hex[]="0123456789ABCDEF";
    char text[128]; unsigned i=0,j=0;
    while(probe_name[j]&&i<40)text[i++]=probe_name[j++];
    text[i++]=' '; j=0;
    while(step[j]&&i<100)text[i++]=step[j++];
    text[i++]='=';
    for(j=0;j<8;j++)text[i++]=hex[(value>>(28-4*j))&15];
    text[i]=0; OutputDebugStringA(text);
}
static void check(const char *step,HRESULT hr)
{
    result(step,(DWORD)hr);
    if(FAILED(hr))ExitProcess(1);
}
static void required(const char *step,int okay)
{
    result(step,okay?1:0);
    if(!okay)ExitProcess(3);
}
static LRESULT CALLBACK procedure(HWND w,UINT msg,WPARAM wp,LPARAM lp)
{
    if(msg==WM_DESTROY||msg==WM_CLOSE||(msg==WM_KEYDOWN&&wp==VK_ESCAPE)){PostQuitMessage(0);return 0;}
    return DefWindowProcA(w,msg,wp,lp);
}
static HWND make_window(const char *title)
{
    WNDCLASSA wc={0}; RECT dims={0,0,320,240};
    wc.style=CS_OWNDC; wc.lpfnWndProc=procedure; wc.hInstance=GetModuleHandleA(NULL);
    wc.lpszClassName="Neo98GraphicsProbe";
    RegisterClassA(&wc);
    AdjustWindowRect(&dims,WS_OVERLAPPEDWINDOW,FALSE);
    HWND w=CreateWindowExA(0,wc.lpszClassName,title,WS_OVERLAPPEDWINDOW|WS_VISIBLE,80,60,
        dims.right-dims.left,dims.bottom-dims.top,NULL,NULL,wc.hInstance,NULL);
    required("window",w!=NULL);
    ShowWindow(w,SW_SHOW);SetForegroundWindow(w);
    return w;
}
static int is_red(DWORD n){return (n&0xff0000)>=0xe00000 && (n&0xffff)<=0x1010;}
static int is_blue(DWORD n){return (n&0xffff00)==0 && (n&0xff)>=0x60;}
static void hold(int pass)
{
    MSG msg;
    result("PASS",pass);
    while(GetMessageA(&msg,NULL,0,0)>0){TranslateMessage(&msg);DispatchMessageA(&msg);}
    ExitProcess(pass?0:2);
}
static unsigned channel(DWORD pixel,DWORD mask)
{
    unsigned shift=0;if(!mask)return 0;while(!(mask&1)){mask>>=1;shift++;}
    return ((pixel>>shift)&mask)*255/mask;
}
static DWORD pixel_at(const void *bits,LONG pitch,unsigned bpp,DWORD r,DWORD g,DWORD b,unsigned x,unsigned y)
{
    const unsigned char *p=(const unsigned char*)bits+y*pitch+x*((bpp+7)/8);
    DWORD n=0; unsigned i;for(i=0;i<(bpp+7)/8;i++)n|=(DWORD)p[i]<<(8*i);
    return (channel(n,r)<<16)|(channel(n,g)<<8)|channel(n,b);
}
static DWORD packed_channel(unsigned color,DWORD mask)
{
    unsigned shift=0;if(!mask)return 0;while(!(mask&1)){mask>>=1;shift++;}
    return ((color*mask+127)/255)<<shift;
}
static DWORD packed(DWORD r,DWORD g,DWORD b,unsigned red,unsigned green,unsigned blue)
{
    return packed_channel(red,r)|packed_channel(green,g)|packed_channel(blue,b);
}
static void fill_rect(void *data,LONG pitch,unsigned bpp,unsigned left,unsigned top,unsigned right,unsigned bottom,DWORD pixel)
{
    unsigned y,x,n=(bpp+7)/8,i;
    for(y=top;y<bottom;y++)for(x=left;x<right;x++){
        unsigned char *p=(unsigned char*)data+y*pitch+x*n;
        for(i=0;i<n;i++)p[i]=(unsigned char)(pixel>>(8*i));
    }
}
