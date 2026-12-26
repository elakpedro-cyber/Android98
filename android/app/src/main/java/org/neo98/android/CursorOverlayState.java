package org.neo98.android;

/** State of the native cursor snapshot; all values belong to one guest image. */
final class CursorOverlayState {
    static final int PIXELS=128*128, FIELDS=10;
    long serial;
    int x,y,w,h,hotX,hotY,guestW,guestH;
    boolean visible,separate;

    boolean drawable(){return serial>0&&separate&&visible;}

    boolean valid(long next,int[] s){
        return next>0&&s!=null&&s.length>=FIELDS&&s[2]>0&&s[3]>0
            &&(long)s[2]*s[3]<=PIXELS&&s[4]>=0&&s[4]<s[2]
            &&s[5]>=0&&s[5]<s[3]&&s[8]>0&&s[9]>0;
    }

    boolean update(long next,int[] s){
        if(!valid(next,s))return clear();
        final boolean was=drawable();
        boolean changes=serial!=next||x!=s[0]||y!=s[1]||w!=s[2]||h!=s[3]
            ||hotX!=s[4]||hotY!=s[5]||guestW!=s[8]||guestH!=s[9];
        serial=next;x=s[0];y=s[1];w=s[2];h=s[3];hotX=s[4];hotY=s[5];
        visible=s[6]!=0;separate=s[7]!=0;guestW=s[8];guestH=s[9];
        return was!=drawable()||(drawable()&&changes);
    }

    boolean clear(){
        boolean changed=drawable();
        serial=0;visible=separate=false;x=y=w=h=hotX=hotY=guestW=guestH=0;
        return changed;
    }

    /** Map the cursor rectangle through the exact displayed guest bounds, including hotspot. */
    void bounds(float left,float top,float right,float bottom,float[] out){
        float sx=(right-left)/guestW, sy=(bottom-top)/guestH;
        out[0]=left+(x-(float)hotX)*sx;
        out[1]=top+(y-(float)hotY)*sy;
        out[2]=out[0]+w*sx;
        out[3]=out[1]+h*sy;
    }
}
