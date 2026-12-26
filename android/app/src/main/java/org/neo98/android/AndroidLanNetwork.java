package org.neo98.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;
import java.net.Inet4Address;
import java.util.ArrayList;

/** Obtain an existing network handle; never changes Android or app-wide routing. */
final class AndroidLanNetwork {
    private AndroidLanNetwork(){}
    @SuppressWarnings("deprecation")
    static long selectedHandle(Context context){
        try{
            // Native remembers this fresh, idle selection and checks it again at start.
            LanInfo target=LanInfo.parse(NativeBridge.nativeLanInfo());
            if(target==null){Log.i("Neo98Lan","no eligible LAN snapshot");return 0;}
            ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if(manager==null)return 0;
            ArrayList<LanNetworkSelector.Candidate> candidates=new ArrayList<>();
            Network[] networks=manager.getAllNetworks();
            if(networks==null)return 0;
            for(Network n:networks){
                if(n==null)continue;
                try{
                    NetworkCapabilities caps=manager.getNetworkCapabilities(n);
                    LinkProperties links=manager.getLinkProperties(n);
                    if(caps==null||links==null||!target.iface.equals(links.getInterfaceName()))continue;
                    ArrayList<String> ipv4=new ArrayList<>();
                    for(LinkAddress a:links.getLinkAddresses()){
                        if(a!=null&&a.getAddress() instanceof Inet4Address)ipv4.add(a.getAddress().getHostAddress());
                    }
                    candidates.add(new LanNetworkSelector.Candidate(n.getNetworkHandle(),links.getInterfaceName(),
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN),
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                        ipv4.toArray(new String[0])));
                }catch(RuntimeException ignored){/* network disappeared during enumeration */}
            }
            long handle=LanNetworkSelector.choose(target,candidates);
            Log.i("Neo98Lan","interface="+target.iface+" matchedNetwork="+(handle!=0?Long.toUnsignedString(handle):"none"));
            return handle;
        }catch(RuntimeException|LinkageError e){
            Log.w("Neo98Lan","LAN network handle unavailable; using native fallback");
            return 0;
        }
    }
}
