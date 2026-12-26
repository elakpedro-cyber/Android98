package org.neo98.android;
import java.util.Arrays;
public class GuestInputTest {
    static int checks;
    static void xy(int x,int y,int[] actual) {
        if(!Arrays.equals(new int[]{x,y},actual)) throw new AssertionError(Arrays.toString(actual));
        ++checks;
    }
    static void key(int ch,int vk) {
        if(GuestInput.printableVk(ch)!=vk) throw new AssertionError("key "+ch);
        ++checks;
    }
    public static void main(String[] args) {
        xy(0,0,GuestInput.pointer(0,0,320,240,640,480));
        xy(320,240,GuestInput.pointer(160,120,320,240,640,480));
        xy(639,479,GuestInput.pointer(320,240,320,240,640,480));
        xy(0,0,GuestInput.pointer(0,0,1000,480,640,480));
        xy(0,0,GuestInput.pointer(180,0,1000,480,640,480));
        xy(320,240,GuestInput.pointer(500,240,1000,480,640,480));
        xy(639,479,GuestInput.pointer(1000,480,1000,480,640,480));
        xy(320,0,GuestInput.pointer(320,0,640,800,640,480));
        xy(320,240,GuestInput.pointer(320,400,640,800,640,480));
        xy(639,479,GuestInput.pointer(1000,1000,640,800,640,480));
        if (GuestInput.pointer(1,1,0,1,1,1)!=null) throw new AssertionError("invalid bounds"); ++checks;
        key('a','A'); key('Z','Z'); key('0','0'); key(' ',' '); key('?',0xbf);
        key('!', '1'); key('\'',0xde); key('\\',0xdc); key('~',0xc0); key(0x4e00,0);
        System.out.println("Passed "+checks+" GuestInput checks");
    }
}
