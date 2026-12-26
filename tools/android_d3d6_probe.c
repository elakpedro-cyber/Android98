/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Android bring-up probe for the original Win98 SE DirectX 6.x runtime.
   No DirectX 7+ install is needed. This deliberately requests HAL, never RGB. */
#define COBJMACROS
#define DIRECTDRAW_VERSION 0x0600
#define DIRECT3D_VERSION 0x0600
#include <windows.h>
#include <ddraw.h>
#include <d3d.h>
#include <string.h>

static void result(const char *step, DWORD code)
{
    static const char hex[]="0123456789ABCDEF";
    char line[100]; unsigned i=0, j=0;
    while (step[j] && i<75) line[i++]=step[j++];
    line[i++]='=';
    for(j=0;j<8;j++) line[i++]=hex[(code>>(28-4*j))&15];
    line[i]=0;
    OutputDebugStringA(line);
}
static void check(const char *step,HRESULT hr)
{
    result(step,(DWORD)hr);
    if(FAILED(hr)) ExitProcess(1);
}
static unsigned channel(DWORD pixel,DWORD mask)
{
    unsigned shift=0;
    if(!mask)return 0;
    while(!(mask&1)){mask>>=1;shift++;}
    return ((pixel>>shift)&mask)*255/mask;
}
static DWORD read_pixel(const DDSURFACEDESC2 *d,unsigned x,unsigned y)
{
    const unsigned char *p=(const unsigned char*)d->lpSurface+y*d->lPitch+x*(d->ddpfPixelFormat.dwRGBBitCount/8);
    DWORD n=0; unsigned i;
    for(i=0;i<d->ddpfPixelFormat.dwRGBBitCount/8;i++)n|=(DWORD)p[i]<<(8*i);
    return (channel(n,d->ddpfPixelFormat.dwRBitMask)<<16)|(channel(n,d->ddpfPixelFormat.dwGBitMask)<<8)|channel(n,d->ddpfPixelFormat.dwBBitMask);
}
static LRESULT CALLBACK proc(HWND w,UINT msg,WPARAM wp,LPARAM lp)
{
    if(msg==WM_DESTROY||msg==WM_CLOSE||(msg==WM_KEYDOWN&&wp==VK_ESCAPE)){PostQuitMessage(0);return 0;}
    return DefWindowProcA(w,msg,wp,lp);
}
void mainCRTStartup(void)
{
    IDirectDraw *first=NULL; IDirectDraw4 *dd=NULL;
    IDirectDrawSurface4 *primary=NULL,*target=NULL;
    IDirectDrawClipper *clipper=NULL;
    IDirect3D3 *d3d=NULL; IDirect3DDevice3 *dev=NULL; IDirect3DViewport3 *view=NULL;
    WNDCLASSA wc={0}; RECT dest={0,0,320,240}; MSG msg;
    wc.lpfnWndProc=proc; wc.hInstance=GetModuleHandleA(NULL); wc.lpszClassName="Neo98AndroidD3D6";
    RegisterClassA(&wc);
    HWND win=CreateWindowExA(0,wc.lpszClassName,"Neo98 Direct3D 6 HAL test",WS_OVERLAPPEDWINDOW|WS_VISIBLE,80,60,340,290,NULL,NULL,wc.hInstance,NULL);
    if(!win)ExitProcess(9);
    check("ANDROID_D3D6 DirectDrawCreate",DirectDrawCreate(NULL,&first,NULL));
    check("ANDROID_D3D6 DirectDraw4",IDirectDraw_QueryInterface(first,&IID_IDirectDraw4,(void**)&dd));
    IDirectDraw_Release(first);
    check("ANDROID_D3D6 cooperative",IDirectDraw4_SetCooperativeLevel(dd,win,DDSCL_NORMAL));
    DDSURFACEDESC2 d={0}; d.dwSize=sizeof d; d.dwFlags=DDSD_CAPS; d.ddsCaps.dwCaps=DDSCAPS_PRIMARYSURFACE;
    check("ANDROID_D3D6 primary",IDirectDraw4_CreateSurface(dd,&d,&primary,NULL));
    memset(&d,0,sizeof d);d.dwSize=sizeof d;d.dwFlags=DDSD_CAPS|DDSD_WIDTH|DDSD_HEIGHT;
    d.dwWidth=320;d.dwHeight=240;d.ddsCaps.dwCaps=DDSCAPS_OFFSCREENPLAIN|DDSCAPS_3DDEVICE|DDSCAPS_VIDEOMEMORY;
    check("ANDROID_D3D6 target",IDirectDraw4_CreateSurface(dd,&d,&target,NULL));
    check("ANDROID_D3D6 Direct3D3",IDirectDraw4_QueryInterface(dd,&IID_IDirect3D3,(void**)&d3d));
    check("ANDROID_D3D6 HAL",IDirect3D3_CreateDevice(d3d,&IID_IDirect3DHALDevice,target,&dev,NULL));
    check("ANDROID_D3D6 viewport",IDirect3D3_CreateViewport(d3d,&view,NULL));
    check("ANDROID_D3D6 addview",IDirect3DDevice3_AddViewport(dev,view));
    D3DVIEWPORT2 vp={0};vp.dwSize=sizeof vp;vp.dwWidth=320;vp.dwHeight=240;vp.dvClipX=-1;vp.dvClipY=1;vp.dvClipWidth=2;vp.dvClipHeight=2;vp.dvMaxZ=1;
    check("ANDROID_D3D6 view2",IDirect3DViewport3_SetViewport2(view,&vp));
    check("ANDROID_D3D6 currentview",IDirect3DDevice3_SetCurrentViewport(dev,view));
    check("ANDROID_D3D6 cull",IDirect3DDevice3_SetRenderState(dev,D3DRENDERSTATE_CULLMODE,D3DCULL_NONE));
    check("ANDROID_D3D6 zoff",IDirect3DDevice3_SetRenderState(dev,D3DRENDERSTATE_ZENABLE,FALSE));
    D3DRECT clear={0,0,320,240};
    D3DTLVERTEX v[3]={{160,25,0.5f,1,0xffff0000,0,0,0},{25,210,0.5f,1,0xffff0000,0,0,0},{295,210,0.5f,1,0xffff0000,0,0,0}};
    check("ANDROID_D3D6 clear",IDirect3DViewport3_Clear2(view,1,&clear,D3DCLEAR_TARGET,0xff000080,1,0));
    check("ANDROID_D3D6 begin",IDirect3DDevice3_BeginScene(dev));
    check("ANDROID_D3D6 draw",IDirect3DDevice3_DrawPrimitive(dev,D3DPT_TRIANGLELIST,D3DFVF_TLVERTEX,v,3,0));
    check("ANDROID_D3D6 end",IDirect3DDevice3_EndScene(dev));
    memset(&d,0,sizeof d);d.dwSize=sizeof d;
    check("ANDROID_D3D6 lock",IDirectDrawSurface4_Lock(target,NULL,&d,DDLOCK_WAIT|DDLOCK_READONLY,NULL));
    DWORD center=read_pixel(&d,160,120), corner=read_pixel(&d,5,5);
    check("ANDROID_D3D6 unlock",IDirectDrawSurface4_Unlock(target,NULL));
    result("ANDROID_D3D6 center",center);result("ANDROID_D3D6 corner",corner);
    DWORD pass=((center&0xff0000)>=0xf00000 && (center&0x00ffff)<=0x001010 && (corner&0xff0000)==0 && (corner&0xff)>=0x70);
    result("ANDROID_D3D6 PASS",pass);
    check("ANDROID_D3D6 clipper",IDirectDraw4_CreateClipper(dd,0,&clipper,NULL));
    check("ANDROID_D3D6 clipwindow",IDirectDrawClipper_SetHWnd(clipper,0,win));
    check("ANDROID_D3D6 clipattach",IDirectDrawSurface4_SetClipper(primary,clipper));
    POINT pos={0,0};ClientToScreen(win,&pos);OffsetRect(&dest,pos.x,pos.y);
    check("ANDROID_D3D6 present",IDirectDrawSurface4_Blt(primary,&dest,target,NULL,DDBLT_WAIT,NULL));
    while(GetMessageA(&msg,NULL,0,0)>0){TranslateMessage(&msg);DispatchMessageA(&msg);}
    ExitProcess(pass?0:2);
}
