package com.zoeykl.simpleshell;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.*;
import android.service.notification.StatusBarNotification;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.*;

final class Tray extends LinearLayout {
    private final Desk desk;
    private final LinearLayout promoted;
    private final TextView overflow;
    private String promotionKey="";
    private final Symbol bell, battery, network;
    private LinearLayout powerFlyout;
    private BatteryStatus powerStatus;
    private final TextView clock;

    Tray(Desk desk) {
        super(desk.c);
        this.desk=desk;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(desk.dp(4),0,desk.dp(4),0);
        overflow=desk.center("⌃",this::showTrayApps);
        overflow.setContentDescription("Show hidden icons");
        overflow.setTooltipText("Show hidden icons");
        addView(overflow,desk.dp(25),-1);
        promoted=desk.row(false);
        promoted.setGravity(Gravity.CENTER_VERTICAL);
        addView(promoted,-2,-1);
        View divider=new View(desk.c);
        divider.setBackgroundColor(0x4affdde6);
        LinearLayout.LayoutParams separator=new LinearLayout.LayoutParams(desk.dp(1),desk.dp(22));
        separator.setMargins(desk.dp(3),0,desk.dp(4),0);
        addView(divider,separator);
        bell=new Symbol(desk.c,0);
        add(bell,"Notifications",desk::notifications);
        network=new Symbol(desk.c,1);
        add(network,"Network",this::networkDetails);
        battery=new Symbol(desk.c,2);
        add(battery,"Battery",this::batteryDetails);
        clock=desk.center("",()->calendar(Calendar.getInstance()));
        clock.setSingleLine(false);
        clock.setTextSize(12);
        addView(clock,desk.dp(76),-1);
        bell.setOnLongClickListener(v->{showTrayApps();return true;});
        setOnContextClickListener(v->{showTrayApps();return true;});
    }

    private void add(Symbol icon,String name,Runnable action) {
        icon.setFocusable(true);
        icon.setOnClickListener(v->action.run());
        icon.setContentDescription(name);
        icon.setTooltipText(name);
        addView(icon,desk.dp(27),desk.dp(36));
    }

    void refresh() {
        Calendar now=Calendar.getInstance();
        String time=desk.h.p.getBoolean("clock24",false)?new SimpleDateFormat("HH:mm",Locale.getDefault()).format(now.getTime()):DateFormat.getTimeInstance(DateFormat.SHORT).format(now.getTime());
        String date=new SimpleDateFormat("MMM d",Locale.getDefault()).format(now.getTime());
        String value=desk.h.p.getBoolean("clockDate",true)?time+"\n"+date:time;
        bell.setVisibility(desk.h.p.getBoolean("showBell",true)?VISIBLE:GONE);
        battery.setVisibility(desk.h.p.getBoolean("showBattery",true)?VISIBLE:GONE);
        network.setVisibility(desk.h.p.getBoolean("showNetwork",true)?VISIBLE:GONE);
        if(!value.contentEquals(clock.getText()))clock.setText(value);
        clock.setContentDescription("Calendar — "+DateFormat.getDateTimeInstance().format(now.getTime()));

        refreshBattery();

        ConnectivityManager manager=desk.h.getSystemService(ConnectivityManager.class);
        Network active=manager.getActiveNetwork();
        NetworkCapabilities caps=active==null?null:manager.getNetworkCapabilities(active);
        network.value=caps==null?0:caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?1:2;
        network.charging=caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        network.setContentDescription(networkLabel());
        network.setTooltipText(networkLabel());
        network.invalidate();

        bell.value=Notices.items.size();
        bell.setContentDescription(Notices.service==null?"Notification access":"Notifications, "+bell.value+" active");
        bell.invalidate();
        populateIcons();
    }

