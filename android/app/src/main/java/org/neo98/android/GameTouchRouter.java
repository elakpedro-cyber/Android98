package org.neo98.android;

import java.util.LinkedHashMap;
import java.util.Map;

/** Own each pointer from DOWN until UP, independently of other fingers.
 *  Free space is a relative mouse; a pointer beginning on a button stays
 *  assigned to that button even when it slides outside its bounds. */
final class GameTouchRouter {
    static final int MOUSE=-1;
    interface Sink {
        void controlDown(int control,int id,float x,float y);
        void controlMove(int control,int id,float x,float y);
        void controlUp(int control,int id);
        void pointerDown(int id,float x,float y);
        void pointerMove(int id,float x,float y);
        void pointerUp(int id);
    }
    private static final class Held {
        final int control;
        float x,y;
        Held(int control,float x,float y){this.control=control;this.x=x;this.y=y;}
    }
    private final Map<Integer,Held> held=new LinkedHashMap<>();
    private final Sink sink;
    private int mouse=-1;
    GameTouchRouter(Sink sink){this.sink=sink;}
    void down(int id,int control,float x,float y){
        if(id<0||control<MOUSE||held.containsKey(id))return;
        held.put(id,new Held(control,x,y));
        if(control!=MOUSE)sink.controlDown(control,id,x,y);
        else if(mouse<0){mouse=id;sink.pointerDown(id,x,y);}
    }
    void move(int id,float x,float y){
        Held h=held.get(id);if(h==null)return;
        h.x=x;h.y=y;
        if(h.control!=MOUSE)sink.controlMove(h.control,id,x,y);
        else if(id==mouse)sink.pointerMove(id,x,y);
    }
    void up(int id){
        Held h=held.remove(id);if(h==null)return;
        if(h.control!=MOUSE){sink.controlUp(h.control,id);return;}
        if(id!=mouse)return;
        sink.pointerUp(id);mouse=-1;
        // Rebase to another already-held free finger without a camera jump.
        for(Map.Entry<Integer,Held> e:held.entrySet()){
            if(e.getValue().control==MOUSE){
                mouse=e.getKey();Held next=e.getValue();
                sink.pointerDown(mouse,next.x,next.y);break;
            }
        }
    }
    void cancel(){
        if(mouse>=0)sink.pointerUp(mouse);
        mouse=-1;
        for(Map.Entry<Integer,Held> e:held.entrySet())
            if(e.getValue().control!=MOUSE)sink.controlUp(e.getValue().control,e.getKey());
        held.clear();
    }
}
