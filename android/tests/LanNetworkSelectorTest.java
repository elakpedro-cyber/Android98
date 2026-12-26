package org.neo98.android;
import java.util.Arrays;
import java.util.Collections;

public final class LanNetworkSelectorTest {
    private static int count;
    private static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
    private static LanNetworkSelector.Candidate wifi(long handle,String iface,String... ips){
        return new LanNetworkSelector.Candidate(handle,iface,true,false,false,true,false,ips);
    }
    private static LanNetworkSelector.Candidate eth(long handle,String iface,String... ips){
        return new LanNetworkSelector.Candidate(handle,iface,false,true,false,true,false,ips);
    }
    private static void choose(long expected,LanInfo lan,LanNetworkSelector.Candidate... candidates){
        long got=LanNetworkSelector.choose(lan,Arrays.asList(candidates));
        check(got==expected,"expected "+expected+" got "+got);
    }
    public static void main(String[] args){
        LanInfo wifi=LanInfo.parse("192.168.0.66/24 (wlan0)");
        LanInfo hotspot=LanInfo.parse("192.168.43.1/24 (ap_br_wlan0)");
        LanInfo ethernet=LanInfo.parse("10.2.3.4/24 (eth0)");
        check(wifi!=null&&hotspot!=null&&ethernet!=null,"valid native snapshots");
        choose(0,null,wifi(1,"wlan0","192.168.0.66"));
        check(LanNetworkSelector.choose(wifi,null)==0,"null candidates");
        choose(0,wifi);choose(0,wifi,(LanNetworkSelector.Candidate)null);
        choose(1,wifi,wifi(1,"wlan0","192.168.0.66"));
        choose(2,wifi,wifi(2,"wlan0","192.168.0.3","192.168.0.66"));
        choose(0,wifi,wifi(1,"wlan1","192.168.0.66")); // cloned address on unrelated interface
        choose(0,wifi,wifi(1,"wlan0","192.168.0.67")); // stale/contradictory address
        choose(2,wifi,wifi(1,"wlan0","192.168.0.67"),wifi(2,"wlan0","192.168.0.66"));
        choose(1,wifi,wifi(1,"wlan0")); // exact interface, IPv4 not exposed by Android
        choose(2,wifi,wifi(1,"wlan0"),wifi(2,"wlan0","192.168.0.66"));
        choose(2,wifi,wifi(2,"wlan0","192.168.0.66"),wifi(1,"wlan0"));
        choose(0,wifi,wifi(1,"wlan0","192.168.0.66"),wifi(2,"wlan0","192.168.0.66")); // ambiguous
        choose(1,wifi,wifi(1,"wlan0","192.168.0.66"),wifi(1,"wlan0","192.168.0.66")); // duplicate same handle
        choose(3,wifi,wifi(1,"wlan0"),wifi(2,"wlan0"),wifi(3,"wlan0","192.168.0.66"));
        choose(0,wifi,wifi(1,"wlan0"),wifi(2,"wlan0"));
        choose(0,wifi,wifi(0,"wlan0","192.168.0.66"));
        choose(0,wifi,new LanNetworkSelector.Candidate(1,"wlan0",true,false,true,true,false,"192.168.0.66")); // VPN transport
        choose(0,wifi,new LanNetworkSelector.Candidate(1,"wlan0",true,false,false,false,false,"192.168.0.66")); // no NOT_VPN
        choose(0,wifi,new LanNetworkSelector.Candidate(1,"wlan0",true,false,false,true,true,"192.168.0.66")); // cellular mixed
        choose(0,wifi,new LanNetworkSelector.Candidate(1,"wlan0",false,false,false,true,false,"192.168.0.66")); // not physical
        choose(2,wifi,new LanNetworkSelector.Candidate(1,"wlan0",true,false,true,false,false,"192.168.0.66"),wifi(2,"wlan0","192.168.0.66"));
        choose(0,hotspot,wifi(1,"wlan0","192.168.0.66")); // hotspot has no Android Network
        choose(0,hotspot,wifi(1,"wlan0","192.168.43.1")); // no unrelated Wi-Fi even with IP match
        choose(5,hotspot,wifi(5,"ap_br_wlan0","192.168.43.1"));
        choose(6,ethernet,eth(6,"eth0","10.2.3.4"));
        choose(0,ethernet,wifi(1,"wlan0","10.2.3.4"));
        choose(7,ethernet,eth(7,"eth0","10.2.3.4"),eth(8,"eth1","10.2.3.4"));
        System.out.println("Passed "+count+" Android LAN network matching/isolation checks.");
    }
}
