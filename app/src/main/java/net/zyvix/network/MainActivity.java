// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 ZYVIX contributors
package net.zyvix.network;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Network;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff05050a,CARD=0xff10111a,EDGE=0xff262837,FG=0xfff5f4fc,MUTED=0xffa8aabd,CYAN=0xff69e8ff,VIOLET=0xffb49aff,GREEN=0xff78e5b3;
    private static final int MATCH=-1,WRAP=-2;
    private LinearLayout root,body,nav,results,deviceResults;
    private ScrollView scroll;
    private TextView workStatus;
    private EditText domain;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(1));
    private Future<?> job;
    private int generation=0,tab=0;
    private String selectedTool="dns",lastDomain="zyvix.net",lastSpeedHost=SpeedServer.DEFAULT;
    private LanDiscovery discovery;
    private List<String> lastDevices=Collections.emptyList();
    private NetworkSnapshot snapshot;
    private long started;
    private PlatformBack back;
    private final Handler ui=new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        getWindow().setBackgroundDrawableResource(android.R.color.black);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        discovery=new LanDiscovery(this);
        if(Build.VERSION.SDK_INT>=33)back=new PlatformBack(this);
        if(b!=null){tab=b.getInt("tab",0);selectedTool=b.getString("tool","dns");}
        render();
    }
    @Override protected void onResume(){super.onResume();if(root!=null&&tab==0)refresh();}
    @Override protected void onSaveInstanceState(Bundle b){saveDomain();b.putInt("tab",tab);b.putString("tool",selectedTool);super.onSaveInstanceState(b);}
    @Override protected void onStop(){super.onStop();cancelWork();if(discovery!=null)discovery.cancel();if(tab==1&&results!=null)showMessage("Analyse-Ergebnis","Bereit für eine neue Prüfung.");if(tab==2&&deviceResults!=null)deviceState(Collections.emptyList(),"Suche beendet.");}
    @Override protected void onDestroy(){cancelWork();worker.shutdownNow();ui.removeCallbacksAndMessages(null);if(back!=null)back.setEnabled(false);super.onDestroy();}
    private int d(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("kern");
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));t.setIncludeFontPadding(false);t.setLineSpacing(d(3),1f);return t;
    }
    private GradientDrawable box(int fill,int outline,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(d(radius));if(outline!=0)g.setStroke(d(1),outline);return g;
    }
    private GradientDrawable gradient(float radius,int a,int b){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});g.setCornerRadius(d(radius));return g;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void pad(View v,int n){v.setPadding(d(n),d(n),d(n),d(n));}
    private void space(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,d(n)));}
    private void add(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(MATCH,WRAP));}
    private LinearLayout panel(){LinearLayout l=vertical();l.setBackground(box(CARD,EDGE,20));pad(l,16);return l;}
    private void section(String title,String subtitle){add(body,text(title,23,FG,true));if(subtitle!=null){space(body,7);add(body,text(subtitle,13,MUTED,false));}space(body,18);}
    private TextView action(String label, boolean primary,Runnable r){
        TextView t=text(label,14,primary?BG:FG,true);t.setGravity(Gravity.CENTER);t.setMinHeight(d(49));t.setPadding(d(14),d(12),d(14),d(12));
        t.setBackground(primary?gradient(14,VIOLET,CYAN):box(0xff141622,0xff3d4359,14));
        t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->r.run());return t;
    }
    private void pair(LinearLayout l,View a,View b){LinearLayout row=horizontal();row.setBaselineAligned(false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,WRAP,1);p.setMarginEnd(d(10));row.addView(a,p);row.addView(b,new LinearLayout.LayoutParams(0,WRAP,1));add(l,row);}
    private void info(LinearLayout l,String key,String value){space(l,12);add(l,text(key,11,MUTED,true));space(l,5);TextView t=text(value,14,FG,false);t.setTextIsSelectable(true);add(l,t);}
    private void saveDomain(){if(domain!=null){if("speed".equals(selectedTool))lastSpeedHost=domain.getText().toString();else lastDomain=domain.getText().toString();}}
    private void cancelWork(){generation++;if(job!=null){job.cancel(true);job=null;worker.purge();}}
    private void go(int n){saveDomain();cancelWork();discovery.cancel();tab=n;render();}
    private void openTool(String k){selectedTool=k;go(1);}
    private void render(){
        domain=null;results=null;workStatus=null;deviceResults=null;
        root=vertical();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());android.graphics.Insets ime=i.getInsets(WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));}
            else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(root);root.requestApplyInsets();
        LinearLayout header=horizontal();header.setPadding(d(20),d(14),d(20),d(14));
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.zyvix_logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setBackground(box(0xff000000,EDGE,12));logo.setClipToOutline(true);header.addView(logo,new LinearLayout.LayoutParams(d(45),d(45)));
        LinearLayout brand=vertical();brand.setPadding(d(12),0,0,0);TextView name=text("ZYVIX",23,FG,true);name.setLetterSpacing(.15f);add(brand,name);
        header.addView(brand,new LinearLayout.LayoutParams(0,WRAP,1));
        TextView about=action("ⓘ",false,()->go(3));header.addView(about,new LinearLayout.LayoutParams(d(48),d(48)));add(root,header);
        View divider=new View(this);divider.setBackgroundColor(EDGE);root.addView(divider,new LinearLayout.LayoutParams(MATCH,d(1)));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        body=vertical();body.setPadding(d(20),d(24),d(20),d(24));scroll.addView(body,new ScrollView.LayoutParams(MATCH,WRAP));root.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        nav=horizontal();nav.setPadding(d(8),d(8),d(8),d(8));nav.setBackground(box(0xff0d0e16,EDGE,18));
        String[] names={"Übersicht","Tools","Geräte","Mehr"};String[] glyph={"home","tools","devices","more"};
        for(int i=0;i<4;i++){final int ix=i;LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER);cell.setMinimumHeight(d(62));if(tab==i)cell.setBackground(box(0xff202036,0xff454064,13));Icon icon=new Icon(glyph[i],tab==i?CYAN:MUTED);cell.addView(icon,new LinearLayout.LayoutParams(d(24),d(24)));space(cell,5);add(cell,center(text(names[i],10,tab==i?FG:MUTED,tab==i)));cell.setContentDescription(names[i]);cell.setClickable(true);cell.setFocusable(true);cell.setOnClickListener(v->go(ix));nav.addView(cell,new LinearLayout.LayoutParams(0,WRAP,1));}
        LinearLayout.LayoutParams navP=new LinearLayout.LayoutParams(MATCH,WRAP);navP.setMargins(d(12),0,d(12),d(10));root.addView(nav,navP);
        if(back!=null)back.setEnabled(tab!=0);
        if(tab==0)home();else if(tab==1)tools();else if(tab==2)devices();else more();
    }
    private TextView center(TextView t){t.setGravity(Gravity.CENTER);return t;}
    private void refresh(){snapshot=NetworkSnapshot.read(this);if(tab==0&&body!=null){body.removeAllViews();home();}}
    private void home(){
        if(snapshot==null)snapshot=NetworkSnapshot.read(this);
        NetworkSnapshot s=snapshot;
        section("Dein Netzwerk","Verbindung, Signal und Sicherheit auf einen Blick.");
        LinearLayout hero=panel();hero.setBackground(gradient(20,0xff18182c,0xff0a1a22));
        TextView link=text(s.connected?(s.validated?"●  INTERNET VERFÜGBAR":s.captive?"●  ANMELDUNG ERFORDERLICH":"●  VERBUNDEN · NICHT BESTÄTIGT"):"●  OFFLINE",11,s.validated?GREEN:CYAN,true);link.setLetterSpacing(.07f);add(hero,link);space(hero,12);
        LinearLayout ringRow=horizontal();Gauge gauge=new Gauge(s.signal);ringRow.addView(gauge,new LinearLayout.LayoutParams(d(128),d(128)));
        LinearLayout h=vertical();h.setPadding(d(13),0,0,0);add(h,text(s.transport,25,FG,true));space(h,7);add(h,text(s.wifi?s.ssid:s.connected?"Aktive Verbindung":"Keine aktive Verbindung",13,MUTED,false));space(h,6);add(h,text(s.wifi&&s.rssi>-127?s.rssi+" dBm · Signal geschätzt":s.validated?"Android-Internetprüfung":"Status laut Android",12,CYAN,false));ringRow.addView(h,new LinearLayout.LayoutParams(0,WRAP,1));add(hero,ringRow);space(hero,12);add(hero,action("↻  Aktualisieren",false,this::refresh));add(body,hero);space(body,14);
        pair(body,metric("FREQUENZ",s.wifi&&s.frequency>0?NetMath.band(s.frequency):"—",s.frequency>0?"Kanal "+(NetMath.channel(s.frequency)>0?NetMath.channel(s.frequency):"—"):"Kein WLAN-Wert"),metric("LINK-TEMPO",s.speedText(),"Ausgehandelter Link"));space(body,20);
        add(body,text("Schnelltests",19,FG,true));space(body,12);
        pair(body,quick("speed","Speedtest","Down- / Upload"),quick("latency","Latenz","TCP-Verbindungszeit"));space(body,10);
        pair(body,quick("dns","DNS","Domain auflösen"),quick("tls","TLS","Zertifikat prüfen"));space(body,20);
        LinearLayout detail=panel();add(detail,text("Verbindungsdetails",18,FG,true));info(detail,"Lokale IP",NetworkSnapshot.list(s.addresses));info(detail,"Gateway",NetworkSnapshot.list(s.gateways));info(detail,"DNS-Server",NetworkSnapshot.list(s.dns));info(detail,"Privater DNS",s.privateDns);info(detail,"WLAN-Verschlüsselung",s.security);info(detail,"VPN",s.vpn?"Aktiv":"Nicht als aktiv gemeldet");info(detail,"Getaktete Verbindung",s.metered?"Ja":"Nein / nicht gemeldet");if(s.wifi&&"Nicht verfügbar".equals(s.ssid)){space(detail,12);add(detail,action("WLAN-Name freigeben",false,this::wifiPermission));}add(body,detail);
        space(body,12);add(body,text("Der Verbindungsstatus ist kein Nachweis für ein sicheres Netzwerk. Werte können durch Android eingeschränkt sein.",12,MUTED,false));
    }
    private LinearLayout metric(String title,String val,String detail){LinearLayout a=panel();add(a,text(title,10,CYAN,true));space(a,10);add(a,text(val,20,FG,true));space(a,6);add(a,text(detail,10,MUTED,false));return a;}
    private LinearLayout quick(String tool,String title,String desc){LinearLayout q=panel();Icon ic=new Icon(tool,CYAN);q.addView(ic,new LinearLayout.LayoutParams(d(28),d(28)));space(q,10);add(q,text(title,15,FG,true));space(q,5);add(q,text(desc,11,MUTED,false));q.setOnClickListener(v->openTool(tool));q.setClickable(true);q.setFocusable(true);return q;}
    private void wifiPermission(){new AlertDialog.Builder(this).setTitle("WLAN-Name anzeigen").setMessage("Android kann für den WLAN-Namen eine Standortfreigabe und aktivierte Standortdienste verlangen. ZYVIX speichert oder sendet deinen Standort nicht. Du kannst die App auch ohne Freigabe nutzen.").setNegativeButton("Nicht jetzt",null).setPositiveButton("Freigabe",(a,b)->requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},10)).show();}
    private String title(String k){switch(k){case "speed":return "Speedtest";case "latency":return "TCP-Latenz";case "tls":return "TLS-Zertifikat";case "headers":return "HTTP-Header";default:return "DNS-Auflösung";}}
    private String description(String k){switch(k){case "speed":return "Adaptive Messung mit Download, Upload, TCP-Latenz und Jitter.";case "latency":return "Fünf TCP-Verbindungen zu Port 443 messen die Verbindungszeit.";case "tls":return "Prüft die Zertifikatskette, Gültigkeit und den Hostnamen.";case "headers":return "Prüft ausgewählte Sicherheitsheader einer HTTPS-HEAD-Antwort.";default:return "Zeigt die IPv4- und IPv6-Adressen aus deinem DNS-Resolver.";} }
    private void tools(){
        section("Netzwerk-Tools","Diagnosen direkt von deinem Android-Gerät.");
        String[] keys={"dns","latency","tls","headers","speed"};
        for(int i=0;i<keys.length;i+=2){View a=selector(keys[i]);if(i+1<keys.length)pair(body,a,selector(keys[i+1]));else add(body,a);space(body,8);}
        space(body,8);LinearLayout p=panel();add(p,text(title(selectedTool),20,FG,true));space(p,8);add(p,text(description(selectedTool),13,MUTED,false));space(p,18);
        if("speed".equals(selectedTool)){
            add(p,text("TESTSERVER",11,CYAN,true));space(p,7);
            TextView serverName=text(lastSpeedHost,14,FG,true);serverName.setTextIsSelectable(true);add(p,serverName);space(p,12);
            pair(p,action("Frankfurt",SpeedServer.DEFAULT.equals(lastSpeedHost),()->selectSpeedServer(SpeedServer.DEFAULT)),action("London",SpeedServer.ALTERNATIVE.equals(lastSpeedHost),()->selectSpeedServer(SpeedServer.ALTERNATIVE)));
            space(p,10);add(p,action("Eigener kompatibler Testserver",false,this::customSpeedServer));space(p,9);
            add(p,text("Speedtest misst die Internetverbindung über einen geeigneten Testserver, nicht eine beliebige Website.",12,MUTED,false));space(p,8);
            add(p,action("Normale Domain prüfen  →",false,()->{cancelWork();selectedTool="latency";render();}));space(p,12);
        }else{
            add(p,text("DOMAIN",11,CYAN,true));space(p,7);domain=new EditText(this);domain.setSingleLine(true);domain.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(254)});domain.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);domain.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);domain.setText(lastDomain);domain.setHint("beispiel.at");domain.setTextColor(FG);domain.setHintTextColor(MUTED);domain.setTextSize(15);domain.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);domain.setBackground(box(BG,EDGE,12));pad(domain,13);add(p,domain);space(p,14);
        }
        add(p,action("Analyse starten  →",true,this::requestAnalysis));space(p,10);add(p,text("speed".equals(selectedTool)?"Frankfurt / London: LibreSpeed. Bis ca. 65 MB Testdaten + Overhead.":"DNS-Anfragen und ggf. Verbindungen gehen an deinen Resolver und das Ziel. Keine ZYVIX-Cloud.",12,MUTED,false));add(body,p);space(body,16);
        results=panel();workStatus=text("Bereit für deine Prüfung.",13,MUTED,false);add(results,text("Analyse-Ergebnis",17,FG,true));space(results,8);add(results,workStatus);add(body,results);
    }
    private void selectSpeedServer(String host){cancelWork();lastSpeedHost=host;render();}
    private void customSpeedServer(){
        LinearLayout content=vertical();pad(content,18);
        add(content,text("Nur für einen eigenen HTTPS-Speedtestserver mit /__down und /__up. Eine gewöhnliche Website liefert dort häufig HTTP 404. Für normale Domains verwende TCP-Latenz.",13,MUTED,false));
        space(content,12);
        EditText input=new EditText(this);input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(254)});
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setHint("testserver.beispiel.at");if(!SpeedServer.DEFAULT.equals(lastSpeedHost)&&!SpeedServer.ALTERNATIVE.equals(lastSpeedHost))input.setText(lastSpeedHost);
        add(content,input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Eigener Testserver").setView(content).setNegativeButton("Abbrechen",null).setPositiveButton("Übernehmen",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            try{String host=NetMath.host(input.getText().toString());dialog.dismiss();selectSpeedServer(host);}
            catch(IllegalArgumentException ex){input.setError(ex.getMessage());}
        }));dialog.show();
    }
    private TextView selector(String k){TextView t=action(title(k),false,()->{saveDomain();cancelWork();selectedTool=k;render();});if(k.equals(selectedTool)){t.setTextColor(CYAN);t.setBackground(box(0xff181e30,0xff657cb0,14));}return t;}
    private void requestAnalysis(){
        if(job!=null&&!job.isDone()){Toast.makeText(this,"Eine Analyse läuft bereits.",Toast.LENGTH_SHORT).show();return;}
        saveDomain();String tool=selectedTool,host="speed".equals(selectedTool)?lastSpeedHost:lastDomain;
        {try{host=NetMath.host(host);}catch(IllegalArgumentException ex){if(domain!=null)domain.setError(ex.getMessage());else showMessage("Ungültiger Testserver",ex.getMessage());return;}}
        final String checked=host;
        if("speed".equals(tool)){new AlertDialog.Builder(this).setTitle("Speedtest starten?").setMessage(""+checked+" erhält deine IP-Adresse. Es werden je nach Verbindung bis ca. 65 MB synthetische Testdaten plus Protokolloverhead übertragen. Im Mobilfunk können Kosten entstehen.").setNegativeButton("Abbrechen",null).setPositiveButton("Starten",(a,b)->runAnalysis(tool,checked)).show();}
        else runAnalysis(tool,checked);
    }
    private void runAnalysis(String tool,String host){
        Network n=NetworkSnapshot.active(this);if(n==null){workStatus.setText("Keine aktive Netzwerkverbindung.");return;}
        if(domain!=null){((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(domain.getWindowToken(),0);domain.clearFocus();}
        cancelWork();int id=generation;started=System.currentTimeMillis();results.removeAllViews();add(results,text("Analyse läuft",17,FG,true));space(results,10);workStatus=text("Verbindung wird aufgebaut …",13,CYAN,false);add(results,workStatus);space(results,10);ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);add(results,progress);space(results,10);add(results,action("Abbrechen",false,()->{cancelWork();showMessage("Abgebrochen","Die Anzeige wurde beendet; laufende Netzwerk-I/O kann bis zum Timeout dauern.");}));
        try{job=worker.submit(()->{try{
            NetworkTools.Progress status=value->ui.post(()->{if(id==generation&&tab==1&&workStatus!=null)workStatus.setText(value);});
            NetworkTools.Result r;switch(tool){case "speed":r=NetworkTools.speed(n,host,status);break;case "latency":r=NetworkTools.latency(n,host,status);break;case "tls":r=NetworkTools.https(n,host,false,status);break;case "headers":r=NetworkTools.https(n,host,true,status);break;default:r=NetworkTools.dns(n,host,status);}
            ui.post(()->{if(id==generation&&tab==1){job=null;showResult(r);}});
        }catch(Exception e){String msg=NetMath.displayText(e.getLocalizedMessage(),240);ui.post(()->{if(id==generation&&tab==1){job=null;showMessage("Prüfung nicht abgeschlossen",msg.isEmpty()?"Netzwerkfehler oder Zeitlimit.":msg);}});}});}catch(RejectedExecutionException e){showMessage("Bitte kurz warten","Die vorherige Netzwerkprüfung wird noch beendet.");}
    }
    private void showMessage(String title,String detail){if(results==null)return;results.removeAllViews();add(results,text(title,17,FG,true));space(results,8);workStatus=text(detail,13,MUTED,false);add(results,workStatus);}
    private void showResult(NetworkTools.Result r){showMessage(r.title,r.summary);space(results,10);TextView done=text(r.partial||r.rows.containsKey("Upload-Fehler")?"●  TEILMESSUNG":"●  MESSUNG ABGESCHLOSSEN",10,CYAN,true);add(results,done);
        if("Geschwindigkeit".equals(r.title)){
            space(results,14);
            pair(results,metric("DOWNLOAD",r.rows.get("Download"),"HTTPS Nutzdaten"),metric("UPLOAD",r.rows.get("Upload"),"HTTPS Nutzdaten"));
            space(results,10);
            pair(results,metric("TCP-LATENZ",r.rows.get("TCP-Latenz"),"Median"),metric("JITTER",r.rows.get("Jitter (TCP)"),"Schwankung"));
        }
        for(Map.Entry<String,String> e:r.rows.entrySet()){
            if("Geschwindigkeit".equals(r.title)&&Arrays.asList("Download","Upload","TCP-Latenz","Jitter (TCP)").contains(e.getKey()))continue;
            info(results,e.getKey(),e.getValue());
        }}
    private void devices(){lastDevices=Collections.emptyList();section("Geräte im Netzwerk","IP-Adressen und verfügbare Details in deinem eigenen WLAN.");
        LinearLayout p=panel();Icon ic=new Icon("devices",CYAN);p.addView(ic,new LinearLayout.LayoutParams(d(34),d(34)));space(p,12);add(p,text("Lokale Gerätesuche",20,FG,true));space(p,8);add(p,text("Erkennt erreichbare lokale IPv4-Geräte sowie angekündigte mDNS-Dienste mit IP und Dienstnamen. Maximal ein /24-Bereich. Nicht antwortende Geräte können fehlen; Gerätetyp und Hersteller nur, soweit gemeldet. MAC-Adressen sind nicht verfügbar.",13,MUTED,false));space(p,15);add(p,action("Geräte suchen  →",true,this::requestDiscovery));space(p,10);add(p,action("Suche stoppen",false,()->{discovery.cancel();deviceState(lastDevices,"Suche gestoppt · bisherige Ergebnisse.");}));add(body,p);space(body,16);deviceResults=panel();add(body,deviceResults);deviceState(Collections.emptyList(),"Noch keine Suche gestartet.");}
    private void requestDiscovery(){NetworkSnapshot s=NetworkSnapshot.read(this);if(!s.wifi||s.vpn){deviceState(Collections.emptyList(),"Bitte mit dem eigenen WLAN ohne aktives VPN verbinden.");return;}new AlertDialog.Builder(this).setTitle("Eigenes WLAN durchsuchen?").setMessage("ZYVIX prüft einen begrenzten lokalen IPv4-Bereich auf Erreichbarkeit und löst angekündigte mDNS-Dienste auf. Nutze dies ausschließlich in deinem eigenen oder ausdrücklich freigegebenen WLAN. Keine Ergebnisse werden übertragen.").setNegativeButton("Abbrechen",null).setPositiveButton("Suchen",(a,b)->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.NEARBY_WIFI_DEVICES},11);else beginDiscovery();}).show();}
    private void beginDiscovery(){if(tab==2)discovery.start((devices,status,done)->{if(tab==2){lastDevices=new ArrayList<>(devices);deviceState(devices,status);}});}
    private void deviceState(List<String> rows,String status){if(deviceResults==null)return;deviceResults.removeAllViews();add(deviceResults,text("Geräte und lokale Adressen · "+rows.size(),17,FG,true));space(deviceResults,8);add(deviceResults,text(status,13,CYAN,false));if(!rows.isEmpty()){space(deviceResults,8);add(deviceResults,text("Mehrere Adressen können zum gleichen Gerät gehören. Namen, Typen und Hersteller werden nur aus Android-Daten oder unbestätigten Dienstankündigungen angezeigt. MAC-Adressen sind nicht verfügbar.",11,MUTED,false));}for(String row:rows){space(deviceResults,10);LinearLayout card=vertical();card.setBackground(box(BG,EDGE,13));pad(card,12);String[] parts=row.split("\\n",2);TextView heading=text(parts[0],14,FG,true);heading.setTextIsSelectable(true);add(card,heading);if(parts.length>1){space(card,7);TextView details=text(parts[1],12,MUTED,false);details.setTextIsSelectable(true);add(card,details);}add(deviceResults,card);}}
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] grants){super.onRequestPermissionsResult(code,perms,grants);if(code==10&&tab==0)refresh();if(code==11&&tab==2){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)beginDiscovery();else deviceState(Collections.emptyList(),"Freigabe verweigert; Suche nicht gestartet.");}}
    private void more(){section("Mehr","ZYVIX");LinearLayout p=panel();add(p,text("Privatsphäre",20,FG,true));info(p,"Lokal","Verbindungsdaten und gefundene Geräte werden in der App angezeigt. Keine Kontoanmeldung, Speicherung der Messergebnisse, Werbung oder ZYVIX-Telemetrie.");info(p,"Online-Tests","Nur nach deiner Aktion: DNS und das eingegebene Ziel; Speedtest nutzt den gewählten HTTPS-Testserver nach Bestätigung. Diese Empfänger sehen gegebenenfalls deine IP.");info(p,"Berechtigungen","Netzwerkstatus; WLAN-Name optional mit Standortberechtigung; Gerätesuche optional mit Zugriff auf Geräte in der Nähe.");info(p,"Version","1.2.1 Beta · native Android-App");info(p,"Hinweis","Diagnosewerte sind keine Garantie für Sicherheit. Die App ist kein Antivirus oder VPN.");add(body,p);space(body,15);add(body,action("WLAN-Name freigeben",false,this::wifiPermission));space(body,10);add(body,action("Open-Source-Lizenz · GPL-3.0",false,this::license));}
    private void license(){
        try(java.io.InputStream in=getAssets().open("LICENSE.txt");java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)data.write(buf,0,n);
            LinearLayout content=vertical();pad(content,16);
            add(content,text("Copyright © 2026 ZYVIX contributors. Diese App darf gemäß GPL-3.0 weitergegeben und verändert werden. Sie wird ohne die in der Lizenz ausgeschlossene Gewährleistung bereitgestellt.",13,FG,false));
            space(content,18);TextView full=text(new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8),12,MUTED,false);full.setTextIsSelectable(true);add(content,full);
            ScrollView box=new ScrollView(this);box.addView(content);
            new AlertDialog.Builder(this).setTitle("GNU General Public License v3").setView(box).setPositiveButton("Schließen",null).show();
        }catch(java.io.IOException e){new AlertDialog.Builder(this).setTitle("GNU GPL-3.0").setMessage("Lizenztext konnte nicht geladen werden. Die Lizenz liegt im Projekt im Stammverzeichnis als LICENSE vor.").setPositiveButton("Schließen",null).show();}
    }
    // Legacy fallback is only used on Android 8–12. Android 13+ uses the native dispatcher.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){if(Build.VERSION.SDK_INT<33&&tab!=0)go(0);else super.onBackPressed();}
    @android.annotation.TargetApi(33)
    private static final class PlatformBack {
        private final MainActivity owner;
        private final android.window.OnBackInvokedCallback callback;
        private boolean registered;
        PlatformBack(MainActivity owner){this.owner=owner;callback=()->owner.go(0);}
        void setEnabled(boolean enabled){
            if(enabled==registered)return;
            android.window.OnBackInvokedDispatcher dispatcher=owner.getOnBackInvokedDispatcher();
            if(enabled)dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            else dispatcher.unregisterOnBackInvokedCallback(callback);
            registered=enabled;
        }
    }

    private class Gauge extends View {
        final int value;final Paint p=new Paint(3);Gauge(int v){super(MainActivity.this);value=v;setContentDescription(v<0?"Signal nicht verfügbar":"Geschätztes WLAN-Signal "+v+" Prozent");}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-d(9);RectF b=new RectF(x-r,y-r,x+r,y+r);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(8));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xff292943);c.drawArc(b,145,250,false,p);if(value>=0){p.setShader(new LinearGradient(0,0,getWidth(),getHeight(),VIOLET,CYAN,Shader.TileMode.CLAMP));c.drawArc(b,145,250*value/100f,false,p);p.setShader(null);}p.setStyle(Paint.Style.FILL);p.setColor(FG);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(d(29));c.drawText(value<0?"—":value+"%",x,y+d(4),p);p.setTypeface(Typeface.DEFAULT);p.setColor(MUTED);p.setTextSize(d(10));c.drawText("WLAN-SIGNAL",x,y+d(22),p);}
    }
    private class Icon extends View {
        final String type;final Paint p=new Paint(3);Icon(String t,int color){super(MainActivity.this);type=t;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
        @Override protected void onDraw(Canvas canvas){canvas.save();canvas.scale(getWidth()/24f,getHeight()/24f);Path a=new Path();switch(type){
            case "home":a.moveTo(3,10);a.lineTo(12,3);a.lineTo(21,10);a.lineTo(21,21);a.lineTo(15,21);a.lineTo(15,14);a.lineTo(9,14);a.lineTo(9,21);a.lineTo(3,21);a.close();canvas.drawPath(a,p);break;
            case "tools":case "speed":canvas.drawArc(3,4,21,22,180,180,false,p);canvas.drawLine(12,13,17,8,p);canvas.drawLine(4,17,20,17,p);break;
            case "devices":canvas.drawRoundRect(3,3,21,14,2,2,p);canvas.drawLine(8,18,16,18,p);canvas.drawLine(12,14,12,18,p);break;
            case "latency":a.moveTo(2,12);a.lineTo(7,12);a.lineTo(10,4);a.lineTo(14,20);a.lineTo(17,12);a.lineTo(22,12);canvas.drawPath(a,p);break;
            case "dns":canvas.drawCircle(12,12,9,p);canvas.drawOval(8,3,16,21,p);canvas.drawLine(3,12,21,12,p);break;
            case "tls":a.moveTo(12,2);a.lineTo(20,5);a.lineTo(20,12);a.quadTo(20,18,12,22);a.quadTo(4,18,4,12);a.lineTo(4,5);a.close();canvas.drawPath(a,p);canvas.drawLine(8,12,11,15,p);canvas.drawLine(11,15,16,9,p);break;
            default:for(int x=5;x<=19;x+=7)canvas.drawCircle(x,12,1,p);
        }canvas.restore();}
    }
}