    private Map<String,StatusBarNotification> notificationApps(){
        LinkedHashMap<String,StatusBarNotification> groups=new LinkedHashMap<>();
        ArrayList<StatusBarNotification> newest=new ArrayList<>(Notices.items.values());
        newest.sort(Comparator.comparingLong(StatusBarNotification::getPostTime).reversed());
        for(StatusBarNotification entry:newest)groups.putIfAbsent(entry.getPackageName(),entry);
        return groups;
    }

    private void populateIcons() {
        Map<String,StatusBarNotification> groups=notificationApps();
        Set<String> pins=desk.h.p.getStringSet("trayPins",Collections.emptySet());
        ArrayList<String> visible=new ArrayList<>();
        int limit=desk.getWidth()<desk.dp(525)?1:2;
        for(String name:pins){
            if(groups.containsKey(name)&&visible.size()<limit)visible.add(name);
        }
        String signature=String.join(",",visible);
        if(signature.equals(promotionKey))return;
        promotionKey=signature;
        promoted.removeAllViews();
        for(String name:visible)addIcon(promoted,appIcon(name),appLabel(name)+" notifications",()->desk.notifications(name));
    }

    private String appLabel(String name){
        try{
            return desk.h.getPackageManager().getApplicationInfo(name,0).loadLabel(desk.h.getPackageManager()).toString();
        }catch(Exception ignored){return name;}
    }

    private Drawable appIcon(String packageName) {
        try{return desk.h.getPackageManager().getApplicationIcon(packageName);}
        catch(Exception ignored){return desk.h.getPackageManager().getDefaultActivityIcon();}
    }

    private void addIcon(LinearLayout section,Drawable icon, String title,Runnable action) {
        ImageButton view=new ImageButton(desk.c);
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setImageDrawable(icon);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad=desk.dp(5);
        view.setPadding(pad,pad,pad,pad);
        view.setContentDescription(title);
        view.setTooltipText(title);
        view.setOnClickListener(v->action.run());
        section.addView(view,desk.dp(26),desk.dp(30));
    }

    void showTrayApps() {
        LinearLayout rows=desk.row(true);
        rows.addView(desk.label("Hidden icons",16));
        Map<String,StatusBarNotification> notices=notificationApps();
        if(!notices.isEmpty()){
            rows.addView(desk.label("Notifications",13));
            for(String name:notices.keySet()){
                boolean pinned=desk.h.p.getStringSet("trayPins",Collections.emptySet()).contains(name);
                LinearLayout group=desk.row(false);
                group.addView(desk.decorate(desk.menuOption(appLabel(name),()->desk.notifications(name)),appIcon(name),false),desk.flex());
                TextView promote=ControlChrome.button(desk,pinned?"−":"＋",()->{
                    desk.h.toggle("trayPins",name,!pinned);
                    refresh();
                    showTrayApps();
                });
                promote.setContentDescription(pinned?"Hide "+appLabel(name)+" icon":"Pin "+appLabel(name)+" icon");
                promote.setTooltipText(pinned?"Hide from taskbar":"Pin to taskbar");
                group.addView(promote,desk.dp(48),-1);
                rows.addView(group,-1,desk.dp(53));
            }
        }
        boolean hasMinimized=false;
        for(Desk.Pane pane:desk.panes)if(pane.getVisibility()==View.GONE)hasMinimized=true;
        if(hasMinimized)rows.addView(desk.label("Minimized windows",13));
        for(Desk.Pane pane:desk.panes)
            if(pane.getVisibility()==View.GONE)rows.addView(desk.menuOption("Restore "+pane.task.getText(),android.R.drawable.ic_menu_view,()->{
                desk.dismissMenu();pane.focusPane();
            }));
        if(desk.h.p.getBoolean("trayProcesses",false)&&desk.h.monitor.snapshot!=null){
            Set<String> running=new HashSet<>();
            int count=0;
            for(TaskMonitor.ProcessRow row:desk.h.monitor.snapshot.processes){
                if(count>=12)break;
                if(row.app==null || (row.app.flags&ApplicationInfo.FLAG_SYSTEM)!=0
                        || row.app.packageName.equals(desk.h.getPackageName()) || !running.add(row.app.packageName))continue;
                if(count++==0)rows.addView(desk.label("Running apps",14));
                rows.addView(desk.decorate(desk.menuOption(row.app.loadLabel(desk.h.getPackageManager()).toString(),
                        ()->TaskWindow.open(desk)),row.app.loadIcon(desk.h.getPackageManager()),false));
            }
        }
        rows.addView(desk.menuOption("Task Manager",android.R.drawable.ic_menu_manage,()->TaskWindow.open(desk)));
        boolean enabled=desk.h.p.getBoolean("trayProcesses",false);
        rows.addView(desk.menuOption(enabled?"Hide running app icons":"Show running app icons via root",android.R.drawable.ic_menu_preferences,()->{
            Runnable set=()->{
                desk.h.p.edit().putBoolean("trayProcesses",!enabled)
                        .putBoolean("taskRoot",!enabled||desk.h.p.getBoolean("taskRoot",false)).apply();
                if(!enabled)desk.h.monitor.update(true);
                refresh();
                showTrayApps();
            };
            if(enabled)set.run();else desk.confirm("Show icons for running apps by reading Android’s process list via root?",set);
        }));
        popup(desk.scroll(rows),315,391);
    }

