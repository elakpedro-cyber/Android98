package org.neo98.android;

/** Trackpad deltas: a new finger starts with no jump, fractions are retained. */
final class RelativeTouch {
    interface Sink { void move(int dx,int dy); }
    private final Sink sink;
    private int id=-1;
    private float x,y,rx,ry;
    RelativeTouch(Sink sink){this.sink=sink;}
    void down(int finger,float sx,float sy){id=finger;x=sx;y=sy;rx=ry=0;}
    void move(int finger,float sx,float sy,float scale){
        if(finger!=id||id==-1||scale<=0)return;
        rx+=(sx-x)/scale;ry+=(sy-y)/scale;x=sx;y=sy;
        int dx=(int)rx,dy=(int)ry;rx-=dx;ry-=dy;
        if(dx!=0||dy!=0)sink.move(dx,dy);
    }
    void up(int finger){if(finger==id)cancel();}
    void cancel(){id=-1;rx=ry=0;}
    int primary(){return id;}
}