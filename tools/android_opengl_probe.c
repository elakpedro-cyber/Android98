/* SPDX-License-Identifier: GPL-2.0-or-later */
/* OpenGL 1.1 original OPENGL32.DLL -> NEO98 ICD; never count generic GDI
   software GL as hardware success. Check actual glReadPixels values. */
#include "android_graphics_common.h"
#include <GL/gl.h>
static int has_vulkan(const char *text)
{
    if(!text)return 0;
    const char key[]="Vulkan";unsigned i,j;
    for(i=0;text[i];i++){for(j=0;key[j]&&text[i+j]==key[j];j++);if(!key[j])return 1;}
    return 0;
}
static void renderer_log(const char *text)
{
    char line[256];const char prefix[]="ANDROID_OPENGL renderer=";
    unsigned i=0,j=0;while(prefix[j])line[i++]=prefix[j++];
    j=0;while(text&&text[j]&&i<255)line[i++]=text[j++];line[i]=0;OutputDebugStringA(line);
}
void mainCRTStartup(void)
{
    probe_name="ANDROID_OPENGL"; HWND w=make_window("Neo98 OpenGL 1.1 ICD");
    HDC dc=GetDC(w);required("dc",dc!=NULL);
    PIXELFORMATDESCRIPTOR p={0};p.nSize=sizeof p;p.nVersion=1;
    p.dwFlags=PFD_DRAW_TO_WINDOW|PFD_SUPPORT_OPENGL|PFD_DOUBLEBUFFER;p.iPixelType=PFD_TYPE_RGBA;p.cColorBits=32;p.cDepthBits=16;
    int format=ChoosePixelFormat(dc,&p);result("format",format);if(!format)ExitProcess(1);
    required("setformat",SetPixelFormat(dc,format,&p));
    required("describe",DescribePixelFormat(dc,format,sizeof p,&p)>0);result("format_flags",p.dwFlags);
    HGLRC ctx=wglCreateContext(dc);required("context",ctx!=NULL);required("current",wglMakeCurrent(dc,ctx));
    const char *renderer=(const char*)glGetString(GL_RENDERER);renderer_log(renderer);
    GLubyte center[4]={0},corner[4]={0};
    glViewport(0,0,320,240);glMatrixMode(GL_PROJECTION);glLoadIdentity();glMatrixMode(GL_MODELVIEW);glLoadIdentity();
    glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glClearColor(0,0,.5f,1);glClear(GL_COLOR_BUFFER_BIT);
    glBegin(GL_TRIANGLES);glColor3ub(255,0,0);glVertex2f(0,.8f);glVertex2f(-.85f,-.8f);glVertex2f(.85f,-.8f);glEnd();
    glFinish();glReadBuffer(GL_BACK);glReadPixels(160,120,1,1,GL_RGB,GL_UNSIGNED_BYTE,center);
    glReadPixels(5,5,1,1,GL_RGB,GL_UNSIGNED_BYTE,corner);
    DWORD c=(center[0]<<16)|(center[1]<<8)|center[2],b=(corner[0]<<16)|(corner[1]<<8)|corner[2];
    result("center",c);result("corner",b);GLenum err=glGetError();result("gl_error",err);
    required("swap",SwapBuffers(dc));
    hold(!err&&has_vulkan(renderer)&&is_red(c)&&is_blue(b));
}
