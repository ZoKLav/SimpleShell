package com.zoeykl.simpleshell;

import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

final class HardwareReport {
    static String read(Home home){
        StringBuilder report=new StringBuilder();
        if(Build.VERSION.SDK_INT>=31){
            item(report,"SoC manufacturer",Build.SOC_MANUFACTURER);
            item(report,"SoC model",Build.SOC_MODEL);
        }
        item(report,"Hardware",Build.HARDWARE);
        item(report,"Board",Build.BOARD);
        item(report,"Device",Build.DEVICE);
        item(report,"Security patch",Build.VERSION.SECURITY_PATCH);
        item(report,"Kernel",readLine(new File("/proc/sys/kernel/osrelease")));
        String gpu=readLine(new File("/sys/class/kgsl/kgsl-3d0/gpu_model"));
        if(gpu.isEmpty())gpu=readLine(new File("/sys/class/misc/mali0/device/gpuinfo"));
        item(report,"GPU model",gpu);
        android.app.ActivityManager manager=home.getSystemService(android.app.ActivityManager.class);
        if(manager!=null)item(report,"OpenGL ES",manager.getDeviceConfigurationInfo().getGlEsVersion());

        File[] paths=new File("/sys/devices/system/cpu").listFiles();
        Map<Integer,File> cores=new TreeMap<>();
        if(paths!=null)for(File path:paths){
            String name=path.getName();
            if(name.matches("cpu[0-9]{1,4}"))cores.put(Integer.parseInt(name.substring(3)),path);
        }
        report.append("\nProcessor cores\n");
        if(cores.isEmpty()){
            report.append(Runtime.getRuntime().availableProcessors()).append(" available to SimpleShell\n");
        }else for(Map.Entry<Integer,File> core:cores.entrySet()){
            File policy=new File(core.getValue(),"cpufreq");
            String online=readLine(new File(core.getValue(),"online"));
            String min=frequency(new File(policy,"cpuinfo_min_freq"));
            String max=frequency(new File(policy,"cpuinfo_max_freq"));
            String current=frequency(new File(policy,"scaling_cur_freq"));
            report.append("CPU ").append(core.getKey()).append("  ");
            if("0".equals(online))report.append("Offline");
            else{
                report.append(current.isEmpty()?"Frequency unavailable":current);
                if(!min.isEmpty()&&!max.isEmpty())report.append("  ·  ").append(min).append("–").append(max);
            }
            report.append('\n');
        }
        SensorManager sensorManager=home.getSystemService(SensorManager.class);
        report.append("\nSensors\n");
        if(sensorManager!=null){
            for(Sensor sensor:sensorManager.getSensorList(Sensor.TYPE_ALL))
                report.append(sensor.getName()).append("  ·  ").append(sensor.getVendor()).append('\n');
        }
        return report.toString().trim();
    }

    private static void item(StringBuilder report,String title,String value){
        report.append(title).append("  ").append(value==null||value.isEmpty()||"unknown".equalsIgnoreCase(value)
                ?"Unavailable":value).append('\n');
    }

    private static String readLine(File path){
        try(BufferedReader in=new BufferedReader(new FileReader(path))){
            String value=in.readLine();
            return value==null?"":value.trim();
        }catch(IOException|SecurityException ignored){return "";}
    }

    private static String frequency(File path){
        try{
            long khz=Long.parseLong(readLine(path));
            return khz>0?String.format(Locale.getDefault(),"%,.0f MHz",khz/1000d):"";
        }catch(NumberFormatException e){return "";}
    }

}
