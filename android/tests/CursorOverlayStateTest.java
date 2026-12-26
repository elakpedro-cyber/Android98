package org.neo98.android;

public final class CursorOverlayStateTest {
    private static int count;
    private static void check(boolean ok,String what){count++;if(!ok)throw new AssertionError(what);}
    private static int[] state(int x,int y,int w,int h,int hx,int hy,boolean visible,boolean separate,int gw,int gh){
        return new int[]{x,y,w,h,hx,hy,visible?1:0,separate?1:0,gw,gh};
    }
    private static boolean approx(float a,float b){return Math.abs(a-b)<0.001f;}
    private static void rect(CursorOverlayState c,float l,float t,float r,float b,float a,float d,float e,float f){
        float[] out=new float[4];c.bounds(l,t,r,b,out);
        check(approx(out[0],a)&&approx(out[1],d)&&approx(out[2],e)&&approx(out[3],f),"mapped rectangle "+java.util.Arrays.toString(out));
    }
    public static void main(String[] args){
        CursorOverlayState c=new CursorOverlayState();
        int[] s=state(100,50,32,24,4,6,true,true,800,600);
        check(c.update(1,s),"first change");
        check(c.drawable(),"visible");
        check(!c.update(1,s),"stable snapshot");
        rect(c,0,0,800,600,96,44,128,68);
        rect(c,100,20,1700,1220,292,108,356,156);
        s[0]=110; s[1]=65;
        check(c.update(1,s),"position without shape serial");
        check(c.serial==1,"shape serial unchanged");
        check(!c.update(1,s),"unchanged move");
        check(c.update(2,s),"new shape serial");
        s[6]=0;check(c.update(2,s)&&!c.drawable(),"visibility off");
        s[0]=200;check(!c.update(2,s),"hidden motion doesn't invalidate");
        s[6]=1;check(c.update(2,s)&&c.drawable(),"show updated position");
        s[7]=0;check(c.update(2,s)&&!c.drawable(),"composited cursor not drawn twice");
        check(!c.update(2,s),"legacy no invalidation");
        s[7]=1;check(c.update(2,s),"switch base to separate");
        s[0]=0;s[1]=0;check(c.update(2,s),"edge position");
        rect(c,100,20,1700,1220,92,8,156,56);
        check(c.clear()&&!c.drawable()&&c.serial==0,"reset raster request");
        check(!c.clear(),"idempotent reset");
        check(!c.update(0,s),"uninitialized serial");
        check(c.update(1,s),"new session same serial");
        check(c.update(1,state(0,0,1,1,0,0,true,true,1280,720)),"size/mode change");
        rect(c,0,32,1920,1112,0,32,1.5f,33.5f);
        check(c.update(2,state(0,0,128,128,127,127,true,true,1280,720)),"maximum shape");
        check(c.update(3,state(0,0,129,128,0,0,true,true,1280,720))&&!c.drawable(),"reject overflow");
        check(!c.update(3,state(0,0,0,0,0,0,true,true,1280,720)),"reject empty shape");
        check(!c.update(3,state(0,0,32,32,32,0,true,true,1280,720)),"reject invalid hotspot");
        check(!c.update(3,state(0,0,32,32,0,0,true,true,0,720)),"reject invalid guest");
        check(!c.update(3,new int[3]),"reject short state");
        check(!c.update(3,null),"reject null state");
        System.out.println("Passed "+count+" native cursor state and geometry checks.");
    }
}
