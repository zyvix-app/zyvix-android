// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;

import android.content.Context;
import android.net.*;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.OsConstants;
import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

final class LanDiscovery {
    interface Callback { void update(List<String> devices, String status, boolean done); }
    private final Context context;
    private final ConnectivityManager cm;
    private final NsdManager nsd;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private static final String[] TYPES={"_http._tcp.","_https._tcp.","_ipp._tcp.","_ipps._tcp.","_googlecast._tcp.","_airplay._tcp.","_raop._tcp.","_smb._tcp.","_device-info._tcp.","_workstation._tcp."};
    private Session session;
    private static final class Device {
        final String ip; String role="Netzwerkgerät";
        final Set<String> evidence=new LinkedHashSet<>(), services=new LinkedHashSet<>(), names=new LinkedHashSet<>(),categories=new LinkedHashSet<>(), models=new LinkedHashSet<>(), vendors=new LinkedHashSet<>();
        long latency=-1;
        Device(String ip){this.ip=ip;}
        String display(){
            StringBuilder s=new StringBuilder(role).append("  ·  ").append(ip);
            if(!evidence.isEmpty())s.append("\nErkennung: ").append(android.text.TextUtils.join(", ",evidence));
            if(latency>=0)s.append("\nAntwortzeit (TCP): ").append(latency).append(" ms");
            if(!names.isEmpty())s.append("\nName: ").append(android.text.TextUtils.join(", ",names));
            if(!categories.isEmpty())s.append("\nGerätetyp / Dienst-Hinweis: ").append(android.text.TextUtils.join(", ",categories));
            if(!models.isEmpty())s.append("\nModell: ").append(android.text.TextUtils.join(", ",models));
            if(!vendors.isEmpty())s.append("\nHerstellerangabe: ").append(android.text.TextUtils.join(", ",vendors));
            if(!services.isEmpty())s.append("\nAngekündigte Dienste:\n").append(android.text.TextUtils.join("\n",services));
            return s.toString();
        }
    }
    private final class Session {
        final Network net; final LinkProperties links; final Callback callback;
        final Map<String,Device> devices=new LinkedHashMap<>();
        final Set<String> seenServices=new HashSet<>();
        final ArrayDeque<NsdServiceInfo> resolveQueue=new ArrayDeque<>();
        final ExecutorService pool=Executors.newFixedThreadPool(12);
        final AtomicInteger nextTarget=new AtomicInteger(),checked=new AtomicInteger();
        final List<InetAddress> targets=new ArrayList<>();
        WifiManager.MulticastLock lock;
        NsdManager.DiscoveryListener browse; NsdManager.ResolveListener resolving;
        int typeIndex, workerDone, failures; boolean browseDone,stopping,emitPending; long lastEmit; String pendingStatus;
        volatile boolean cancelled;
        final long deadline=android.os.SystemClock.elapsedRealtime()+48000;
        Session(Network n,LinkProperties lp,Callback cb){net=n;links=lp;callback=cb;}
        boolean active(){return !cancelled&&session==this&&android.os.SystemClock.elapsedRealtime()<deadline;}
        boolean stillOnNetwork(){
            if(cancelled)return false;
            try {NetworkCapabilities caps=cm.getNetworkCapabilities(net);LinkProperties current=cm.getLinkProperties(net);
                return net.equals(cm.getActiveNetwork())&&caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    &&!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)&&current!=null
                    &&Objects.equals(links.getInterfaceName(),current.getInterfaceName())&&links.getLinkAddresses().equals(current.getLinkAddresses());
            }catch(RuntimeException e){return false;}
        }
        Device add(InetAddress addr,String source){
            if(addr==null||addr.isAnyLocalAddress()||addr.isLoopbackAddress()||addr.isMulticastAddress())return null;
            String ip=addr.getHostAddress();if(ip==null)return null;
            // Keep the address numeric, strip redundant zone suffix for grouping on this single interface.
            int zone=ip.indexOf('%');if(zone>=0)ip=ip.substring(0,zone);
            Device d=devices.get(ip);
            if(d==null){if(devices.size()>=300)return null;d=new Device(ip);devices.put(ip,d);}
            d.evidence.add(source);return d;
        }
        boolean onLink(InetAddress address){
            if(address==null||address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isMulticastAddress())return false;
            if(address instanceof Inet4Address&&!NetMath.privateV4(address.getAddress()))return false;
            for(LinkAddress la:links.getLinkAddresses())
                if(NetMath.sameSubnet(la.getAddress().getAddress(),address.getAddress(),la.getPrefixLength()))return true;
            return false;
        }
        void emit(String status,boolean done) {
            if(session!=this||cancelled)return;
            long now=android.os.SystemClock.elapsedRealtime();
            if(!done&&now-lastEmit<350){
                pendingStatus=status;
                if(!emitPending){emitPending=true;handler.postDelayed(()->{emitPending=false;if(active())emit(pendingStatus,false);},350-(now-lastEmit));}
                return;
            }
            lastEmit=now;
            List<String> rows=new ArrayList<>();
            for(Device d:devices.values())rows.add(d.display());
            callback.update(rows,status,done);
        }
        String status(){return "IPv4: "+checked.get()+"/"+targets.size()+" geprüft · mDNS: "+Math.min(typeIndex,TYPES.length)+"/"+TYPES.length;}
        void maybeFinish(){if(!active())return;if(workerDone==12&&browseDone&&resolving==null&&resolveQueue.isEmpty())finish(this,"Suche abgeschlossen"+(failures>0?" · einzelne Dienste nicht auflösbar":"")+".");}
    }
    LanDiscovery(Context c){context=c.getApplicationContext();cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);nsd=(NsdManager)context.getSystemService(Context.NSD_SERVICE);}
    void start(Callback cb){
        if(session!=null){session.emit("Suche läuft bereits.",false);return;}
        Network n=cm==null?null:cm.getActiveNetwork();
        NetworkCapabilities caps=n==null?null:cm.getNetworkCapabilities(n);
        LinkProperties lp=n==null?null:cm.getLinkProperties(n);
        if(caps==null||lp==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
            cb.update(Collections.emptyList(),"Bitte mit deinem eigenen WLAN ohne VPN verbinden.",true);return;
        }
        Session s=new Session(n,lp,cb);session=s;
        // Report local configuration as such, never claim a configured gateway responded.
        for(LinkAddress la:lp.getLinkAddresses()){
            Device d=s.add(la.getAddress(),"Android-Netzwerkdaten");if(d!=null){d.role="Dieses Handy";d.categories.add("Android-Gerät");
                String model=NetMath.displayText(Build.MODEL,96),vendor=NetMath.displayText(Build.MANUFACTURER,96);
                if(!model.isEmpty())d.models.add(model+" (Android)");
                if(!vendor.isEmpty())d.vendors.add(vendor+" (Android)");
            }
            if(s.targets.isEmpty()&&la.getAddress() instanceof Inet4Address){
                for(byte[] a:NetMath.localTargets(la.getAddress().getAddress(),la.getPrefixLength())){
                    try{s.targets.add(InetAddress.getByAddress(a));}catch(UnknownHostException ignored){}
                }
            }
        }
        for(RouteInfo route:lp.getRoutes())if(route.isDefaultRoute()&&s.onLink(route.getGateway())){
            Device d=s.add(route.getGateway(),"Konfiguriertes Gateway laut Android");if(d!=null&&!d.role.equals("Dieses Handy"))d.role="Router / Gateway";
        }
        try {
            WifiManager wm=(WifiManager)context.getSystemService(Context.WIFI_SERVICE);
            if(wm!=null){s.lock=wm.createMulticastLock("ZYVIX-LAN");s.lock.setReferenceCounted(false);s.lock.acquire();}
        }catch(RuntimeException ignored){}
        s.emit("Lokale Suche startet · "+s.targets.size()+" IPv4-Ziele im eigenen Subnetz.",false);
        for(int i=0;i<12;i++)s.pool.execute(()->probeLoop(s));
        if(nsd==null){s.browseDone=true;s.failures++;}else browseNext(s);
        handler.postDelayed(()->{if(session==s)finish(s,"Zeitlimit erreicht · bisher gefundene Geräte.");},48000);
    }
    private void probeLoop(Session s){
        try {
            int i;
            while(!Thread.currentThread().isInterrupted()&&!s.cancelled&&(i=s.nextTarget.getAndIncrement())<s.targets.size()){
                if(android.os.SystemClock.elapsedRealtime()>=s.deadline||!s.stillOnNetwork()){
                    handler.post(()->{if(session==s)finish(s,"Netzwerk geändert oder Zeitlimit erreicht.");});break;
                }
                InetAddress a=s.targets.get(i);
                long response=responds(s.net,a,443);
                if(response<0&&!s.cancelled&&!Thread.currentThread().isInterrupted()&&s.stillOnNetwork())response=responds(s.net,a,80);
                final long elapsed=response;
                int checked=s.checked.incrementAndGet();
                final boolean found=elapsed>=0;
                if(found||checked%16==0||checked==s.targets.size())handler.post(()->{
                    if(!s.active())return;
                    if(found){Device d=s.add(a,"TCP-Antwort");if(d!=null)d.latency=elapsed;}
                    s.emit(s.status(),false);
                });
            }
        }finally{handler.post(()->{if(s.active()){s.workerDone++;s.maybeFinish();}});}
    }
    // A successful connection OR a peer refusal can establish reachability; no application payload is sent.
    private static long responds(Network n,InetAddress ip,int port){
        long start=android.os.SystemClock.elapsedRealtime();
        try(Socket socket=n.getSocketFactory().createSocket()){
            socket.connect(new InetSocketAddress(ip,port),450);return android.os.SystemClock.elapsedRealtime()-start;
        }catch(IOException e){
            for(Throwable t=e;t!=null;t=t.getCause()){
                if(t instanceof ErrnoException&&((ErrnoException)t).errno==OsConstants.ECONNREFUSED)return android.os.SystemClock.elapsedRealtime()-start;
                String m=t.getMessage();if(t instanceof ConnectException&&m!=null&&(m.contains("ECONNREFUSED")||m.contains("Connection refused")))return android.os.SystemClock.elapsedRealtime()-start;
            }
        }catch(RuntimeException ignored){}
        return -1;
    }
    private void browseNext(Session s){
        if(!s.active())return;
        if(!s.stillOnNetwork()){finish(s,"Netzwerk geändert.");return;}
        if(s.typeIndex>=TYPES.length){s.browseDone=true;s.maybeFinish();return;}
        String type=TYPES[s.typeIndex++];s.stopping=false;
        NsdManager.DiscoveryListener l=new NsdManager.DiscoveryListener(){
            @Override public void onDiscoveryStarted(String t){handler.post(()->{if(s.active()&&s.browse==this)handler.postDelayed(()->stopBrowse(s,this),3000);});}
            @Override public void onServiceFound(NsdServiceInfo i){handler.post(()->{
                if(!s.active()||s.browse!=this||s.seenServices.size()>=80)return;
                String key=NetMath.displayText(i.getServiceName(),128)+"|"+NetMath.displayText(i.getServiceType(),64);
                if(s.seenServices.add(key)){s.resolveQueue.add(i);resolveNext(s);}
            });}
            @Override public void onServiceLost(NsdServiceInfo i){}
            @Override public void onDiscoveryStopped(String t){handler.post(()->browseEnded(s,this,false));}
            @Override public void onStartDiscoveryFailed(String t,int e){handler.post(()->browseEnded(s,this,true));}
            @Override public void onStopDiscoveryFailed(String t,int e){handler.post(()->{if(s.browse==this&&s.active()){s.failures++;s.browseDone=true;s.maybeFinish();}});}
        };
        s.browse=l;
        try{
            if(Build.VERSION.SDK_INT>=33)nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,s.net,handler::post,l);
            else nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,l);
            handler.postDelayed(()->stopBrowse(s,l),5500);
        }catch(RuntimeException e){browseEnded(s,l,true);}
    }
    private void stopBrowse(Session s,NsdManager.DiscoveryListener l){
        if(s.browse!=l||s.stopping||nsd==null)return;
        s.stopping=true;
        try{nsd.stopServiceDiscovery(l);}catch(RuntimeException e){if(s.active()){s.failures++;s.browseDone=true;s.maybeFinish();}}
    }
    private void browseEnded(Session s,NsdManager.DiscoveryListener l,boolean failed){
        if(s.browse!=l)return;s.browse=null;s.stopping=false;
        if(!s.active())return;
        if(failed)s.failures++;
        s.emit(s.status(),false);handler.postDelayed(()->browseNext(s),120);
    }
    @SuppressWarnings("deprecation")
    private void resolveNext(Session s){
        if(!s.active()||s.resolving!=null||s.resolveQueue.isEmpty()){s.maybeFinish();return;}
        NsdServiceInfo item=s.resolveQueue.remove();
        NsdManager.ResolveListener rl=new NsdManager.ResolveListener(){
            @Override public void onResolveFailed(NsdServiceInfo i,int error){handler.post(()->resolved(s,this,null));}
            @Override public void onServiceResolved(NsdServiceInfo info){handler.post(()->resolved(s,this,info));}
        };
        s.resolving=rl;
        try{
            if(Build.VERSION.SDK_INT>=33)nsd.resolveService(item,handler::post,rl);else nsd.resolveService(item,rl);
        }catch(RuntimeException e){resolved(s,rl,null);}
    }
    @SuppressWarnings("deprecation")
    private void resolved(Session s,NsdManager.ResolveListener l,NsdServiceInfo info){
        if(s.resolving!=l)return;s.resolving=null;if(!s.active())return;
        if(info==null)s.failures++;
        else if(s.stillOnNetwork()){
            List<InetAddress> ips=new ArrayList<>();
            if(Build.VERSION.SDK_INT>=34)ips.addAll(info.getHostAddresses());else if(info.getHost()!=null)ips.add(info.getHost());
            String name=NetMath.displayText(info.getServiceName(),128),type=NetMath.displayText(info.getServiceType(),64);
            String hostname=Build.VERSION.SDK_INT>=36?NetMath.displayText(info.getHostname(),128):"";
            String category=DeviceMetadata.category(type);
            String model=DeviceMetadata.model(info.getAttributes()),vendor=DeviceMetadata.vendor(info.getAttributes());
            for(InetAddress a:ips)if(s.onLink(a)){
                Device d=s.add(a,"mDNS/DNS-SD");if(d!=null&&d.services.size()<12){d.services.add((name.isEmpty()?"Dienst":name)+" · "+type+(info.getPort()>0?" · Port "+info.getPort():""));
                    if(!name.isEmpty()&&d.names.size()<4)d.names.add(name+" (mDNS)");
                    if(!hostname.isEmpty()&&d.names.size()<4)d.names.add(hostname+".local");
                    if(!category.isEmpty()&&d.categories.size()<4)d.categories.add(category);
                    if(!model.isEmpty()&&d.models.size()<4)d.models.add(model+" (gemeldet)");
                    if(!vendor.isEmpty()&&d.vendors.size()<4)d.vendors.add(vendor+" (gemeldet)");
                }
            }
            s.emit(s.status(),false);
        }
        handler.post(()->resolveNext(s));
    }
    private void finish(Session s,String status){if(session!=s)return;s.emit(status,true);cleanup(s);}
    private void cleanup(Session s){
        s.cancelled=true;session=null;handler.removeCallbacksAndMessages(null);s.pool.shutdownNow();
        if(s.browse!=null&&nsd!=null){try{nsd.stopServiceDiscovery(s.browse);}catch(RuntimeException ignored){}}
        if(Build.VERSION.SDK_INT>=34&&s.resolving!=null&&nsd!=null){try{nsd.stopServiceResolution(s.resolving);}catch(RuntimeException ignored){}}
        s.resolveQueue.clear();
        if(s.lock!=null&&s.lock.isHeld())try{s.lock.release();}catch(RuntimeException ignored){}
    }
    void cancel(){if(session!=null)cleanup(session);}
}
