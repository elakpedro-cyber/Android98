/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_graphics_common.h"
static int wHeld,spaceHeld,mouseSeen,chordSeen,wUp,spaceUp;
static char last[64]="Use the on-screen game controls.";
static LRESULT CALLBACK input_wnd(HWND w,UINT msg,WPARAM wp,LPARAM lp){
    switch(msg){
    case WM_MOUSEMOVE:
        if(!mouseSeen){mouseSeen=1;result("move",(DWORD)lp);}
        break;
    case WM_LBUTTONDOWN: result("left_down",(DWORD)lp);SetFocus(w);break;
    case WM_LBUTTONUP: result("left_up",(DWORD)lp);break;
    case WM_RBUTTONDOWN: result("right_down",(DWORD)lp);SetFocus(w);break;
    case WM_RBUTTONUP: result("right_up",(DWORD)lp);break;
    case WM_KEYDOWN:
        if(!(lp&(1L<<30)))result("key_down",(DWORD)wp);
        if(wp=='W')wHeld=1;if(wp==VK_SPACE)spaceHeld=1;
        if(wHeld&&spaceHeld&&!chordSeen){chordSeen=1;result("simultaneous_W_SPACE",1);}
        InvalidateRect(w,NULL,TRUE);break;
    case WM_KEYUP:
        result("key_up",(DWORD)wp);
        if(wp=='W'){wHeld=0;wUp=1;}if(wp==VK_SPACE){spaceHeld=0;spaceUp=1;}
        if(chordSeen&&wUp&&spaceUp&&!wHeld&&!spaceHeld)result("both_released",1);
        InvalidateRect(w,NULL,TRUE);break;
    case WM_PAINT:{
        PAINTSTRUCT ps;HDC dc=BeginPaint(w,&ps);
        const char *a="W and SPACE: hold both at once.";
        const char *b=wHeld?"W: HELD":"W: released";
        const char *c=spaceHeld?"SPACE: HELD":"SPACE: released";
        const char *d=chordSeen&&wUp&&spaceUp?"Multi-touch: PASS":chordSeen?"Chord seen, release both":"Waiting for two held keys";
        TextOutA(dc,15,20,a,lstrlenA(a));TextOutA(dc,15,52,b,lstrlenA(b));TextOutA(dc,15,82,c,lstrlenA(c));TextOutA(dc,15,115,d,lstrlenA(d));
        EndPaint(w,&ps);return 0;
    }
    case WM_CLOSE:DestroyWindow(w);return 0;
    case WM_DESTROY:PostQuitMessage(0);return 0;
    }
    return DefWindowProcA(w,msg,wp,lp);
}
void mainCRTStartup(void){
    probe_name="ANDROID_INPUT";
    WNDCLASSA wc={0};wc.hInstance=GetModuleHandleA(NULL);wc.lpfnWndProc=input_wnd;wc.lpszClassName="Neo98InputCheck";wc.hbrBackground=(HBRUSH)(COLOR_WINDOW+1);
    RegisterClassA(&wc);
    HWND w=CreateWindowExA(0,wc.lpszClassName,"Neo98 touch & game profile test",WS_OVERLAPPEDWINDOW|WS_VISIBLE,220,100,390,230,NULL,NULL,wc.hInstance,NULL);
    required("window",w!=NULL);ShowWindow(w,SW_SHOW);SetForegroundWindow(w);SetFocus(w);
    MSG msg;
    while(GetMessageA(&msg,NULL,0,0)>0){TranslateMessage(&msg);DispatchMessageA(&msg);}
    result("PASS",chordSeen&&wUp&&spaceUp&&mouseSeen);
    ExitProcess(chordSeen&&wUp&&spaceUp&&mouseSeen?0:2);
}