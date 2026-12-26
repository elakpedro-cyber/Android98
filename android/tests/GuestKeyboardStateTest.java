package org.neo98.android;
import java.util.ArrayList;
import java.util.Arrays;

public final class GuestKeyboardStateTest {
    private static int checks;
    private static final ArrayList<String> events=new ArrayList<>();
    private static void check(boolean v,String label){checks++;if(!v)throw new AssertionError(label);}
    private static void expect(String... expected){
        check(events.equals(Arrays.asList(expected)),"expected "+Arrays.toString(expected)+" got "+events);
        events.clear();
    }
    public static void main(String[] args){
        GuestKeyboardState s=new GuestKeyboardState((vk,ch,down)->events.add(vk+":"+ch+":"+down));
        check(s.mode()==GuestKeyboardState.LETTERS&&s.letter('a')=='a',"default");
        s.pressLetter(1,'a');expect("65:97:true");
        s.pressLetter(1,'a');expect();s.release(2);expect();
        s.release(1);expect("65:0:false");
        s.toggleShift();check(s.shift()&&s.letter('a')=='A',"shift label");
        s.pressLetter(1,'a');expect("160:0:true","65:65:true");
        check(!s.shift(),"one shot");
        s.release(1);expect("65:0:false","160:0:false");
        s.toggleCaps();expect("20:0:true","20:0:false");check(s.caps()&&s.letter('z')=='Z',"caps");
        s.pressLetter(2,'z');s.release(2);expect("90:90:true","90:0:false");
        s.toggleShift();check(s.letter('z')=='z',"caps xor shift");
        s.pressLetter(2,'z');s.release(2);expect("160:0:true","90:122:true","90:0:false","160:0:false");
        s.toggleCaps();expect("20:0:true","20:0:false");
        s.setMode(GuestKeyboardState.SYMBOLS);check(s.mode()==GuestKeyboardState.SYMBOLS,"symbols");
        s.pressPrintable(3,'!');s.release(3);expect("160:0:true","49:33:true","49:0:false","160:0:false");
        s.pressPrintable(3,'-');s.releaseAll();expect("189:45:true","189:0:false");
        s.setMode(GuestKeyboardState.MORE);check(s.mode()==GuestKeyboardState.MORE,"more");
        s.pressPrintable(4,'|');s.release(4);expect("160:0:true","220:124:true","220:0:false","160:0:false");
        s.pressSpecial(5,8,8);expect("8:8:true");s.releaseAll();expect("8:0:false");
        s.pressSpecial(6,13,13);s.release(6);expect("13:13:true","13:0:false");
        s.pressSpecial(7,32,32);s.release(7);expect("32:32:true","32:0:false");
        s.pressSpecial(8,37,0);s.pressSpecial(9,39,0);expect("37:0:true","37:0:false","39:0:true");
        s.release(8);expect();s.release(9);expect("39:0:false");
        s.toggleShift();s.pressSpecial(9,9,9);s.release(9);expect("160:0:true","9:9:true","9:0:false","160:0:false");
        s.pressPrintable(9,'?');s.reset();expect("160:0:true","191:63:true","191:0:false","160:0:false");
        check(!s.caps()&&!s.shift()&&s.mode()==GuestKeyboardState.LETTERS,"session reset");
        s.releaseAll();expect();
        for(char ch=32;ch<127;ch++)check(GuestInput.printableVk(ch)!=0,"ASCII coverage "+ch);
        System.out.println("Passed "+checks+" keyboard state, VK and ASCII checks.");
    }
}
