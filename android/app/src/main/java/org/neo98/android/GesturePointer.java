package org.neo98.android;

import java.util.Objects;

/**
 * Absolute desktop/direct and relative cursor gestures. Android adapters must
 * pass the original pointer IDs and both coordinates for a paired MOVE.
 */
final class GesturePointer {
    interface Sink {
        void pointer(int x,int y,int buttons);
        void relative(int dx,int dy,int buttons);
        /** Signed Win32 wheel units; +120 is one upward notch. */
        void wheel(int delta);
    }

    private static final long TAP_MS=500, DRAG_MS=500;
    private final Sink sink;
    private InputProfile mode=InputProfile.DESKTOP;
    private int first=-1, second=-1, anchorX,anchorY,lastX,lastY,held;
    private float startX,startY,lastRawX,lastRawY,secondX,secondY;
    private float pairFirstX,pairFirstY,pairSecondX,pairSecondY;
    private float pairStartY,lastCentroidY,wheelRemainder,rx,ry,slop,scale=1;
    private long downTime;
    private boolean active,paired,waitingAll,scrolling,chordEligible,cursorMoving;

    GesturePointer(Sink sink){this.sink=Objects.requireNonNull(sink);}

    void down(int id,int guestX,int guestY,float rawX,float rawY,
              float threshold,float guestScale,long timeMs,InputProfile inputMode) {
        cancel();
        if(id<0||inputMode==null||inputMode.overlay()||!finite(rawX,rawY))return;
        mode=inputMode; first=id; active=true; downTime=timeMs;
        anchorX=lastX=guestX; anchorY=lastY=guestY;
        startX=lastRawX=rawX; startY=lastRawY=rawY;
        slop=Float.isFinite(threshold)?Math.max(1,threshold):1;
        scale=validScale(guestScale)?guestScale:1;
        if(mode==InputProfile.DIRECT)absolute(guestX,guestY,1);
        else if(mode==InputProfile.DESKTOP)absolute(guestX,guestY,0);
    }

    void secondDown(int id,float rawX,float rawY,float firstRawX,float firstRawY,long timeMs) {
        if(!active||id<0||id==first)return;
        if(paired) {
            if(id!=second)chordEligible=false; // a third finger is never a right tap
            return;
        }
        if(waitingAll||!finite(rawX,rawY)||!finite(firstRawX,firstRawY))return;
        second=id; paired=true;
        chordEligible=mode!=InputProfile.DIRECT && held==0 && !cursorMoving
            && !far(firstRawX-startX,firstRawY-startY) && elapsed(timeMs)<=TAP_MS;
        if(held!=0)releaseHeld();
        pairFirstX=lastRawX=firstRawX; pairFirstY=lastRawY=firstRawY;
        pairSecondX=secondX=rawX; pairSecondY=secondY=rawY;
        pairStartY=lastCentroidY=(firstRawY+rawY)*0.5f;
        wheelRemainder=rx=ry=0;
    }

    void move(int id,int guestX,int guestY,float rawX,float rawY,
              int secondId,float secondRawX,float secondRawY,float guestScale,long timeMs) {
        if(!active)return;
        if(waitingAll){
            if(paired){
                // The surviving finger may move while waiting for the last UP.
                // Such motion can invalidate a right tap but never emits scroll.
                if(id==first&&finite(rawX,rawY)&&far(rawX-pairFirstX,rawY-pairFirstY))chordEligible=false;
                if(id==second&&finite(rawX,rawY)&&far(rawX-pairSecondX,rawY-pairSecondY))chordEligible=false;
                if(secondId==second&&finite(secondRawX,secondRawY)&&far(secondRawX-pairSecondX,secondRawY-pairSecondY))chordEligible=false;
            }
            return;
        }
        if(id!=first||!finite(rawX,rawY))return;
        if(validScale(guestScale))scale=guestScale;
        if(paired){
            if(secondId!=second||!finite(secondRawX,secondRawY))return;
            pairedMove(rawX,rawY,secondRawX,secondRawY);
            return;
        }
        singleMove(guestX,guestY,rawX,rawY,timeMs);
    }

    private void singleMove(int x,int y,float rawX,float rawY,long timeMs) {
        if(mode==InputProfile.CURSOR){
            if(!cursorMoving){
                if(!far(rawX-startX,rawY-startY))return;
                cursorMoving=true;
                // A stationary one-finger hold followed by motion grabs at the
                // current guest cursor, not the physical finger position.
                if(elapsed(timeMs)>=DRAG_MS){held=1;sink.relative(0,0,held);}
            }
            rx+=(rawX-lastRawX)/scale; ry+=(rawY-lastRawY)/scale;
            lastRawX=rawX; lastRawY=rawY;
            int dx=(int)rx,dy=(int)ry;
            rx-=dx;ry-=dy;
            if(dx!=0||dy!=0)sink.relative(dx,dy,held);
            return;
        }
        if(mode==InputProfile.DESKTOP&&held==0){
            if(!far(rawX-startX,rawY-startY))return;
            absolute(anchorX,anchorY,1);
        }
        lastRawX=rawX;lastRawY=rawY;
        absolute(x,y,1);
    }

