package com.zoeykl.simpleshell;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import java.util.Locale;

final class BatteryStatus {
    final int level,plug,status,health,voltage,temperature;
    final String technology;
    final long current,average,charge,energy,timeToFull;
    final boolean saver;

    private BatteryStatus(Context context,Intent data,boolean detailed){
        BatteryManager manager=context.getSystemService(BatteryManager.class);
        int raw=number(data,BatteryManager.EXTRA_LEVEL),scale=number(data,BatteryManager.EXTRA_SCALE);
        int capacity=manager==null?-1:manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        level=raw>=0&&scale>0&&raw<=scale?Math.round(raw*100f/scale):capacity>=0&&capacity<=100?capacity:-1;
        plug=number(data,BatteryManager.EXTRA_PLUGGED);
        status=number(data,BatteryManager.EXTRA_STATUS);
        health=number(data,BatteryManager.EXTRA_HEALTH);
        voltage=number(data,BatteryManager.EXTRA_VOLTAGE);
        temperature=data==null?Integer.MIN_VALUE:data.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        technology=data==null?null:data.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        PowerManager power=context.getSystemService(PowerManager.class);
        saver=power!=null&&power.isPowerSaveMode();
        BatteryManager readings=detailed?manager:null;
        current=counter(readings,BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        average=counter(readings,BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
        charge=counter(readings,BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        energy=readings==null?Long.MIN_VALUE:readings.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER);
        timeToFull=readings!=null&&charging()?readings.computeChargeTimeRemaining():-1;
    }

    static BatteryStatus read(Context context,boolean detailed){
        Intent data=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return new BatteryStatus(context,data,detailed);
    }

    private static int number(Intent data,String name){return data==null?-1:data.getIntExtra(name,-1);}
    private static long counter(BatteryManager manager,int id){
        if(manager==null)return Long.MIN_VALUE;
        int value=manager.getIntProperty(id);
        return value==Integer.MIN_VALUE?Long.MIN_VALUE:value;
    }
    boolean charging(){return status==BatteryManager.BATTERY_STATUS_CHARGING;}
    boolean plugged(){return plug>0;}
    String chargeState(){
        if(status==BatteryManager.BATTERY_STATUS_FULL)return "Fully charged";
        if(charging())return "Charging";
        if(plugged())return "Plugged in, charging paused";
        return plug==0?"On battery power":"Power source unavailable";
    }
    String label(){return (level>=0?level+"% · ":"")+chargeState();}
    String source(){
        if(!plugged())return plug==0?"Battery":"Unavailable";
        switch(plug){
            case BatteryManager.BATTERY_PLUGGED_AC:return "AC";
            case BatteryManager.BATTERY_PLUGGED_USB:return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:return "Wireless";
            case BatteryManager.BATTERY_PLUGGED_DOCK:return "Dock";
            default:return "External power";
        }
    }
    String health(){
        switch(health){
            case BatteryManager.BATTERY_HEALTH_GOOD:return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:return "Overheating";
            case BatteryManager.BATTERY_HEALTH_DEAD:return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:return "Overvoltage";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:return "Failure";
            case BatteryManager.BATTERY_HEALTH_COLD:return "Too cold";
            default:return "Unavailable";
        }
    }
    static String measured(long reading,double scale,String unit){
        return reading==Long.MIN_VALUE?"Unavailable":String.format(Locale.getDefault(),"%,.1f %s",reading/scale,unit);
    }
    String remaining(){
        if(timeToFull<0)return "Unavailable";
        long minutes=(timeToFull+59_999)/60_000;
        return minutes>=60?(minutes/60)+" h "+(minutes%60)+" min":minutes+" min";
    }
}
