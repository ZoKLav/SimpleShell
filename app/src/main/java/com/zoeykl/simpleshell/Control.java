package com.zoeykl.simpleshell;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Control extends LinearLayout {
    final Desk d;
    final Home h;
    final String[] topics={"Display","App hosting","File Explorer Options","Home and startup","Android integration","Administrative tools","Personalization","Programs and Features"};
    final LinearLayout nav,body;
    final ScrollView scroll,sidebar;
    final LinearLayout compactBar;
    int selected;
    Control(Desk desk){
        super(desk.c);d=desk;h=d.h;
        nav=d.row(true);body=d.row(true);scroll=d.scroll(body);
        nav.setBackground(new Glass(Glass.BAR,dp(6)));
        nav.setPadding(dp(7),dp(12),dp(7),dp(12));
        body.setPadding(dp(17),dp(14),dp(17),dp(17));
        sidebar=d.scroll(nav);
        addView(sidebar,dp(186),-1);
        LinearLayout screen=d.row(true);
        addView(screen,d.flex());
        compactBar=d.row(false);
        compactBar.setBackground(new Glass(Glass.BAR,dp(4)));
        compactBar.addView(d.button("Control Panel Home",this::home),d.flex());
        compactBar.addView(d.center("Categories",this::categories),dp(94),-1);
        compactBar.setVisibility(GONE);
        screen.addView(compactBar,-1,dp(43));
        screen.addView(scroll,d.fill());
        TextView brand=d.label("SimpleShell",19);brand.setTypeface(Typeface.DEFAULT_BOLD);nav.addView(brand,-1,dp(48));
        nav.addView(d.button("Control Panel Home",this::home),-1,dp(44));
        for(int i=0;i<topics.length;i++){
            int page=i;
            TextView tab=d.button(topics[i],()->showPage(page));tab.setTextSize(15);
            nav.addView(tab,-1,dp(46));
        }
        nav.addView(d.label("Version 0.15",12));home();
    }
    @Override protected void onMeasure(int width,int height){
        boolean narrow=MeasureSpec.getSize(width)<dp(620);
        sidebar.setVisibility(narrow?GONE:VISIBLE);
        compactBar.setVisibility(narrow?VISIBLE:GONE);
        super.onMeasure(width,height);
    }
    private void categories(){
        LinearLayout list=d.row(true);
        for(int i=0;i<topics.length;i++){
            int index=i;
            list.addView(d.button(topics[i],()->{d.hideSheet();showPage(index);}));
        }
        d.sheet("Control Panel categories",list,"Close",null);
    }
    int dp(int n){return d.dp(n);}
    void sub(String text){
        TextView t=d.label(text,14);t.setTextColor(0xffcbbfc3);t.setPadding(dp(6),dp(4),dp(6),dp(11));body.addView(t);
    }
    void action(String name,String detail,Runnable job){
        LinearLayout line=d.row(false);line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBackground(new Glass(Glass.WELL,dp(6)));line.setPadding(dp(7),dp(7),dp(6),dp(7));
        LinearLayout text=d.row(true);
        TextView caption=d.label(name,16);caption.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(caption);TextView hint=d.label(detail,13);hint.setTextColor(0xffcbbfc3);text.addView(hint);
        line.addView(text,new LayoutParams(0,-2,1));
        TextView arrow=d.center("›",job);arrow.setTextSize(24);arrow.setTextColor(0xffffa4b2);
        line.addView(arrow,dp(40),dp(40));line.setOnClickListener(v->job.run());
        line.setFocusable(true);line.setOnHoverListener((v,e)->{v.setBackground(new Glass(e.getActionMasked()==MotionEvent.ACTION_HOVER_EXIT?Glass.WELL:Glass.SELECT,dp(6)));return false;});
        LayoutParams params=new LayoutParams(-1,-2);params.bottomMargin=dp(6);body.addView(line,params);
    }
    void home(){
        selected=-1;
        for(int i=0;i<topics.length;i++)nav.getChildAt(i+2).setBackground(null);
        body.removeAllViews();
        scroll.scrollTo(0,0);
        TextView title=d.label("Control Panel",24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(title);
        new ControlCatalog(this).attach();
    }
    void systemPage(String title,String action,String button){
        selected=-2;
        body.removeAllViews();
        scroll.scrollTo(0,0);
        TextView header=d.label(title,23);header.setTypeface(Typeface.DEFAULT_BOLD);body.addView(header);
        if(Settings.ACTION_DATE_SETTINGS.equals(action))
            action("View calendar","Open the desktop clock and month view.",d.tray::openCalendar);
        action(button,"This setting is managed by Android.",()->d.open(new Intent(action)));
    }
    void managePrograms(){
        body.addView(d.label("Show in Start",16));
        EditText search=new EditText(d.c);
        search.setSingleLine();search.setHint("Filter programs");search.setTextColor(d.ink);
        body.addView(search);
        LinearLayout results=d.row(true);
        body.addView(results);
        Runnable rebuild=()->{
            results.removeAllViews();
            String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for(Program app:h.apps){
                if(!(app.title+" "+app.packageName()).toLowerCase(Locale.ROOT).contains(query))continue;
                CheckBox show=new CheckBox(d.c);
                show.setText(app.title);
                show.setTextColor(d.ink);
                show.setChecked(!h.p.getStringSet("hiddenPrograms",Collections.emptySet()).contains(app.key));
                show.setOnCheckedChangeListener((button,on)->h.toggle("hiddenPrograms",app.key,!on));
                results.addView(show,-1,dp(44));
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){rebuild.run();}
        });
        rebuild.run();
    }
    private void fileOption(String title,String key,boolean defaultValue){
        boolean on=h.p.getBoolean(key,defaultValue);
        action(title,on?"On":"Off",()->{
            h.p.edit().putBoolean(key,!on).apply();
            for(Desk desk:h.desks)for(Desk.Pane pane:desk.panes)
                if(pane.body instanceof Explorer)((Explorer)pane.body).applyFolderOptions();
            showPage(2);
        });
    }
    void showPage(int page){
        selected=page;
        for(int i=0;i<topics.length;i++)nav.getChildAt(i+2).setBackground(i==page?new Glass(Glass.SELECT,dp(6)):null);
        body.removeAllViews();scroll.scrollTo(0,0);
        TextView title=d.label(topics[page],23);title.setTypeface(Typeface.DEFAULT_BOLD);body.addView(title);
        switch(page){
        case 0:
            sub("Display "+d.display.getDisplayId()+"    •    "+d.getWidth()+" × "+d.getHeight()+" px    •    "+getResources().getDisplayMetrics().densityDpi+" dpi");
            boolean extend=h.p.getBoolean("extend",true);
            action("Extend desktop    "+(extend?"On":"Off"),"Use additional public displays when connected.",()->{
                h.p.edit().putBoolean("extend",!extend).apply();h.sync();showPage(0);
            });
            action("Desktop widgets","Add a widget to the primary desktop.",h::pick);
            action("Notifications","Open notification access and listener status.",()->showPage(4));
            action("SimpleFiles","Browse folders in the desktop file manager.",d::files);break;
        case 1:
            sub("Apps open inside SimpleShell by default. Third-party hosting requires device support and root. Use Open externally at the far left of an app window’s title bar or from the app menu.");
            action("Diagnostic log","View and copy recent Start, launch and root events.",()->h.diagnostics.show(d));
            action("Launch details","View the latest app, launch method and errors.",()->d.info("Application launch",h.lastLaunch));
            action("Reset app access","Close hosted windows and ask again before using root.",()->d.ask("Close hosted apps?","Unsaved changes may be lost.","Reset",()->{
                h.p.edit().remove("panelAccess").apply();
                for(Desk current:h.desks)for(Desk.Pane w:new ArrayList<>(current.panes))if(w.body instanceof AppPanel)w.close();
                d.toast("Root consent reset.");
            }));
            action("File access","Choose shared storage access for the desktop file manager.",()->Explorer.access(d));break;
        case 2:
            fileOption("Show hidden dot files","filesShowHidden",true);
            fileOption("Show file extensions","filesExtensions",true);
            fileOption("Single-click to open","filesSingleClick",false);
            sub("Choose a folder and document color. The glass frame stays the same.");
            for(boolean dark:new boolean[]{true,false})for(Appearance.Palette palette:h.theme.presets(dark)){
                LinearLayout item=d.row(false);item.setGravity(Gravity.CENTER_VERTICAL);
                boolean active=dark==h.theme.dark&&palette.id.equals(h.theme.selected(dark));
                item.setBackground(new Glass(active?Glass.SELECT:Glass.WELL,dp(5)));
                for(int i=5;i<=6;i++){
                    ImageView v=new ImageView(d.c);v.setImageDrawable(new FileIcon(i==5,"txt",palette.colors[i]));
                    v.setPadding(dp(5),dp(5),dp(5),dp(5));item.addView(v,dp(43),dp(43));
                }
                item.addView(d.label(palette.label+"   ·   "+(dark?"Dark":"Light")+(active?"   ✓":""),15),d.flex());
                item.setOnClickListener(v->{
                    h.theme.selectPreset(dark,palette.id);h.p.edit().putBoolean("dark",dark).apply();h.theme=new Appearance(h);
                    for(Desk desk:h.desks){desk.icons();for(Desk.Pane p:desk.panes)if(p.body instanceof Explorer)((Explorer)p.body).render();}
                    showPage(2);
                });
                LayoutParams params=new LayoutParams(-1,dp(49));params.bottomMargin=dp(5);body.addView(item,params);
            }break;
        case 3:
            sub("Select your default Home app through Android. Changing system Home is separate from in-shell windows.");
            action("Android Home chooser","Request the Home role through Android.",h::requestHome);
            boolean boot=h.p.getBoolean("boot",false);
            action("Launch at boot    "+(boot?"On":"Off"),"Request root to open the desktop after startup.",()->{
                Runnable toggle=()->{
                    h.getPackageManager().setComponentEnabledSetting(new ComponentName(h,Startup.class),boot?PackageManager.COMPONENT_ENABLED_STATE_DISABLED:PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
                    h.p.edit().putBoolean("boot",!boot).apply();showPage(3);
                };
                if(boot)toggle.run();else d.confirm("Start SimpleShell via root after each boot?",toggle);
            });
            for(boolean restore:new boolean[]{false,true}){
                String name=restore?"Restore saved Home":"Set Android Home via root";
                action(name,"Change the Android default for this user.",()->d.confirm(name+"? This may affect startup.",()->h.runRoot(()->Privileged.home(h,restore))));
            }
            break;
        case 4:
            Integration.setup(this);break;
        case 6:
            Personalization.controls(this);break;
        case 7:
            managePrograms();break;
        default:
            action("Task Manager","View running apps, memory, storage, network and process information.",()->TaskWindow.open(d));
            sub("These root commands apply to Android tasks outside the desktop.");
            action("List task IDs","Read the current task list.",()->h.runRoot(Privileged::tasks));
            EditText id=new EditText(d.c);id.setHint("Task ID");id.setHintTextColor(0xffcbbfc3);id.setTextColor(d.ink);id.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);body.addView(id);
            for(int i=0;i<3;i++){
                int k=i;
                action(new String[]{"Snap left","Snap right","Expand"}[k],"Request new bounds for the specified task.",()->{
                    try{
                        int task=Integer.parseInt(id.getText().toString());
                        Rect r=new Rect(k==1?d.getWidth()/2:0,0,k==0?d.getWidth()/2:d.getWidth(),d.layer.getHeight());
                        d.confirm("Resize Android task "+task+"?",()->h.runRoot(()->Privileged.resize(task,r)));
                    }catch(NumberFormatException e){d.toast("Enter a task ID.");}
                });
            }
        }
    }
}
