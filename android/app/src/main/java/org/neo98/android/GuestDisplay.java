package org.neo98.android;

/** Match the physical landscape aspect while limiting framebuffer pixel cost. */
final class GuestDisplay {
    private GuestDisplay() {}
    static int[] forScreen(int first,int second){
        int w=Math.max(first,second), h=Math.min(first,second);
        if(w<=0||h<=0)return new int[]{800,600};
        double ratio=(double)w/h;
        int height=Math.max(480,Math.min(600,h));
        int width=(int)Math.round(height*ratio);
        if(width>1280){
            width=1280;
            height=Math.max(480,(int)Math.round(width/ratio));
        }
        width=Math.max(640,Math.min(1280,width));
        return new int[]{width,height};
    }
}
