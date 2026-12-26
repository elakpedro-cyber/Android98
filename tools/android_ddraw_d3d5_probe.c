/* SPDX-License-Identifier: GPL-2.0-or-later */
/* DirectDraw first interface and Direct3D 5 IDirect3DDevice2 use only the
   installed Windows 98 SE DirectX 6.1 originals, not newer runtime DLLs. */
#define COBJMACROS
#define DIRECTDRAW_VERSION 0x0500
#define DIRECT3D_VERSION 0x0500
#include "android_graphics_common.h"
#include <ddraw.h>
#include <d3d.h>
static DWORD sample(const DDSURFACEDESC *d,unsigned x,unsigned y)
{
    return pixel_at(d->lpSurface,d->lPitch,d->ddpfPixelFormat.dwRGBBitCount,
        d->ddpfPixelFormat.dwRBitMask,d->ddpfPixelFormat.dwGBitMask,d->ddpfPixelFormat.dwBBitMask,x,y);
}
void mainCRTStartup(void)
{
#ifdef TEST_D3D5
    probe_name="ANDROID_D3D5";
    HWND w=make_window("Neo98 Direct3D 5 HAL");
#else
    probe_name="ANDROID_DDRAW";
    HWND w=make_window("Neo98 DirectDraw");
#endif
    IDirectDraw *dd=NULL; IDirectDrawSurface *primary=NULL,*target=NULL; IDirectDrawClipper *clipper=NULL;
    check("DirectDrawCreate",DirectDrawCreate(NULL,&dd,NULL));
    check("cooperative",IDirectDraw_SetCooperativeLevel(dd,w,DDSCL_NORMAL));
    DDSURFACEDESC primary_desc={0};primary_desc.dwSize=sizeof primary_desc;primary_desc.dwFlags=DDSD_CAPS;
    primary_desc.ddsCaps.dwCaps=DDSCAPS_PRIMARYSURFACE;
    check("primary",IDirectDraw_CreateSurface(dd,&primary_desc,&primary,NULL));
    DDSURFACEDESC desc={0};desc.dwSize=sizeof desc;desc.dwFlags=DDSD_CAPS|DDSD_WIDTH|DDSD_HEIGHT;
    desc.dwWidth=320;desc.dwHeight=240;desc.ddsCaps.dwCaps=DDSCAPS_OFFSCREENPLAIN|DDSCAPS_VIDEOMEMORY;
#ifdef TEST_D3D5
    desc.ddsCaps.dwCaps|=DDSCAPS_3DDEVICE;
#endif
    check("video_target",IDirectDraw_CreateSurface(dd,&desc,&target,NULL));
    DDSURFACEDESC lock={0};lock.dwSize=sizeof lock;
    check("initial_lock",IDirectDrawSurface_Lock(target,NULL,&lock,DDLOCK_WAIT,NULL));
    DWORD r=lock.ddpfPixelFormat.dwRBitMask,g=lock.ddpfPixelFormat.dwGBitMask,b=lock.ddpfPixelFormat.dwBBitMask;
    result("bpp",lock.ddpfPixelFormat.dwRGBBitCount);
    fill_rect(lock.lpSurface,lock.lPitch,lock.ddpfPixelFormat.dwRGBBitCount,0,0,320,240,packed(r,g,b,0,0,128));
#ifndef TEST_D3D5
    fill_rect(lock.lpSurface,lock.lPitch,lock.ddpfPixelFormat.dwRGBBitCount,80,60,240,180,packed(r,g,b,255,0,0));
#endif
    check("initial_unlock",IDirectDrawSurface_Unlock(target,lock.lpSurface));
#ifdef TEST_D3D5
    IDirect3D2 *d3d=NULL; IDirect3DDevice2 *device=NULL; IDirect3DViewport2 *view=NULL;
    check("Direct3D2",IDirectDraw_QueryInterface(dd,&IID_IDirect3D2,(void**)&d3d));
    check("HAL",IDirect3D2_CreateDevice(d3d,&IID_IDirect3DHALDevice,target,&device));
    check("viewport",IDirect3D2_CreateViewport(d3d,&view,NULL));
    check("viewport_attach",IDirect3DDevice2_AddViewport(device,view));
    D3DVIEWPORT2 vp={0};vp.dwSize=sizeof vp;vp.dwWidth=320;vp.dwHeight=240;
    vp.dvClipX=-1;vp.dvClipY=1;vp.dvClipWidth=2;vp.dvClipHeight=2;vp.dvMaxZ=1;
    check("viewport2",IDirect3DViewport2_SetViewport2(view,&vp));
    check("currentview",IDirect3DDevice2_SetCurrentViewport(device,view));
    check("cull",IDirect3DDevice2_SetRenderState(device,D3DRENDERSTATE_CULLMODE,D3DCULL_NONE));
    check("zoff",IDirect3DDevice2_SetRenderState(device,D3DRENDERSTATE_ZENABLE,FALSE));
    D3DTLVERTEX v[3]={{160,25,.5f,1,0xffff0000,0,0,0},{25,210,.5f,1,0xffff0000,0,0,0},{295,210,.5f,1,0xffff0000,0,0,0}};
    check("begin",IDirect3DDevice2_BeginScene(device));
    check("draw",IDirect3DDevice2_DrawPrimitive(device,D3DPT_TRIANGLELIST,D3DVT_TLVERTEX,v,3,0));
    check("end",IDirect3DDevice2_EndScene(device));
#endif
    DDSURFACEDESC read={0};read.dwSize=sizeof read;
    check("readback_lock",IDirectDrawSurface_Lock(target,NULL,&read,DDLOCK_WAIT|DDLOCK_READONLY,NULL));
    DWORD center=sample(&read,160,120),corner=sample(&read,5,5);
    result("center",center);result("corner",corner);
    check("readback_unlock",IDirectDrawSurface_Unlock(target,read.lpSurface));
    check("clipper",IDirectDraw_CreateClipper(dd,0,&clipper,NULL));
    check("clipwindow",IDirectDrawClipper_SetHWnd(clipper,0,w));
    check("clipattach",IDirectDrawSurface_SetClipper(primary,clipper));
    RECT dest={0,0,320,240};POINT p={0,0};ClientToScreen(w,&p);OffsetRect(&dest,p.x,p.y);
    check("present",IDirectDrawSurface_Blt(primary,&dest,target,NULL,DDBLT_WAIT,NULL));
    hold(is_red(center)&&is_blue(corner));
}
