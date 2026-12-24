// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;

import java.nio.charset.StandardCharsets;
import java.util.*;

final class DeviceMetadata {
    private DeviceMetadata(){}
    static String category(String raw){
        String t=raw==null?"":raw.toLowerCase(Locale.ROOT);
        if(t.startsWith("_ipp.")||t.startsWith("_ipps.")||t.startsWith("_printer."))return "Druckdienst";
        if(t.startsWith("_googlecast.")||t.startsWith("_airplay.")||t.startsWith("_raop."))return "Mediengerät / Streaming";
        if(t.startsWith("_smb."))return "Dateidienst";
        if(t.startsWith("_workstation."))return "Arbeitsstation (Ankündigung)";
        if(t.startsWith("_http.")||t.startsWith("_https."))return "Webdienst";
        return "";
    }
    private static String value(Map<String,byte[]> txt,String... keys){
        if(txt==null)return "";
        for(String key:keys){
            for(Map.Entry<String,byte[]> e:txt.entrySet()){
                if(!key.equalsIgnoreCase(e.getKey()))continue;
                byte[] b=e.getValue();if(b==null||b.length==0)continue;
                String v=NetMath.displayText(new String(b,0,Math.min(b.length,256),StandardCharsets.UTF_8),96).trim();
                if(!v.isEmpty())return v;
            }
        }
        return "";
    }
    static String model(Map<String,byte[]> txt){return value(txt,"model","md","ty","product");}
    static String vendor(Map<String,byte[]> txt){return value(txt,"manufacturer","mfg","vendor");}
}