    void refreshBattery(){
        BatteryStatus next=BatteryStatus.read(desk.h,false);
        boolean changed=powerStatus==null||!powerStatus.label().equals(next.label());
        powerStatus=next;
        battery.value=powerStatus.level;
        battery.plugged=powerStatus.plugged();
        battery.setTooltipText(powerStatus.label());
        battery.setContentDescription(powerStatus.label());
        battery.invalidate();
        if(changed&&powerFlyout!=null&&powerFlyout.isAttachedToWindow())renderBattery(powerFlyout);
    }

    private void batteryDetails() {
        if(powerFlyout!=null&&powerFlyout.isAttachedToWindow()){
            desk.dismissMenu();
            return;
        }
        powerStatus=BatteryStatus.read(desk.h,false);
        LinearLayout panel=desk.row(true);
        powerFlyout=panel;
        renderBattery(panel);
        popup(panel,310,164);
    }

    private void renderBattery(LinearLayout panel){
        panel.removeAllViews();
        panel.addView(PowerOptions.summary(desk,powerStatus),-1,-2);
        panel.addView(desk.menuOption("Power Options",android.R.drawable.ic_menu_manage,
                ()->PowerOptions.open(desk.control())));
    }

    private String networkLabel() {
        if(network.value==0)return "Network disconnected";
        return (network.value==1?"Wi-Fi":"Network")+(network.charging?" connected":" • No validated internet");
    }

    private void networkDetails(){WifiPane.open(desk);}

    private void popup(View content,int width,int height) {
        desk.popup(content,width,height,Gravity.END);
    }

    void openCalendar(){calendar(Calendar.getInstance());}

    private void calendar(Calendar month) {
        Calendar first=(Calendar)month.clone();
        first.set(Calendar.DAY_OF_MONTH,1);
        Calendar today=Calendar.getInstance();
        LinearLayout body=desk.row(true);
        LinearLayout header=desk.row(false);
        header.addView(ControlChrome.button(desk,"‹",()->shift(month,-1)),desk.dp(48),-1);
        TextView title=ControlChrome.button(desk,new SimpleDateFormat("MMMM yyyy",Locale.getDefault()).format(first.getTime()),
                ()->calendar(today));
        header.addView(title,desk.flex());
        header.addView(ControlChrome.button(desk,"›",()->shift(month,1)),desk.dp(48),-1);
        body.addView(header,-1,desk.dp(48));
        int weekStart=first.getFirstDayOfWeek();
        String[] weekdays=new java.text.DateFormatSymbols().getShortWeekdays();
        LinearLayout headings=desk.row(false);
        for(int i=0;i<7;i++)headings.addView(dayLabel(weekdays[(weekStart+i-1)%7+1]),desk.flex());
        body.addView(headings,-1,desk.dp(28));
        int offset=(first.get(Calendar.DAY_OF_WEEK)-weekStart+7)%7;
        for(int row=0;row<6;row++){
            LinearLayout week=desk.row(false);
            for(int column=0;column<7;column++){
                int day=row*7+column-offset+1;
                TextView cell=dayLabel(day<1||day>first.getActualMaximum(Calendar.DAY_OF_MONTH)?"":Integer.toString(day));
                if(first.get(Calendar.YEAR)==today.get(Calendar.YEAR)&&first.get(Calendar.MONTH)==today.get(Calendar.MONTH)
                        && day==today.get(Calendar.DAY_OF_MONTH))cell.setBackground(new Glass(Glass.SELECT,desk.dp(5)));
                week.addView(cell,desk.flex());
            }
            body.addView(week,-1,desk.dp(30));
        }
        popup(body,328,274);
    }

