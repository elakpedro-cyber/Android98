/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "android_graphics_common.h"
void mainCRTStartup(void){
    probe_name="ANDROID_GDI";
    HWND w=make_window("Neo98 GDI pattern acceleration");
    HDC dc=GetDC(w); required("dc",dc!=NULL);
    struct { BITMAPINFOHEADER info; DWORD pixels[64]; } image={0};
    image.info.biSize=sizeof(BITMAPINFOHEADER);
    image.info.biWidth=8; image.info.biHeight=8;
    image.info.biPlanes=1; image.info.biBitCount=32; image.info.biCompression=BI_RGB;
    for(unsigned y=0;y<8;++y)for(unsigned x=0;x<8;++x)
        image.pixels[y*8+x]=(x&1)?0x00ff0000:0x000000ff;
    HBRUSH brush=CreateDIBPatternBrushPt(&image,DIB_RGB_COLORS);
    required("brush",brush!=NULL);
    HGDIOBJ old=SelectObject(dc,brush);required("select",old!=NULL);
    required("PATCOPY",PatBlt(dc,0,0,320,240,PATCOPY));
    COLORREF p=GetPixel(dc,110,100),q=GetPixel(dc,111,100);
    result("p",p);result("q",q);
    int pass=(p==RGB(255,0,0)&&q==RGB(0,0,255))||(q==RGB(255,0,0)&&p==RGB(0,0,255));
    SelectObject(dc,old);DeleteObject(brush);ReleaseDC(w,dc);
    hold(pass);
}