// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;

import java.net.IDN;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class NetMath {
    private NetMath() {}
    static String host(String raw) {
        String s = raw == null ? "" : raw.trim();
        if(s.length()>254)throw new IllegalArgumentException("Domain ist zu lang.");
        if (s.endsWith(".")) s=s.substring(0,s.length()-1);
        if (s.isEmpty() || s.indexOf('/')>=0 || s.indexOf(':')>=0 || s.indexOf('@')>=0
                || s.indexOf('?')>=0 || s.indexOf('#')>=0 || s.indexOf('\\')>=0)
            throw new IllegalArgumentException("Nur Domain eingeben, keine URL, keinen Port und keine Zugangsdaten.");
        String h=IDN.toASCII(s,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        if(h.length()>253 || !h.contains(".") || h.matches("[0-9.]+"))
            throw new IllegalArgumentException("Bitte einen vollständigen Domainnamen eingeben.");
        for(String label:h.split("\\.",-1)) {
            if(label.isEmpty() || label.length()>63 || !label.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?"))
                throw new IllegalArgumentException("Ungültiger Domainname.");
        }
        // Externe Diagnosen sind bewusst auf öffentliche Domainnamen beschränkt.
        if(h.endsWith(".local") || h.endsWith(".localhost") || h.endsWith(".internal")
                || h.endsWith(".home.arpa") || h.endsWith(".home") || h.endsWith(".test") || h.endsWith(".invalid")
                || h.endsWith(".example") || h.endsWith(".onion") || h.endsWith(".lan"))
            throw new IllegalArgumentException("Lokale Netze nur über die Ansicht Geräte prüfen.");
        return h;
    }
    static String displayText(String input,int limit) {
        if(input==null||limit<=0)return "";
        StringBuilder out=new StringBuilder();
        for(int i=0;i<input.length()&&out.length()<limit;){
            int cp=input.codePointAt(i);i+=Character.charCount(cp);
            int kind=Character.getType(cp);
            if(kind==Character.CONTROL||kind==Character.FORMAT||kind==Character.SURROGATE
                ||kind==Character.LINE_SEPARATOR||kind==Character.PARAGRAPH_SEPARATOR)continue;
            if(out.length()+Character.charCount(cp)>limit)break;
            out.appendCodePoint(cp);
        }
        return out.toString();
    }
    static int signalPercent(int rssi) {
        if(rssi<=-127 || rssi>=0) return -1;
        return Math.max(0, Math.min(100, Math.round((rssi+90)*100f/40f)));
    }
    static int channel(int f) {
        if(f==2484)return 14;
        if(f>=2412 && f<=2472 && (f-2407)%5==0)return (f-2407)/5;
        if(f>=5000 && f<=5895 && (f-5000)%5==0)return (f-5000)/5;
        if(f==5935)return 2;
        if(f>=5955 && f<=7115 && (f-5950)%5==0)return (f-5950)/5;
        return -1;
    }
    static String band(int f) {
        if(f>=2400&&f<=2500)return "2,4 GHz";
        if(f>=4900&&f<5925)return "5 GHz";
        if(f>=5925&&f<=7125)return "6 GHz";
        return "—";
    }
    static double median(List<Double> samples) {
        if(samples.isEmpty())return Double.NaN;
        List<Double> v=new ArrayList<>(samples);Collections.sort(v);
        int n=v.size(); return n%2==1?v.get(n/2):(v.get(n/2-1)+v.get(n/2))/2;
    }
    static double jitter(List<Double> samples) {
        if(samples.size()<2)return Double.NaN;
        double total=0;for(int i=1;i<samples.size();i++)total+=Math.abs(samples.get(i)-samples.get(i-1));
        return total/(samples.size()-1);
    }
    static double mbps(long bytes,long elapsedMillis) {
        if(bytes<=0||elapsedMillis<=0)return Double.NaN;
        return bytes*8.0/(elapsedMillis*1000.0);
    }
    static double mbpsNanos(long bytes,long nanos) {
        if(bytes<=0||nanos<=0)return Double.NaN;
        return bytes*8000.0/nanos;
    }
    static int adaptiveDownloadBytes(double mbps) {
        if(!Double.isFinite(mbps)||mbps<=0)return 1048576;
        // About 2 seconds of payload; LibreSpeed uses whole MiB chunks.
        int chunks=(int)Math.ceil(Math.min(16.0,mbps*250000.0/1048576.0));
        return Math.max(1,chunks)*1048576;
    }
    static int adaptiveUploadBytes(double mbps) {
        if(!Double.isFinite(mbps)||mbps<=0)return 128000;
        return (int)Math.max(128000,Math.min(4000000,mbps*250000.0));
    }
    static boolean privateV4(byte[] a) {
        if(a.length!=4)return false;
        int x=a[0]&255,y=a[1]&255;
        return x==10||x==172&&y>=16&&y<=31||x==192&&y==168||x==169&&y==254;
    }
    static boolean sameSubnet(byte[] a,byte[] b,int prefix) {
        if(a.length!=b.length||prefix<0||prefix>a.length*8)return false;
        for(int i=0;i<a.length&&prefix>0;i++,prefix-=8) {
            int mask=0xff << (8-Math.min(8,prefix)) & 0xff;
            if(((a[i]^b[i])&mask)!=0)return false;
        }
        return true;
    }
    static List<byte[]> localTargets(byte[] own,int prefix) {
        List<byte[]> out=new ArrayList<>();
        if(!privateV4(own)||prefix<8||prefix>30)return out;
        int p=Math.max(24,prefix), count=1<<(32-p);
        long ip=0;
        for(byte b:own)ip=(ip<<8)|(b&255);
        long network=ip & ~(count-1L);
        for(long n=network+1;n<network+count-1;n++) {
            if(n==ip)continue;
            byte[] a={(byte)(n>>>24),(byte)(n>>>16),(byte)(n>>>8),(byte)n};
            if(privateV4(a)&&sameSubnet(own,a,prefix))out.add(a);
        }
        return out;
    }
    static boolean routable(byte[] a) {
        if(a.length==4) {
            int x=a[0]&255,y=a[1]&255,z=a[2]&255;
            return !(x==0||x==10||x==127||x>=224||x==169&&y==254||x==172&&y>=16&&y<=31
                ||x==192&&y==168||x==192&&y==0&&(z==0||z==2)||x==192&&y==88&&z==99||x==100&&y>=64&&y<=127
                ||x==198&&(y==18||y==19||y==51&&z==100)||x==203&&y==0&&z==113);
        }
        if(a.length==16) {
            // Only global-unicast IPv6; exclude documentation and special transition blocks.
            int x=a[0]&255,y=a[1]&255,z=a[2]&255,w=a[3]&255;
            return (x&0xe0)==0x20 && !(x==0x20&&y==1&&((z==0x0d&&w==0xb8)||z<=1))
                && !(x==0x20&&y==2) && !(x==0x3f&&y==0xff);
        }
        return false;
    }
}
