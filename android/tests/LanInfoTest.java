package org.neo98.android;

public final class LanInfoTest {
    private static int count;
    private static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
    private static void allowed(String raw,String ip,int prefix,String iface){
        LanInfo i=LanInfo.parse(raw);
        check(i!=null&&i.ip.equals(ip)&&i.prefix==prefix&&i.iface.equals(iface),"parse "+raw);
        check(i.details().equals(raw),"exact details");check(!i.ip.contains("/"),"copy bare IPv4");
    }
    private static void denied(String raw){check(LanInfo.parse(raw)==null,"reject "+raw);}
    public static void main(String[] args){
        allowed("192.168.0.66/24 (wlan0)","192.168.0.66",24,"wlan0");
        allowed("192.168.43.1/24 (ap0)","192.168.43.1",24,"ap0");
        allowed("10.1.0.4/16 (eth0)","10.1.0.4",16,"eth0");
        allowed("172.16.0.10/24 (wlan1)","172.16.0.10",24,"wlan1");
        allowed("172.31.255.253/30 (softap0)","172.31.255.253",30,"softap0");
        allowed("192.168.1.1/24 (ap_br0)","192.168.1.1",24,"ap_br0");
        allowed("10.0.0.1/24 (swlan)","10.0.0.1",24,"swlan");
        allowed("192.168.0.66/24 (wlan2)","192.168.0.66",24,"wlan2");
        allowed("192.168.1.1/24 (ap_br_wlan0)","192.168.1.1",24,"ap_br_wlan0");
        allowed("192.168.1.1/24 (ap_br_ap0)","192.168.1.1",24,"ap_br_ap0");
        denied("192.168.1.1/24 (ap_br_tun0)");denied("192.168.0.66/24 (wlan0-vpn)");
        denied("192.168.0.66/24 (eth)");denied("192.168.0.66/24 (en0)");denied("192.168.0.66/24 (apfake)");
        denied(null);denied("");denied("127.0.0.1/8 (wlan0)");denied("0.0.0.0/24 (wlan0)");
        denied("8.8.8.8/24 (wlan0)");denied("100.64.0.2/24 (wlan0)");denied("169.254.0.2/16 (eth0)");
        denied("172.15.0.2/24 (wlan0)");denied("172.32.0.2/24 (wlan0)");denied("192.169.0.2/24 (ap0)");
        denied("192.168.0.66/32 (wlan0)");denied("192.168.0.66/31 (wlan0)");denied("192.168.0.66/8 (wlan0)");
        denied("192.168.0.0/24 (wlan0)");denied("192.168.0.255/24 (wlan0)");
        denied("172.31.0.66/24 (tun0)");denied("172.31.0.66/24 (vgate)");denied("10.0.0.2/24 (rmnet0)");
        denied("192.168.0.256/24 (wlan0)");denied("192.168.00.66/24 (wlan0)");
        denied("192.168.0.66/-1 (wlan0)");denied("192.168.0.66/24 wlan0");
        denied("192.168.0.66/24 (wlan0)\nextra");denied("::1/128 (wlan0)");
        System.out.println("Passed "+count+" LAN address parsing and peer copy checks.");
    }
}