    private TextView dayLabel(String value) {
        TextView label=desk.label(value,12);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0,0,0,0);
        label.setSingleLine();
        return label;
    }

    private void shift(Calendar date,int amount) {
        Calendar next=(Calendar)date.clone();
        next.set(Calendar.DAY_OF_MONTH,1);
        next.add(Calendar.MONTH,amount);
        calendar(next);
    }

    private static final class Symbol extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int type;
        int value;
        boolean charging,plugged;
        Symbol(Context context,int type) {super(context);this.type=type;}
        @Override protected void onDraw(Canvas c) {
            c.save();
            c.translate(getWidth()*.5f,getHeight()*.5f);
            float unit=Math.min(getWidth(),getHeight())/32f;
            c.scale(unit,unit);
            paint.setColor(0xfff4e9ed);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1.65f);
            if(type==2) {
                float left=plugged?0:-5,right=plugged?9:5;
                paint.setStrokeWidth(1.5f);
                c.drawRoundRect(left,-8,right,9,1,1,paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawRect(left+2,-10,right-2,-8,paint);
                if(value>=0){
                    paint.setColor(value<=10?0xfff395a0:0xfff4e9ed);
                    c.drawRect(left+2,7-13*value/100f,right-2,7,paint);
                }
                if(plugged){
                    paint.setColor(0xfff4e9ed);
                    c.drawRoundRect(-11,-2,-3,3,1.4f,1.4f,paint);
                    paint.setStyle(Paint.Style.STROKE);
                    c.drawLine(-10,-5,-10,-2,paint);
                    c.drawLine(-5,-5,-5,-2,paint);
                    Path cable=new Path();
                    cable.moveTo(-7,3);cable.cubicTo(-7,8,-10,8,-12,8);
                    c.drawPath(cable,paint);
                }
            } else if(type==1) {
                if(value==2) {
                    c.drawRoundRect(-9,-7,9,5,2,2,paint);
                    c.drawLine(0,5,0,9,paint);c.drawLine(-5,9,5,9,paint);
                } else {
                    for(int radius=4;radius<=11;radius+=3)
                        c.drawArc(-radius,-radius+5,radius,radius+5,220,100,false,paint);
                    c.drawPoint(0,5,paint);
                }
                if(!charging){paint.setColor(0xffff7188);c.drawLine(3,8,10,1,paint);}
            } else {
                Path bell=new Path();
                bell.moveTo(-7,4);bell.cubicTo(-5,2,-6,-2,-5,-4);
                bell.cubicTo(-4,-10,4,-10,5,-4);bell.cubicTo(6,-2,5,2,7,4);bell.close();
                c.drawPath(bell,paint);c.drawArc(-3,3,3,10,8,164,false,paint);
                if(value>0){
                    paint.setStyle(Paint.Style.FILL);paint.setColor(0xffdf3f61);
                    c.drawCircle(8,-7,5,paint);
                    paint.setColor(Color.WHITE);paint.setTextSize(7);paint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(value>9?"9+":Integer.toString(value),8,-4.5f,paint);
                }
            }
            c.restore();
        }
    }
}
