package com.zoeykl.simpleshell;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.service.notification.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;

final class Desk extends FrameLayout {
    static final int F=-1,W=-2;
    static final String FILES="com.zoeykl.SimpleFiles";
    final Home h;
    final Context c;
    final Display display;
    final FrameLayout layer;
    final DesktopLayout desktop;
    final SnapGuide guide;
    final LinearLayout tasks,pins,bar;
    final Tray tray;
    final List<Pane> panes=new ArrayList<>();
    final int ink,paper,accent,base;
    View menu;
    int menuX,menuY;
    private long menuPointTime=-1;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int units(int n){return Math.round(n/getResources().getDisplayMetrics().density);}
    LinearLayout row(boolean vertical){
        LinearLayout v=new LinearLayout(c);
        v.setOrientation(vertical?1:0);
        return v;
    }
    LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,F,1);}
    LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(F,0,1);}
    StartOrb orb;
    TextView label(String s,int size){
        TextView t=new TextView(c);t.setText(s);t.setTextColor(ink);t.setTextSize(size);t.setShadowLayer(dp(2),0,dp(1),0xc0001023);
        t.setPadding(dp(8),dp(3),dp(8),dp(3));t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView button(String s,Runnable r){
        TextView t=label(s,14);t.setMinHeight(dp(40));t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        t.setFocusable(true);
        t.setOnClickListener(v->r.run());
        StateListDrawable bg=new StateListDrawable();
        for(int state:new int[]{android.R.attr.state_pressed,android.R.attr.state_hovered,android.R.attr.state_focused})
            bg.addState(new int[]{state},new Glass(Glass.SELECT,dp(5)));
        bg.addState(new int[0],new ColorDrawable(0));
        t.setBackground(bg);return t;
    }
    TextView center(String s,Runnable r){
        TextView t=button(s,r);t.setGravity(Gravity.CENTER);return t;
    }
    ScrollView scroll(View v){ScrollView s=new ScrollView(c);s.addView(v);return s;}
    Desk(Home home,Context context,Display screen){
        super(context); h=home;c=context;display=screen;
        ink=0xfff4f3f4;paper=0xff28272a;accent=h.theme.color("accent");base=0xff1d1b1e;
        updateWallpaper();
        desktop=new DesktopLayout(this);
        LayoutParams area=new LayoutParams(F,F);area.bottomMargin=barHeight();
        addView(desktop,area);
        layer=new FrameLayout(c);addView(layer,new LayoutParams(area));
        guide=new SnapGuide(this);addView(guide,new LayoutParams(area));
        bar=row(false);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setBackground(new Glass(Glass.BAR,0));
        orb=new StartOrb(this);bar.addView(orb,barHeight(),barHeight());
        HorizontalScrollView strip=new HorizontalScrollView(c);
        LinearLayout inner=row(false);pins=row(false);tasks=row(false);
        inner.addView(pins,W,F);inner.addView(tasks,W,F);strip.addView(inner,W,F);
        bar.addView(strip,flex());
        tray=new Tray(this);
        bar.addView(tray,W,F);
        bar.setOnContextClickListener(v->{taskbarMenu(v);return true;});
        bar.setOnLongClickListener(v->{taskbarMenu(v);return true;});
        TextView edge=center("",this::showDesktop);edge.setBackground(new Glass(Glass.BAR,dp(2)));bar.addView(edge,dp(16),F);
        addView(bar,new LayoutParams(F,barHeight(),Gravity.BOTTOM));
        if(h.main==null)post(()->{for(String id:h.p.getStringSet("widgets",Collections.emptySet()))widget(Integer.parseInt(id));});
    }
    int barHeight(){
        int size=Math.max(0,Math.min(2,h.p.getInt("taskbarHeight",1)));
        return dp(new int[]{41,50,61}[size]);
    }
    int iconWidth(){return new int[]{76,94,112}[Math.max(0,Math.min(2,h.p.getInt("iconSize",1)))];}
    void updateWallpaper(){
        setBackground(h.wallpaper==null?new Glass(Glass.WALL,0):Personalization.wallpaper(h.wallpaper,Personalization.fit(h.p)));
    }
    void applyPreferences(){
        dismissMenu();
        updateWallpaper();
        for(View item:new View[]{desktop,layer,guide}){
            LayoutParams area=(LayoutParams)item.getLayoutParams();
            area.bottomMargin=barHeight();item.setLayoutParams(area);
        }
        LayoutParams settings=(LayoutParams)bar.getLayoutParams();
        settings.height=barHeight();bar.setLayoutParams(settings);
        orb.setLayoutParams(new LinearLayout.LayoutParams(barHeight(),barHeight()));
        icons();tray.refresh();redraw(this);
        for(Pane pane:panes)pane.updateChrome();
        post(()->{for(Pane pane:panes)pane.fit();});
    }
    private void redraw(View view){
        view.invalidate();
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)redraw(group.getChildAt(i));
        }
    }
    protected void onSizeChanged(int w,int y,int old,int prior){
        super.onSizeChanged(w,y,old,prior);
        post(()->{dismissMenu();icons();for(Pane v:panes)v.fit();});
    }
    void status(){tray.refresh();}
    ComponentName name(Program a){return a.component;}
    String title(Program a){return a.title;}
    Drawable icon(Program a){return a.icon(h.getPackageManager());}
    TextView decorate(TextView t,Drawable image,boolean tile){
        int size=dp(tile?Math.round(iconWidth()*.41f):25);
        if(image!=null)image.setBounds(0,0,size,size);
        t.setCompoundDrawables(tile?null:image,tile?image:null,null,null);
        t.setCompoundDrawablePadding(dp(5));
        if(tile){
            t.setTextColor(Color.WHITE);t.setTextSize(13);t.setShadowLayer(4,1,2,Color.BLACK);
            t.setSingleLine(false);t.setMaxLines(2);t.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        }
        return t;
    }
    boolean has(String key,Program a){return h.p.getStringSet(key,Collections.emptySet()).contains(a.key);}
    void icons(){
        if(menu instanceof FrameLayout && ((FrameLayout)menu).getChildAt(0) instanceof Programs)((Programs)((FrameLayout)menu).getChildAt(0)).filter();
        desktop.refresh();pins.removeAllViews();
        pins.addView(decorate(center("",this::files),new FileIcon(true,"",h),false),dp(46),F);
        for(Program a:h.apps){
            if(has("pins",a)){TextView t=appButton(a,false);t.setText("");t.setTooltipText(title(a));pins.addView(t,dp(46),F);}
        }
    }
    TextView appButton(Program a,boolean tile){
        TextView t=decorate(button(title(a),()->launch(a)),icon(a),tile);
        t.setOnLongClickListener(v->{options(a,v);return true;});
        t.setOnContextClickListener(v->{options(a,v);return true;});
        return t;
    }
    void options(Program app,View anchor){
        ShellMenu options=new ShellMenu(this,anchor,title(app));
        options.item(android.R.drawable.ic_menu_view,"Open inside SimpleShell",()->launch(app));
        if(!app.internalBrowser())options.item(android.R.drawable.ic_menu_directions,"Open externally",()->openExternally(app));
        options.divider();
        boolean onDesktop=has("desktop",app),pinned=has("pins",app);
        options.item(android.R.drawable.ic_menu_add,onDesktop?"Remove desktop shortcut":"Add to desktop",
                ()->h.toggle("desktop",app.key,!onDesktop));
        options.item(android.R.drawable.ic_menu_set_as,pinned?"Unpin from taskbar":"Pin to taskbar",
                ()->h.toggle("pins",app.key,!pinned));
        if(!app.internalBrowser()){
            options.divider();
            options.item(android.R.drawable.ic_menu_info_details,"App information",()->open(
                    new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+app.packageName()))));
        }
        options.show();
    }
    private void taskbarMenu(View anchor){
        ShellMenu actions=new ShellMenu(this,anchor,"Taskbar");
        actions.item(android.R.drawable.ic_menu_manage,"Task Manager",()->TaskWindow.open(this));
        actions.item(android.R.drawable.ic_menu_preferences,"Taskbar and Start settings",()->Personalization.appearance(control()));
        actions.show();
    }
    private void rememberMenuPoint(MotionEvent event){
        menuX=(int)event.getX();menuY=(int)event.getY();
        menuPointTime=event.getEventTime();
    }
    boolean hasMenuPoint(int left,int top,int width,int height){
        return menuPointTime>=0&&SystemClock.uptimeMillis()-menuPointTime<2000
                &&menuX>=left&&menuX<left+width&&menuY>=top&&menuY<top+height;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN)rememberMenuPoint(event);
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_BUTTON_PRESS)rememberMenuPoint(event);
        return super.dispatchGenericMotionEvent(event);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(menu!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ESCAPE&&event.getAction()==KeyEvent.ACTION_DOWN)
            return dismissMenu();
        return super.dispatchKeyEvent(event);
    }
    void launch(Program a){
        h.log("Launch",name(a).flattenToShortString()+" • "+a.route.getAction());
        String id=a.key;
        ArrayList<String> recent=new ArrayList<>(Arrays.asList(h.p.getString("recent","").split(",")));
        recent.remove(id);recent.add(0,id);
        h.p.edit().putString("recent",TextUtils.join(",",recent.subList(0,Math.min(10,recent.size())))).apply();
        if(FILES.equals(a.packageName())){files();return;}
        if("com.zoeykl.simplegallery".equals(a.packageName())){GalleryBrowser.open(this);return;}
        if("com.zoeykl.simpleplayer".equals(a.packageName())){PlayerPane.open(this);return;}
        if(a.internalBrowser()){BrowserPane.open(this);return;}
        embed(a);
    }
    void launchAndroidSettings(){
        for(Program program:h.apps){
            if(Program.SETTINGS_KEY.equals(program.key)){
                launch(program);
                return;
            }
        }
        ask("Open Android settings?","No embedded Settings target is available.","Open outside",()->open(new Intent(Settings.ACTION_SETTINGS)));
    }
    void open(Intent i){
        dismissMenu();
        try{
            ActivityOptions o=ActivityOptions.makeBasic();
            if(display.getDisplayId()!=Display.DEFAULT_DISPLAY)o.setLaunchDisplayId(display.getDisplayId());
            
            h.startActivity(i,o.toBundle());
            h.log("Android UI","Started "+(i.getComponent()==null?i.getAction():i.getComponent().flattenToShortString()));
        }catch(Exception e){h.log("Android UI",e.getClass().getSimpleName());h.say("Could not open on this display. "+e.getMessage());}
    }
    boolean openExternally(Program target) {
        dismissMenu();
        Intent intent=target.launchIntent();
        ActivityOptions options=ActivityOptions.makeBasic();
        options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
        try {
            h.startActivity(intent,options.toBundle());
            h.log("Android UI","External launch requested for "+target.component.flattenToShortString());
            return true;
        } catch (RuntimeException error) {
            h.log("Android UI","External launch failed for "+target.component.flattenToShortString()+" • "+error);
            toast("Could not open "+target.title+" externally.");
            return false;
        }
    }
    void files(){Explorer.open(this);}
    void embed(Program target){
        ComponentName component=target.component;
        dismissMenu();
        for(Pane window:new ArrayList<>(panes)){
            if(window.body instanceof AppPanel){
                AppPanel app=(AppPanel)window.body;
                if(component.equals(app.component)){
                    if(!app.released){window.focusPane();return;}
                    window.close();
                }
            }
        }
        if(!h.p.getBoolean("panelAccess",false)){
            ask("Open inside SimpleShell?","Third-party windows use an Android virtual display. SimpleShell needs su for privileged placement and input forwarding. You can revoke consent in Control Panel.","Use root",()->{
                h.p.edit().putBoolean("panelAccess",true).apply();
                h.log("Launch","Root display approved");
                embed(target);
            });
            return;
        }
        AppPanel app=new AppPanel(this,target);
        int w=Math.min(960,units(layer.getWidth())*84/100),ht=Math.min(710,units(layer.getHeight())*88/100);
        if(target.prefersLandscape())ht=Math.min(ht,w*9/16+h.p.getInt("titleHeight",38)+28);
        Pane win=pane(target.title,app,w,ht,-1);
        int offset=dp((panes.size()-1)%4*16);
        win.place((layer.getWidth()-win.w)/2+offset,(layer.getHeight()-win.ySize)/2+offset,win.w,win.ySize);
    }
    boolean dismissMenu(){if(menu==null)return false;removeView(menu);menu=null;orb.setSelected(false);return true;}
    void popup(View content,int width,int height){popup(content,width,height,Gravity.START);}
    void popup(View content,int width,int height,int side){
        dismissMenu();
        FrameLayout shade=new FrameLayout(c);menu=shade;shade.setOnClickListener(v->dismissMenu());
        content.setClickable(true);content.setBackground(new Glass(Glass.PANEL,dp(10)));
        content.setPadding(dp(7),dp(7),dp(7),dp(7));
        shade.addView(content,new LayoutParams(Math.min(dp(width),getWidth()),Math.min(dp(height),layer.getHeight()),Gravity.BOTTOM|side));
        LayoutParams params=new LayoutParams(F,F);params.bottomMargin=barHeight();addView(shade,params);
    }
    void start(){
        if(dismissMenu())return;
        h.log("Start","Menu opened on display "+display.getDisplayId());
        Programs programs=new Programs(this);
        popup(programs,454,509);
        programs.requestFocus();
        orb.setSelected(true);
    }
    private View notificationPanel;
    private String noticeFilter;
    private boolean noticeOpen(){return menu instanceof FrameLayout&&((FrameLayout)menu).getChildAt(0)==notificationPanel;}
    void notifications(){notifications(null);}
    void notifications(String filter){
        if(Objects.equals(filter,noticeFilter)&&noticeOpen()){dismissMenu();return;}
        renderNotifications(filter);
    }
    void refreshNoticePopup(){if(noticeOpen())renderNotifications(noticeFilter);}
    private void renderNotifications(String filter){
        noticeFilter=filter;
        LinearLayout shell=row(true);
        LinearLayout header=row(false);
        TextView heading=label("Notifications",17);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(heading,flex());
        ArrayList<String> clearable=new ArrayList<>();
        for(StatusBarNotification item:Notices.items.values())
            if(item.isClearable()&&(filter==null||filter.equals(item.getPackageName())))clearable.add(item.getKey());
        TextView clear=ControlChrome.button(this,filter==null?"Clear all":"Clear list",()->{
            Notices listener=Notices.service;
            if(listener==null||clearable.isEmpty())return;
            try{listener.cancelNotifications(clearable.toArray(new String[0]));}
            catch(RuntimeException e){toast("Android declined the clear request.");}
        });
        clear.setEnabled(Notices.service!=null&&!clearable.isEmpty());
        clear.setAlpha(clear.isEnabled()?1f:.45f);
        header.addView(clear,dp(87),F);
        TextView settings=ControlChrome.button(this,"⚙",()->{dismissMenu();Integration.notificationSettings(this);});
        settings.setContentDescription("Notification settings");
        header.addView(settings,dp(48),F);
        shell.addView(header,F,dp(48));
        LinearLayout list=row(true);
        if(Notices.service==null)list.addView(label("Notification listener disconnected",14));
        List<StatusBarNotification> all=new ArrayList<>(Notices.items.values());
        all.sort(Comparator.comparingLong(StatusBarNotification::getPostTime).reversed());
        int displayed=0;
        for(StatusBarNotification entry:all){
            if(filter!=null&&!filter.equals(entry.getPackageName()))continue;
            displayed++;
            Notification n=entry.getNotification();
            LinearLayout line=row(false);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setBackground(new Glass(Glass.ROW,dp(5)));
            String name=entry.getPackageName();
            Drawable icon=null;
            try{
                android.content.pm.ApplicationInfo app=h.getPackageManager().getApplicationInfo(name,0);
                name=app.loadLabel(h.getPackageManager()).toString();
                icon=app.loadIcon(h.getPackageManager());
            }catch(Exception ignored){}
            ImageView image=new ImageView(c);
            image.setImageDrawable(icon);
            image.setPadding(dp(7),dp(7),dp(7),dp(7));
            line.addView(image,dp(43),dp(43));

            LinearLayout copy=row(true);
            TextView meta=label(name+"   ·   "+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                    .format(new Date(entry.getPostTime())),11);
            meta.setTextColor(0xffd2cdd0);
            copy.addView(meta);
            copy.addView(label(String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TITLE,"")),15));
            CharSequence body=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT,
                    n.extras.getCharSequence(Notification.EXTRA_TEXT,""));
            if(body!=null&&body.length()>0){
                TextView preview=label(body.toString(),13);
                preview.setMaxLines(3);
                preview.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(preview);
            }
            if(n.contentIntent!=null)copy.setOnClickListener(v->{
                dismissMenu();
                try{n.contentIntent.send();}catch(Exception e){h.say(e.toString());}
            });
            line.addView(copy,new LinearLayout.LayoutParams(0,W,1));
            if(entry.isClearable()){
                TextView dismiss=ControlChrome.button(this,"×",()->{
                    try{if(Notices.service!=null)Notices.service.cancelNotification(entry.getKey());}
                    catch(RuntimeException e){toast("Android declined the clear request.");}
                });
                dismiss.setContentDescription("Dismiss notification");
                line.addView(dismiss,dp(48),dp(48));
            }
            LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(F,W);
            gap.bottomMargin=dp(6);
            list.addView(line,gap);
        }
        if(displayed==0&&Notices.service!=null)list.addView(label("No notifications",14));
        shell.addView(scroll(list),fill());
        popup(shell,399,446);
        notificationPanel=shell;
        FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)shell.getLayoutParams();
        params.gravity=Gravity.BOTTOM|Gravity.END;
        shell.setLayoutParams(params);
    }
    View modal,banner;
    void toast(String text){
        if(banner!=null)removeView(banner);
        TextView t=label(text,15);t.setBackground(new Glass(Glass.BAR,dp(7)));
        t.setPadding(dp(17),dp(11),dp(17),dp(11));t.setMaxWidth(dp(490));banner=t;
        LayoutParams b=new LayoutParams(W,W,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        b.bottomMargin=barHeight()+dp(14);addView(t,b);
        postDelayed(()->{removeView(t);if(banner==t)banner=null;},4300);
    }
    boolean hideSheet(){
        if(modal==null)return false;
        View old=modal;modal=null;removeView(old);return true;
    }
    TextView menuOption(String title,Runnable open){
        return menuOption(title,android.R.drawable.ic_menu_more,open);
    }

    TextView menuOption(String title,int resource,Runnable open){
        TextView option=ControlChrome.button(this,title,open);
        option.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        option.setPadding(dp(10),dp(6),dp(10),dp(6));
        option.setCompoundDrawablePadding(dp(9));
        Drawable icon=h.getDrawable(resource).mutate();
        icon.setTint(Glass.tint(0xfff0cbd7));
        LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(F,W);
        placement.bottomMargin=dp(4);
        option.setLayoutParams(placement);
        return decorate(option,icon,false);
    }

    void sheet(String title,View content,String primary,Runnable go){
        sheet(title,content,primary,go,true);
    }

    void sheet(String title,View content,String primary,Runnable go,boolean scrollContent){
        dismissMenu();hideSheet();
        FrameLayout block=new FrameLayout(c);modal=block;
        block.setBackgroundColor(0x65101012);block.setClickable(true);block.setFocusableInTouchMode(true);
        LinearLayout card=new LinearLayout(c){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                if(!scrollContent){
                    int height=Math.min(dp(605),MeasureSpec.getSize(heightSpec));
                    heightSpec=MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY);
                }
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);card.setBackground(new Glass(Glass.PANEL,dp(9)));
        card.setPadding(dp(4),dp(3),dp(4),dp(4));
        LinearLayout cap=row(false);TextView heading=label(title,16);heading.setTypeface(Typeface.DEFAULT_BOLD);
        cap.addView(heading,flex());TextView x=center("×",this::hideSheet);
        x.setContentDescription("Close");
        x.setBackground(new Glass(Glass.CLOSE,dp(4)));cap.addView(x,dp(48),dp(48));card.addView(cap,F,dp(50));
        LinearLayout well=row(true);well.setBackground(new Glass(Glass.WELL,dp(6)));
        well.setPadding(dp(12),dp(12),dp(12),dp(11));
        if(scrollContent)well.addView(scroll(content),new LinearLayout.LayoutParams(F,W,1));
        else well.addView(content,fill());
        LinearLayout actions=row(false);actions.setGravity(Gravity.RIGHT);
        if(go!=null)actions.addView(ControlChrome.button(this,"Cancel",this::hideSheet),dp(94),F);
        TextView ok=center(primary,()->{hideSheet();if(go!=null)go.run();});
        ok.setBackground(new Glass(Glass.ROW_ACTIVE,dp(5)));actions.addView(ok,dp(138),F);
        LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(F,dp(48));footer.topMargin=dp(8);well.addView(actions,footer);
        card.addView(well,scrollContent?new LinearLayout.LayoutParams(F,W,1):fill());
        block.setPadding(dp(12),dp(12),dp(12),dp(12));
        int width=Math.min(dp(scrollContent?500:610),Math.max(1,getWidth()-dp(24)));
        block.addView(card,new LayoutParams(width,scrollContent?W:F,Gravity.CENTER));
        addView(block,new LayoutParams(F,F));block.requestFocus();
    }
    void info(String title,String text){TextView detail=label(text,15);detail.setTextIsSelectable(true);sheet(title,detail,"Close",null);}
    void ask(String title,String msg,String action,Runnable job){sheet(title,label(msg,15),action,job);}
    void edit(String title,String initial,java.util.function.Consumer<String> job){
        EditText input=new EditText(c);input.setSingleLine();input.setTextColor(ink);input.setText(initial);
        input.setSelectAllOnFocus(true);sheet(title,input,"Save",()->job.accept(input.getText().toString()));
        input.requestFocus();
    }
    void confirm(String msg,Runnable job){ask("Administrator access",msg,"Continue",job);}
    void settings(){control();}
    Control control(){
        dismissMenu();
        for(Pane p:panes)if(p.body instanceof Control){p.focusPane();return (Control)p.body;}
        Control control=new Control(this);
        Pane w=pane("Control Panel",control,880,575,-1);
        w.place((layer.getWidth()-w.w)/2,(layer.getHeight()-w.ySize)/2,w.w,w.ySize);
        return control;
    }
    void widget(int id){
        AppWidgetProviderInfo info=h.widgets.getAppWidgetInfo(id);if(info==null)return;
        try{
            AppWidgetHostView view=h.host.createView(c,id,info);
            String key="widget"+id;
            Pane p=pane(info.loadLabel(h.getPackageManager()),view,h.p.getInt(key+"w",Math.max(250,units(info.minWidth))),h.p.getInt(key+"h",Math.max(170,units(info.minHeight)+54)),id);
            p.place(dp(h.p.getInt(key+"x",100)),dp(h.p.getInt(key+"y",14)),p.w,p.ySize);
        }catch(RuntimeException e){h.say(e.toString());}
    }
    Pane pane(String title,View content,int width,int height,int widget){
        dismissMenu();Pane p=new Pane(title,content,width,height,widget);
        panes.add(p);layer.addView(p);p.fit();p.focusPane();return p;
    }
    void back(){
        if(hideSheet()||dismissMenu())return;
        for(int i=layer.getChildCount()-1;i>=0;i--){
            Pane pane=(Pane)layer.getChildAt(i);
            if(pane.widget>=0||pane.getVisibility()!=VISIBLE)continue;
            if(pane.body instanceof Control)((Control)pane.body).backPage();
            else if(pane.body instanceof Explorer)((Explorer)pane.body).backLocation();
            else if(pane.body instanceof AppPanel&&!((AppPanel)pane.body).released)((AppPanel)pane.body).back();
            else if(pane.body instanceof GalleryBrowser)((GalleryBrowser)pane.body).back();
            else if(pane.body instanceof GalleryPane)pane.close();
            else if(pane.body instanceof BrowserPane)((BrowserPane)pane.body).goBack();
            return;
        }
    }
    boolean quickLookKey(){
        if(menu!=null||modal!=null||findFocus() instanceof EditText)return false;
        for(int i=layer.getChildCount()-1;i>=0;i--){
            Pane pane=(Pane)layer.getChildAt(i);
            if(pane.getVisibility()!=VISIBLE||pane.widget>=0)continue;
            if(pane.body instanceof QuickLook&&((QuickLook)pane.body).isQuick()){pane.close();return true;}
            return pane.body instanceof Explorer&&((Explorer)pane.body).quickLook();
        }
        return false;
    }
    boolean routeShortcut(KeyEvent event){
        if(modal!=null||menu!=null||!event.isCtrlPressed())return false;
        for(int i=layer.getChildCount()-1;i>=0;i--){
            Pane pane=(Pane)layer.getChildAt(i);
            if(pane.getVisibility()!=VISIBLE||pane.widget>=0)continue;
            if(pane.body instanceof BrowserPane)return ((BrowserPane)pane.body).shortcut(event);
            if(pane.body instanceof Explorer){
                View focus=findFocus();
                int key=event.getKeyCode();
                if(focus instanceof android.widget.EditText && (key==KeyEvent.KEYCODE_A||key==KeyEvent.KEYCODE_C
                        ||key==KeyEvent.KEYCODE_V||key==KeyEvent.KEYCODE_X))return false;
                return ((Explorer)pane.body).shortcut(event);
            }
            break;
        }
        return false;
    }
    void showDesktop(){
        dismissMenu();for(Pane p:panes)if(p.widget<0)p.minimize();
    }
    void tile(){
        dismissMenu();int n=0;
        for(Pane p:panes)if(p.widget<0)n++;
        if(n==0)return;
        int cols=(int)Math.ceil(Math.sqrt(n)),rows=(n+cols-1)/cols;
        int width=layer.getWidth()/cols,height=layer.getHeight()/rows,i=0;
        for(Pane p:panes)if(p.widget<0){
            p.snapZone=0;p.place(i%cols*width,i/cols*height,width,height);p.focusPane();i++;
        }
    }
    boolean snapShortcut(int key){
        if(!h.p.getBoolean("snapEnabled",true))return false;
        for(int i=layer.getChildCount()-1;i>=0;i--){
            Pane pane=(Pane)layer.getChildAt(i);
            if(pane.getVisibility()!=VISIBLE||pane.widget>=0)continue;
            switch(key){
                case KeyEvent.KEYCODE_DPAD_LEFT:pane.snap(SnapGuide.LEFT);return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:pane.snap(SnapGuide.RIGHT);return true;
                case KeyEvent.KEYCODE_DPAD_UP:pane.snap(SnapGuide.TOP);return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if(pane.snapZone!=0)pane.restore();else pane.minimize();
                    return true;
                default:return false;
            }
        }
        return false;
    }
    final class Pane extends LinearLayout {
        int x,y,w,ySize,widget,snapZone;
        final LinearLayout top;
        final TextView caption,min,maxButton;
        Rect previous;
        TextView task;
        View body;
        Pane(String title,View content,int width,int height,int id){
            super(c);widget=id;body=content;
            setOrientation(VERTICAL);setPadding(dp(3),dp(2),dp(3),0);setClickable(true);
            setBackground(new Glass(Glass.PANEL,dp(8)));
            x=dp(48+panes.size()%6*24);y=dp(18+panes.size()%6*22);w=dp(width);ySize=dp(height);
            top=row(false);
            if(content instanceof AppPanel){
                AppPanel app=(AppPanel)content;
                TextView external=center("↗",()->app.openExternally(this::close));
                external.setTextSize(22);
                external.setContentDescription("Open externally");
                external.setTooltipText("Open externally");
                external.setBackground(new Glass(Glass.BAR,dp(4)));
                top.addView(external,dp(40),F);
                TextView back=center("‹",app::back);back.setTextSize(24);back.setContentDescription("Back");
                top.addView(back,dp(38),F);
                TextView keys=center("⌨",app::type);keys.setContentDescription("Send keystrokes");keys.setTooltipText("Send keystrokes");
                top.addView(keys,dp(42),F);
            }
            caption=button(title,()->{});caption.setTypeface(Typeface.DEFAULT_BOLD);drag(caption,false);
            top.addView(caption,flex());
            min=center("−",this::minimize);min.setBackground(new Glass(Glass.BAR,dp(4)));min.setContentDescription("Minimize");
            top.addView(min,dp(38),F);
            maxButton=center("□",this::maximize);maxButton.setContentDescription("Maximize or restore");maxButton.setBackground(new Glass(Glass.BAR,dp(4)));top.addView(maxButton,dp(38),F);
            TextView close=center("×",this::close);close.setTextColor(Color.WHITE);close.setBackground(new Glass(Glass.CLOSE,dp(4)));
            top.addView(close,dp(40),F);
            addView(top,F,dp(38));updateChrome();content.setBackground(new Glass(Glass.WELL,dp(5)));addView(content,fill());
            TextView resize=label("◢",16);resize.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);resize.setPadding(0,0,0,0);drag(resize,true);
            addView(resize,F,dp(22));
            task=center(title,()->{if(getVisibility()==VISIBLE&&layer.indexOfChild(this)==layer.getChildCount()-1)minimize();else focusPane();});
            tasks.addView(task,dp(128),F);
        }
        public boolean dispatchTouchEvent(MotionEvent e){
            if(e.getActionMasked()==0)focusPane();
            return super.dispatchTouchEvent(e);
        }
        void focusPane(){
            bringToFront();setVisibility(VISIBLE);if(body instanceof AppPanel&&modal==null)((AppPanel)body).screen.requestFocus();
            for(Pane p:panes)p.task.setBackground(new Glass(p==this?Glass.SELECT:Glass.BAR,dp(5)));
            tray.refresh();
        }
        void minimize(){setVisibility(GONE);task.setBackground(new Glass(Glass.WELL,dp(5)));tray.refresh();}
        void close(){
            if(body instanceof Notepad&&!((Notepad)body).closeAllowed(this::close))return;
            if(body instanceof GalleryPane&&!((GalleryPane)body).closeAllowed(this::close))return;
            if(body instanceof AppPanel)((AppPanel)body).release();
            if(widget>=0){
                h.toggle("widgets",""+widget,false);h.host.deleteAppWidgetId(widget);
            }
            panes.remove(this);layer.removeView(this);tasks.removeView(task);tray.refresh();
        }
        void updateChrome(){
            int border=h.p.getInt("windowBorder",3);
            setPadding(dp(border),dp(border),dp(border),dp(border));
            top.getLayoutParams().height=dp(h.p.getInt("titleHeight",38));
            top.setLayoutParams(top.getLayoutParams());
            caption.setTextColor(h.p.getInt("titleText",ink));
            int titleColor=h.p.getInt("titleFill",Color.TRANSPARENT);
            top.setBackground(titleColor==Color.TRANSPARENT?null:new Glass(Glass.BAR,dp(5),titleColor));
            caption.setGravity(Gravity.CENTER_VERTICAL|(h.p.getBoolean("titleCentered",false)?Gravity.CENTER_HORIZONTAL:Gravity.START));
            min.setVisibility(h.p.getBoolean("titleMinimize",true)?VISIBLE:GONE);
            maxButton.setVisibility(h.p.getBoolean("titleMaximize",true)?VISIBLE:GONE);
            int radius=dp(h.p.getInt("windowCorner",8)),frame=h.p.getInt("frameColor",Color.TRANSPARENT);
            setBackground(new Glass(Glass.PANEL,radius,frame));
        }
        void maximize(){if(snapZone==SnapGuide.TOP)restore();else snap(SnapGuide.TOP);}
        void snap(int zone){
            if(snapZone==0)previous=new Rect(x,y,x+w,y+ySize);
            snapZone=zone;
            fit();
        }
        void restore(){
            snapZone=0;
            if(previous!=null)place(previous.left,previous.top,previous.width(),previous.height());
        }
        void fit(){
            if(snapZone==0){place(x,y,w,ySize);return;}
            Rect rect=SnapGuide.bounds(snapZone,layer.getWidth(),layer.getHeight());
            place(rect.left,rect.top,rect.width(),rect.height());
        }
        void place(int left,int top,int width,int height){
            int a=layer.getWidth(),b=layer.getHeight();if(a<=0||b<=0)return;
            w=Math.min(a,snapZone!=0?width:Math.max(dp(body instanceof TaskWindow?500:body instanceof Explorer?490:body instanceof Control?456:body instanceof AppPanel?300:208),width));ySize=Math.min(b,Math.max(dp(128),height));
            x=Math.max(0,Math.min(a-w,left));y=Math.max(0,Math.min(b-ySize,top));
            FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(w,ySize);params.leftMargin=x;params.topMargin=y;
            setLayoutParams(params);
            if(widget>=0 && body instanceof AppWidgetHostView){
                int ww=units(w)-6,hh=units(ySize)-62;
                if(ww>0&&hh>0)((AppWidgetHostView)body).updateAppWidgetSize(null,ww,hh,ww,hh);
            }
        }
        void drag(View handle,boolean resize){
            handle.setOnTouchListener(new OnTouchListener(){
                int startX,startY,left,top,width,height,snap;
                long lastTap;
                boolean moved;
                final int[] origin=new int[2];
                public boolean onTouch(View v,MotionEvent e){
                    int px=(int)e.getRawX(),py=(int)e.getRawY();
                    switch(e.getActionMasked()){
                        case MotionEvent.ACTION_DOWN:
                            startX=px;startY=py;left=x;top=y;width=w;height=ySize;
                            moved=false;snap=SnapGuide.NONE;layer.getLocationOnScreen(origin);
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            if(!moved&&Math.abs(px-startX)+Math.abs(py-startY)<ViewConfiguration.get(c).getScaledTouchSlop())return true;
                            if(!moved&&snapZone!=0){
                                if(resize)return true;
                                float fraction=width==0?.5f:Math.max(.1f,Math.min(.9f,(startX-origin[0]-left)/(float)width));
                                restore();width=w;height=ySize;
                                left=startX-origin[0]-Math.round(fraction*width);
                                top=startY-origin[1]-dp(16);
                            }
                            moved=true;
                            if(resize)place(left,top,Math.min(layer.getWidth()-left,width+px-startX),Math.min(layer.getHeight()-top,height+py-startY));
                            else{
                                place(left+px-startX,top+py-startY,width,height);
                                if(widget<0&&h.p.getBoolean("snapEnabled",true)){
                                    snap=SnapGuide.hit(px-origin[0],py-origin[1],layer.getWidth(),layer.getHeight(),dp(20),dp(72));
                                    guide.show(snap);
                                }
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            guide.show(SnapGuide.NONE);
                            if(moved&&snap!=SnapGuide.NONE)snap(snap);
                            else if(!resize&&!moved){
                                long now=android.os.SystemClock.uptimeMillis();
                                if(now-lastTap<350){maximize();lastTap=0;}else lastTap=now;
                            }
                            if(widget>=0&&moved){
                                String key="widget"+widget;
                                h.p.edit().putInt(key+"x",units(x)).putInt(key+"y",units(y)).putInt(key+"w",units(w)).putInt(key+"h",units(ySize)).apply();
                            }
                            return true;
                        case MotionEvent.ACTION_CANCEL:guide.show(SnapGuide.NONE);return true;
                        default:return true;
                    }
                }
            });
        }
    }
}
