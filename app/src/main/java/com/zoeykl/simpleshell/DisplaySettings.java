package com.zoeykl.simpleshell;

import android.app.Presentation;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class DisplaySettings {
    static void attach(Control panel){
        Home home=panel.h;
        Desk desk=panel.d;
        LinearLayout monitors=desk.row(false);
        for(Desk target:home.desks){
            Display display=target.display;
            boolean current=target==desk;
            String name=display.getName();
            LinearLayout monitor=desk.row(true);
            monitor.setGravity(Gravity.CENTER);
            monitor.setPadding(desk.dp(6),desk.dp(5),desk.dp(6),desk.dp(6));
            LauncherIcon screen=ControlChrome.badge(desk,android.R.drawable.ic_menu_view,
                    ControlChrome.badgeColor(desk),9);
            monitor.addView(screen,desk.dp(51),desk.dp(38));
            TextView caption=desk.label(display.getDisplayId()+"  "+name,13);
            caption.setGravity(Gravity.CENTER);
            caption.setMaxLines(2);
            monitor.addView(caption,-1,-2);
            monitor.setFocusable(true);
            monitor.setContentDescription("Display "+display.getDisplayId()+", "+name);
            monitor.setOnClickListener(v->mode(panel,target));
            ControlChrome.background(desk,monitor,Glass.ROW,current);
            LinearLayout.LayoutParams tile=new LinearLayout.LayoutParams(desk.dp(138),desk.dp(96));
            tile.setMargins(desk.dp(4),desk.dp(4),desk.dp(4),desk.dp(4));
            monitors.addView(monitor,tile);
        }
        HorizontalScrollView strip=new HorizontalScrollView(desk.c);
        strip.addView(monitors);panel.body.addView(strip);
        panel.sub("Select a display to see its active and supported modes.");
        panel.action("Identify displays","Show a display number on each SimpleShell desktop.",()->{
            for(Desk target:home.desks)target.toast("Display "+target.display.getDisplayId()+"  •  "+target.display.getName());
        });
        boolean extend=home.p.getBoolean("extend",true);
        panel.choice("Extend desktop","Use public displays when connected.",extend,value->{
            home.p.edit().putBoolean("extend",value).apply();home.sync();panel.redraw();
        });
        panel.action("Hosted App Displays",summary(home),()->hosted(panel));
        panel.action("Brightness and Sleep","Change Android display brightness and timeout.",()->DeviceControls.display(panel));
        panel.systemLink("Android display size and text",Settings.ACTION_DISPLAY_SETTINGS);
    }

    private static void mode(Control panel,Desk target){
        Display display=target.display;
        panel.route("Display "+display.getDisplayId(),ControlCatalog.GROUPS[4],()->{
            if(!display.isValid()){panel.sub("Display disconnected.");return;}
            Window window=window(target);
            Display.Mode active=display.getMode();
            panel.sub(display.getName()+"\nActive mode  "+label(active)+"\nDesktop  "
                    +target.getWidth()+" × "+target.getHeight()+" px   •   "+target.getResources().getDisplayMetrics().densityDpi+" dpi");
            if(window==null)return;
            int requested=window.getAttributes().preferredDisplayModeId;
            panel.action("Automatic",requested==0?"Selected":"Let Android choose the mode.",()->request(panel,target,0));
            for(Display.Mode candidate:display.getSupportedModes()){
                int id=candidate.getModeId();
                String state=id==requested?"Requested":id==active.getModeId()?"Active":"Supported";
                panel.action(label(candidate),state,()->request(panel,target,id));
            }
            panel.sub("SimpleShell requests the selected mode for this desktop window. Android decides which mode is active.");
        });
    }

    private static Window window(Desk desk){
        if(desk==desk.h.main)return desk.h.getWindow();
        Presentation presentation=desk.h.screens.get(desk.display.getDisplayId());
        return presentation==null?null:presentation.getWindow();
    }

    private static void request(Control panel,Desk target,int id){
        Window window=window(target);
        if(window==null || !target.display.isValid()){panel.d.toast("Display disconnected.");return;}
        WindowManager.LayoutParams params=window.getAttributes();
        params.preferredDisplayModeId=id;
        window.setAttributes(params);
        panel.redraw();
        panel.postDelayed(()->{
            if(panel.isAttachedToWindow()&&panel.onPage("Display "+target.display.getDisplayId()))panel.redraw();
        },800);
    }

    private static String label(Display.Mode mode){
        return String.format(Locale.ROOT,"%d × %d   •   %.2f Hz",
                mode.getPhysicalWidth(),mode.getPhysicalHeight(),mode.getRefreshRate());
    }

    private static String summary(Home home){
        int count=0;
        for(Desk desk:home.desks)for(Desk.Pane pane:desk.panes)if(pane.body instanceof AppPanel){
            AppPanel app=(AppPanel)pane.body;
            if(app.display!=null&&!app.released)count++;
        }
        return count+" active private "+(count==1?"display":"displays");
    }

    static void hosted(Control panel){
        panel.route("Hosted App Displays",ControlCatalog.GROUPS[4],()->{
            panel.sub("Each hosted app renders to a private display inside its own desktop window.");
            panel.action("Rendering quality",panel.h.p.getInt("hostScale",160)+"% maximum scale",()->choices(panel,true));
            int dpi=panel.h.p.getInt("hostDpi",0);
            panel.action("Rendering density",dpi==0?"Automatic":dpi+" dpi",()->choices(panel,false));
            panel.sub(summary(panel.h));
            for(Desk desk:panel.h.desks)for(Desk.Pane pane:desk.panes)if(pane.body instanceof AppPanel){
                AppPanel app=(AppPanel)pane.body;
                if(app.display==null||app.released)continue;
                panel.action(app.target.title,"Private display "+app.displayId+"   •   "+app.width+" × "+app.height
                        +" px   •   "+app.dpi+" dpi",pane::focusPane);
            }
            panel.body.addView(panel.d.button("Refresh",panel::redraw));
        });
    }

    private static void choices(Control panel,boolean scale){
        Desk desk=panel.d;
        LinearLayout list=desk.row(true);
        String key=scale?"hostScale":"hostDpi";
        for(int value:scale?new int[]{75,100,125,160}:new int[]{0,120,160,200,240,320,420}){
            String label=scale?value+"%":value==0?"Automatic":value+" dpi";
            list.addView(desk.menuOption(label,android.R.drawable.ic_menu_view,()->{
                desk.hideSheet();
                panel.h.p.edit().putInt(key,value).apply();
                for(Desk display:panel.h.desks)for(Desk.Pane pane:display.panes)
                    if(pane.body instanceof AppPanel)((AppPanel)pane.body).resizeDisplay();
                panel.redraw();
            }));
        }
        desk.sheet(scale?"Rendering quality":"Rendering density",list,"Close",null);
    }
}
