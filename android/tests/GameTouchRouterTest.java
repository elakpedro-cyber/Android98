package org.neo98.android;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class GameTouchRouterTest {
    static int checks;
    static void expect(List<String> events,String... want){
        if(!events.equals(Arrays.asList(want)))throw new AssertionError(events+" != "+Arrays.toString(want));
        checks++;events.clear();
    }
    public static void main(String[] args){
        List<String> events=new ArrayList<>();
        RelativeTouch relative=new RelativeTouch((dx,dy)->events.add("mouse:"+dx+","+dy));
        GameTouchRouter router=new GameTouchRouter(new GameTouchRouter.Sink(){
            public void controlDown(int c,int id,float x,float y){events.add("down:"+c+":"+id);}
            public void controlMove(int c,int id,float x,float y){events.add("move:"+c+":"+id);}
            public void controlUp(int c,int id){events.add("up:"+c+":"+id);}
            public void pointerDown(int id,float x,float y){relative.down(id,x,y);}
            public void pointerMove(int id,float x,float y){relative.move(id,x,y,1);}
            public void pointerUp(int id){relative.up(id);}
        });
        // The reported order: button first, camera second.
        router.down(4,0,50,100);router.down(9,-1,300,200);
        router.move(4,45,95);router.move(9,340,185);
        router.up(9);router.up(4);
        expect(events,"down:0:4","move:0:4","mouse:40,-15","up:0:4");
        // Camera first, attack second. Moving across pad does not reassign.
        router.down(2,-1,500,500);router.down(15,1,80,40);
        router.move(2,450,470);router.move(15,500,500);
        router.up(15);router.move(2,460,470);router.up(2);
        expect(events,"down:1:15","mouse:-50,-30","move:1:15","up:1:15","mouse:10,0");
        // Two buttons plus free finger, releasing button first does not stop camera.
        router.down(1,0,10,10);router.down(7,1,20,20);router.down(12,-1,300,300);
        router.up(1);router.move(12,302,306);router.up(7);router.move(12,308,300);router.up(12);
        expect(events,"down:0:1","down:1:7","up:0:1","mouse:2,6","up:1:7","mouse:6,-6");
        // Finger handed over to another free finger without a jump.
        router.down(3,-1,100,100);router.down(5,-1,500,500);
        router.move(5,510,510);router.move(3,110,110);router.up(3);
        router.move(5,515,506);router.up(5);
        expect(events,"mouse:10,10","mouse:5,-4");
        // Cancellation releases each control and resets pointer.
        router.down(8,1,50,50);router.down(9,-1,300,300);router.down(10,2,60,60);
        router.cancel();router.move(9,500,500);router.up(8);router.cancel();
        expect(events,"down:1:8","down:2:10","up:1:8","up:2:10");
        router.down(9,-1,500,500);router.move(9,503,504);router.up(9);
        expect(events,"mouse:3,4");
        router.down(4,0,1,1);router.down(4,-1,2,2);router.up(4);router.up(4);
        expect(events,"down:0:4","up:0:4");
        System.out.println("Passed "+checks+" independent multi-finger routing scenarios");
    }
}
