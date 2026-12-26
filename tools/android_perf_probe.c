/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Original, deterministic Win32/Direct3D 9 workload for Neo98 comparisons.
   Times are guest QPC microseconds, not a third-party game FPS benchmark. */
#define COBJMACROS
#include "android_graphics_common.h"
#include <d3d9.h>
typedef IDirect3D9 *(WINAPI *Create9)(UINT);
static LARGE_INTEGER freq,origin;
static volatile DWORD sink;
static DWORD now_us(void) {
    LARGE_INTEGER t;
    QueryPerformanceCounter(&t);
    return (DWORD)(((t.QuadPart-origin.QuadPart)*1000000LL)/freq.QuadPart);
}
static DWORD integer_loop(void){
    DWORD state=0x5ca17f3du, total=0;
    for(unsigned i=0;i<12000000u;++i){
        state=state*1664525u+1013904223u;
        if(state&0x80000000u)total^=state>>7;else total+=state^(i<<7);
        total=(total<<5)|(total>>27);
    }
    return total;
}
typedef struct {float x,y,z,vx,vy,vz;} Entity;
static Entity entities[512];
static DWORD simulation(void){
    for(unsigned i=0;i<512;i++){
        entities[i].x=(float)(i%97)*.01f;
        entities[i].y=(float)(i%53)*.02f;
        entities[i].z=(float)(i%31)*.03f;
        entities[i].vx=.1f;entities[i].vy=.2f;entities[i].vz=.3f;
    }
    for(unsigned step=0;step<12000u;step++){
        for(unsigned i=0;i<512;i++){
            Entity *e=&entities[i];
            e->vx=(e->vx+.001f*e->y)*.999f;
            e->vy=(e->vy-.002f*e->z)*.999f;
            e->vz=(e->vz+.003f*e->x)*.999f;
            e->x+=e->vx*.016f;e->y+=e->vy*.016f;e->z+=e->vz*.016f;
            if(e->x>10||e->x< -10)e->vx=-e->vx;
            if(e->y>10||e->y< -10)e->vy=-e->vy;
            if(e->z>10||e->z< -10)e->vz=-e->vz;
        }
    }
    DWORD sum=0;
    for(unsigned i=0;i<512;i++)sum+=(DWORD)(int)(entities[i].x*1000+entities[i].y*1000+entities[i].z*1000);
    return sum;
}
static DWORD api_loop(HWND w){
    DWORD sum=0;RECT r;
    for(unsigned i=0;i<20000u;i++){
        GetClientRect(w,&r);sum+=(DWORD)(r.right-r.left);
        sum+=(DWORD)GetSystemMetrics(SM_CXSCREEN);
        sum^=(DWORD)GetWindowLongA(w,GWL_STYLE);
    }
    return sum;
}
static DWORD gdi_loop(HDC dc,HDC src,HDC dst){
    DWORD sum=0;
    for(unsigned i=0;i<1500u;i++){
        PatBlt(src,0,0,128,128,(i&1)?WHITENESS:BLACKNESS);
        BitBlt(dst,0,0,128,128,src,0,0,SRCCOPY);
        sum+=GetPixel(dst,12,12);
    }
    return sum;
}
typedef struct {float x,y,z,rhw;DWORD color;} Vertex;
static Vertex verts[24*3];
static void render_bench(IDirect3DDevice9 *dev,unsigned count){
    for(unsigned f=0;f<count;f++){
        for(unsigned i=0;i<24;i++){
            float x=(float)((i*13+f*2)%285),y=(float)((i*19+f)%205);
            DWORD c=0xff000000u|((i*0x1534u+f*0x1567u)&0xffffffu);
            verts[3*i]=(Vertex){x,y,.5f,1,c};
            verts[3*i+1]=(Vertex){x+34,y,.5f,1,c};
            verts[3*i+2]=(Vertex){x,y+34,.5f,1,c};
        }
        if(FAILED(IDirect3DDevice9_Clear(dev,0,NULL,D3DCLEAR_TARGET,0xff000040u,1,0)))ExitProcess(7);
        if(FAILED(IDirect3DDevice9_BeginScene(dev)))ExitProcess(8);
        if(FAILED(IDirect3DDevice9_DrawPrimitiveUP(dev,D3DPT_TRIANGLELIST,24,verts,sizeof(Vertex))))ExitProcess(9);
        if(FAILED(IDirect3DDevice9_EndScene(dev)))ExitProcess(10);
        if(FAILED(IDirect3DDevice9_Present(dev,NULL,NULL,NULL,NULL)))ExitProcess(11);
    }
}
static void report(const char *label,DWORD start,DWORD value){
    result(label,now_us()-start);result("checksum",value);sink=value;
}
void mainCRTStartup(void){
    probe_name="NEO98_PERF";
    required("qpc",QueryPerformanceFrequency(&freq)&&freq.QuadPart>0);
    result("freq",(DWORD)freq.QuadPart);QueryPerformanceCounter(&origin);
    HWND w=make_window("Neo98 benchmark");
    HDC dc=GetDC(w),src=CreateCompatibleDC(dc),dst=CreateCompatibleDC(dc);
    HBITMAP a=CreateCompatibleBitmap(dc,128,128),b=CreateCompatibleBitmap(dc,128,128);
    required("gdi",dc&&src&&dst&&a&&b);
    HGDIOBJ oa=SelectObject(src,a),ob=SelectObject(dst,b);
    for(unsigned i=0;i<3;i++){
        DWORD t=now_us();DWORD value=integer_loop();report("integer_us",t,value);
        t=now_us();value=simulation();report("fp_game_us",t,value);
        t=now_us();value=api_loop(w);report("win32_us",t,value);
        t=now_us();value=gdi_loop(dc,src,dst);report("gdi_us",t,value);
    }
    SelectObject(src,oa);SelectObject(dst,ob);DeleteObject(a);DeleteObject(b);DeleteDC(src);DeleteDC(dst);ReleaseDC(w,dc);
    HMODULE dll=LoadLibraryA("D3D9.DLL");required("d3d9_runtime",dll!=NULL);
    Create9 create=(Create9)GetProcAddress(dll,"Direct3DCreate9");required("d3d9_create",create!=NULL);
    IDirect3D9 *root=create(D3D_SDK_VERSION);required("d3d9_root",root!=NULL);
    D3DDISPLAYMODE mode={0};check("display",IDirect3D9_GetAdapterDisplayMode(root,0,&mode));
    D3DPRESENT_PARAMETERS pp={0};
    pp.BackBufferWidth=320;pp.BackBufferHeight=240;pp.BackBufferCount=1;pp.BackBufferFormat=mode.Format;
    pp.Windowed=TRUE;pp.SwapEffect=D3DSWAPEFFECT_DISCARD;pp.hDeviceWindow=w;
    pp.PresentationInterval=D3DPRESENT_INTERVAL_IMMEDIATE;
    IDirect3DDevice9 *dev=NULL;
    check("device",IDirect3D9_CreateDevice(root,0,D3DDEVTYPE_HAL,w,D3DCREATE_SOFTWARE_VERTEXPROCESSING,&pp,&dev));
    check("cull",IDirect3DDevice9_SetRenderState(dev,D3DRS_CULLMODE,D3DCULL_NONE));
    check("zoff",IDirect3DDevice9_SetRenderState(dev,D3DRS_ZENABLE,FALSE));
    check("lighting",IDirect3DDevice9_SetRenderState(dev,D3DRS_LIGHTING,FALSE));
    check("fvf",IDirect3DDevice9_SetFVF(dev,D3DFVF_XYZRHW|D3DFVF_DIFFUSE));
    render_bench(dev,8);
    for(unsigned i=0;i<3;i++){
        DWORD t=now_us();render_bench(dev,90);report("d3d9_90frames_us",t,90);
    }
    IDirect3DDevice9_Release(dev);IDirect3D9_Release(root);
    result("PASS",1);ExitProcess(0);
}
