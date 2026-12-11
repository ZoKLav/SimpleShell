package com.zoeykl.simpleshell;

import android.content.*;
import android.os.*;

public final class Startup extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;
        PendingResult result=goAsync();
        new Thread(()->{
            try{
                if(c.getSharedPreferences("prefs",0).getBoolean("boot",false))
                    Privileged.boot(android.os.Process.myUid()/100000);
            }catch(Exception e){android.util.Log.w("SimpleShell","Startup unavailable",e);}
            finally{result.finish();}
        },"SimpleShellStartup").start();
    }
}
