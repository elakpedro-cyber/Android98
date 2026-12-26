package org.neo98.android;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Pure touch binding state machine used by the real Android overlay. */
final class ControlInputState {
    interface Sink {void key(int vk,boolean down);void mouse(int mask,boolean down);}
    private static final int MOUSE_BASE=256;
    static final float DEADZONE=.22f;
    private static final float DIAGONAL=.41421356f; // tan(22.5 degrees)
    private static final int[] NONE=new int[0];
    private static final class Held {
        final ControlLayout.Control control;
        int[] bindings=NONE;
        Held(ControlLayout.Control c){control=c;}
    }
    private final Sink sink;
    private final Map<Integer,Held> fingers=new LinkedHashMap<>();
    private final int[] refs=new int[MOUSE_BASE+5];
    ControlInputState(Sink sink){this.sink=Objects.requireNonNull(sink);}

    /** Coordinates are relative to the stick center, divided by its radius. */
    boolean down(int finger,ControlLayout.Control control,float x,float y){
        if(finger<0||control==null||fingers.containsKey(finger))return false;
        if(control.kind==ControlLayout.Kind.STICK)
            for(Held h:fingers.values())if(h.control.id.equals(control.id))return false;
        Held h=new Held(control);fingers.put(finger,h);
        update(h,bindings(control,x,y));return true;
    }
    void move(int finger,float x,float y){
        Held h=fingers.get(finger);
        if(h!=null&&h.control.kind==ControlLayout.Kind.STICK)update(h,bindings(h.control,x,y));
    }
    void up(int finger){
        Held h=fingers.remove(finger);
        if(h!=null)update(h,NONE);
    }
    void releaseAll(){
        // Release each distinct binding exactly once, even when several
        // controls and/or fingers held it simultaneously.
        fingers.clear();
        for(int i=1;i<refs.length;++i)if(refs[i]!=0){
            refs[i]=0;emit(i,false);
        }
    }
    boolean active(int finger){return fingers.containsKey(finger);}
    int activeCount(){return fingers.size();}
    private static int[] bindings(ControlLayout.Control c,float x,float y){
        if(c.kind==ControlLayout.Kind.KEY)return new int[]{c.code};
        if(c.kind==ControlLayout.Kind.MOUSE)return new int[]{MOUSE_BASE+c.code};
        if(!Float.isFinite(x)||!Float.isFinite(y))return NONE;
        final float ax=Math.abs(x),ay=Math.abs(y);
        if(Math.hypot(ax,ay)<DEADZONE)return NONE;
        final boolean horizontal=ax>=ay*DIAGONAL,vertical=ay>=ax*DIAGONAL;
        final int h=x<0?c.left:c.right,v=y<0?c.up:c.down;
        if(horizontal&&vertical)return new int[]{v,h};
        return new int[]{horizontal?h:v};
    }
    private static boolean contains(int[] values,int value){
        for(int v:values)if(v==value)return true;
        return false;
    }
    private void update(Held h,int[] next){
        // Stable binding set: no redundant key repeat when the stick moves
        // within one direction sector. Release old directions before new.
        if(Arrays.equals(h.bindings,next))return;
        for(int old:h.bindings)if(!contains(next,old)&&--refs[old]==0)emit(old,false);
        for(int n:next)if(!contains(h.bindings,n)&&refs[n]++==0)emit(n,true);
        h.bindings=next;
    }
    private void emit(int binding,boolean down){
        if(binding>MOUSE_BASE)sink.mouse(binding-MOUSE_BASE,down);
        else sink.key(binding,down);
    }
}
