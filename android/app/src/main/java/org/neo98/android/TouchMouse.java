package org.neo98.android;

/** Pointer gesture state machine, independent of Android events. */
final class TouchMouse {
    interface Sink { void pointer(int x,int y,int buttons); }
    private final Sink sink;
    private int primary=-1, ax,ay,lastX,lastY, held;
    private float rawX,rawY,slop;
    private boolean desktop, active, consumed;
    TouchMouse(Sink sink){this.sink=sink;}
    void down(int id,int x,int y,float sx,float sy,float threshold,boolean desktopMode){
        cancel();
        primary=id; ax=lastX=x; ay=lastY=y; rawX=sx; rawY=sy; slop=threshold;
        desktop=desktopMode; active=true; consumed=false;
        // A desktop press stays uncommitted until motion or release.
        // This permits a two-finger chord without a spurious left click.
        emit(x,y,desktop?0:1);
    }
    void move(int id,int x,int y,float sx,float sy){
        if(!active||consumed||id!=primary)return;
        if(desktop && held==0){
            float dx=sx-rawX,dy=sy-rawY;
            if(dx*dx+dy*dy<slop*slop)return;
            emit(ax,ay,1);
        }
        emit(x,y,1);
    }
    void secondDown(){
        if(!active || consumed || !desktop)return;
        if(held!=0)emit(lastX,lastY,0);
        emit(ax,ay,2); emit(ax,ay,0);
        consumed=true; // no left click or repeat on either finger's release
    }
    void up(int id,int x,int y,boolean allUp){
        if(!active)return;
        if(!consumed&&id==primary){
            if(desktop && held==0){
                emit(ax,ay,1);emit(ax,ay,0);
            } else if(held!=0)emit(x,y,0);
            consumed=true;
        }
        if(allUp)reset();
    }
    void cancel(){
        if(active&&held!=0)emit(lastX,lastY,0);
        reset();
    }
    int primary(){return active&&!consumed?primary:-1;}
    private void emit(int x,int y,int buttons){lastX=x;lastY=y;held=buttons;sink.pointer(x,y,buttons);}
    private void reset(){primary=-1;active=false;consumed=false;held=0;}
}