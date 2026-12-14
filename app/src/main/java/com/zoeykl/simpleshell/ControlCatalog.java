package com.zoeykl.simpleshell;

import android.provider.Settings;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;

final class ControlCatalog {
    static final String[] GROUPS={"System and Security","Network and Internet","Hardware and Sound",
            "Programs","Appearance and Personalization","Clock, Language, and Region","User Accounts","Ease of Access"};
    private static final int[] GROUP_ICONS={android.R.drawable.ic_secure,android.R.drawable.ic_menu_share,
            android.R.drawable.ic_lock_silent_mode_off,android.R.drawable.ic_menu_agenda,android.R.drawable.ic_menu_gallery,
            android.R.drawable.ic_menu_my_calendar,android.R.drawable.ic_menu_myplaces,android.R.drawable.ic_menu_help};
    private final Control panel;
    private final Desk desk;
    private final List<Applet> entries=new ArrayList<>();
    private int mode;

    private static final class Applet {
        final int group, icon;
        final String title, description;
        final Runnable open;
        Applet(int group,int icon,String title,String description,Runnable open){
            this.group=group;this.icon=icon;this.title=title;this.description=description;this.open=open;
        }
    }

    ControlCatalog(Control panel){
        this.panel=panel;desk=panel.d;
        mode=Math.max(0,Math.min(2,desk.h.p.getInt("controlView",desk.h.p.getBoolean("controlIcons",false)?1:0)));
        add(0,0,"System","Device information, Android version, memory and storage",()->systemPage());
        add(0,1,"Administrative Tools","Startup, diagnostics and system tasks",()->panel.showPage(5));
        add(0,1,"Task Manager","Running apps, performance and background processes",()->TaskWindow.open(desk));
        add(0,1,"App Hosting","Permissions and diagnostics for hosted Android apps",()->panel.showPage(1));
        add(0,1,"Home and Startup","Default desktop and startup",()->panel.showPage(3));
        setting(0,"Security","Screen lock, encryption and credentials",Settings.ACTION_SECURITY_SETTINGS);
        setting(0,"Backup and Restore","Android backup and recovery options","android.settings.BACKUP_SETTINGS");
        setting(0,"System Update","Device software updates","android.settings.SYSTEM_UPDATE_SETTINGS");
        setting(0,"Storage","Internal storage usage",Settings.ACTION_INTERNAL_STORAGE_SETTINGS);

        add(1,2,"Network and Sharing Center","Connection status and networking tools",()->NetworkSettings.center(panel));
        add(1,2,"Network Connections","Active network interfaces and Wi-Fi",()->NetworkSettings.connections(panel));
        add(1,2,"Wireless Network Connection","Scan, connect, and view saved networks",()->NetworkSettings.wireless(panel));
        add(1,2,"Saved Wireless Networks","Manage saved wireless profiles",()->NetworkSettings.saved(panel));
        add(1,2,"Wireless Properties","IP addresses, default gateway and proxy",()->NetworkSettings.properties(panel));
        setting(1,"VPN","Virtual private networking",Settings.ACTION_VPN_SETTINGS);
        setting(1,"Data Usage","Mobile and Wi-Fi data usage",Settings.ACTION_DATA_USAGE_SETTINGS);
        setting(1,"Airplane Mode","Radio and mobile network settings",Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        add(1,2,"Internet Options","Browser and default apps",()->panel.route("Internet Options",GROUPS[1],()->{
            panel.action("Open browser","Start the SimpleShell browser.",()->BrowserPane.open(desk));
            panel.systemLink("Default browser",Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
        }));

        setting(2,"Bluetooth Devices","Pair and manage connected devices",Settings.ACTION_BLUETOOTH_SETTINGS);
        setting(2,"Printers","Android print services",Settings.ACTION_PRINT_SETTINGS);
        add(2,1,"Sound","Media, ring and alarm volume",()->DeviceControls.sound(panel));
        add(2,1,"Power Options","Battery readings, charging and battery saver",()->PowerOptions.open(panel));
        setting(2,"Keyboard and Input","Physical keyboards and input methods",Settings.ACTION_INPUT_METHOD_SETTINGS);
        setting(2,"Casting","Discover wireless displays",Settings.ACTION_CAST_SETTINGS);
        add(2,1,"Devices","Device report and connected hardware settings",()->panel.route("Devices",GROUPS[2],()->{
            panel.action("System Information","Hardware, Android build and attached displays.",()->Accessories.system(desk));
            panel.systemLink("Connected devices",Settings.ACTION_BLUETOOTH_SETTINGS);
            panel.systemLink("Printers",Settings.ACTION_PRINT_SETTINGS);
        }));
        add(2,1,"Desktop Gadgets","Add an Android widget",desk.h::pick);

        add(3,3,"Programs and Features","Manage Start visibility and installed apps",()->panel.showPage(7));
        setting(3,"Installed Apps","Android app information and uninstall",Settings.ACTION_APPLICATION_SETTINGS);
        setting(3,"Default Programs","Select defaults for Android links and files",Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
        setting(3,"Special App Access","Manage system-level app access","android.settings.MANAGE_SPECIAL_APP_ACCESSES");

        add(4,4,"Personalization","Choose a theme, window color and background",()->panel.showPage(6));
        add(4,4,"Window Color and Appearance","Shell accent, gloss and chrome",()->Personalization.appearance(panel));
        add(4,4,"Display","Resolution, display density and additional displays",()->panel.showPage(0));
        add(4,4,"Hosted App Displays","Private render surfaces and app density",()->DisplaySettings.hosted(panel));
        add(4,4,"File Explorer Options","File icons, extensions and folder behavior",()->panel.showPage(2));
        add(4,4,"Taskbar and Start Menu","Taskbar, Start menu and notification area",()->Personalization.appearance(panel));

        add(5,1,"Date and Time","Date, clock and time-zone settings",()->panel.route("Date and Time",GROUPS[5],()->{
            panel.action("Calendar","View the desktop calendar.",desk.tray::openCalendar);
            panel.systemLink("Date and time settings",Settings.ACTION_DATE_SETTINGS);
        }));
        setting(5,"Region and Language","Device language and regional formats",Settings.ACTION_LOCALE_SETTINGS);

        setting(6,"Accounts","Android accounts and synchronization",Settings.ACTION_SYNC_SETTINGS);
        setting(7,"Accessibility Center","Display, interaction and assistive services",Settings.ACTION_ACCESSIBILITY_SETTINGS);
        setting(7,"Captions","Caption language and appearance","android.settings.CAPTIONING_SETTINGS");
        setting(7,"Text-to-Speech","Android speech engines and speech rate","com.android.settings.TTS_SETTINGS");
        setting(7,"Display Size and Text","Text size and Android interface scaling",Settings.ACTION_DISPLAY_SETTINGS);
        setting(6,"Location","Location access and provider controls",Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        setting(6,"Privacy","Privacy and permission settings",Settings.ACTION_PRIVACY_SETTINGS);
        add(6,0,"Android Integration","Notifications, intents and permissions",()->panel.showPage(4));
        add(6,0,"File Access","Shared storage and folder permissions",()->Explorer.access(desk));
    }

    void home(){panel.route("Control Panel",null,()->{
        viewChooser(mode);
        if(mode==0)categories();
        else items(entries,mode);
    });}
    void allItems(){panel.route("All Control Panel Items",null,()->{
        int style=mode==1?1:2;
        viewChooser(style);
        items(entries,style);
    });}
    void category(String group){
        panel.route(group,null,()->{
            List<Applet> matches=new ArrayList<>();
            for(Applet item:entries)if(GROUPS[item.group].equals(group))matches.add(item);
            items(matches,1);
        });
    }
    void search(String raw){
        String query=raw.trim().toLowerCase(Locale.ROOT);
        if(query.isEmpty()){home();return;}
        panel.route("Results for “"+raw.trim()+"”",null,()->{
            List<Applet> matches=new ArrayList<>();
            for(Applet item:entries)
                if((item.title+" "+item.description+" "+GROUPS[item.group]).toLowerCase(Locale.ROOT).contains(query))matches.add(item);
            if(matches.isEmpty())panel.sub("No matching settings.");
            items(matches,1);
        });
    }
    boolean open(String name){
        if(name.equalsIgnoreCase("Control Panel")||name.equalsIgnoreCase("control")){home();return true;}
        for(String group:GROUPS)if(group.equalsIgnoreCase(name)){category(group);return true;}
        for(Applet item:entries)if(item.title.equalsIgnoreCase(name)){item.open.run();return true;}
        return false;
    }

    static int groupIndex(String category){
        for(int i=0;i<GROUPS.length;i++)if(GROUPS[i].equals(category))return i;
        return -1;
    }

    static int icon(String category){
        int group=groupIndex(category);
        return group<0?android.R.drawable.ic_menu_preferences:GROUP_ICONS[group];
    }

    private void viewChooser(int active){
        String[] names={"Category","Large icons","Small icons"};
        LinearLayout choices=desk.row(false);
        choices.setBackground(new Glass(Glass.WELL,desk.dp(8)));
        choices.setPadding(desk.dp(3),desk.dp(3),desk.dp(3),desk.dp(3));
        for(int i=0;i<names.length;i++){
            int choice=i;
            TextView button=ControlChrome.button(desk,names[i],()->{
                mode=choice;
                desk.h.p.edit().putInt("controlView",mode).apply();
                home();
            });
            button.setSelected(i==active);
            ControlChrome.background(desk,button,Glass.ROW,i==active);
            choices.addView(button,weight());
        }
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.bottomMargin=desk.dp(7);
        panel.body.addView(choices,layout);
    }

    private void categories(){
        int columns=panel.contentWidth()>=desk.dp(480)?2:1;
        for(int i=0;i<GROUPS.length;i+=columns){
            LinearLayout line=desk.row(false);
            for(int col=0;col<columns;col++){
                int group=i+col;
                LinearLayout card=desk.row(true);
                card.setPadding(desk.dp(4),desk.dp(4),desk.dp(4),desk.dp(4));
                card.setBackground(new Glass(Glass.WELL,desk.dp(9)));
                int color=ControlChrome.badgeColor(desk);
                card.addView(ControlChrome.entry(desk,GROUPS[group],null,GROUP_ICONS[group],color,
                        false,Glass.ROW,()->category(GROUPS[group])),-1,-2);
                int count=0;
                for(Applet item:entries){
                    if(item.group!=group)continue;
                    if(count++==2)break;
                    LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,-2);
                    placement.topMargin=desk.dp(3);
                    card.addView(ControlChrome.entry(desk,item.title,null,item.icon,color,true,Glass.ROW,item.open),placement);
                }
                line.addView(card,weight());
            }
            panel.body.addView(line,-1,-2);
        }
    }

    private void items(List<Applet> source,int style){
        List<Applet> items=new ArrayList<>(source);
        items.sort(Comparator.comparing(item->item.title,String.CASE_INSENSITIVE_ORDER));
        int width=panel.contentWidth();
        boolean compact=style==2;
        int columns=compact?(width>=desk.dp(690)?3:width>=desk.dp(430)?2:1):width>=desk.dp(555)?2:1;
        for(int i=0;i<items.size();i+=columns){
            LinearLayout row=desk.row(false);
            for(int j=0;j<columns;j++){
                if(i+j>=items.size()){row.addView(new View(desk.c),weight());continue;}
                Applet item=items.get(i+j);
                View tile=ControlChrome.entry(desk,item.title,compact?null:item.description,item.icon,
                        ControlChrome.badgeColor(desk),compact,Glass.ROW,item.open);
                row.addView(tile,weight());
            }
            panel.body.addView(row,-1,-2);
        }
    }

    private LinearLayout.LayoutParams weight(){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);
        params.setMargins(desk.dp(4),desk.dp(4),desk.dp(4),desk.dp(4));
        return params;
    }
    private void add(int group,int icon,String name,String detail,Runnable open){
        int[] icons={android.R.drawable.ic_menu_info_details,android.R.drawable.ic_menu_manage,
                android.R.drawable.ic_menu_share,android.R.drawable.ic_menu_agenda,android.R.drawable.ic_menu_gallery};
        entries.add(new Applet(group,icons[icon],name,detail,open));
    }
    private void setting(int group,String name,String description,String setting){
        add(group,group==1?2:group==3?3:1,name,description,()->panel.systemPage(name,GROUPS[group],setting));
    }
    private void systemPage(){
        panel.route("System",GROUPS[0],()->{
            android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo();
            desk.h.getSystemService(android.app.ActivityManager.class).getMemoryInfo(memory);
            panel.sub(android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL+"\nAndroid "+android.os.Build.VERSION.RELEASE
                    +"   •   API "+android.os.Build.VERSION.SDK_INT);
            panel.sub(String.format(Locale.ROOT,"Installed memory  %.1f GiB\nArchitecture  %s\nBuild  %s",
                    memory.totalMem/1073741824d,String.join(", ",android.os.Build.SUPPORTED_ABIS),android.os.Build.DISPLAY));
            panel.action("Display","Monitor modes and hosted displays",()->panel.showPage(0));
            panel.action("System Information","Detailed hardware and storage report",()->Accessories.system(desk));
            panel.systemLink("About device",Settings.ACTION_DEVICE_INFO_SETTINGS);
        });
    }
}
