// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;
import java.net.InetAddress;
import java.util.Arrays;
public final class NetMathTest {
    private static int count=0;
    private static void check(boolean ok){count++;if(!ok)throw new AssertionError("Test "+count);}
    private static boolean reject(String host){try{NetMath.host(host);return false;}catch(IllegalArgumentException e){return true;}}
    public static void main(String[] args)throws Exception{
        check(NetMath.host("  ZYVIX.NET. ").equals("zyvix.net"));
        check(NetMath.host("bücher.de").equals("xn--bcher-kva.de"));
        for(String s:Arrays.asList("https://zyvix.net","zyvix.net:443","a@zyvix.net","x.local","127.0.0.1","hello","a..com","-x.com","a.com/path","router.home.arpa","a.com\r\nHost: evil.test","a.com:80",new String(new char[255]).replace('\0','a'),""))check(reject(s));
        check(NetMath.channel(2412)==1);check(NetMath.channel(2484)==14);check(NetMath.channel(5180)==36);check(NetMath.channel(5955)==1);check(NetMath.channel(5935)==2);
        check(NetMath.signalPercent(-127)==-1);check(NetMath.signalPercent(-55)==88);check(NetMath.signalPercent(-90)==0);check(NetMath.signalPercent(-40)==100);
        check(NetMath.median(Arrays.asList(10.,20.,30.,40.))==25);check(NetMath.jitter(Arrays.asList(10.,20.,30.))==10);
        check(NetMath.mbps(1000000,1000)==8);check(Double.isNaN(NetMath.mbps(0,100)));
        for(String s:Arrays.asList("127.0.0.1","10.1.1.1","192.168.1.1","169.254.1.1","100.64.1.1","2001:db8::1","fc00::1","::1","203.0.113.1","192.88.99.1","2002:c0a8:101::1","3fff::1","2001:100::1"))check(!NetMath.routable(InetAddress.getByName(s).getAddress()));
        check(NetMath.routable(InetAddress.getByName("1.1.1.1").getAddress()));
        check(NetMath.routable(InetAddress.getByName("2606:4700:4700::1111").getAddress()));
        check(NetMath.displayText("Abc\u202eDEF\nXYZ",100).equals("AbcDEFXYZ"));
        check(NetMath.displayText("abcdef",3).equals("abc"));
        check(NetMath.displayText(null,10).isEmpty());
        byte[] home=InetAddress.getByName("192.168.10.8").getAddress();
        check(NetMath.localTargets(home,24).size()==253);
        check(NetMath.localTargets(home,16).size()==253);
        check(NetMath.localTargets(home,28).size()==13);
        check(NetMath.localTargets(home,32).isEmpty());
        check(NetMath.localTargets(InetAddress.getByName("8.8.8.8").getAddress(),24).isEmpty());
        for(byte[] target:NetMath.localTargets(home,16)) {check(NetMath.sameSubnet(home,target,24));check(!Arrays.equals(home,target));}
        check(NetMath.sameSubnet(home,InetAddress.getByName("192.168.11.5").getAddress(),23));
        check(!NetMath.sameSubnet(home,InetAddress.getByName("192.168.11.5").getAddress(),24));
        check(SpeedServer.from(SpeedServer.DEFAULT).downloadPath.equals("backend/garbage.php?ckSize=12"));
        check(SpeedServer.from(SpeedServer.DEFAULT).downBytes==12*1048576);
        check(SpeedServer.from(SpeedServer.ALTERNATIVE).uploadPath.equals("backend/empty.php"));
        check(SpeedServer.from("speed.cloudflare.com").uploadPath.equals("__up"));
        check(DeviceMetadata.category("_ipp._tcp.").equals("Druckdienst"));
        check(DeviceMetadata.category("_AIRPLAY._tcp.").equals("Mediengerät / Streaming"));
        check(DeviceMetadata.category("_smb._tcp.").equals("Dateidienst"));
        check(DeviceMetadata.category("_unknown._tcp.").isEmpty());
        java.util.Map<String,byte[]> txt=new java.util.HashMap<>();
        txt.put("MD","Test\u202eModel\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        txt.put("manufacturer","Example maker".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        check(DeviceMetadata.model(txt).equals("TestModel"));
        check(DeviceMetadata.vendor(txt).equals("Example maker"));
        txt.put("model",new byte[5000]);check(DeviceMetadata.model(txt).equals("TestModel"));
        check(DeviceMetadata.model(null).isEmpty());
        txt.put("model",new String(new char[5000]).replace('\0','x').getBytes(java.nio.charset.StandardCharsets.UTF_8));
        check(DeviceMetadata.model(txt).length()==96);
        check(NetMath.mbpsNanos(1000000,1000000000L)==8);
        check(NetMath.mbpsNanos(125000,1000000L)==1000);
        check(Double.isNaN(NetMath.mbpsNanos(0,1000)));
        check(NetMath.adaptiveDownloadBytes(0.1)==1048576);
        check(NetMath.adaptiveDownloadBytes(10000)==16*1048576);
        check(NetMath.adaptiveDownloadBytes(20)%1048576==0);
        check(NetMath.adaptiveUploadBytes(0.1)==128000);
        check(NetMath.adaptiveUploadBytes(1000)==4000000);
        check(SpeedServer.from(SpeedServer.DEFAULT).downloadPathFor(16*1048576).equals("backend/garbage.php?ckSize=16"));
        check(SpeedServer.from("speed.cloudflare.com").downloadPathFor(1048576).equals("__down?bytes=1048576"));
        System.out.println("OK: "+count+" NetMath assertions.");
    }
}
