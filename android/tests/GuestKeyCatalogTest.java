package org.neo98.android;
import java.util.HashSet;
public final class GuestKeyCatalogTest {
    public static void main(String[] args){
        HashSet<Integer> keys=new HashSet<>();
        for(int i=0;i<GuestKeyCatalog.groupCount();i++){
            int[] g=GuestKeyCatalog.group(i);
            if(g.length<1)throw new AssertionError("empty group");
            for(int k:g)if(k<1||k>255||!keys.add(k)||!GuestKeyCatalog.named(k))throw new AssertionError("duplicate or invalid: "+k);
            g[0]=255;if(GuestKeyCatalog.group(i)[0]==255)throw new AssertionError("mutable group");
        }
        for(int k:new int[]{65,90,48,57,32,13,27,16,17,18,37,38,39,40,112,123,96,105,106,107,109,110,111,144,186,222})if(!keys.contains(k))throw new AssertionError("missing "+k);
        for(int k:new int[]{0,1,7,10,14,15,58,64,94,95,124,135,255})if(keys.contains(k))throw new AssertionError("raw code visible "+k);
        if(GuestKeyCatalog.parseAdvanced("0xFF")!=255||GuestKeyCatalog.parseAdvanced(" 0x57 ")!=87||GuestKeyCatalog.parseAdvanced("87")!=87||GuestKeyCatalog.parseAdvanced("01")!=1)throw new AssertionError("valid advanced");
        for(String bad:new String[]{"","0","0x00","256","0x100","-1","+1","1.2","VK 57","00FF","xyz"})if(GuestKeyCatalog.parseAdvanced(bad)!=-1)throw new AssertionError("invalid "+bad);
        System.out.println("PASS: "+keys.size()+" distinct named keys; raw VKs hidden; advanced decimal/hex validated.");
    }
}
