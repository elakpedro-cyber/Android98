/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_graphics_common.h"
static int ticks,up,down,left,right;
static LRESULT CALLBACK wnd(HWND w,UINT msg,WPARAM wp,LPARAM lp){
    switch(msg){
    case WM_MOUSEWHEEL:{
        int d=(short)HIWORD(wp);
        result("wheel",(DWORD)d);
        if(d>0)up=1; if(d<0)down=1;
        break;
    }
    case WM_LBUTTONDOWN:left=1;result("left",1);SetFocus(w);break;
    case WM_RBUTTONDOWN:right=1;result("right",1);SetFocus(w);break;
    case WM_MOUSEMOVE:++ticks;InvalidateRect(w,NULL,FALSE);break;
    case WM_TIMER:++ticks;InvalidateRect(w,NULL,FALSE);break;
    case WM_PAINT:{
        PAINTSTRUCT ps;HDC dc=BeginPaint(w,&ps);RECT r;
        GetClientRect(w,&r);FillRect(dc,&r,(HBRUSH)(COLOR_WINDOW+1));
        RECT bar={10+(ticks%220),75,60+(ticks%220),125};
        HBRUSH b=CreateSolidBrush(RGB((ticks*19)%255,100,(ticks*11)%255));
        FillRect(dc,&bar,b);DeleteObject(b);
        const char *s="D: read-only / mouse wheel / frame test";TextOutA(dc,10,10,s,lstrlenA(s));
        s=up&&down?"Wheel: PASS":"Scroll up and down";TextOutA(dc,10,32,s,lstrlenA(s));EndPaint(w,&ps);return 0;
    }
    case WM_DESTROY:PostQuitMessage(0);return 0;
    }
    return DefWindowProcA(w,msg,wp,lp);
}
void mainCRTStartup(void){
    probe_name="NEO98_SHARED";
    HANDLE f=CreateFileA("D:\\nested\\hello.txt",GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    required("nested_file",f!=INVALID_HANDLE_VALUE);
    char b[16]={0};DWORD n=0;
    required("read",ReadFile(f,b,5,&n,NULL)&&n==5&&b[0]=='h'&&b[4]=='o');CloseHandle(f);
    f=CreateFileA("D:\\write-check.tmp",GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
    required("readonly",f==INVALID_HANDLE_VALUE);
    result("mount_PASS",1);
    WNDCLASSA wc={0};wc.hInstance=GetModuleHandleA(NULL);wc.lpfnWndProc=wnd;wc.lpszClassName="Neo98SharedCheck";wc.hbrBackground=(HBRUSH)(COLOR_WINDOW+1);RegisterClassA(&wc);
    HWND w=CreateWindowExA(0,wc.lpszClassName,"Neo98 shared storage and scroll",WS_OVERLAPPEDWINDOW|WS_VISIBLE,100,80,440,280,NULL,NULL,wc.hInstance,NULL);
    required("window",w!=NULL);ShowWindow(w,SW_SHOW);SetForegroundWindow(w);SetFocus(w);SetTimer(w,1,16,NULL);
    MSG msg;while(GetMessageA(&msg,NULL,0,0)>0){TranslateMessage(&msg);DispatchMessageA(&msg);}
    result("wheel_PASS",up&&down&&left&&right);ExitProcess(0);
}
