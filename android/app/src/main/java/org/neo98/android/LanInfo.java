package org.neo98.android;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One selected IPv4/prefix and Android interface returned by the native LAN policy. */
final class LanInfo {
    private static final Pattern FORMAT=Pattern.compile("([0-9]{1,3}(?:\\.[0-9]{1,3}){3})/([0-9]{1,2}) \\(([A-Za-z0-9_.:-]{1,32})\\)");
    final String ip,iface;
    final int prefix;
    private LanInfo(String ip,int prefix,String iface){this.ip=ip;this.prefix=prefix;this.iface=iface;}
    static LanInfo parse(String text){
        if(text==null||text.length()>80)return null;
        Matcher m=FORMAT.matcher(text);
        if(!m.matches())return null;
        String ip=m.group(1);
        String[] octets=ip.split("\\.");
        int[] address=new int[4];
        for(int i=0;i<octets.length;i++){
            String part=octets[i];
            if(part.length()>1&&part.charAt(0)=='0')return null;
            int n=Integer.parseInt(part);
            if(n>255)return null;
            address[i]=n;
        }
        // Only RFC1918 subnets; public, loopback, CGNAT, link-local and VPN are not peer addresses.
        int minimum=address[0]==10?8:address[0]==172&&address[1]>=16&&address[1]<=31?12:
            address[0]==192&&address[1]==168?16:0;
        int prefix=Integer.parseInt(m.group(2));
        if(minimum==0||prefix<minimum||prefix>30)return null;
        long ipv4=((long)address[0]<<24)|((long)address[1]<<16)|((long)address[2]<<8)|address[3];
        long hostMask=(1L<<(32-prefix))-1,host=ipv4&hostMask;
        if(host==0||host==hostMask)return null;
        String iface=m.group(3);
        if(!eligibleInterface(iface))return null;
        return new LanInfo(ip,prefix,iface);
    }
    private static boolean eligibleInterface(String name){
        return name.matches("(?:wlan[0-9]+|ap[0-9]*|ap_br[0-9]*|ap_br_wlan[0-9]+|ap_br_ap[0-9]+|softap[0-9]*|swlan[0-9]*|eth[0-9]+)");
    }
    String details(){return ip+"/"+prefix+" ("+iface+")";}
}
