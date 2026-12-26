package org.neo98.android;
import java.util.*;

public final class GesturePointerTest {
    static int checks;
    static final List<String> events=new ArrayList<>();
    static final GesturePointer g=new GesturePointer(new GesturePointer.Sink(){
        public void pointer(int x,int y,int b){events.add("P "+x+" "+y+" "+b);}
        public void relative(int x,int y,int b){events.add("R "+x+" "+y+" "+b);}
        public void wheel(int d){events.add("W "+d);}
    });
    static void expect(String... want){
        if(!events.equals(Arrays.asList(want)))throw new AssertionError(events+" expected "+Arrays.toString(want));
        events.clear();++checks;
    }
    static void yes(boolean condition){if(!condition)throw new AssertionError("check "+checks);++checks;}
    static void down(InputProfile p){g.down(7,50,60,100,100,8,2,100,p);}
    static void first(float x,float y){g.move(7,75,85,x,y,-1,0,0,2,150);}
    static void pair(){g.secondDown(12,140,100,100,100,130);}
    static void both(float x,float y,float x2,float y2){g.move(7,75,85,x,y,12,x2,y2,2,150);}
    static void upFirst(float x,float y,boolean all,long t){g.up(7,75,85,x,y,all,t);}
    static void upSecond(float x,float y,boolean all,long t){g.up(12,111,222,x,y,all,t);}
    public static void main(String[] args){
        yes(InputProfile.parse("CURSOR",InputProfile.DESKTOP)==InputProfile.CURSOR);
        yes(!InputProfile.CURSOR.overlay());
        down(InputProfile.CURSOR);first(103,104);upFirst(103,104,true,200);
        expect("R 0 0 1","R 0 0 0");
        down(InputProfile.CURSOR);first(108,100);first(109,99);first(110,98);upFirst(110,98,true,250);
        expect("R 4 0 0","R 1 -1 0");
        down(InputProfile.CURSOR);first(120,108);upFirst(123,110,true,250);
        expect("R 10 4 0","R 1 1 0");
        down(InputProfile.CURSOR);upFirst(100,100,true,700);expect();
        down(InputProfile.CURSOR);g.cancel();upFirst(100,100,true,200);expect();
        down(InputProfile.CURSOR);pair();yes(g.primary()==7&&g.secondary()==12);
        both(102,101,142,101);upSecond(142,101,false,190);upFirst(102,101,true,200);
        expect("R 0 0 2","R 0 0 0");yes(g.primary()==-1&&g.secondary()==-1);
        down(InputProfile.CURSOR);pair();upFirst(100,100,false,160);upSecond(140,100,true,170);
        expect("R 0 0 2","R 0 0 0");
        down(InputProfile.CURSOR);pair();both(100,82,140,82);both(100,65,140,65);upFirst(100,65,false,250);upSecond(140,65,true,270);
        expect("W -120","W -120");
        down(InputProfile.CURSOR);pair();both(100,117,140,117);both(100,135,140,135);upSecond(140,135,false,250);upFirst(100,135,true,270);
        expect("W 120","W 120");
        down(InputProfile.CURSOR);pair();both(130,100,170,100);upFirst(130,100,false,190);upSecond(170,100,true,200);expect();
        down(InputProfile.CURSOR);pair();both(100,80,140,120);upFirst(100,80,false,190);upSecond(140,120,true,200);expect();
        down(InputProfile.CURSOR);pair();upFirst(100,100,false,160);
        g.move(-1,0,0,0,0,12,180,100,2,170);g.move(-1,0,0,0,0,12,140,100,2,180);
        upSecond(140,100,true,200);expect();
        down(InputProfile.CURSOR);pair();g.secondDown(19,160,100,100,100,150);
        upFirst(100,100,false,160);upSecond(140,100,false,170);g.up(19,0,0,160,100,true,180);expect();
        down(InputProfile.CURSOR);pair();g.cancel();upFirst(100,100,true,200);expect();
        down(InputProfile.CURSOR);first(120,100);g.secondDown(12,140,100,120,100,140);
        upFirst(120,100,false,160);upSecond(140,100,true,170);expect("R 10 0 0");
        down(InputProfile.CURSOR);pair();upFirst(100,100,false,190);upSecond(140,100,true,700);expect();

        down(InputProfile.DESKTOP);first(104,105);upFirst(104,105,true,200);
        expect("P 50 60 0","P 50 60 1","P 50 60 0");
        down(InputProfile.DESKTOP);first(120,100);upFirst(120,100,true,200);
        expect("P 50 60 0","P 50 60 1","P 75 85 1","P 75 85 0");
        down(InputProfile.DESKTOP);first(120,100);g.cancel();
        expect("P 50 60 0","P 50 60 1","P 75 85 1","P 75 85 0");
        down(InputProfile.DESKTOP);pair();upSecond(140,100,false,190);upFirst(100,100,true,200);
        expect("P 50 60 0","P 50 60 2","P 50 60 0");
        down(InputProfile.DESKTOP);pair();both(100,80,140,80);upFirst(100,80,false,190);upSecond(140,80,true,200);
        expect("P 50 60 0","W -120");
        down(InputProfile.DESKTOP);first(120,100);g.secondDown(12,140,100,120,100,140);
        upFirst(120,100,false,160);upSecond(140,100,true,170);
        expect("P 50 60 0","P 50 60 1","P 75 85 1","P 75 85 0");
        down(InputProfile.DESKTOP);pair();both(100,135,140,135);g.cancel();
        expect("P 50 60 0","W 240");

        down(InputProfile.DIRECT);first(101,102);upFirst(101,102,true,200);
        expect("P 50 60 1","P 75 85 1","P 75 85 0");
        down(InputProfile.DIRECT);pair();both(100,70,140,70);upFirst(100,70,false,180);upSecond(140,70,true,190);
        expect("P 50 60 1","P 50 60 0","W -120");
        down(InputProfile.DIRECT);pair();upSecond(140,100,false,180);upFirst(100,100,true,190);
        expect("P 50 60 1","P 50 60 0");
        down(InputProfile.DIRECT);g.cancel();g.cancel();expect("P 50 60 1","P 50 60 0");
        down(InputProfile.DIRECT);g.down(12,33,44,10,10,8,1,150,InputProfile.CURSOR);g.cancel();
        expect("P 50 60 1","P 50 60 0");
        g.down(7,50,60,Float.NaN,100,8,2,100,InputProfile.CURSOR);yes(g.primary()==-1);expect();
        g.down(7,50,60,100,100,8,2,100,InputProfile.WASD);yes(g.primary()==-1);expect();
        down(InputProfile.CURSOR);g.move(99,90,90,400,400,-1,0,0,2,150);upFirst(100,100,true,200);
        expect("R 0 0 1","R 0 0 0");
        // Relative long-hold drag: press at existing cursor, move while held, release.
        down(InputProfile.CURSOR);g.move(7,75,85,103,103,-1,0,0,2,599);expect();
        g.move(7,75,85,120,100,-1,0,0,2,600);expect("R 0 0 1","R 10 0 1");
        g.move(7,75,85,140,110,-1,0,0,2,650);expect("R 10 5 1");
        upFirst(144,112,true,700);expect("R 2 1 1","R 0 0 0");
        // Motion just before threshold remains ordinary cursor motion for whole gesture.
        down(InputProfile.CURSOR);g.move(7,75,85,120,100,-1,0,0,2,599);
        g.move(7,75,85,140,100,-1,0,0,2,800);upFirst(140,100,true,900);
        expect("R 10 0 0","R 10 0 0");
        // 499 ms stationary is a tap; the exact 500 ms hold and longer are not.
        down(InputProfile.CURSOR);upFirst(100,100,true,599);expect("R 0 0 1","R 0 0 0");
        down(InputProfile.CURSOR);upFirst(100,100,true,600);expect();
        down(InputProfile.CURSOR);upFirst(100,100,true,601);expect();
        down(InputProfile.CURSOR);upFirst(100,100,true,1300);expect();
        // Same 500 ms boundary on an UP-only motion (no extra tap).
        down(InputProfile.CURSOR);upFirst(120,100,true,599);expect("R 10 0 0");
        down(InputProfile.CURSOR);upFirst(120,100,true,600);
        expect("R 0 0 1","R 10 0 1","R 0 0 0");
        // Holding without moving does not press a button; moving beyond the
        // slop after the threshold starts at the current guest cursor.
        down(InputProfile.CURSOR);g.move(7,75,85,103,103,-1,0,0,2,600);expect();
        g.move(7,75,85,120,100,-1,0,0,2,601);g.cancel();
        expect("R 0 0 1","R 10 0 1","R 0 0 0");
        // Cancel or mode switch never leaves the guest button stuck.
        down(InputProfile.CURSOR);g.move(7,75,85,120,100,-1,0,0,2,600);g.cancel();g.cancel();
        expect("R 0 0 1","R 10 0 1","R 0 0 0");
        // Second finger releases drag and scrolls, never triggers RMB.
        down(InputProfile.CURSOR);g.move(7,75,85,120,100,-1,0,0,2,600);
        g.secondDown(12,160,100,120,100,700);both(120,135,160,135);
        upFirst(120,135,false,800);upSecond(160,135,true,850);
        expect("R 0 0 1","R 10 0 1","R 0 0 0","W 240");
        down(InputProfile.CURSOR);upFirst(120,100,true,1200);
        expect("R 0 0 1","R 10 0 1","R 0 0 0");
        System.out.println("Passed "+checks+" cursor/scroll/drag gesture checks");
    }
}
