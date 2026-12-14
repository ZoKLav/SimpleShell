package com.zoeykl.simpleshell;

import android.content.Intent;
import android.provider.Settings;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.Gravity;
import android.graphics.*;
import android.widget.*;
import java.io.IOException;

final class WifiPane extends LinearLayout {
    final Desk desk;
    final LinearLayout networks;
    final TextView status, heading, power, refresh;
    final boolean flyout;
    RootWifi.Status latest;
    boolean busy,initialScan;
    final boolean saved;

    static void open(Desk desk){
        if(desk.menu instanceof FrameLayout&&((FrameLayout)desk.menu).getChildAt(0) instanceof WifiPane){
            desk.dismissMenu();return;
        }
        WifiPane panel=new WifiPane(desk,true,false);
        panel.showFlyout();panel.load(false);
    }

    private void showFlyout(){desk.popup(this,355,426,Gravity.END);}

    WifiPane(Desk desk,boolean flyout,boolean saved){
        super(desk.c);this.desk=desk;this.flyout=flyout;this.saved=saved;setOrientation(VERTICAL);
        LinearLayout toolbar=desk.row(false);
        toolbar.setBackground(new Glass(Glass.BAR,desk.dp(5)));
        heading=desk.label("Wi-Fi",16);
        heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setSingleLine();
        toolbar.addView(heading,desk.flex());
        power=desk.button("Wi-Fi",this::togglePower);
        if(!flyout)toolbar.addView(power,desk.dp(120),-1);
        refresh=ControlChrome.button(desk,"↻",()->load(true));
        refresh.setTextSize(21);
        refresh.setContentDescription("Refresh wireless networks");
        toolbar.addView(refresh,desk.dp(48),-1);
        addView(toolbar,-1,desk.dp(48));
        status=desk.label("",13);status.setTextColor(0xffd2cdd0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status,-1,-2);
        LinearLayout well=desk.row(true);
        well.setBackground(new Glass(Glass.WELL,desk.dp(6)));
        TextView section=desk.label(saved?"Saved networks":"Nearby networks",13);
        well.addView(section);
        networks=desk.row(true);networks.setPadding(desk.dp(5),0,desk.dp(5),0);
        ScrollView list=desk.scroll(networks);
        list.setNestedScrollingEnabled(true);
        well.addView(list,desk.fill());
        addView(well,desk.fill());
        LinearLayout bottom=desk.row(false);
        bottom.setBackground(new Glass(Glass.BAR,desk.dp(5)));
        if(flyout){
            bottom.addView(desk.center("Network and Sharing Center",()->NetworkSettings.center(desk.control())),desk.flex());
        }else{
            View hidden=desk.button("Join hidden network…",this::hidden);
            if(!saved)bottom.addView(hidden,desk.flex());
            bottom.addView(desk.button(saved?"Nearby networks":"Saved networks",()->{
                Control panel=desk.control();
                if(saved)NetworkSettings.wireless(panel);else NetworkSettings.saved(panel);
            }),desk.flex());
        }
        addView(bottom,-1,desk.dp(48));
    }

