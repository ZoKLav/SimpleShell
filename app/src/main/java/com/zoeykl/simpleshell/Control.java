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
    final Map<String,TextView> navigation=new LinkedHashMap<>();
    final TextView backButton,forwardButton,breadcrumb;
    final ArrayDeque<Page> back=new ArrayDeque<>(),forward=new ArrayDeque<>();
    final ControlCatalog catalog;
    Page current;

    private static final class Page {
        final String title,category;
        final Runnable content;
        int scrollY;
        Page(String title,String category,Runnable content){
            this.title=title;this.category=category;this.content=content;
        }
    }
    int selected;
    Control(Desk desk){
        super(desk.c);d=desk;h=d.h;
        setOrientation(VERTICAL);
        catalog=new ControlCatalog(this);
        LinearLayout tools=d.row(false);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(dp(4),dp(4),dp(4),dp(4));
        tools.setBackground(new Glass(Glass.WELL,dp(8)));
        backButton=ControlChrome.button(d,"‹",this::backPage);
        backButton.setTextSize(26);backButton.setContentDescription("Back");
        forwardButton=ControlChrome.button(d,"›",()->history(forward,back));
        forwardButton.setTextSize(26);forwardButton.setContentDescription("Forward");
        tools.addView(backButton,toolbarSlot(48));tools.addView(forwardButton,toolbarSlot(48));
        breadcrumb=d.button("Control Panel",this::breadcrumbMenu);
        ControlChrome.background(d,breadcrumb,Glass.ROW,false);
        breadcrumb.setContentDescription("Control Panel location");
        LayoutParams address=new LayoutParams(0,dp(48),1);
        address.setMargins(dp(2),0,dp(2),0);
        tools.addView(breadcrumb,address);
        TextView find=ControlChrome.button(d,"Search",()->d.edit("Search Control Panel","",catalog::search));
        tools.addView(find,toolbarSlot(69));
        addView(tools,-1,dp(56));

        LinearLayout workspace=d.row(false);
        addView(workspace,d.fill());
        nav=d.row(true);body=d.row(true);scroll=d.scroll(body);
        nav.setPadding(dp(5),dp(4),dp(5),dp(8));
        nav.setBackground(new Glass(Glass.WELL,dp(8)));
        body.setPadding(dp(8),dp(8),dp(8),dp(12));
        sidebar=d.scroll(nav);
        sidebar.setFillViewport(true);
        LayoutParams rail=new LayoutParams(dp(174),-1);
        rail.setMargins(dp(3),dp(6),0,dp(5));
        workspace.addView(sidebar,rail);
        workspace.addView(scroll,d.flex());
        addNavigation("Control Panel",this::home);
        addNavigation("All Control Panel Items",catalog::allItems);
        for(String group:ControlCatalog.GROUPS)addNavigation(group,()->catalog.category(group));
        home();
    }

    private LayoutParams toolbarSlot(int width){
        LayoutParams params=new LayoutParams(dp(width),dp(48));
        params.setMargins(dp(2),0,dp(2),0);
        return params;
    }

    private void addNavigation(String label,Runnable action){
        TextView button=ControlChrome.button(d,label,action);
        button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        button.setPadding(dp(8),dp(5),dp(6),dp(5));
        navigation.put(label,button);
        LayoutParams params=new LayoutParams(-1,-2);
        params.bottomMargin=dp(4);
        nav.addView(button,params);
    }

    @Override protected void onMeasure(int width,int height){
        sidebar.setVisibility(MeasureSpec.getSize(width)<dp(650)?GONE:VISIBLE);
        super.onMeasure(width,height);
    }

    int contentWidth(){
        int width=getWidth()>0?getWidth():Math.min(d.getWidth(),dp(880));
        return width-(width>=dp(650)?dp(177):0)-dp(16);
    }
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
        super.onSizeChanged(width,height,oldWidth,oldHeight);
        if(width!=oldWidth&&current!=null&&current.category==null)
            post(()->{if(current!=null&&current.category==null)redraw();});
    }
    private void breadcrumbMenu(){
        ShellMenu locations=new ShellMenu(d,breadcrumb,"Control Panel");
        locations.item(android.R.drawable.ic_menu_preferences,"Control Panel Home",this::home);
        locations.item(android.R.drawable.ic_menu_agenda,"All Control Panel Items",catalog::allItems);
        locations.divider();
        for(String category:ControlCatalog.GROUPS)
            locations.item(ControlCatalog.icon(category),category,()->catalog.category(category));
        locations.show();
    }
    void route(String title,String category,Runnable content){
        if(current!=null){
            current.scrollY=scroll.getScrollY();
            if(current.title.equals(title)&&Objects.equals(current.category,category)){
                Page replacement=new Page(title,category,content);
                replacement.scrollY=current.scrollY;
                draw(replacement);
                return;
            }
            back.push(current);
            forward.clear();
        }
        draw(new Page(title,category,content));
    }
    void backPage(){history(back,forward);}
    private void history(ArrayDeque<Page> from,ArrayDeque<Page> to){
        if(from.isEmpty())return;
        current.scrollY=scroll.getScrollY();
        to.push(current);
        draw(from.pop());
    }
    boolean onPage(String title){return current!=null&&current.title.equals(title);}
    void redraw(){
        if(current==null)return;
        current.scrollY=scroll.getScrollY();
        draw(current);
    }
    private void draw(Page page){
        current=page;
        selected=-1;
        body.removeAllViews();
        String location=page.category==null?page.title:page.category+"  ›  "+page.title;
        breadcrumb.setText(location+"  ⌄");
        breadcrumb.setContentDescription("Control Panel location, "+location);
        backButton.setEnabled(!back.isEmpty());backButton.setAlpha(back.isEmpty()?.55f:1f);
        forwardButton.setEnabled(!forward.isEmpty());forwardButton.setAlpha(forward.isEmpty()?.55f:1f);
        String active=page.category==null?page.title:page.category;
        for(Map.Entry<String,TextView> link:navigation.entrySet()){
            boolean selected=link.getKey().equals(active);
            link.getValue().setSelected(selected);
            ControlChrome.background(d,link.getValue(),Glass.ROW,selected);
        }
        LinearLayout title=ControlChrome.heading(d,page.title,page.category,ControlCatalog.icon(active),
                ControlChrome.badgeColor(d));
        LayoutParams banner=new LayoutParams(-1,-2);
        banner.bottomMargin=dp(8);
        body.addView(title,banner);
        page.content.run();
        scroll.post(()->{if(current==page)scroll.scrollTo(0,page.scrollY);});
    }
    int dp(int n){return d.dp(n);}
    void sub(String text){
        TextView t=d.label(text,14);t.setTextColor(0xffccc8cc);t.setPadding(dp(6),dp(4),dp(6),dp(11));body.addView(t);
    }
    void action(String name,String detail,Runnable job){
        LinearLayout item=ControlChrome.entry(d,name,detail,0,0,false,Glass.ROW,job);
        LayoutParams placement=new LayoutParams(-1,-2);
        placement.bottomMargin=dp(6);
        body.addView(item,placement);
    }
    void choice(String name,String detail,boolean value,java.util.function.Consumer<Boolean> update){
        LinearLayout line=d.row(false);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(54));
        line.setPadding(dp(8),dp(4),dp(10),dp(4));
        line.setBackground(new Glass(Glass.ROW,dp(7)));
        LinearLayout copy=d.row(true);
        TextView title=d.label(name,15);title.setTypeface(Typeface.DEFAULT_BOLD);
        copy.addView(title);
        if(detail!=null)copy.addView(d.label(detail,12));
        line.addView(copy,new LayoutParams(0,-2,1));
        Switch toggle=new Switch(d.c);
        toggle.setMinHeight(dp(48));toggle.setMinWidth(dp(64));
        toggle.setContentDescription(name);
        toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff5eaf2));
        int[][] states={{android.R.attr.state_checked},{}};
        int[] colors={Glass.tint(0xffe06283),0xff776772};
        toggle.setTrackTintList(new android.content.res.ColorStateList(states,colors));
        toggle.setChecked(value);
        toggle.setOnCheckedChangeListener((button,checked)->update.accept(checked));
        line.addView(toggle,-2,-2);
        line.setOnClickListener(v->toggle.toggle());
        LayoutParams placement=new LayoutParams(-1,-2);placement.bottomMargin=dp(6);
        body.addView(line,placement);
    }
    void home(){catalog.home();}
    void systemPage(String title,String category,String setting){
        route(title,category,()->systemLink(title,setting));
    }
    void systemLink(String label,String setting){
        Intent intent=new Intent(setting);
        boolean available=intent.resolveActivity(h.getPackageManager())!=null;
        action(label,available?"Managed by Android":"Open Android Settings",()->d.open(
                available?intent:new Intent(Settings.ACTION_SETTINGS)));
    }
    void managePrograms(){
        systemLink("Android installed apps",Settings.ACTION_APPLICATION_SETTINGS);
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
        choice(title,null,on,value->{
            h.p.edit().putBoolean(key,value).apply();
            for(Desk desk:h.desks)for(Desk.Pane pane:desk.panes)
                if(pane.body instanceof Explorer)((Explorer)pane.body).applyFolderOptions();
            showPage(2);
        });
    }
    void showPage(int page){
        route(topics[page],ControlCatalog.GROUPS[new int[]{4,0,4,0,6,0,4,3}[page]],()->content(page));
    }
    private void content(int page){
        selected=page;
        switch(page){
        case 0:
            DisplaySettings.attach(this);break;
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
            boolean independent=h.p.getBoolean("separateFileIconPalette",false);
            action("Follow desktop accent",independent?"Use the desktop color for folder and document icons.":"On",()->{
                h.p.edit().remove("separateFileIconPalette").apply();
                Personalization.apply(h);redraw();
            });
            sub("File icon palettes");
            for(boolean dark:new boolean[]{true,false})for(Appearance.Palette palette:h.theme.presets(dark)){
                LinearLayout item=d.row(false);item.setGravity(Gravity.CENTER_VERTICAL);
                boolean active=independent&&dark==h.theme.dark&&palette.id.equals(h.theme.selected(dark));
                item.setBackground(new Glass(active?Glass.ROW_ACTIVE:Glass.ROW,dp(5)));
                for(int i=5;i<=6;i++){
                    ImageView v=new ImageView(d.c);v.setImageDrawable(new FileIcon(i==5,"txt",palette.colors[i]));
                    v.setPadding(dp(5),dp(5),dp(5),dp(5));item.addView(v,dp(43),dp(43));
                }
                item.addView(d.label(palette.label+"   ·   "+(dark?"Dark":"Light")+(active?"   ✓":""),15),d.flex());
                item.setOnClickListener(v->{
                    h.theme.selectPreset(dark,palette.id);h.p.edit().putBoolean("dark",dark).putBoolean("separateFileIconPalette",true).apply();h.theme=new Appearance(h);
                    Personalization.apply(h);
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
            EditText id=new EditText(d.c);id.setHint("Task ID");id.setHintTextColor(0xffccc8cc);id.setTextColor(d.ink);id.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);body.addView(id);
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
