package com.zoeykl.simpleshell;

import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

final class PowerOptions {
    static void open(Control panel){
        panel.route("Power Options",ControlCatalog.GROUPS[2],()->{
            BatteryStatus battery=BatteryStatus.read(panel.h,true);
            panel.body.addView(summary(panel.d,battery),-1,-2);
            field(panel,"Power source",battery.source());
            field(panel,"Battery health",battery.health());
            field(panel,"Technology",battery.technology==null||battery.technology.isEmpty()?"Unavailable":battery.technology);
            field(panel,"Voltage",BatteryStatus.measured(battery.voltage>0?battery.voltage:Long.MIN_VALUE,1,"mV"));
            field(panel,"Temperature",BatteryStatus.measured(battery.temperature==Integer.MIN_VALUE?Long.MIN_VALUE:battery.temperature,10,"°C"));
            field(panel,"Instantaneous current",BatteryStatus.measured(battery.current,1000,"mA"));
            field(panel,"Average current",BatteryStatus.measured(battery.average,1000,"mA"));
            field(panel,"Remaining charge",BatteryStatus.measured(battery.charge>=0?battery.charge:Long.MIN_VALUE,1000,"mAh"));
            field(panel,"Remaining energy",BatteryStatus.measured(battery.energy>=0?battery.energy:Long.MIN_VALUE,1_000_000,"Wh"));
            if(battery.charging())field(panel,"Estimated time to full",battery.remaining());
            panel.action("Refresh","Read the current battery measurements.",panel::redraw);
            panel.action("Battery saver",battery.saver?"On":"Off",()->panel.d.confirm(
                    (battery.saver?"Turn off":"Turn on")+" Android battery saver using root?",
                    ()->DeviceControls.batterySaver(panel,!battery.saver)));
            panel.action("Brightness and sleep","Adjust display brightness and screen timeout.",()->DeviceControls.display(panel));
            panel.systemLink("Android battery settings",Settings.ACTION_BATTERY_SAVER_SETTINGS);
        });
    }

    static LinearLayout summary(Desk desk,BatteryStatus battery){
        LinearLayout summary=desk.row(true);
        summary.setPadding(desk.dp(8),desk.dp(8),desk.dp(8),desk.dp(8));
        summary.setBackground(new Glass(Glass.WELL,desk.dp(6)));
        TextView title=desk.label(battery.level>=0?battery.level+"% remaining":"Battery level unavailable",20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        summary.addView(title);
        if(battery.level>=0){
            ProgressBar meter=new ProgressBar(desk.c,null,android.R.attr.progressBarStyleHorizontal);
            meter.setMax(100);meter.setProgress(battery.level);
            meter.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.tint(0xffe67e9b)));
            meter.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            summary.addView(meter,-1,desk.dp(13));
        }
        summary.addView(desk.label(battery.chargeState(),14));
        return summary;
    }

    private static void field(Control panel,String name,String value){
        LinearLayout row=panel.d.row(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(panel.dp(39));
        TextView label=panel.d.label(name,14);
        TextView detail=panel.d.label(value,13);
        detail.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
        panel.body.addView(row);
    }
}
