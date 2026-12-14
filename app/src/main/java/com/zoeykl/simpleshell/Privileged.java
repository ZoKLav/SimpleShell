package com.zoeykl.simpleshell;

import android.content.*;
import android.graphics.Rect;
import java.io.*;
import java.util.concurrent.*;

final class Privileged {
    private static String command(String request) throws Exception {
        Process p=new ProcessBuilder("su","-c",request).redirectErrorStream(true).start();
        try {
            p.getOutputStream().close();
            if(!p.waitFor(24,TimeUnit.SECONDS)) throw new IOException("Root request timed out");
            BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder result=new StringBuilder();
            for(String line;(line=in.readLine())!=null;) result.append(line).append('\n');
            if(p.exitValue()!=0) throw new IOException("su returned "+p.exitValue()+" "+result);
            return result.toString().trim();
        } finally { p.destroy(); }
    }
    static void batterySaver(boolean enabled)throws Exception{
        command("cmd power set-mode "+(enabled?1:0));
    }
    private static String safe(String component) throws IOException {
        if(component==null || !component.matches("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+"))
            throw new IOException("No valid component. Use Android Home settings.");
        return "'"+component+"'";
    }
    private static String current(int user) throws Exception {
        String s=command("cmd package resolve-activity --brief --user "+user+" -a android.intent.action.MAIN -c android.intent.category.HOME");
        String name=s.substring(s.lastIndexOf('\n')+1);
        safe(name);
        return name;
    }
    static String home(Home h,boolean restore) throws Exception {
        int user=Integer.parseInt(command("am get-current-user"));
        if(user!=android.os.Process.myUid()/100000) throw new IOException("Active user differs from app user.");
        String now=current(user), key="priorHome"+user;
        String self=new ComponentName(h,Home.class).flattenToShortString();
        String target=restore?h.p.getString(key,null):self;
        String arg=safe(target);
        if(ComponentName.unflattenFromString(self).equals(ComponentName.unflattenFromString(now)) && !restore)
            return "SimpleShell already resolves Android Home.";
        if(!restore){
            if(now.startsWith("android/") || now.contains("ResolverActivity"))
                throw new IOException("No fixed previous Home. Use Android Home settings.");
            if(!h.p.edit().putString(key,now).commit()) throw new IOException("Could not save previous Home.");
        }
        String result;
        try{result=command("cmd package set-home-activity --user "+user+" "+arg);}
        catch(IOException e){
            if(e.getMessage()!=null&&e.getMessage().contains("Failed to set default home"))return
                "Android rejected the Home role change. Current Android Home: "+current(user)+
                "\n\nYou can also check the Android Home chooser.";
            throw e;
        }
        return result+"\nAndroid Home now resolves to "+current(user)+"\nPrevious selection: "+now+".";
    }
    static void notificationAccess(Home home,boolean grant) throws Exception {
        int user=android.os.Process.myUid()/100000;
        String component=safe(Integration.listener(home).flattenToString());
        command("cmd notification "+(grant?"allow_listener":"disallow_listener")+" "+component+" "+user);
    }
    static String resize(int id,Rect r) throws Exception {
        if(id<0) throw new IOException("No task ID");
        return command("am task resize "+id+" "+r.left+" "+r.top+" "+r.right+" "+r.bottom);
    }
    static void boot(int user) throws Exception {
        command("am start --user "+user+" -n com.zoeykl.simpleshell/.Home");
    }
    static String tasks() throws Exception {
        return command("dumpsys activity activities | grep -E 'Task\\{|topResumedActivity' | head -35 | cut -c1-145");
    }
}