    private void render(){
        networks.removeAllViews();
        power.setEnabled(!busy&&latest!=null);
        refresh.setEnabled(!busy);
        if(latest==null){
            if(!busy && status.length()==0)status.setText("Reading Wi-Fi status…");
            return;
        }
        power.setText(latest.enabled?"Turn Wi-Fi off":"Turn Wi-Fi on");
        heading.setText(latest.enabled?(latest.ssid.isEmpty()?"Not connected":latest.ssid):"Wi-Fi off");
        if(!busy)status.setText(latest.enabled?(latest.ssid.isEmpty()
                ?(latest.nearby.isEmpty()?"Wi-Fi is on":"Connections available"):"Connected"):"Wireless is disabled");
        if(saved){
            if(latest.savedIssue!=null)networks.addView(desk.label(latest.savedIssue,13));
            else if(latest.saved.isEmpty())networks.addView(desk.label("No saved Wi-Fi networks.",14));
            for(RootWifi.Saved network:latest.saved){
                LinearLayout row=desk.row(false);
                row.addView(desk.label(network.name+"   ·   "+network.security,14),desk.flex());
                row.setBackground(new Glass(Glass.ROW,desk.dp(5)));
                row.addView(ControlChrome.button(desk,"Forget…",()->desk.ask("Forget "+network.name+"?",
                        "Android will remove the saved Wi-Fi credentials.", "Forget",()->request("Forgetting network…",()->RootWifi.forget(network.id),false))),desk.dp(92),desk.dp(44));
                networks.addView(row,-1,desk.dp(44));
            }
        }else if(latest.enabled){
            if(latest.scanIssue!=null)networks.addView(desk.label(latest.scanIssue,13));
            else if(latest.nearby.isEmpty()&&!busy)networks.addView(desk.label("No nearby networks. Refresh to scan.",14));
            for(RootWifi.AccessPoint ap:latest.nearby){
                boolean connected=ap.name.equals(latest.ssid);
                LinearLayout row=desk.row(false);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(new Glass(connected?Glass.ROW_ACTIVE:Glass.ROW,desk.dp(5)));
                TextView name=desk.button(ap.name+"\n"+(connected?"Connected":ap.security.equals("unsupported")
                        ?"Use Android Wi-Fi settings":ap.security.toUpperCase(java.util.Locale.ROOT)),
                        ()->join(ap.name,ap.security,false));
                name.setSingleLine(false);name.setMaxLines(2);name.setEnabled(!busy&&!connected);
                row.addView(name,desk.flex());
                int accent=desk.h.p.getInt("shellAccent",Personalization.RED);
                int strength=ap.signal>=-55?5:ap.signal>=-65?4:ap.signal>=-72?3:ap.signal>=-82?2:1;
                View signal=new View(desk.c){
                    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(Canvas canvas){
                        float u=Math.min(getWidth(),getHeight())/34f;
                        float x=(getWidth()-27*u)/2f,b=getHeight()/2f+8*u;
                        for(int i=0;i<5;i++){
                            paint.setColor(i<strength?Appearance.blend(accent,0xfff4eff0,.72f):Glass.tint(0xff71616a));
                            float left=x+i*5.5f*u;
                            canvas.drawRoundRect(left,b-(4+i*3.5f)*u,left+3.5f*u,b,u,u,paint);
                        }
                    }
                };
                signal.setContentDescription("Signal "+strength+" out of 5");
                row.addView(signal,desk.dp(39),-1);
                LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,desk.dp(50));
                placement.bottomMargin=desk.dp(4);
                networks.addView(row,placement);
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
        LinearLayout form=desk.row(true);
        EditText name=new EditText(desk.c);
        name.setSingleLine();
        name.setHint("Network name (SSID)");
        name.setTextColor(desk.ink);
        form.addView(name);
        String[] types={"wpa2","wpa3","owe","open"};
        Spinner security=new Spinner(desk.c);
        ArrayAdapter<String> options=new ArrayAdapter<>(desk.c,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"WPA2 Personal","WPA3 Personal","Enhanced Open","Open"});
        security.setAdapter(options);
        form.addView(desk.label("Security type",13));
        form.addView(security);
        EditText password=passwordField();
        form.addView(password);
        CheckBox show=new CheckBox(desk.c);
        show.setText("Show password");
        show.setTextColor(desk.ink);
        show.setOnCheckedChangeListener((button,checked)->{
            password.setTransformationMethod(checked?null:PasswordTransformationMethod.getInstance());
            password.setSelection(password.length());
        });
        form.addView(show);
        security.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> list,View item,int position,long id){
                password.setVisibility(position<2?VISIBLE:GONE);
                show.setVisibility(position<2?VISIBLE:GONE);
            }
            public void onNothingSelected(AdapterView<?> list){}
        });
        desk.sheet("Manually connect to a wireless network",form,"Connect",()->{
            String type=types[security.getSelectedItemPosition()];
            String ssid=name.getText().toString();
            String secret=password.getText().toString();
            password.setText("");
            request("Connecting…",()->RootWifi.join(ssid,type,secret,true),true);
        });
    }

    private EditText passwordField(){
        EditText password=new EditText(desk.c);
        password.setSingleLine();
        password.setTextColor(desk.ink);
        password.setHint("Wi-Fi password");
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return password;
    }

    private void join(String ssid,String security,boolean hidden){
        if(security.equals("unsupported")){
            desk.ask("Connect to "+ssid,"This security mode is managed by Android Wi-Fi settings.","Open settings",
                    ()->desk.open(new Intent(Settings.ACTION_WIFI_SETTINGS)));
            return;
        }
        if(security.equals("open")||security.equals("owe")){
            desk.ask("Join "+ssid+"?","Android will save this network.", "Join",
                    ()->request("Connecting…",()->RootWifi.join(ssid,security,"",hidden),true));
            return;
        }
        EditText password=passwordField();
        desk.sheet("Join "+ssid,password,"Join",()->{
            String secret=password.getText().toString();
            password.setText("");
            request("Connecting…",()->RootWifi.join(ssid,security,secret,hidden),true);
        });
        password.requestFocus();
    }

    void load(boolean rescan){
        boolean scan=rescan&&(latest==null||latest.enabled);
        request(scan?"Scanning…":"Reading Wi-Fi…",scan?RootWifi::scan:null,scan);
    }

    private interface Action{void run()throws IOException;}
    private void request(String pending,Action action,boolean followUp){
        if(busy||desk.h.worker.isShutdown())return;
        if(flyout&&getParent()!=desk.menu){
            if(getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)getParent()).removeView(this);
            showFlyout();
        }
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
                else if(!saved&&!initialScan&&next!=null&&next.enabled&&next.scanIssue==null&&next.nearby.isEmpty()){
                    initialScan=true;
                    load(true);
                }
            });
        });
    }
}