    private void pairedMove(float x,float y,float x2,float y2) {
        observeMovement(x,y,x2,y2);
        float centroidY=(y+y2)*0.5f;
        if(!scrolling && Math.abs(centroidY-pairStartY)>=slop){
            scrolling=true;chordEligible=false;
            wheelRemainder=centroidY-pairStartY;
        } else if(scrolling)wheelRemainder+=centroidY-lastCentroidY;
        lastRawX=x;lastRawY=y;secondX=x2;secondY=y2;
        lastCentroidY=centroidY;
        if(scrolling){
            // Raw touch pixels rather than guest resolution keep scroll feel stable.
            float notch=Math.max(12f,2f*slop);
            int n=(int)(wheelRemainder/notch);
            wheelRemainder-=n*notch;
            if(n!=0)sink.wheel(n*120);
        }
    }

    private void observeMovement(float x,float y,float x2,float y2) {
        // Horizontal swipes and pinches also invalidate a tap; only centroid
        // vertical travel emits wheel events.
        if(far(x-pairFirstX,y-pairFirstY)||far(x2-pairSecondX,y2-pairSecondY))
            chordEligible=false;
    }

    void up(int id,int guestX,int guestY,float rawX,float rawY,boolean allUp,long timeMs) {
        if(!active)return;
        if(paired){
            if(!waitingAll){
                if(id==first&&finite(rawX,rawY)){
                    // Account for last movement before the first finger lifts.
                    pairedMove(rawX,rawY,secondX,secondY);
                    waitingAll=true;
                } else if(id==second&&finite(rawX,rawY)){
                    pairedMove(lastRawX,lastRawY,rawX,rawY);
                    waitingAll=true;
                } else if(id==first||id==second) {
                    chordEligible=false;waitingAll=true;
                }
            } else if(id==first&&finite(rawX,rawY)) {
                if(far(rawX-pairFirstX,rawY-pairFirstY))chordEligible=false;
            } else if(id==second&&finite(rawX,rawY)) {
                if(far(rawX-pairSecondX,rawY-pairSecondY))chordEligible=false;
            }
            if(allUp){
                if(chordEligible&&!scrolling&&elapsed(timeMs)<=TAP_MS
                    && (id==first||id==second)){
                    if(mode==InputProfile.CURSOR){
                        sink.relative(0,0,2);sink.relative(0,0,0);
                    }else if(mode==InputProfile.DESKTOP){
                        absolute(anchorX,anchorY,2);absolute(anchorX,anchorY,0);
                    }
                }
                reset();
            }
            return;
        }
        if(id==first&&!waitingAll){
            if(mode==InputProfile.CURSOR){
                if(finite(rawX,rawY))singleMove(guestX,guestY,rawX,rawY,timeMs);
                if(held!=0)releaseHeld();
                // At the drag threshold, an unmoved hold is not a click.
                else if(!cursorMoving&&elapsed(timeMs)<DRAG_MS){
                    sink.relative(0,0,1);sink.relative(0,0,0);
                }
            }else if(mode==InputProfile.DESKTOP){
                if(held==0){
                    if(finite(rawX,rawY)&&far(rawX-startX,rawY-startY)){
                        absolute(anchorX,anchorY,1);absolute(guestX,guestY,0);
                    } else {
                        absolute(anchorX,anchorY,1);absolute(anchorX,anchorY,0);
                    }
                }else absolute(guestX,guestY,0);
            }else if(held!=0)absolute(guestX,guestY,0);
            waitingAll=true;
        }
        if(allUp){
            if(held!=0)releaseHeld();
            reset();
        }
    }

    void cancel(){
        if(active&&held!=0)releaseHeld();
        reset();
    }
    int primary(){return active?first:-1;}
    int secondary(){return active&&paired?second:-1;}
    private void absolute(int x,int y,int buttons){
        lastX=x;lastY=y;held=buttons;sink.pointer(x,y,buttons);
    }
    private void releaseHeld(){
        if(mode==InputProfile.CURSOR){held=0;sink.relative(0,0,0);}
        else absolute(lastX,lastY,0);
    }
    private boolean far(float x,float y){return x*x+y*y>=slop*slop;}
    private long elapsed(long timeMs){return timeMs>=downTime?timeMs-downTime:Long.MAX_VALUE;}
    private static boolean finite(float x,float y){return Float.isFinite(x)&&Float.isFinite(y);}
    private static boolean validScale(float value){return Float.isFinite(value)&&value>0;}
    private void reset(){
        first=second=-1;active=paired=waitingAll=scrolling=chordEligible=cursorMoving=false;
        held=0;wheelRemainder=rx=ry=0;
    }
}

