package org.neo98.android;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class TouchMouseTest {
    static int checks;
    static void expect(List<String> events,String... want){
        if(!events.equals(Arrays.asList(want)))throw new AssertionError(events+" expected "+Arrays.toString(want));
        checks++;events.clear();
    }
    static void yes(boolean value){if(!value)throw new AssertionError();checks++;}
    public static void main(String[] args){
        List<String> events=new ArrayList<>();
        TouchMouse m=new TouchMouse((x,y,b)->events.add(x+","+y+","+b));
        m.down(7,100,200,500,700,10,true);m.move(7,101,201,504,704);m.up(7,101,201,true);
        expect(events,"100,200,0","100,200,1","100,200,0");
        m.down(41,70,43,100,200,10,true);m.move(41,72,44,103,202);m.secondDown();m.up(41,72,44,false);
        m.up(99,800,400,true);
        expect(events,"70,43,0","70,43,2","70,43,0");
        m.down(52,21,31,100,100,10,true);m.secondDown();m.secondDown();m.up(21,3,4,false);m.move(52,70,80,500,500);m.up(52,70,80,true);
        expect(events,"21,31,0","21,31,2","21,31,0");
        m.down(2,10,20,20,40,8,true);m.move(2,20,30,40,60);m.move(2,30,40,60,80);m.up(2,35,45,true);
        expect(events,"10,20,0","10,20,1","20,30,1","30,40,1","35,45,0");
        m.down(1,10,20,10,20,8,true);m.move(1,30,50,30,50);m.cancel();
        expect(events,"10,20,0","10,20,1","30,50,1","30,50,0");
        m.down(9,12,13,12,13,8,true);m.cancel();m.up(9,12,13,true);
        expect(events,"12,13,0");
        m.down(9,4,8,4,8,8,false);m.secondDown();m.move(9,6,12,6,12);m.up(9,7,13,false);m.up(2,20,30,true);
        expect(events,"4,8,1","6,12,1","7,13,0");
        m.down(3,3,3,3,3,8,false);m.cancel();m.cancel();
        expect(events,"3,3,1","3,3,0");
        m.down(4,5,6,5,6,8,true);m.move(4,30,40,30,40);m.secondDown();m.up(4,30,40,false);m.up(5,25,25,true);
        expect(events,"5,6,0","5,6,1","30,40,1","30,40,0","5,6,2","5,6,0");
        yes(m.primary()==-1);
        RelativeTouch r=new RelativeTouch((dx,dy)->events.add(dx+","+dy));
        r.down(10,100,100);r.move(10,102,99,4);r.move(11,900,900,4);r.move(10,105,95,4);
        expect(events,"1,-1");
        r.up(10);r.move(10,500,500,4);r.down(17,900,900);r.move(17,900,900,4);
        expect(events);
        r.move(17,892,908,4);r.cancel();
        expect(events,"-2,2");yes(r.primary()==-1);
        yes(InputProfile.parse("WASD",InputProfile.DIRECT)==InputProfile.WASD);
        yes(InputProfile.parse("not-a-profile",InputProfile.DESKTOP)==InputProfile.DESKTOP);
        yes(InputProfile.WASD.up()=='W'&&InputProfile.ARROWS.up()==38);
        yes(!InputProfile.DIRECT.overlay()&&InputProfile.ARROWS.overlay());
        System.out.println("Passed "+checks+" multi-touch/profile checks");
    }
}