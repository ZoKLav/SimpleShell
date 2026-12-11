package com.zoeykl.simpleshell;

import android.content.Intent;
import android.graphics.Typeface;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class ControlCatalog {
    private static final String[] GROUPS={"System and Maintenance","Network and Internet","Hardware and Sound",
            "Programs","Appearance and Personalization","Clock and Region","Security and Permissions"};
    private final Control panel;
    private final Desk desk;
    private final List<Applet> entries=new ArrayList<>();
    private LinearLayout results;
    private TextView mode;
    private EditText search;
    private boolean all;

    private static final class Applet {
        final int group, icon;
        final String title, description;
        final Runnable open;
        Applet(int group,int icon,String title,String text,Runnable open){
            this.group=group;this.icon=icon;this.title=title;description=text;this.open=open;
        }
    }

    ControlCatalog(Control panel){
        this.panel=panel;desk=panel.d;
        all=desk.h.p.getBoolean("controlIcons",false);
        add(0,android.R.drawable.ic_menu_info_details,"System Information","Device, firmware, memory and displays",()->Accessories.system(desk));
        add(0,android.R.drawable.ic_menu_manage,"Task Manager","Running apps and performance",()->TaskWindow.open(desk));
        add(0,android.R.drawable.ic_menu_view,"Administrative Tools","Startup, diagnostics and system tasks",()->panel.showPage(5));
        add(0,android.R.drawable.ic_menu_recent_history,"Launch Diagnostics","Recent desktop events",()->desk.h.diagnostics.show(desk));

        add(1,android.R.drawable.ic_menu_share,"Network Connections","Wi-Fi and connectivity status",()->WifiPane.open(desk));
        add(1,android.R.drawable.ic_menu_compass,"Internet Options","Open the desktop browser",()->BrowserPane.open(desk));

        add(2,android.R.drawable.ic_menu_gallery,"Display","Desktop size and additional displays",()->panel.showPage(0));
        add(2,android.R.drawable.ic_lock_silent_mode_off,"Sound","Android volume and audio settings",()->panel.systemPage(
                "Sound",Settings.ACTION_SOUND_SETTINGS,"Open Android sound settings"));
        add(2,android.R.drawable.ic_media_play,"SimplePlayer","Local music library and playback",()->PlayerPane.open(desk));
        add(2,android.R.drawable.ic_menu_add,"Desktop Gadgets","Add an Android widget",desk.h::pick);

        add(3,android.R.drawable.ic_menu_agenda,"Programs and Features","Installed programs and Start menu visibility",()->panel.showPage(7));
        add(3,android.R.drawable.ic_menu_preferences,"Default Programs","Home chooser and boot launch",()->panel.showPage(3));
        add(3,android.R.drawable.ic_menu_search,"Run","Open a program by name",()->Accessories.run(desk));

        add(4,android.R.drawable.ic_menu_edit,"Personalization","Colors, wallpaper, taskbar and Start menu",()->panel.showPage(6));
        add(4,android.R.drawable.ic_menu_sort_by_size,"File Explorer Options","File icons and palettes",()->panel.showPage(2));
        add(4,android.R.drawable.ic_menu_info_details,"Notification Area Icons","Clock and system tray controls",()->panel.showPage(6));

        add(5,android.R.drawable.ic_menu_my_calendar,"Date and Time","Calendar and device date settings",()->panel.systemPage(
                "Date and Time",Settings.ACTION_DATE_SETTINGS,"Open Android date settings"));
        add(5,android.R.drawable.ic_menu_mapmode,"Region and Language","Device language and region settings",()->panel.systemPage(
                "Region and Language",Settings.ACTION_LOCALE_SETTINGS,"Open Android language settings"));

        add(6,android.R.drawable.ic_secure,"Android Integration","Notifications, intents and permissions",()->panel.showPage(4));
        add(6,android.R.drawable.ic_menu_save,"File Access","Shared storage and folder permissions",()->Explorer.access(desk));
        add(6,android.R.drawable.ic_menu_set_as,"App Hosting","Embedded app consent and diagnostics",()->panel.showPage(1));
    }

    void attach(){
        LinearLayout actions=desk.row(false);
        search=new EditText(desk.c);
        search.setSingleLine();search.setTextSize(14);search.setTextColor(desk.ink);
        search.setHintTextColor(0xffc6b5bd);search.setHint("Search Control Panel");
        search.setPadding(desk.dp(9),0,desk.dp(8),0);
        search.setBackground(new Glass(Glass.WELL,desk.dp(5)));
        actions.addView(search,desk.flex());
        mode=desk.button("",()->{
            all=!all;
            desk.h.p.edit().putBoolean("controlIcons",all).apply();
            draw();
        });
        actions.addView(mode,desk.dp(113),-1);
        panel.body.addView(actions,-1,desk.dp(43));
        results=desk.row(true);
        panel.body.addView(results,-1,-2);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable text){draw();}
        });
        draw();
    }

    private void add(int group,int icon,String title,String text,Runnable open){
        entries.add(new Applet(group,icon,title,text,open));
    }

    private void draw(){
        mode.setText(all?"All icons  ⌄":"Category  ⌄");
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        results.removeAllViews();
        if(!query.isEmpty()||all){
            ArrayList<Applet> matches=new ArrayList<>();
            for(Applet item:entries)if((item.title+" "+item.description+" "+GROUPS[item.group]).toLowerCase(Locale.ROOT).contains(query))matches.add(item);
            matches.sort(Comparator.comparing(item->item.title,String.CASE_INSENSITIVE_ORDER));
            if(matches.isEmpty())results.addView(desk.label("No matching settings.",15));
            appendTiles(results,matches);
        }else{
            for(int group=0;group<GROUPS.length;group++){
                ArrayList<Applet> matches=new ArrayList<>();
                for(Applet item:entries)if(item.group==group)matches.add(item);
                TextView heading=desk.label(GROUPS[group],16);
                heading.setTypeface(Typeface.DEFAULT_BOLD);
                heading.setTextColor(0xfff2a9b8);
                results.addView(heading,-1,desk.dp(37));
                appendTiles(results,matches);
            }
        }
    }

    private void appendTiles(LinearLayout parent,List<Applet> items){
        boolean twoColumns=panel.getWidth()==0?desk.getWidth()>=desk.dp(740):panel.getWidth()>=desk.dp(660);
        int columns=twoColumns?2:1;
        for(int i=0;i<items.size();i+=columns){
            LinearLayout line=desk.row(false);
            for(int j=0;j<columns;j++){
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);
                params.setMargins(desk.dp(3),desk.dp(2),desk.dp(3),desk.dp(2));
                if(i+j>=items.size())line.addView(new android.view.View(desk.c),params);
                else line.addView(tile(items.get(i+j)),params);
            }
            parent.addView(line,-1,desk.dp(67));
        }
    }

    private LinearLayout tile(Applet item){
        LinearLayout line=desk.row(false);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(desk.dp(5),0,desk.dp(4),0);
        line.setBackground(new Glass(Glass.WELL,desk.dp(5)));
        line.addView(new LauncherIcon(desk,desk.h.getDrawable(item.icon),6),desk.dp(42),desk.dp(42));
        LinearLayout text=desk.row(true);
        TextView title=desk.label(item.title,14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        text.addView(title);
        TextView caption=desk.label(item.description,12);
        caption.setTextColor(0xffcbbdc3);caption.setMaxLines(2);
        text.addView(caption);
        line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        line.setFocusable(true);
        line.setContentDescription(item.title);
        line.setOnClickListener(v->item.open.run());
        line.setOnHoverListener((v,event)->{
            v.setBackground(new Glass(event.getActionMasked()==android.view.MotionEvent.ACTION_HOVER_EXIT?Glass.WELL:Glass.SELECT,desk.dp(5)));
            return false;
        });
        return line;
    }
}
