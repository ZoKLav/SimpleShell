package com.zoeykl.simpleshell;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.display.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity implements DisplayManager.DisplayListener {
    SharedPreferences p;
    Appearance theme;
    AppWidgetHost host;
    AppWidgetManager widgets;
    int pending=-1;
    Desk main;
    Diagnostics diagnostics;
    TaskMonitor monitor;
    ShellClipboard clipboard;
    android.graphics.Bitmap wallpaper;
    int wallpaperRequest;
    int orbGeneration,orbRequest;
    android.graphics.Bitmap orbBitmap;
    void log(String area,String message){if(diagnostics!=null)diagnostics.add(area,message);}
    String lastLaunch="No application launch attempted since opening SimpleShell.";
    final Map<Integer,Presentation> screens=new HashMap<>();
    final List<Desk> desks=new ArrayList<>();
    final List<Program> apps=new ArrayList<>();
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    DisplayManager manager;
    final Handler timer=new Handler(Looper.getMainLooper());
    final Runnable tick=new Runnable(){
        public void run(){ for(Desk d:desks)d.status(); timer.postDelayed(this,15000); }
    };
    final Runnable taskTick=new Runnable(){
        public void run(){monitor.update(false);timer.postDelayed(this,3000);}
    };
    final BroadcastReceiver packages=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){reload();}
    };
    protected void onCreate(Bundle state){
        super.onCreate(state);
        diagnostics=new Diagnostics(this);
        log("Shell","SimpleShell 0.16.8 • Android API "+Build.VERSION.SDK_INT+" • "+Build.MODEL);
        p=getSharedPreferences("prefs",0);
        Personalization.restoreGlassDefault(p);
        monitor=new TaskMonitor(this);
        clipboard=new ShellClipboard(this);
        Glass.configure(p);
        updateSystemBars();
        theme=new Appearance(this);
        manager=getSystemService(DisplayManager.class);
        widgets=AppWidgetManager.getInstance(this);
        host=new AppWidgetHost(this,703);
        if(state!=null)pending=state.getInt("pending",-1);
        main=new Desk(this,this,getWindowManager().getDefaultDisplay());
        desks.add(main);
        setContentView(main);
        Personalization.restoreWallpaper(this);
        StartOrb.restore(this);
        Integration.handle(this,state==null?getIntent():null);
        reload();
        IntentFilter f=new IntentFilter();
        for(String a:new String[]{Intent.ACTION_PACKAGE_ADDED,Intent.ACTION_PACKAGE_REMOVED,Intent.ACTION_PACKAGE_CHANGED}) f.addAction(a);
        f.addDataScheme("package");
        registerReceiver(packages,f);
        Notices.refresh=()->{for(Desk d:desks){d.status();d.refreshNoticePopup();}};
        Notices.connection=connected->log("Notifications",connected?"Listener connected":"Listener disconnected");
    }
    void updateSystemBars(){
        int color=Glass.tint(0xff292329);
        getWindow().setNavigationBarColor(color);
        getWindow().setStatusBarColor(color);
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("pending",pending);}
    void reload(){
        worker.execute(()->{
            List<Program> list=Program.discover(this);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                Program.migrateSavedEntries(p,list);
                apps.clear();
                apps.addAll(list);
                log("Programs",list.size()+" launch activities");
                for(Program program:list){
                    if(Program.SETTINGS_KEY.equals(program.key)||Program.BROWSER_KEY.equals(program.key))
                        log("Programs",program.key+" → "+program.component.flattenToShortString()+" • "+program.route.getAction());
                }
                for(Desk desk:desks)desk.icons();
            });
        });
    }
    private final BroadcastReceiver batteryChanged=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            for(Desk desk:desks)desk.tray.refreshBattery();
        }
    };

    protected void onStart(){
        super.onStart();
        try{host.startListening();}catch(RuntimeException e){say(e.toString());}
        manager.registerDisplayListener(this,null);
        IntentFilter batteryEvents=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        batteryEvents.addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(batteryChanged,batteryEvents,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(batteryChanged,batteryEvents);
        sync();
        tick.run();
        taskTick.run();
    }
    @Override protected void onResume(){
        super.onResume();
        if(main==null)return;
        for(Desk desk:desks){
            for(Desk.Pane pane:desk.panes){
                if(pane.body instanceof Control){
                    Control control=(Control)pane.body;
                    if(control.selected==4)control.showPage(4);
                }
            }
        }
    }
    protected void onStop(){
        timer.removeCallbacks(tick);
        timer.removeCallbacks(taskTick);
        manager.unregisterDisplayListener(this);
        unregisterReceiver(batteryChanged);
        try{host.stopListening();}catch(RuntimeException ignored){}
        for(int id:new ArrayList<>(screens.keySet())) remove(id);
        super.onStop();
    }
    protected void onDestroy(){
        unregisterReceiver(packages); Notices.refresh=null; Notices.connection=null; worker.shutdownNow();diagnostics.close();monitor.executor.shutdownNow();super.onDestroy();
    }
    void remove(int id){
        Presentation w=screens.remove(id);
        desks.removeIf(d->d!=main && d.display.getDisplayId()==id);
        if(w!=null)w.dismiss();
    }
    void sync(){
        if(!p.getBoolean("extend",true)){for(int id:new ArrayList<>(screens.keySet()))remove(id);return;}
        for(Display d:manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)){
            int id=d.getDisplayId();
            if(id==main.display.getDisplayId()||screens.containsKey(id)||(d.getFlags()&Display.FLAG_PRIVATE)!=0)continue;
            try{
                Presentation w=new Presentation(this,d){
                    @Override public void onBackPressed(){
                        for(Desk current:desks){
                            if(current.display.getDisplayId()!=id)continue;
                            current.back();
                            return;
                        }
                    }
                };
                Desk desk=new Desk(this,w.getContext(),d);
                w.setContentView(desk);
                w.show();
                desks.add(desk);screens.put(id,w);desk.status();
            }catch(RuntimeException e){say(e.toString());}
        }
    }
    public void onDisplayAdded(int id){sync();}
    public void onDisplayChanged(int id){sync();}
    public void onDisplayRemoved(int id){remove(id);}
    void say(String s){if(main!=null)main.toast(s);}
    void requestHome(){
        try{
            if(Build.VERSION.SDK_INT>=29){
                android.app.role.RoleManager roles=getSystemService(android.app.role.RoleManager.class);
                if(roles!=null&&roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)){
                    if(roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)){main.info("Android Home","SimpleShell already holds the Android Home role.");return;}
                    startActivityForResult(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME),31);return;
                }
            }
            startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
        }catch(Exception e){main.info("Android Home unavailable","This device did not provide an Android Home chooser.");}
    }
    void runRoot(Callable<String> job){
        worker.execute(()->{
            String answer;
            try{answer=job.call();}catch(Exception e){answer=e.getMessage()==null?e.toString():e.getMessage();}
            log("Root",answer);
            String msg=answer.isEmpty()?"Command returned without output.":answer;
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())main.info("Root operation",msg);});
        });
    }
    void pick(){
        if(pending!=-1)return;
        try{
            List<AppWidgetProviderInfo> providers=widgets.getInstalledProviders();
            if(providers.isEmpty()){say("Android reports no installed widget providers.");return;}
            new WidgetPicker(main,providers,this::bindWidget).show();
        }catch(RuntimeException e){say(e.toString());}
    }
    private void bindWidget(AppWidgetProviderInfo provider){
        if(pending!=-1)return;
        main.hideSheet();
        try{
            pending=host.allocateAppWidgetId();
            if(widgets.bindAppWidgetIdIfAllowed(pending,provider.getProfile(),provider.provider,null)){
                configureWidget();
            }else{
                Intent bind=new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE,provider.getProfile());
                startActivityForResult(bind,10);
            }
        }catch(Exception e){cancelWidget();say("Widget binding unavailable. "+e);}
    }
    void configureWidget(){
        AppWidgetProviderInfo info=widgets.getAppWidgetInfo(pending);
        if(info==null){cancelWidget();return;}
        if(info.configure!=null)host.startAppWidgetConfigureActivityForResult(this,pending,0,11,null);
        else attachWidget();
    }
    void attachWidget(){
        toggle("widgets",String.valueOf(pending),true);
        int id=pending;pending=-1;main.widget(id);
    }
    void cancelWidget(){
        if(pending>=0)host.deleteAppWidgetId(pending);
        pending=-1;
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==GalleryBrowser.MEDIA_ACCESS&&main!=null){
            GalleryBrowser view=GalleryBrowser.find(main);
            if(view!=null)view.reload();
        }
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==StartOrb.PICK_PNG||code==StartOrb.PICK_WEBM){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)StartOrb.picked(this,data.getData(),code);
            return;
        }
        if(code==PlayerPane.PICK_LIBRARY){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)PlayerPane.granted(main,data);
            return;
        }
        if(code==GalleryBrowser.PICK_FOLDER){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)GalleryBrowser.granted(main,data);
            return;
        }
        if(code==GalleryPane.PICK_IMAGE){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)GalleryPane.picked(main,data.getData());
            return;
        }
        if(code==Personalization.PICK_WALLPAPER){
            if(result==RESULT_OK&&data!=null)Personalization.picked(this,data);
            return;
        }
        if(code==31){
            log("Home","Home role request returned "+result);
            main.info("Android Home",result==RESULT_OK?"Android approved the Home request.":"Android did not grant the Home role.");
            return;
        }
        if(code==30){
            if(result==RESULT_OK && data!=null && data.getData()!=null)Explorer.grant(this,data);
            return;
        }
        if((code!=10&&code!=11)||pending<0)return;
        if(result!=RESULT_OK){cancelWidget();return;}
        try{if(code==10)configureWidget();else attachWidget();}catch(Exception e){cancelWidget();say(e.toString());}
    }
    void toggle(String key,String s,boolean on){
        Set<String> a=new TreeSet<>(p.getStringSet(key,Collections.emptySet()));
        if(on)a.add(s);else a.remove(s);
        p.edit().putStringSet(key,a).apply();
        if(!key.equals("widgets"))for(Desk d:desks)d.icons();
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(!Integration.handle(this,i))main.showDesktop();}
    public void onBackPressed(){if(main!=null)main.back();}
    public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 && main!=null){
            if(e.getKeyCode()==KeyEvent.KEYCODE_SPACE&&!e.isMetaPressed()&&!e.isCtrlPressed()&&main.quickLookKey())return true;
            if(main.routeShortcut(e))return true;
            if(e.isCtrlPressed()&&e.isShiftPressed()&&e.getKeyCode()==KeyEvent.KEYCODE_ESCAPE){
                TaskWindow.open(main);return true;
            }
            if(e.getKeyCode()==KeyEvent.KEYCODE_ESCAPE){onBackPressed();return true;}
            if(e.isMetaPressed()){
                if(main.snapShortcut(e.getKeyCode()))return true;
                switch(e.getKeyCode()){
                    case KeyEvent.KEYCODE_D:main.showDesktop();return true;
                    case KeyEvent.KEYCODE_E:main.files();return true;
                    case KeyEvent.KEYCODE_R:Accessories.run(main);return true;
                    case KeyEvent.KEYCODE_V:clipboard.show(main);return true;
                    case KeyEvent.KEYCODE_SPACE:main.start();return true;
                }
            }
        }
        return super.dispatchKeyEvent(e);
    }
}
