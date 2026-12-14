package com.zoeykl.simpleshell;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.ContentResolver;
import android.media.AudioManager;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.IntConsumer;

final class DeviceControls {
    static void display(Control panel){
        panel.route("Brightness and Sleep",ControlCatalog.GROUPS[4],()->{
            ContentResolver resolver=panel.h.getContentResolver();
            boolean auto=Settings.System.getInt(resolver,Settings.System.SCREEN_BRIGHTNESS_MODE,0)
                    ==Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
            if(Settings.System.canWrite(panel.h)){
                panel.choice("Automatic brightness",null,auto,enabled->{
                    writeSystem(panel,Settings.System.SCREEN_BRIGHTNESS_MODE,enabled?1:0);
                    panel.redraw();
                });
                if(!auto){
                    int brightness=Settings.System.getInt(resolver,Settings.System.SCREEN_BRIGHTNESS,128);
                    slider(panel,"Brightness",10,255,brightness,
                            value->writeSystem(panel,Settings.System.SCREEN_BRIGHTNESS,value));
                }
                int timeout=Settings.System.getInt(resolver,Settings.System.SCREEN_OFF_TIMEOUT,30_000);
                panel.action("Turn off display after",timeout/1000+" s",()->chooseTimeout(panel));
            }else panel.action("Allow system settings access","Required for brightness and screen timeout.",()->panel.d.open(
                    new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+panel.h.getPackageName()))));
            panel.action("Refresh","Reload the current settings and permissions.",panel::redraw);
            panel.action("System animations","Adjust Android animation speeds.",()->animations(panel));
            panel.systemLink("Android display settings",Settings.ACTION_DISPLAY_SETTINGS);
        });
    }

    private static void writeSystem(Control panel,String key,int value){
        try{
            if(!Settings.System.putInt(panel.h.getContentResolver(),key,value))panel.d.toast("Android declined the change.");
        }catch(SecurityException error){panel.d.toast("Android settings access is required.");}
    }

    private static void chooseTimeout(Control panel){
        LinearLayout list=panel.d.row(true);
        for(int seconds:new int[]{15,30,60,120,300,600,1800}){
            String title=seconds<60?seconds+" seconds":seconds/60+" minutes";
            list.addView(panel.d.menuOption(title,android.R.drawable.ic_menu_recent_history,()->{
                panel.d.hideSheet();
                writeSystem(panel,Settings.System.SCREEN_OFF_TIMEOUT,seconds*1000);
                panel.redraw();
            }));
        }
        panel.d.sheet("Turn off display after",list,"Close",null);
    }

    static void sound(Control panel){
        panel.route("Sound",ControlCatalog.GROUPS[2],()->{
            AudioManager audio=panel.h.getSystemService(AudioManager.class);
            if(audio!=null&&!audio.isVolumeFixed()){
                int[] streams={AudioManager.STREAM_MUSIC,AudioManager.STREAM_RING,AudioManager.STREAM_ALARM};
                String[] names={"Media","Ring","Alarm"};
                for(int i=0;i<streams.length;i++){
                    int stream=streams[i];
                    slider(panel,names[i],audio.getStreamMinVolume(stream),audio.getStreamMaxVolume(stream),
                            audio.getStreamVolume(stream),value->{
                                try{audio.setStreamVolume(stream,value,0);}
                                catch(SecurityException e){panel.d.toast("Android restricts this volume change.");}
                            });
                }
            }else panel.sub("Android reports fixed volume on this device.");
            panel.systemLink("Android sound settings",Settings.ACTION_SOUND_SETTINGS);
        });
    }

    private static void slider(Control panel,String name,int min,int max,int value,IntConsumer change){
        TextView title=panel.d.label(name+"  "+value,15);
        panel.body.addView(title);
        SeekBar slider=new SeekBar(panel.d.c);
        slider.setContentDescription(name);
        slider.setMax(Math.max(0,max-min));
        slider.setProgress(Math.max(0,Math.min(value-min,max-min)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            boolean dragging;
            public void onProgressChanged(SeekBar view,int progress,boolean user){
                title.setText(name+"  "+(progress+min));
                if(user&&!dragging)change.accept(progress+min);
            }
            public void onStartTrackingTouch(SeekBar view){dragging=true;}
            public void onStopTrackingTouch(SeekBar view){dragging=false;change.accept(view.getProgress()+min);}
        });
        panel.body.addView(slider,-1,panel.dp(48));
    }

    private static void animations(Control panel){
        panel.route("System Animations",ControlCatalog.GROUPS[4],()->{
            String[] keys={Settings.Global.WINDOW_ANIMATION_SCALE,Settings.Global.TRANSITION_ANIMATION_SCALE,
                    Settings.Global.ANIMATOR_DURATION_SCALE};
            String[] names={"Window animation","Transition animation","Animator duration"};
            boolean granted=panel.h.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)==PackageManager.PERMISSION_GRANTED;
            if(!granted)panel.sub("Changing these values requires WRITE_SECURE_SETTINGS.");
            for(int i=0;i<keys.length;i++){
                String key=keys[i],name=names[i];
                float value=Settings.Global.getFloat(panel.h.getContentResolver(),key,1);
                panel.action(name,value+"×",()->{
                    if(!granted){panel.d.toast("WRITE_SECURE_SETTINGS has not been granted.");return;}
                    LinearLayout choices=panel.d.row(true);
                    for(float scale:new float[]{0,.5f,1,1.5f,2}){
                        choices.addView(panel.d.menuOption(scale+"×",()->{
                            panel.d.hideSheet();
                            try{
                                if(!Settings.Global.putFloat(panel.h.getContentResolver(),key,scale))
                                    panel.d.toast("Android declined the change.");
                            }catch(SecurityException e){panel.d.toast("Android denied this setting.");}
                            panel.redraw();
                        }));
                    }
                    panel.d.sheet(name,choices,"Close",null);
                });
            }
        });
    }

    static void batterySaver(Control panel,boolean enabled){
        panel.h.worker.execute(()->{
            String error=null;
            try{Privileged.batterySaver(enabled);}
            catch(Exception e){error=e.getMessage();}
            String failure=error;
            panel.h.runOnUiThread(()->{
                if(!panel.isAttachedToWindow())return;
                PowerManager manager=panel.h.getSystemService(PowerManager.class);
                if(failure!=null)panel.d.toast(failure);
                else if(manager==null||manager.isPowerSaveMode()!=enabled)
                    panel.d.toast("Android has not applied the battery saver change.");
                if(panel.onPage("Power Options"))panel.redraw();
                panel.d.status();
            });
        });
    }
}
