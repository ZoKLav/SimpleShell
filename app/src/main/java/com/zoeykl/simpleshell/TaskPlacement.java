package com.zoeykl.simpleshell;

import android.content.ComponentName;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.Collections;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads task placement without modifying or moving any Android tasks. */
final class TaskPlacement {
    private static final Pattern ROOT = Pattern.compile("^RootTask id=\\d+.*?\\bdisplayId=(\\d+)(?:\\s|$)");
    private static final Pattern CHILD = Pattern.compile("^taskId=(\\d+):\\s+(\\S+).*?\\buserId=(\\d+)\\s+visible=(true|false)");
    private static final Pattern TOP = Pattern.compile("\\btopActivity=ComponentInfo\\{([^}]+)\\}");

    private static final Pattern EXIT_TIME=Pattern.compile(
            "^timestamp=(.{23}) pid=\\d+.*\\buser=(\\d+)$");
    private static final Pattern EXIT_REASON=Pattern.compile(
            "^process=(\\S+) reason=(\\d+) \\(([^)]+)\\)");

    static String inspect(ComponentName component, int user, int requested) {
        return snapshot(component,user,requested).describe(Collections.emptySet());
    }

    static Snapshot snapshot(ComponentName component,int user,int requested) {
        return read("am stack list", source -> parse(source,component,user,requested),new Snapshot(requested));
    }

    static String recentCrash(ComponentName component, int user, long since) {
        if (android.os.Build.VERSION.SDK_INT < 30) return "";
        String name=component.getPackageName();
        if (!name.matches("[A-Za-z0-9_.]+")) return "";
        return read("dumpsys -t 4 activity exit-info "+name, source -> {
            SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US);
            format.setLenient(false);
            Date timestamp=null;
            String line;
            while ((line=source.readLine())!=null) {
                String entry=line.trim();
                if (entry.startsWith("timestamp=")) {
                    Matcher match=EXIT_TIME.matcher(entry);
                    timestamp=match.matches()&&Integer.toString(user).equals(match.group(2))
                            ?format.parse(match.group(1),new ParsePosition(0)):null;
                } else if (timestamp!=null&&timestamp.getTime()>=since&&entry.startsWith("process=")) {
                    Matcher match=EXIT_REASON.matcher(entry);
                    if (!match.find()) continue;
                    if (!name.equals(match.group(1))&&!match.group(1).startsWith(name+":")) continue;
                    int reason=Integer.parseInt(match.group(2));
                    if (reason==android.app.ApplicationExitInfo.REASON_CRASH
                            || reason==android.app.ApplicationExitInfo.REASON_CRASH_NATIVE
                            || reason==android.app.ApplicationExitInfo.REASON_ANR)
                        return "Android recorded an app exit during this launch ("+match.group(3)+").";
                }
            }
            return "";
        },"");
    }

    private interface Inspection<T> {
        T read(BufferedReader source) throws IOException;
    }

    private static <T> T read(String args,Inspection<T> inspection,T unavailable) {
        Process process = null;
        FutureTask<T> read = null;
        try {
            process = new ProcessBuilder("su", "-c", args).redirectErrorStream(true).start();
            process.getOutputStream().close();
            Process command = process;
            read = new FutureTask<>(() -> {
                try (BufferedReader output = new BufferedReader(new InputStreamReader(command.getInputStream()))) {
                    return inspection.read(output);
                }
            });
            new Thread(read, "SimpleShell-host-inspection").start();
            return read.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return unavailable;
        } finally {
            if (process != null) process.destroy();
            if (read != null) read.cancel(true);
        }
    }

    static final class Snapshot {
        final int display;
        final Map<String,String> hosted=new LinkedHashMap<>();
        final Map<String,String> elsewhere=new LinkedHashMap<>();
        boolean recognized, visibleOnMain;

        Snapshot(int display){this.display=display;}

        String describe(Set<String> priorTasks){
            StringBuilder detail=new StringBuilder("Display ").append(display).append(": ");
            if(!recognized)return detail.append("task placement unavailable.").toString();
            if(hosted.isEmpty()&&elsewhere.isEmpty())
                return detail.append("no task for this app appeared in the task list.").toString();

            detail.append(hosted.isEmpty()?"no matching task.":String.join(", ",hosted.values())+".");
            for(Map.Entry<String,String> match:elsewhere.entrySet()){
                detail.append(priorTasks.contains(match.getKey())?" Previously hosted task now elsewhere: "
                        :" Other matching task: ").append(match.getValue()).append('.');
            }
            return detail.toString();
        }
    }

    private static Snapshot parse(BufferedReader source,ComponentName component,int user,int requested)
            throws IOException {
        Snapshot snapshot=new Snapshot(requested);
        int display=-1;
        String line;
        while((line=source.readLine())!=null){
            String entry=line.trim();
            Matcher root=ROOT.matcher(entry);
            if(root.find()){
                display=Integer.parseInt(root.group(1));
                snapshot.recognized=true;
                continue;
            }
            if(entry.startsWith("RootTask"))display=-1;
            Matcher task=CHILD.matcher(entry);
            if(display<0||!task.find()||!Integer.toString(user).equals(task.group(3)))continue;
            ComponentName base=ComponentName.unflattenFromString(task.group(2));
            Matcher top=TOP.matcher(entry);
            ComponentName actualTop=top.find()?ComponentName.unflattenFromString(top.group(1)):null;
            if(!samePackage(component,base)&&!samePackage(component,actualTop))continue;

            String id=task.group(1);
            boolean visible="true".equals(task.group(4));
            if(display==android.view.Display.DEFAULT_DISPLAY&&visible
                    &&samePackage(component,actualTop==null?base:actualTop))snapshot.visibleOnMain=true;
            String summary="task "+id+" on display "+display
                    +(visible?" (visible root task)":" (hidden root task)");
            if(samePackage(component,actualTop))summary+=" with "+actualTop.flattenToShortString();
            (display==requested?snapshot.hosted:snapshot.elsewhere).put(id,summary);
        }
        return snapshot;
    }
    private static boolean samePackage(ComponentName requested, ComponentName actual) {
        return actual != null && requested.getPackageName().equals(actual.getPackageName());
    }
}
