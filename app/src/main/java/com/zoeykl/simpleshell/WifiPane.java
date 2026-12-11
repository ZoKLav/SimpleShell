package com.zoeykl.simpleshell;

import android.content.Intent;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.IOException;

final class WifiPane extends LinearLayout {
    final Desk desk;
    final LinearLayout networks;
    final TextView status, power, refresh;
    RootWifi.Status latest;
    boolean busy,saved;

    static void open(Desk desk){
        for(Desk.Pane existing:desk.panes){
            if(existing.body instanceof WifiPane){
                desk.dismissMenu();existing.focusPane();((WifiPane)existing.body).load(false);return;
            }
        }
        desk.pane("Wi-Fi",new WifiPane(desk),460,494,-1);
    }

    private WifiPane(Desk desk){
        super(desk.c);this.desk=desk;setOrientation(VERTICAL);
        LinearLayout toolbar=desk.row(false);
        toolbar.setBackground(new Glass(Glass.BAR,desk.dp(5)));
        power=desk.button("Wi-Fi",this::togglePower);
        refresh=desk.button("Scan",()->load(true));
        toolbar.addView(power,desk.dp(111),-1);
        toolbar.addView(refresh,desk.dp(72),-1);
        toolbar.addView(desk.button("Nearby",()->{saved=false;render();}),desk.dp(78),-1);
        toolbar.addView(desk.button("Saved",()->{saved=true;render();}),desk.dp(76),-1);
        addView(toolbar,-1,desk.dp(42));
        status=desk.label("",14);status.setPadding(desk.dp(12),desk.dp(5),desk.dp(12),desk.dp(5));
        addView(status,-1,-2);
        networks=desk.row(true);networks.setPadding(desk.dp(5),0,desk.dp(5),0);
        addView(desk.scroll(networks),desk.fill());
        LinearLayout bottom=desk.row(false);
        bottom.addView(desk.button("Join hidden network…",this::hidden),desk.flex());
        bottom.addView(desk.button("Android settings",()->desk.open(new Intent(Settings.ACTION_WIFI_SETTINGS))),desk.dp(144),-1);
        addView(bottom,-1,desk.dp(42));
        if(desk.h.p.getBoolean("wifiRoot",false))load(false);else render();
    }

    private void render(){
        networks.removeAllViews();
        boolean access=desk.h.p.getBoolean("wifiRoot",false);
        power.setEnabled(!busy&&latest!=null);
        refresh.setEnabled(!busy&&access);
        if(!access){
            status.setText("Root access is needed for Wi-Fi controls.");
            networks.addView(desk.button("Enable root Wi-Fi controls…",()->desk.confirm(
                    "Allow SimpleShell to scan for and manage Wi-Fi networks through Android’s root Wi-Fi service?",()->{
                desk.h.p.edit().putBoolean("wifiRoot",true).apply();
                load(false);
            })));
            return;
        }
        if(latest==null){
            if(!busy && status.length()==0)status.setText("Reading Wi-Fi status…");
            return;
        }
        power.setText(latest.enabled?"Turn Wi-Fi off":"Turn Wi-Fi on");
        if(!busy)status.setText(latest.enabled?(latest.ssid.isEmpty()?"Wi-Fi on • No active connection":"Connected to "+latest.ssid):"Wi-Fi off");
        if(saved){
            if(latest.saved.isEmpty())networks.addView(desk.label("No saved Wi-Fi networks.",14));
            for(RootWifi.Saved network:latest.saved){
                LinearLayout row=desk.row(false);
                row.addView(desk.label(network.name+"   ·   "+network.security,14),desk.flex());
                row.addView(desk.center("Forget…",()->desk.ask("Forget "+network.name+"?",
                        "Android will remove the saved Wi-Fi credentials.", "Forget",()->request("Forgetting network…",()->RootWifi.forget(network.id),false))),desk.dp(92),desk.dp(44));
                networks.addView(row,-1,desk.dp(44));
            }
        }else if(latest.enabled){
            if(latest.nearby.isEmpty())networks.addView(desk.label("No nearby networks. Try Scan.",14));
            for(RootWifi.AccessPoint ap:latest.nearby){
                String detail=(ap.signal>=-58?"Strong":ap.signal>=-72?"Fair":"Weak")+" • "+ap.frequency+" MHz";
                TextView row=desk.button(ap.name+"\n"+ap.security.toUpperCase(java.util.Locale.ROOT)+"   ·   "+detail,
                        ()->join(ap.name,ap.security,false));
                row.setSingleLine(false);row.setMaxLines(2);
                networks.addView(row,-1,desk.dp(55));
            }
        }
    }

    private void togglePower(){
        if(latest==null)return;
        if(latest.enabled){
            desk.ask("Turn Wi-Fi off?","This can disconnect wireless ADB or scrcpy.","Turn off",
                    ()->request("Turning Wi-Fi off…",()->RootWifi.enable(false),true));
        }else request("Turning Wi-Fi on…",()->RootWifi.enable(true),true);
    }

    private void hidden(){
        if(latest==null||!latest.enabled){desk.toast("Wi-Fi must be on before joining.");return;}
        desk.edit("Hidden network name","",name->{
            LinearLayout options=desk.row(true);
            for(String type:new String[]{"wpa2","wpa3","owe","open"})options.addView(desk.button(type.toUpperCase(java.util.Locale.ROOT),()->{
                desk.hideSheet();join(name,type,true);
            }));
            desk.sheet("Network security",options,"Close",null);
        });
    }

    private void join(String ssid,String security,boolean hidden){
        if(security.equals("unsupported")){
            desk.info("Wi-Fi","This network requires a security mode handled by Android Settings.");
            return;
        }
        if(security.equals("open")||security.equals("owe")){
            desk.ask("Join "+ssid+"?","Android will save this network.", "Join",
                    ()->request("Connecting…",()->RootWifi.join(ssid,security,"",hidden),true));
            return;
        }
        EditText password=new EditText(desk.c);
        password.setSingleLine();password.setTextColor(desk.ink);password.setHint("Wi-Fi password");
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        desk.sheet("Join "+ssid,password,"Join",()->{
            String secret=password.getText().toString();
            password.setText("");
            request("Connecting…",()->RootWifi.join(ssid,security,secret,hidden),true);
        });
        password.requestFocus();
    }

    private void load(boolean rescan){
        if(desk.h.p.getBoolean("wifiRoot",false))request(rescan?"Scanning…":"Reading Wi-Fi…",rescan?RootWifi::scan:null,rescan);
    }

    private interface Action{void run()throws IOException;}
    private void request(String pending,Action action,boolean followUp){
        if(busy||desk.h.worker.isShutdown())return;
        busy=true;status.setText(pending);render();
        desk.h.worker.execute(()->{
            RootWifi.Status result=null;
            String failure=null;
            try{
                if(action!=null)action.run();
                result=RootWifi.read();
            }catch(IOException e){failure=e.getMessage();}
            RootWifi.Status next=result;
            String error=failure;
            desk.h.runOnUiThread(()->{
                busy=false;
                if(!isAttachedToWindow())return;
                if(next!=null)latest=next;
                render();
                if(error!=null){status.setText(error);desk.h.log("Wi-Fi","A Wi-Fi operation failed");}
                else if(followUp)postDelayed(()->{if(isAttachedToWindow())load(false);},2200);
            });
        });
    }
}
