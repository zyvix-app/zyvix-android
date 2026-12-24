// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;
import android.content.Context;
import android.net.*;
import android.net.wifi.*;
import android.os.Build;
import java.net.InetAddress;
import java.util.*;

final class NetworkSnapshot {
    boolean connected=false,wifi=false,vpn=false,validated=false,metered=false,captive=false;
    int rssi=-127,signal=-1,frequency=-1,linkSpeed=-1,rx=-1,tx=-1;
    String transport="Offline",ssid="Nicht verfügbar",security="Nicht verfügbar",privateDns="Nicht verfügbar";
    final List<String> addresses=new ArrayList<>(),gateways=new ArrayList<>(),dns=new ArrayList<>();
    static Network active(Context c){
        ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm==null?null:cm.getActiveNetwork();
    }
    static NetworkSnapshot read(Context context){
        NetworkSnapshot s=new NetworkSnapshot();
        try{
            ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if(cm==null)return s;Network net=cm.getActiveNetwork();if(net==null)return s;
            NetworkCapabilities n=cm.getNetworkCapabilities(net);if(n==null)return s;
            s.connected=true;s.wifi=n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            s.vpn=n.hasTransport(NetworkCapabilities.TRANSPORT_VPN);s.validated=n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            s.captive=n.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);s.metered=cm.isActiveNetworkMetered();
            s.transport=s.vpn?"VPN":s.wifi?"WLAN":n.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobilfunk":n.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"Netzwerk";
            LinkProperties lp=cm.getLinkProperties(net);
            if(lp!=null){
                for(LinkAddress a:lp.getLinkAddresses())s.addresses.add(a.getAddress().getHostAddress()+"/"+a.getPrefixLength());
                for(RouteInfo route:lp.getRoutes())if(route.isDefaultRoute()&&route.getGateway()!=null){String g=route.getGateway().getHostAddress();if(!s.gateways.contains(g))s.gateways.add(g);}
                for(InetAddress a:lp.getDnsServers())s.dns.add(a.getHostAddress());
                if(Build.VERSION.SDK_INT>=28)s.privateDns=lp.isPrivateDnsActive()?"Aktiv"+(lp.getPrivateDnsServerName()==null?"":" · "+NetMath.displayText(lp.getPrivateDnsServerName(),253)):"Nicht aktiv";
            }
            if(s.wifi&&!s.vpn){
                WifiInfo w=null;
                if(Build.VERSION.SDK_INT>=31&&n.getTransportInfo() instanceof WifiInfo)w=(WifiInfo)n.getTransportInfo();
                WifiManager wm=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if(wm!=null&&(w==null||w.getRssi()<=-127||WifiManager.UNKNOWN_SSID.equals(w.getSSID()))) {
                    WifiInfo alt=wm.getConnectionInfo();if(alt!=null)w=alt;
                }
                if(w!=null){
                    String name=w.getSSID();if(name!=null&&!name.equals(WifiManager.UNKNOWN_SSID))s.ssid=NetMath.displayText(name,128).replaceAll("^\"|\"$","");
                    s.rssi=w.getRssi();s.signal=NetMath.signalPercent(s.rssi);s.frequency=w.getFrequency();s.linkSpeed=w.getLinkSpeed();
                    if(Build.VERSION.SDK_INT>=29){s.rx=w.getRxLinkSpeedMbps();s.tx=w.getTxLinkSpeedMbps();}
                    if(Build.VERSION.SDK_INT>=31)s.security=security(w.getCurrentSecurityType());
                }
            }
        }catch(RuntimeException ignored){/* OS may redact restricted fields; leave them unknown. */}
        return s;
    }
    static String security(int type){
        switch(type){
            case WifiInfo.SECURITY_TYPE_OPEN:return "Offen (keine Verschlüsselung)";
            case WifiInfo.SECURITY_TYPE_WEP:return "WEP (veraltet)";
            case WifiInfo.SECURITY_TYPE_PSK:return "WPA/WPA2 Personal";
            case WifiInfo.SECURITY_TYPE_EAP:return "Enterprise EAP";
            case WifiInfo.SECURITY_TYPE_SAE:return "WPA3 Personal";
            case WifiInfo.SECURITY_TYPE_OWE:return "Enhanced Open (OWE)";
            case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE:return "WPA3 Enterprise";
            case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT:return "WPA3 Enterprise 192-bit";
            default:return "Nicht verfügbar";
        }
    }
    static String list(List<String> strings){return strings.isEmpty()?"Nicht verfügbar":android.text.TextUtils.join("\n",strings);}
    String signalText(){return signal<0?"—":signal+" %";}
    String freqText(){return frequency>0?NetMath.band(frequency)+" · "+frequency+" MHz":"—";}
    String speedText(){return linkSpeed>0?linkSpeed+" Mbit/s":"—";}
}
