package com.zoeykl.simpleshell;

import android.service.notification.*;
import java.util.*;

public final class Notices extends NotificationListenerService {
    static Notices service;
    static Runnable refresh;
    static java.util.function.Consumer<Boolean> connection;
    static final Map<String,StatusBarNotification> items = new LinkedHashMap<>();
    private void changed() { if(refresh!=null) refresh.run(); }
    public void onListenerConnected(){
        android.util.Log.i("SimpleShell","Notification listener connected");
        service=this;
        if(connection!=null)connection.accept(true);
        items.clear();
        StatusBarNotification[] list=getActiveNotifications();
        if(list!=null) for(StatusBarNotification n:list) items.put(n.getKey(),n);
        changed();
    }
    public void onListenerDisconnected(){ android.util.Log.i("SimpleShell","Notification listener disconnected"); clear(); }
    public void onDestroy(){ clear(); super.onDestroy(); }
    private void clear(){ if(service==this){service=null;items.clear();if(connection!=null)connection.accept(false);changed();} }
    public void onNotificationPosted(StatusBarNotification n){ items.put(n.getKey(),n); changed(); }
    public void onNotificationRemoved(StatusBarNotification n){ items.remove(n.getKey()); changed(); }
}
