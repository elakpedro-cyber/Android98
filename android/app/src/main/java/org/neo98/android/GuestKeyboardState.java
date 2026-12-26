package org.neo98.android;

/** Keyboard state independent of Android views; output is always paired Win32 VK input. */
final class GuestKeyboardState {
    interface Sink { void key(int vk,int character,boolean down); }
    static final int LETTERS=0, SYMBOLS=1, MORE=2;
    private final Sink sink;
    private int mode=LETTERS, token=-1, heldVk;
    private boolean caps,shift,heldShift;
    GuestKeyboardState(Sink sink){this.sink=sink;}
    int mode(){return mode;}
    boolean caps(){return caps;}
    boolean shift(){return shift;}
    char letter(char lower){return caps^shift?Character.toUpperCase(lower):lower;}
    void toggleShift(){releaseAll();shift=!shift;}
    void toggleCaps(){
        releaseAll();caps=!caps;
        sink.key(0x14,0,true);sink.key(0x14,0,false);
    }
    void setMode(int next){releaseAll();mode=next;shift=false;}
    void pressLetter(int id,char lower){
        if(token==id)return;
        char ch=letter(lower);
        begin(id,GuestInput.printableVk(ch),ch,shift);
        shift=false;
    }
    void pressPrintable(int id,char ch){
        if(token==id)return;
        int vk=GuestInput.printableVk(ch);
        if(vk==0)return;
        begin(id,vk,ch,"~!@#$%^&*()_+{}|:\"<>?".indexOf(ch)>=0);
        shift=false;
    }
    void pressSpecial(int id,int vk,int ch){
        if(token==id)return;
        begin(id,vk,ch,shift);
        shift=false;
    }
    private void begin(int id,int vk,int ch,boolean modifier){
        if(id<0||vk==0)return;
        releaseAll();token=id;heldVk=vk;heldShift=modifier;
        if(heldShift)sink.key(0xa0,0,true);
        sink.key(vk,ch,true);
    }
    void release(int id){if(token==id)releaseAll();}
    void releaseAll(){
        if(token<0)return;
        sink.key(heldVk,0,false);
        if(heldShift)sink.key(0xa0,0,false);
        token=-1;heldVk=0;heldShift=false;
    }
    void reset(){
        releaseAll();mode=LETTERS;shift=false;caps=false;
    }
}
