package org.neo98.android;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A draft layout; editing never changes the saved immutable model. */
final class ControlEditorState {
    private final String original;
    private final ArrayList<ControlLayout.Control> items=new ArrayList<>();
    private String selected;
    ControlEditorState(ControlLayout initial){original=initial.serialize();items.addAll(initial.controls);}
    List<ControlLayout.Control> controls(){return java.util.Collections.unmodifiableList(items);}
    ControlLayout snapshot(){return new ControlLayout(items);}
    boolean dirty(){return !original.equals(snapshot().serialize());}
    ControlLayout.Control selected(){return find(selected);}
    private ControlLayout.Control find(String id){
        if(id!=null)for(ControlLayout.Control c:items)if(c.id.equals(id))return c;
        return null;
    }
    void select(String id){selected=find(id)==null?null:id;}
    ControlLayout.Control hit(float x,float y,float width,float height){
        for(int i=items.size()-1;i>=0;i--){
            ControlLayout.Control c=items.get(i);
            float cx=ControlLayout.centerX(c,width,height),cy=ControlLayout.centerY(c,width,height),half=ControlLayout.pixelSize(c,width,height)/2f;
            if(c.kind==ControlLayout.Kind.STICK){
                float dx=x-cx,dy=y-cy;if(dx*dx+dy*dy<=half*half)return c;
            }else if(Math.abs(x-cx)<=half&&Math.abs(y-cy)<=half)return c;
        }
        return null;
    }
    boolean add(ControlLayout.Kind kind,int code,String label,boolean arrows){
        if(items.size()>=32)return false;
        int up=0,down=0,left=0,right=0;
        if(kind==ControlLayout.Kind.STICK){up=arrows?38:'W';down=arrows?40:'S';left=arrows?37:'A';right=arrows?39:'D';}
        ControlLayout.Control c=new ControlLayout.Control(UUID.randomUUID().toString(),kind,label,code,.5f,.5f,
            kind==ControlLayout.Kind.STICK?.23f:.12f,65,up,down,left,right);
        items.add(c);selected=c.id;return true;
    }
    void move(float nx,float ny){
        ControlLayout.Control c=selected();
        if(c==null||!Float.isFinite(nx)||!Float.isFinite(ny))return;
        replace(new ControlLayout.Control(c.id,c.kind,c.label,c.code,Math.max(0,Math.min(1,nx)),Math.max(0,Math.min(1,ny)),
            c.size,c.opacity,c.up,c.down,c.left,c.right));
    }
    void replace(ControlLayout.Control c){
        for(int i=0;i<items.size();i++)if(items.get(i).id.equals(c.id)){items.set(i,c);return;}
    }
    void deleteSelected(){ControlLayout.Control c=selected();if(c!=null)items.remove(c);selected=null;}
    void reset(ControlLayout template){items.clear();items.addAll(template.controls);selected=null;}
}
