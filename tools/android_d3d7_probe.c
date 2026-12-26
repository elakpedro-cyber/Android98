/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Original DirectDrawCreateEx/IDirect3D7 HAL, no fallback to RGB. */
#define COBJMACROS
#define DIRECTDRAW_VERSION 0x0700
#define DIRECT3D_VERSION 0x0700
#include "android_graphics_common.h"
#include <ddraw.h>
#include <d3d.h>
typedef HRESULT (WINAPI *CreateEx)(GUID*,LPVOID*,REFIID,IUnknown*);
void mainCRTStartup(void)
{
    probe_name="ANDROID_D3D7"; HWND w=make_window("Neo98 Direct3D 7 HAL");
    HMODULE library=LoadLibraryA("DDRAW.DLL");required("ddraw_loaded",library!=NULL);
    CreateEx create=(CreateEx)GetProcAddress(library,"DirectDrawCreateEx");
    required("DirectDrawCreateEx_export",create!=NULL);
    IDirectDraw7 *dd=NULL;IDirectDrawSurface7 *primary=NULL,*target=NULL;IDirectDrawClipper *clipper=NULL;
    IDirect3D7 *d3d=NULL;IDirect3DDevice7 *dev=NULL;
    check("DirectDraw7",create(NULL,(void**)&dd,&IID_IDirectDraw7,NULL));
    check("cooperative",IDirectDraw7_SetCooperativeLevel(dd,w,DDSCL_NORMAL));
    DDSURFACEDESC2 pd={0};pd.dwSize=sizeof pd;pd.dwFlags=DDSD_CAPS;pd.ddsCaps.dwCaps=DDSCAPS_PRIMARYSURFACE;
    check("primary",IDirectDraw7_CreateSurface(dd,&pd,&primary,NULL));
    DDSURFACEDESC2 d={0};d.dwSize=sizeof d;d.dwFlags=DDSD_CAPS|DDSD_WIDTH|DDSD_HEIGHT;d.dwWidth=320;d.dwHeight=240;
    d.ddsCaps.dwCaps=DDSCAPS_OFFSCREENPLAIN|DDSCAPS_3DDEVICE|DDSCAPS_VIDEOMEMORY;
    check("video_target",IDirectDraw7_CreateSurface(dd,&d,&target,NULL));
    check("Direct3D7",IDirectDraw7_QueryInterface(dd,&IID_IDirect3D7,(void**)&d3d));
    check("HAL",IDirect3D7_CreateDevice(d3d,&IID_IDirect3DHALDevice,target,&dev));
    D3DVIEWPORT7 vp={0,0,320,240,0,1};check("viewport",IDirect3DDevice7_SetViewport(dev,&vp));
    check("cull",IDirect3DDevice7_SetRenderState(dev,D3DRENDERSTATE_CULLMODE,D3DCULL_NONE));
    check("zoff",IDirect3DDevice7_SetRenderState(dev,D3DRENDERSTATE_ZENABLE,FALSE));
    check("lightingoff",IDirect3DDevice7_SetRenderState(dev,D3DRENDERSTATE_LIGHTING,FALSE));
    check("clear",IDirect3DDevice7_Clear(dev,0,NULL,D3DCLEAR_TARGET,0xff000080,1,0));
    D3DTLVERTEX v[3]={{160,25,.5f,1,0xffff0000,0,0,0},{25,210,.5f,1,0xffff0000,0,0,0},{295,210,.5f,1,0xffff0000,0,0,0}};
    check("begin",IDirect3DDevice7_BeginScene(dev));
    check("draw",IDirect3DDevice7_DrawPrimitive(dev,D3DPT_TRIANGLELIST,D3DFVF_TLVERTEX,v,3,0));
    check("end",IDirect3DDevice7_EndScene(dev));
    DDSURFACEDESC2 read={0};read.dwSize=sizeof read;
    check("readback_lock",IDirectDrawSurface7_Lock(target,NULL,&read,DDLOCK_WAIT|DDLOCK_READONLY,NULL));
    DWORD center=pixel_at(read.lpSurface,read.lPitch,read.ddpfPixelFormat.dwRGBBitCount,read.ddpfPixelFormat.dwRBitMask,read.ddpfPixelFormat.dwGBitMask,read.ddpfPixelFormat.dwBBitMask,160,120);
    DWORD corner=pixel_at(read.lpSurface,read.lPitch,read.ddpfPixelFormat.dwRGBBitCount,read.ddpfPixelFormat.dwRBitMask,read.ddpfPixelFormat.dwGBitMask,read.ddpfPixelFormat.dwBBitMask,5,5);
    result("center",center);result("corner",corner);
    check("readback_unlock",IDirectDrawSurface7_Unlock(target,NULL));
    check("clipper",IDirectDraw7_CreateClipper(dd,0,&clipper,NULL));
    check("clipwindow",IDirectDrawClipper_SetHWnd(clipper,0,w));
    check("clipattach",IDirectDrawSurface7_SetClipper(primary,clipper));
    RECT dest={0,0,320,240};POINT p={0,0};ClientToScreen(w,&p);OffsetRect(&dest,p.x,p.y);
    check("present",IDirectDrawSurface7_Blt(primary,&dest,target,NULL,DDBLT_WAIT,NULL));
    hold(is_red(center)&&is_blue(corner));
}
