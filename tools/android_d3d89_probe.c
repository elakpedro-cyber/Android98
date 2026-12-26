/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Real Direct3D8/9 HAL device, backbuffer readback and Present. Runtime DLL
   is loaded by name so the diagnostic distinguishes a missing redistributable. */
#define COBJMACROS
#include "android_graphics_common.h"
#ifdef TEST_DX9
#include <d3d9.h>
#define ROOT IDirect3D9
#define DEVICE IDirect3DDevice9
#define SURFACE IDirect3DSurface9
#define ROOTCALL(name) IDirect3D9_##name
#define DEVCALL(name) IDirect3DDevice9_##name
#define SURCALL(name) IDirect3DSurface9_##name
#define DLL "D3D9.DLL"
#define ENTRY "Direct3DCreate9"
#define TITLE "Neo98 Direct3D 9 HAL"
#define PREFIX "ANDROID_D3D9"
#else
#include <d3d8.h>
#define ROOT IDirect3D8
#define DEVICE IDirect3DDevice8
#define SURFACE IDirect3DSurface8
#define ROOTCALL(name) IDirect3D8_##name
#define DEVCALL(name) IDirect3DDevice8_##name
#define SURCALL(name) IDirect3DSurface8_##name
#define DLL "D3D8.DLL"
#define ENTRY "Direct3DCreate8"
#define TITLE "Neo98 Direct3D 8 HAL"
#define PREFIX "ANDROID_D3D8"
#endif
typedef ROOT *(WINAPI *Create)(UINT);
static DWORD read_pixel(const D3DLOCKED_RECT *locked,D3DFORMAT format,unsigned x,unsigned y)
{
    if(format==D3DFMT_R5G6B5)
        return pixel_at(locked->pBits,locked->Pitch,16,0xf800,0x7e0,0x1f,x,y);
    if(format==D3DFMT_X1R5G5B5 || format==D3DFMT_A1R5G5B5)
        return pixel_at(locked->pBits,locked->Pitch,16,0x7c00,0x3e0,0x1f,x,y);
    if(format==D3DFMT_X8R8G8B8 || format==D3DFMT_A8R8G8B8)
        return pixel_at(locked->pBits,locked->Pitch,32,0xff0000,0xff00,0xff,x,y);
    return ~0u;
}
void mainCRTStartup(void)
{
    probe_name=PREFIX; HWND w=make_window(TITLE);
    HMODULE library=LoadLibraryA(DLL);required("runtime_loaded",library!=NULL);
    Create create=(Create)GetProcAddress(library,ENTRY);required("create_export",create!=NULL);
    ROOT *root=create(D3D_SDK_VERSION);required("root",root!=NULL);
    D3DDISPLAYMODE mode={0};check("display_mode",ROOTCALL(GetAdapterDisplayMode)(root,0,&mode));
    result("display_format",mode.Format);
#ifdef TEST_DX9
    D3DCAPS9 caps={0};
#else
    D3DCAPS8 caps={0};
#endif
    check("HAL_caps",ROOTCALL(GetDeviceCaps)(root,0,D3DDEVTYPE_HAL,&caps));
    result("pixel_shader_version",caps.PixelShaderVersion);result("vertex_shader_version",caps.VertexShaderVersion);
    D3DPRESENT_PARAMETERS pp={0};pp.BackBufferWidth=320;pp.BackBufferHeight=240;pp.BackBufferCount=1;
    pp.BackBufferFormat=mode.Format;pp.SwapEffect=D3DSWAPEFFECT_DISCARD;pp.hDeviceWindow=w;pp.Windowed=TRUE;
    pp.Flags=D3DPRESENTFLAG_LOCKABLE_BACKBUFFER;
    DEVICE *dev=NULL;
    check("HAL_device",ROOTCALL(CreateDevice)(root,0,D3DDEVTYPE_HAL,w,D3DCREATE_SOFTWARE_VERTEXPROCESSING,&pp,&dev));
    check("cull",DEVCALL(SetRenderState)(dev,D3DRS_CULLMODE,D3DCULL_NONE));
    check("zoff",DEVCALL(SetRenderState)(dev,D3DRS_ZENABLE,FALSE));
    check("lightingoff",DEVCALL(SetRenderState)(dev,D3DRS_LIGHTING,FALSE));
#ifndef TEST_DX9
    D3DVIEWPORT8 vp={0,0,320,240,0,1};
    check("viewport",DEVCALL(SetViewport)(dev,&vp));
    check("fvf",DEVCALL(SetVertexShader)(dev,D3DFVF_XYZRHW|D3DFVF_DIFFUSE));
#else
    D3DVIEWPORT9 vp={0,0,320,240,0,1};
    check("viewport",DEVCALL(SetViewport)(dev,&vp));
    check("fvf",DEVCALL(SetFVF)(dev,D3DFVF_XYZRHW|D3DFVF_DIFFUSE));
#endif
    check("clear",DEVCALL(Clear)(dev,0,NULL,D3DCLEAR_TARGET,0xff000080,1,0));
    struct Vertex{float x,y,z,rhw;DWORD color;};
    const struct Vertex v[3]={{160,25,.5f,1,0xffff0000},{25,210,.5f,1,0xffff0000},{295,210,.5f,1,0xffff0000}};
    check("begin",DEVCALL(BeginScene)(dev));check("draw",DEVCALL(DrawPrimitiveUP)(dev,D3DPT_TRIANGLELIST,1,v,sizeof(v[0])));
    check("end",DEVCALL(EndScene)(dev));
    SURFACE *back=NULL;
#ifdef TEST_DX9
    check("backbuffer",DEVCALL(GetBackBuffer)(dev,0,0,D3DBACKBUFFER_TYPE_MONO,&back));
#else
    check("backbuffer",DEVCALL(GetBackBuffer)(dev,0,D3DBACKBUFFER_TYPE_MONO,&back));
#endif
    D3DSURFACE_DESC desc={0};check("surface_desc",SURCALL(GetDesc)(back,&desc));
    D3DLOCKED_RECT lock={0};check("readback_lock",SURCALL(LockRect)(back,&lock,NULL,D3DLOCK_READONLY));
    DWORD center=read_pixel(&lock,desc.Format,160,120),corner=read_pixel(&lock,desc.Format,5,5);
    result("center",center);result("corner",corner);
    check("readback_unlock",SURCALL(UnlockRect)(back));SURCALL(Release)(back);
    check("present",DEVCALL(Present)(dev,NULL,NULL,NULL,NULL));
    hold(is_red(center)&&is_blue(corner));
}
