package org.neo98.android;

/** Pure policy for selecting precisely the Android network that owns the native LAN interface. */
final class LanNetworkSelector {
    private LanNetworkSelector(){}
    static final class Candidate {
        final long handle;
        final String iface;
        final boolean wifi,ethernet,vpn,notVpn,cellular;
        final String[] ipv4;
        Candidate(long handle,String iface,boolean wifi,boolean ethernet,boolean vpn,boolean notVpn,boolean cellular,String... ipv4){
            this.handle=handle;this.iface=iface;this.wifi=wifi;this.ethernet=ethernet;
            this.vpn=vpn;this.notVpn=notVpn;this.cellular=cellular;
            this.ipv4=ipv4==null?new String[0]:ipv4.clone();
        }
    }
    static long choose(LanInfo target,Iterable<Candidate> candidates){
        if(target==null||candidates==null)return 0;
        int best=0;long handle=0;boolean ambiguous=false;
        for(Candidate c:candidates){
            int score=score(target,c);
            if(score>best){best=score;handle=c.handle;ambiguous=false;}
            else if(score>0&&score==best&&c.handle!=handle)ambiguous=true;
        }
        return ambiguous?0:handle;
    }
    private static int score(LanInfo target,Candidate c){
        if(c==null||c.handle==0||!target.iface.equals(c.iface)||c.vpn||!c.notVpn||c.cellular||(!c.wifi&&!c.ethernet))return 0;
        // Prefer an exact IPv4 address, and decline a contradictory LinkProperties snapshot.
        // Some physical interfaces (notably tethering) may expose no IPv4 here.
        boolean hasAddress=false;
        for(String ip:c.ipv4){
            if(ip==null||ip.isEmpty())continue;
            hasAddress=true;
            if(target.ip.equals(ip))return 2;
        }
        return hasAddress?0:1;
    }
}
