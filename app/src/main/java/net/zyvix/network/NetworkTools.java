// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;

import android.net.Network;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.*;
import javax.net.ssl.*;

final class NetworkTools {
    interface Progress { void update(String text); }
    static final class Result {
        final String title, summary;
        boolean partial=false;
        final LinkedHashMap<String,String> rows = new LinkedHashMap<>();
        Result(String title,String summary) {this.title=title;this.summary=summary;}
        Result row(String key,String value){rows.put(key,value);return this;}
    }
    private static void interrupted() throws InterruptedIOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Abgebrochen");
    }
    private static long now(){return System.nanoTime()/1_000_000L;}
    private static String fmt(double v,String unit){return Double.isNaN(v)?"Nicht verfügbar":String.format(Locale.GERMAN,"%.1f %s",v,unit);}
    private static InetAddress[] resolve(Network n,String host) throws IOException {
        return n==null?InetAddress.getAllByName(host):n.getAllByName(host);
    }
    private static InetAddress publicAddress(Network n,String host) throws IOException {
        InetAddress[] all=resolve(n,host);
        for(InetAddress a:all)if(NetMath.routable(a.getAddress())&&!a.isAnyLocalAddress()&&!a.isLoopbackAddress()&&!a.isSiteLocalAddress()&&!a.isLinkLocalAddress()&&!a.isMulticastAddress())return a;
        throw new IOException("Keine öffentliche Zieladresse gefunden.");
    }
    private static Socket socket(Network n,InetAddress address,int port) throws IOException {
        Socket s=n==null?new Socket():n.getSocketFactory().createSocket();
        try {s.connect(new InetSocketAddress(address,port),4500);s.setSoTimeout(6000);return s;}
        catch(IOException e){try{s.close();}catch(IOException ignored){}throw e;}
    }
    static Result dns(Network n,String input,Progress p) throws IOException {
        String host=NetMath.host(input);interrupted();p.update("DNS-Auflösung läuft …");
        InetAddress[] all=resolve(n,host);
        Result r=new Result("DNS-Auflösung","Die angezeigten Adressen stammen vom konfigurierten DNS-Resolver. Das ist keine Reputationsprüfung.").row("Domain",host);
        Set<String> seen=new LinkedHashSet<>();
        for(InetAddress a:all)seen.add(a.getHostAddress());
        if(seen.isEmpty())r.row("Antwort","Keine Adresse");
        int ix=0;for(String a:seen){r.row("Adresse "+(++ix),a);if(ix>=20)break;}
        return r;
    }
    static Result latency(Network n,String input,Progress p) throws IOException {
        String host=NetMath.host(input);InetAddress a=publicAddress(n,host);
        List<Double> values=new ArrayList<>();int failed=0;
        for(int i=1;i<=5;i++){
            interrupted();p.update("TCP-Verbindung "+i+" / 5");
            long start=now();
            try(Socket s=socket(n,a,443)){values.add((double)(now()-start));}
            catch(IOException e){failed++;}
            if(i<5)try{Thread.sleep(150);}catch(InterruptedException e){Thread.currentThread().interrupt();interrupted();}
        }
        Result r=new Result("Verbindungszeit","TCP-Verbindungen zu Port 443; kein ICMP-Ping und keine Paketverlustmessung.").row("Ziel",host).row("Erfolgreich",values.size()+" / 5").row("Fehlgeschlagen",String.valueOf(failed));
        if(!values.isEmpty())r.row("Median",fmt(NetMath.median(values),"ms")).row("Min. / Max.",fmt(Collections.min(values),"ms")+" / "+fmt(Collections.max(values),"ms")).row("Schwankung",fmt(NetMath.jitter(values),"ms"));
        return r;
    }
    static Result https(Network n,String raw,boolean headers,Progress p) throws Exception {
        String host=NetMath.host(raw);interrupted();p.update("TLS-Zertifikat prüfen …");
        InetAddress target=publicAddress(n,host);
        try(Socket base=socket(n,target,443);
            SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(base,host,443,true)){
            SSLParameters params=tls.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            List<String> modern=new ArrayList<>();for(String protocol:tls.getSupportedProtocols())if("TLSv1.2".equals(protocol)||"TLSv1.3".equals(protocol))modern.add(protocol);
            if(modern.isEmpty())throw new SSLException("Kein TLS 1.2 oder TLS 1.3 verfügbar");
            params.setProtocols(modern.toArray(new String[0]));
            params.setServerNames(Collections.singletonList(new SNIHostName(host)));
            tls.setSSLParameters(params);tls.setSoTimeout(6500);
            tls.startHandshake();
            SSLSession session=tls.getSession();
            X509Certificate leaf=(X509Certificate)session.getPeerCertificates()[0];
            leaf.checkValidity();
            Result r=new Result(headers?"Website-Header":"TLS-Verbindung","Zertifikatskette und Hostname wurden mit dem Systemvertrauen geprüft. Der Befund beweist nicht, dass die Website vertrauenswürdig ist.")
                .row("Domain",host).row("TLS",session.getProtocol()).row("Cipher",session.getCipherSuite())
                .row("Zertifikat","Gültig für diese Verbindung")
                .row("Gültig bis",java.text.DateFormat.getDateInstance().format(leaf.getNotAfter()))
                .row("Aussteller",NetMath.displayText(leaf.getIssuerX500Principal().getName(),512));
            if(!headers)return r;
            interrupted();p.update("Antwort-Header lesen …");
            OutputStream out=tls.getOutputStream();
            out.write(("HEAD / HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: ZYVIX/1.2.1\r\nAccept: */*\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();
            InputStream in=tls.getInputStream();long deadline=now()+12000;
            String status=line(in,deadline);if(!status.startsWith("HTTP/"))throw new IOException("Unerwartete HTTP-Antwort");
            Map<String,String> h=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);int total=status.length();
            for(int i=0;i<100;i++){String l=line(in,deadline);if(l.isEmpty())break;total+=l.length();if(total>32768)throw new IOException("Header zu groß");int cut=l.indexOf(':');if(cut>0)h.put(l.substring(0,cut).trim(),l.substring(cut+1).trim());if(i==99)throw new IOException("Zu viele Header");}
            r.row("HTTP",NetMath.displayText(status,120));
            for(String key:Arrays.asList("Strict-Transport-Security","Content-Security-Policy","X-Content-Type-Options","Referrer-Policy","Permissions-Policy","X-Frame-Options"))r.row(key,h.containsKey(key)?"Vorhanden":"Nicht in HEAD-Antwort");
            return r.row("Hinweis","Keine Weiterleitungen verfolgt; Header vorhanden ≠ korrekt konfiguriert.");
        }
    }
    private static String line(InputStream in,long deadline)throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();while(b.size()<8192){interrupted();if(now()>deadline)throw new IOException("Zeitlimit");int ch=in.read();if(ch<0){if(b.size()==0)throw new EOFException("Antwort unvollständig");break;}if(ch=='\n')break;if(ch!='\r')b.write(ch);}if(b.size()>=8192)throw new IOException("Headerzeile zu lang");return new String(b.toByteArray(),StandardCharsets.ISO_8859_1);
    }
    private static HttpsURLConnection speedConnection(Network n,String host,String path)throws IOException {
        interrupted();
        for(InetAddress address:resolve(n,host))if(!NetMath.routable(address.getAddress())||address.isSiteLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isAnyLocalAddress()||address.isMulticastAddress())throw new IOException("Testserver muss öffentlich erreichbar sein.");
        URL url=new URL("https://"+host+"/"+path);
        HttpsURLConnection c=(HttpsURLConnection)(n==null?url.openConnection():n.openConnection(url));
        c.setConnectTimeout(6000);c.setReadTimeout(7000);c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("Cache-Control","no-store");c.setRequestProperty("User-Agent","ZYVIX/1.2.1");
        return c;
    }
    private static final class Sample {
        final long bytes,nanos;
        Sample(long b,long n){bytes=b;nanos=Math.max(1,n);}
        double rate(){return NetMath.mbpsNanos(bytes,nanos);}
    }
    private static Sample download(Network n,SpeedServer server,int count,Progress p,String label)throws IOException {
        HttpsURLConnection c=speedConnection(n,server.host,server.downloadPathFor(count)+"&r="+UUID.randomUUID());
        try {
            int code=c.getResponseCode();if(code==404)throw new IOException("Dieser Server hat keine kompatible Speedtest-API. Wähle Frankfurt oder London; normale Domains prüfst du mit TCP-Latenz.");if(code!=200)throw new IOException("Download HTTP "+code+" · anderen Testserver wählen.");
            String contentType=c.getContentType();if(contentType==null||!contentType.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"))throw new IOException("Testserver hat keine gültigen binären Testdaten geliefert.");
            String contentEncoding=c.getContentEncoding();if(contentEncoding!=null&&!"identity".equalsIgnoreCase(contentEncoding))throw new IOException("Komprimierte Testantwort wird nicht gewertet.");
            long read=0,start,last,end;boolean timed=false;
            try(InputStream in=c.getInputStream()){
                start=System.nanoTime();last=start;
                byte[] b=new byte[32768];
                while(read<count){
                    interrupted();
                    long elapsed=System.nanoTime()-start;
                    if(elapsed>=8_000_000_000L&&read>=8192){timed=true;break;}
                    if(elapsed>25_000_000_000L)throw new IOException("Download-Zeitlimit");
                    int got=in.read(b,0,(int)Math.min(b.length,count-read));if(got<0)break;read+=got;
                    long tick=System.nanoTime();if(tick-last>=500_000_000L){p.update(label+" · "+fmt(read/1e6,"MB")+" / "+fmt(count/1e6,"MB"));last=tick;}
                }
                end=System.nanoTime();
            }
            if(read!=count&&!timed)throw new IOException("Unvollständiger Download");
            return new Sample(read,end-start);
        }finally{c.disconnect();}
    }
    private static Sample upload(Network n,SpeedServer server,int count,Progress p,String label)throws IOException {
        HttpsURLConnection c=speedConnection(n,server.host,server.uploadPath);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(count);c.setRequestProperty("Content-Type","application/octet-stream");
        long start;
        try {
            // Generate reusable incompressible test payload before starting the timer.
            byte[] b=new byte[32768];new Random().nextBytes(b);
            try(OutputStream out=c.getOutputStream()){
                start=System.nanoTime();long last=start;int written=0;
                while(written<count){interrupted();if(System.nanoTime()-start>28_000_000_000L)throw new IOException("Upload-Zeitlimit");
                    int size=Math.min(b.length,count-written);out.write(b,0,size);written+=size;
                    long tick=System.nanoTime();if(tick-last>=500_000_000L){p.update(label+" · "+fmt(written/1e6,"MB")+" / "+fmt(count/1e6,"MB"));last=tick;}
                }
            }
            int code=c.getResponseCode();if(code<200||code>=300)throw new IOException("Upload HTTP "+code+" · anderen Testserver wählen.");
            // Server acknowledgment ensures data was actually delivered, not merely buffered locally.
            return new Sample(count,System.nanoTime()-start);
        }finally{c.disconnect();}
    }
    private static List<Double> speedLatency(Network n,String host,Progress p)throws IOException {
        InetAddress a=publicAddress(n,host);List<Double> samples=new ArrayList<>();
        for(int i=1;i<=5;i++){
            interrupted();p.update("TCP-Latenz "+i+"/5 …");
            long t=System.nanoTime();
            try(Socket s=n==null?new Socket():n.getSocketFactory().createSocket()){
                s.connect(new InetSocketAddress(a,443),1800);samples.add((System.nanoTime()-t)/1e6);
            }catch(IOException ignored){}
            if(i<5)try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();interrupted();}
        }return samples;
    }
    static Result speed(Network n,String input,Progress p)throws IOException {
        SpeedServer server=SpeedServer.from(input);
        Result r=new Result("Geschwindigkeit","HTTPS-Nutzdatendurchsatz: drei adaptive Messintervalle nach einer kurzen Vorprobe. Die TCP-Latenz ist keine ICMP-Ping-Messung. Server, Auslastung und WLAN beeinflussen das Ergebnis.");
        List<Double> latency=new ArrayList<>();
        try{latency=speedLatency(n,server.host,p);}catch(IOException e){interrupted();r.row("Latenz-Hinweis",NetMath.displayText(e.getMessage(),160));}
        r.row("TCP-Latenz",fmt(NetMath.median(latency),"ms")).row("Jitter (TCP)",fmt(NetMath.jitter(latency),"ms")).row("TCP-Antworten",latency.size()+" / 5");
        if(latency.size()<5)r.partial=true;
        long counted=0;boolean customDownloadValidated=server.builtIn();
        for(boolean down:new boolean[]{true,false}){
            String key=down?"Download":"Upload";
            if(!down&&!customDownloadValidated){r.row("Upload","Nicht gestartet").row("Upload-Hinweis","Kein gültiger Download-Test am eigenen Server; kein Upload gesendet.").row("Upload-Messungen","0 / 3");r.partial=true;continue;}
            List<Double> values=new ArrayList<>();Sample initial=null;String failure=null;
            p.update(key+" · Vorprobe …");
            try{
                initial=down?download(n,server,1048576,p,key+" Vorprobe"):upload(n,server,256000,p,key+" Vorprobe");
                if(down)customDownloadValidated=true;
                counted+=initial.bytes;double estimate=initial.rate();
                for(int i=1;i<=3;i++){
                    interrupted();String label=key+" "+i+"/3";p.update(label+" …");
                    Sample s=down?download(n,server,NetMath.adaptiveDownloadBytes(estimate),p,label):upload(n,server,NetMath.adaptiveUploadBytes(estimate),p,label);
                    counted+=s.bytes;values.add(s.rate());estimate=NetMath.median(values);
                    p.update(label+" · "+fmt(s.rate(),"Mbit/s"));
                }
            }catch(IOException e){interrupted();failure=NetMath.displayText(e.getMessage(),160);}
            boolean onlyWarmup=values.isEmpty()&&initial!=null;
            if(onlyWarmup)r.row(key,fmt(initial.rate(),"Mbit/s")+" (nur Vorprobe)");
            else r.row(key,fmt(NetMath.median(values),"Mbit/s"));
            r.row(key+"-Messungen",values.size()+" / 3");
            if(values.size()>0)r.row(key+"-Spanne",fmt(Collections.min(values),"Mbit/s")+" – "+fmt(Collections.max(values),"Mbit/s"));
            if(failure!=null)r.row(key+"-Hinweis",failure.isEmpty()?"Netzwerkfehler":failure);
            if(values.size()<3)r.partial=true;
        }
        return r.row("Testserver",server.host).row("Gewertete Testdaten",fmt(counted/1e6,"MB")).row("Methode","Median der abgeschlossenen Intervalle; TCP-Latenz separat. Vorprobe nicht im Median.");
    }
}
