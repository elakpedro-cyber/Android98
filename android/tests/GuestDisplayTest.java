package org.neo98.android;
import java.util.Arrays;
public class GuestDisplayTest {
    private static int n;
    private static void mode(int w,int h,int a,int b) {
        int[] actual=GuestDisplay.forScreen(w,h);
        if(!Arrays.equals(actual,new int[]{a,b}))throw new AssertionError(Arrays.toString(actual)+" expected "+a+"x"+b);
        if(actual[0]>1280||actual[1]>600||actual[0]<640||actual[1]<480)throw new AssertionError("budget");
        n++;
    }
    public static void main(String[] args) {
        mode(2800,1272,1280,581);
        mode(1272,2800,1280,581);
        mode(1920,1080,1067,600);
        mode(800,600,800,600);
        mode(640,480,640,480);
        mode(2560,1080,1280,540);
        mode(0,0,800,600);
        int[] p=GuestInput.pointer(1400,636,2800,1272,1280,581);
        if(Math.abs(p[0]-640)>1||Math.abs(p[1]-291)>1)throw new AssertionError("widescreen cursor");
        System.out.println("Passed "+(n+1)+" display and pointer checks.");
    }
}

