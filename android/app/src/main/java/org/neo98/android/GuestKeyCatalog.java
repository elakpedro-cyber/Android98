package org.neo98.android;

import java.util.Locale;

/** Named keyboard keys only; arbitrary legacy VKs require explicit advanced entry. */
final class GuestKeyCatalog {
    private static final int[][] GROUPS={
        range(65,90),
        {48,49,50,51,52,53,54,55,56,57,186,187,188,189,190,191,192,219,220,221,222},
        {32,13,27,9,8,16,17,18,37,38,39,40,45,46,33,34,35,36,20,19,44,91,92,93,145,160,161,162,163,164,165},
        range(112,123),
        {96,97,98,99,100,101,102,103,104,105,106,107,109,110,111,144}
    };
    private GuestKeyCatalog(){}
    private static int[] range(int a,int b){int[] r=new int[b-a+1];for(int i=0;i<r.length;i++)r[i]=a+i;return r;}
    static int groupCount(){return GROUPS.length;}
    static int[] group(int i){return GROUPS[i].clone();}
    static boolean named(int key){for(int[] g:GROUPS)for(int c:g)if(c==key)return true;return false;}
    static int parseAdvanced(String value){
        if(value==null)return -1;
        String t=value.trim();
        try {
            int k;
            if(t.matches("(?i)0x[0-9a-f]{1,2}"))k=Integer.parseInt(t.substring(2),16);
            else if(t.matches("[0-9]{1,3}"))k=Integer.parseInt(t);
            else return -1;
            return k>=1&&k<=255?k:-1;
        }catch(NumberFormatException e){return -1;}
    }
    static String hex(int key){return String.format(Locale.ROOT,"0x%02X",key);}
}
