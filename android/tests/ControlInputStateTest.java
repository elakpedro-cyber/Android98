package org.neo98.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ControlInputStateTest {
    static int checks;
    static final List<String> events=new ArrayList<>();
    static final ControlInputState state=new ControlInputState(new ControlInputState.Sink(){
        public void key(int vk,boolean down){events.add("K"+vk+(down?"+":"-"));}
        public void mouse(int mask,boolean down){events.add("M"+mask+(down?"+":"-"));}
    });
    static ControlLayout.Control key(String id,int code){
        return new ControlLayout.Control(id,ControlLayout.Kind.KEY,id,code,.2f,.2f,.1f,60,0,0,0,0);
    }
    static ControlLayout.Control mouse(String id,int code){
        return new ControlLayout.Control(id,ControlLayout.Kind.MOUSE,id,code,.2f,.2f,.1f,60,0,0,0,0);
    }
    static ControlLayout.Control stick(String id){
        return new ControlLayout.Control(id,ControlLayout.Kind.STICK,id,0,.2f,.2f,.25f,60,'W','S','A','D');
    }
    static void yes(boolean v){if(!v)throw new AssertionError("check "+checks);++checks;}
    static void expect(String... wanted){if(!events.equals(Arrays.asList(wanted)))throw new AssertionError(events+" != "+Arrays.toString(wanted));events.clear();++checks;}
    public static void main(String[] args){
        ControlLayout.Control a=key("first",65),dup=key("second",65),space=key("space",32);
        yes(state.down(1,a,0,0));expect("K65+");
        yes(state.down(2,dup,0,0));yes(state.down(3,a,0,0));expect();
        state.up(2);state.up(1);expect();state.up(3);expect("K65-");
        state.up(3);expect();
        yes(state.down(4,space,0,0));yes(state.down(5,a,0,0));expect("K32+","K65+");
        state.releaseAll();expect("K32-","K65-");yes(state.activeCount()==0);
        state.releaseAll();expect();

        ControlLayout.Control m=mouse("mouse",1),m2=mouse("mouseAgain",1),k1=key("keyOne",1);
        yes(state.down(1,m,0,0));yes(state.down(2,m2,0,0));yes(state.down(3,k1,0,0));
        expect("M1+","K1+");state.up(1);expect();state.up(3);expect("K1-");state.up(2);expect("M1-");

        ControlLayout.Control s=stick("stick");
        yes(state.down(10,s,0,0));expect();
        yes(!state.down(11,s,1,0));expect(); // one stick owner, other controls unaffected
        state.move(10,.1f,.1f);expect(); // radial deadzone
        state.move(10,0,-.6f);expect("K87+");
        state.move(10,.6f,-.6f);expect("K68+");
        state.move(10,.9f,-.1f);expect("K87-");
        state.move(10,.5f,.5f);expect("K83+");
        state.move(10,-.7f,.7f);expect("K68-","K65+");
        state.move(10,-.8f,.05f);expect("K83-");
        state.move(10,-.8f,-.8f);expect("K87+");
        state.move(10,0,0);expect("K87-","K65-");
        yes(state.down(12,key("sharedW",'W'),0,0));expect("K87+");
        state.move(10,0,-1);expect();state.up(12);expect();
        state.up(10);expect("K87-");yes(state.activeCount()==0);
        yes(state.down(11,s,0,.9f));expect("K83+");
        state.move(11,Float.NaN,0);expect("K83-");
        state.move(11,1,0);expect("K68+");state.releaseAll();expect("K68-");
        state.move(11,1,1);state.up(11);expect();
        yes(!state.down(-1,a,0,0));yes(!state.down(3,null,0,0));
        yes(state.down(20,a,0,0));yes(!state.down(20,space,0,0));expect("K65+");
        state.up(20);expect("K65-");
        System.out.println("Passed "+checks+" actual overlay input/refcount/stick checks");
    }
}
