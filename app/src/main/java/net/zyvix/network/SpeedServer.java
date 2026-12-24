// SPDX-License-Identifier: GPL-3.0-only
package net.zyvix.network;
final class SpeedServer {
    static final String DEFAULT="fra.speedtest.clouvider.net";
    static final String ALTERNATIVE="lon.speedtest.clouvider.net";
    final String host, downloadPath, uploadPath;
    final int downBytes,upBytes;
    private SpeedServer(String host,String down,String up,int size) {
        this.host=host;downloadPath=down;uploadPath=up;downBytes=size;upBytes=4_000_000;
    }
    boolean builtIn(){return DEFAULT.equals(host)||ALTERNATIVE.equals(host);}
    String downloadPathFor(int bytes) {
        if(bytes<=0||bytes>16*1048576)throw new IllegalArgumentException("Invalid test size");
        if(DEFAULT.equals(host)||ALTERNATIVE.equals(host)) {
            if(bytes%1048576!=0)throw new IllegalArgumentException("LibreSpeed requires MiB chunks");
            return "backend/garbage.php?ckSize="+(bytes/1048576);
        }
        return "__down?bytes="+bytes;
    }
    static SpeedServer from(String raw) {
        String host=NetMath.host(raw);
        if(DEFAULT.equals(host))return new SpeedServer(host,"backend/garbage.php?ckSize=12","backend/empty.php",12*1048576);
        if(ALTERNATIVE.equals(host))return new SpeedServer(host,"backend/garbage.php?ckSize=12","backend/empty.php",12*1048576);
        // Existing custom HTTPS backends use the documented ZYVIX / Cloudflare paths.
        return new SpeedServer(host,"__down?bytes=12000000","__up",12_000_000);
    }
}
