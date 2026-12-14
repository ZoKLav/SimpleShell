package com.zoeykl.simpleshell;

import android.app.ActivityManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.TrafficStats;
import android.os.Environment;
import android.os.StatFs;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class TaskMonitor {
    static final class ProcessRow {
        final int pid, uid;
        final long rssKiB;
        final float cpu;
        final String state, time, name;
        final ApplicationInfo app;

        ProcessRow(String[] fields, Map<String, ApplicationInfo> packages) {
            pid = Integer.parseInt(fields[0]);
            uid = Integer.parseInt(fields[1]);
            rssKiB = Long.parseLong(fields[2]);
            state = fields[3];
            time = fields[4];
            cpu = Float.parseFloat(fields[5].replace("%", ""));
            name = fields[6];
            String packageName = name.split(":", 2)[0];
            ApplicationInfo candidate = packages.get(packageName);
            app = candidate != null && candidate.uid == uid ? candidate : null;
        }
    }

    static final class Snapshot {
        final ArrayList<ProcessRow> processes = new ArrayList<>();
        final PerformanceStats performance=new PerformanceStats();
        long time,memory,available,storage,free,rx,tx;
        String error;
    }

    final Home home;
    final ExecutorService executor = Executors.newSingleThreadExecutor();
    Snapshot snapshot;
    boolean busy;
    long lastSample;

    TaskMonitor(Home home) { this.home = home; }

    boolean needed() {
        if (home.p.getBoolean("trayProcesses", false)) return true;
        for (Desk desk : home.desks)
            for (Desk.Pane pane : desk.panes)
                if (pane.getVisibility() == android.view.View.VISIBLE && pane.body instanceof TaskWindow)
                    return true;
        return false;
    }

    void update(boolean immediate) {
        long time = android.os.SystemClock.elapsedRealtime();
        if (executor.isShutdown() || busy || (!immediate && (!needed() || time-lastSample < 3000))) return;
        boolean allowRoot = home.p.getBoolean("taskRoot", false);
        busy = true;
        lastSample = time;
        executor.execute(() -> {
            Snapshot sampled;
            try {
                sampled=sample(allowRoot);
            } catch(RuntimeException e) {
                sampled=new Snapshot();
                sampled.performance.addMissingLinks();
                sampled.time=android.os.SystemClock.elapsedRealtime();
                sampled.error="Could not sample Android device stats.";
            }
            Snapshot next=sampled;
            home.runOnUiThread(() -> {
                busy = false;
                if (home.isDestroyed()) return;
                snapshot = next;
                for (Desk desk : home.desks) {
                    desk.status();
                    for (Desk.Pane pane : desk.panes)
                        if (pane.body instanceof TaskWindow) ((TaskWindow)pane.body).update(next);
                }
            });
        });
    }

    private Snapshot sample(boolean allowRoot) {
        Snapshot result = new Snapshot();
        ActivityManager.MemoryInfo ram = new ActivityManager.MemoryInfo();
        home.getSystemService(ActivityManager.class).getMemoryInfo(ram);
        result.memory = ram.totalMem;
        result.available = ram.availMem;
        try {
            StatFs disk = new StatFs(Environment.getDataDirectory().toString());
            result.storage = disk.getTotalBytes();
            result.free = disk.getAvailableBytes();
        } catch (RuntimeException ignored) {}
        result.rx = TrafficStats.getTotalRxBytes();
        result.tx = TrafficStats.getTotalTxBytes();
        result.performance.readDevice(home);
        if (!allowRoot) {
            result.performance.addMissingLinks();
            result.time=android.os.SystemClock.elapsedRealtime();
            return result;
        }

        try {
            Map<String, ApplicationInfo> packages = new HashMap<>();
            for (ApplicationInfo info : home.getPackageManager().getInstalledApplications(0))
                packages.put(info.packageName, info);
            List<String> rows = readRoot("cat /proc/stat /proc/net/dev; "
                    +"printf 'POSSIBLE %s\\n' \"$(cat /sys/devices/system/cpu/possible 2>/dev/null)\"; "
                    +"for item in /sys/class/net/*; do "
                    +"state=$(cat \"$item/operstate\" 2>/dev/null); "
                    +"printf 'STATE %s %s\\n' \"${item##*/}\" \"$state\"; "
                    +"carrier=$(cat \"$item/carrier\" 2>/dev/null) || continue; "
                    +"printf 'CARRIER %s %s\\n' \"${item##*/}\" \"$carrier\"; done; "
                    +"ps -A -o PID,UID,RSS,S,TIME,PCPU,NAME; true");
            for (String line : rows) {
                if (result.performance.readLine(line))continue;
                String[] fields=line.trim().split("\\s+",7);
                if (fields.length==7&&fields[0].matches("[0-9]+")){
                    try{result.processes.add(new ProcessRow(fields,packages));}
                    catch(NumberFormatException ignored){}
                }
            }
            if (result.processes.isEmpty()) result.error = "Android returned no readable processes.";
        } catch (Exception e) {
            result.error = "Process list unavailable. " + e.getMessage();
        }
        result.performance.addMissingLinks();
        result.time=android.os.SystemClock.elapsedRealtime();
        return result;
    }

    private static List<String> readRoot(String request) throws Exception {
        Process process = new ProcessBuilder("su", "-c", request).redirectErrorStream(true).start();
        process.getOutputStream().close();
        FutureTask<List<String>> reader = new FutureTask<>(() -> {
            ArrayList<String> lines = new ArrayList<>();
            try (BufferedReader output = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                for (String line; (line = output.readLine()) != null;) {
                    if (lines.size() < 6000) lines.add(line);
                }
            }
            if (process.waitFor() != 0)
                throw new IOException(lines.isEmpty() ? "Root command failed." : lines.get(lines.size()-1));
            return lines;
        });
        new Thread(reader, "SimpleShell-process-read").start();
        try {
            return reader.get(7, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IOException("Root request timed out.");
        } finally {
            process.destroy();
            reader.cancel(true);
        }
    }

    static boolean stoppable(Home home, ApplicationInfo app) {
        return app != null
                && app.uid / 100000 == android.os.Process.myUid() / 100000
                && app.uid % 100000 >= 10000
                && (app.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0
                && !home.getPackageName().equals(app.packageName)
                && app.packageName.matches("[a-zA-Z0-9_.]+");
    }

    boolean killable(ProcessRow row){
        return row.app!=null && row.pid>1 && row.pid!=android.os.Process.myPid()
                && row.uid/100000==android.os.Process.myUid()/100000 && row.uid%100000>=10000
                && !home.getPackageName().equals(row.app.packageName)
                && row.name.matches("[A-Za-z0-9_.$:-]+");
    }

    void prepareKill(ProcessRow row,Desk desk){
        if(!killable(row)||!home.p.getBoolean("taskRoot",false)){
            desk.toast("This row does not identify an app process that can be killed.");
            return;
        }
        if(executor.isShutdown())return;
        executor.execute(()->{
            try{
                String identity=identityCheck(row);
                String start=readRoot(identity+"; "+startTime(row.pid)).get(0).trim();
                if(!start.matches("[0-9]+"))throw new IOException("Process start time is unavailable.");
                home.runOnUiThread(()->{
                    if(!desk.isAttachedToWindow())return;
                    desk.ask("Kill "+row.name+"?",
                            "Send SIGKILL to PID "+row.pid+". Unsaved work may be lost. Android or the app may restart the process.",
                            "Kill process",()->kill(row,desk,start));
                });
            }catch(Exception e){home.runOnUiThread(()->desk.info("Process unavailable",String.valueOf(e.getMessage())));}
        });
    }

    private static String identityCheck(ProcessRow row){
        return "actual=$(ps -p "+row.pid+" -o UID,NAME | awk 'NR==2 {print $1 \" \" $2}'); "
                +"[ \"$actual\" = '"+row.uid+" "+row.name+"' ] || { echo 'Process changed or exited.'; exit 1; }";
    }

    private static String startTime(int pid){
        return "awk '{sub(/^.*\\) /,\"\"); print $20}' /proc/"+pid+"/stat";
    }

    private void kill(ProcessRow row,Desk desk,String start){
        if(!killable(row)||!home.p.getBoolean("taskRoot",false)||executor.isShutdown())return;
        executor.execute(()->{
            try{
                readRoot(identityCheck(row)+"; "
                        +"[ \"$("+startTime(row.pid)+")\" = '"+start+"' ] || { echo 'PID was reused.'; exit 1; }; "
                        +"kill -KILL "+row.pid);
                home.log("Task Manager","Killed "+row.name+" PID "+row.pid);
                home.runOnUiThread(()->{desk.toast("Killed PID "+row.pid);update(true);});
            }catch(Exception e){
                home.runOnUiThread(()->desk.info("Process was not killed",String.valueOf(e.getMessage())));
            }
        });
    }

    void stop(ApplicationInfo app, TaskWindow window) {
        if (!home.p.getBoolean("taskRoot",false) || !stoppable(home, app) || executor.isShutdown()) return;
        executor.execute(() -> {
            try {
                ApplicationInfo current = home.getPackageManager().getApplicationInfo(app.packageName, 0);
                if (!stoppable(home, current) || current.uid != app.uid) throw new IOException("App identity changed.");
                int user = current.uid / 100000;
                readRoot("am force-stop --user "+user+" '"+current.packageName+"'");
                home.log("Task Manager", "Stopped " + current.packageName);
                home.runOnUiThread(() -> {
                    window.desk.toast("Stopped " + current.loadLabel(home.getPackageManager()));
                    update(true);
                });
            } catch (Exception e) {
                home.runOnUiThread(() -> window.desk.info("Could not stop app", String.valueOf(e.getMessage())));
            }
        });
    }
}
