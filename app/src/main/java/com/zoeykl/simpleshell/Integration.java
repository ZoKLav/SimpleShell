package com.zoeykl.simpleshell;

import android.app.NotificationManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Integration {
    static final String FILES = "com.zoeykl.simpleshell.action.OPEN_FILES";
    static final String PANEL = "com.zoeykl.simpleshell.action.OPEN_CONTROL_PANEL";
    static final String LISTENER = "android.service.notification.NotificationListenerService";

    static ComponentName listener(Context context) {
        return new ComponentName(context, Notices.class);
    }

    static boolean allowed(Context context) {
        return context.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(listener(context));
    }

    static String notificationStatus(Context context) {
        boolean grant = allowed(context);
        return (grant ? "Access granted" : "Access off") + "  •  "
                + (Notices.service == null ? "Listener disconnected" : "Listener connected");
    }

    static void notificationSettings(Desk desk) {
        Home home = desk.h;
        if (Build.VERSION.SDK_INT >= 30) {
            Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener(home).flattenToString());
            try {
                home.startActivity(detail);
                home.log("Notifications", "Opened SimpleShell listener settings");
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                home.log("Notifications", "Listener details unavailable on this OS");
            }
        }
        try {
            home.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            home.log("Notifications", "Opened system listener list");
        } catch (ActivityNotFoundException | SecurityException e) {
            home.log("Notifications", "System listener settings unavailable");
            desk.info("Notification access", "Android did not open notification access settings. The Android integration page has a root grant for the SimpleShell listener.");
        }
    }

    static void setup(Control control) {
        Desk desk = control.d;
        Home home = desk.h;
        control.sub(notificationStatus(home));
        control.action("Request notification access", "Open Android settings for SimpleShell’s listener.", () -> notificationSettings(desk));
        boolean grant = allowed(home);
        control.action(grant ? "Revoke notification access via root" : "Grant notification access via root",
                "Change access for the SimpleShell listener and this Android user.", () -> desk.ask(
                "Notification listener", grant ? "Revoke SimpleShell’s notification access?"
                        : "Allow SimpleShell to read and dismiss Android notifications for this user?",
                grant ? "Revoke" : "Grant", () -> home.runRoot(() -> {
                    Privileged.notificationAccess(home, !grant);
                    boolean effective = allowed(home);
                    if (effective) NotificationListenerService.requestRebind(listener(home));
                    return notificationStatus(home) + (effective != !grant ? "\nAndroid did not apply the requested state." : "");
                })));
        control.action("Reconnect listener", "Refresh access status and ask Android to bind the service.", () -> {
            if (allowed(home)) NotificationListenerService.requestRebind(listener(home));
            home.log("Notifications", notificationStatus(home));
            control.showPage(control.selected);
        });
        boolean storage = Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                : home.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        control.action("Shared storage    " + (storage ? "On" : "Off"), "Request file access or choose a folder for SimpleFiles.", () -> {
            if (Build.VERSION.SDK_INT < 30 && !storage)
                home.requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, 33);
            else Explorer.access(desk);
        });
        control.action("Bind a desktop widget", "Choose a provider and request Android’s widget binding approval.", home::pick);
        control.action("Request Home role", "Open Android’s Home chooser.", home::requestHome);
        control.action("Advertised intents", "View or copy SimpleShell’s activity, service and startup declarations.", () -> advertise(desk));
    }

    static void advertise(Desk desk) {
        String name = desk.h.getPackageName();
        String details = "Activity  " + name + "/.Home\n"
                + Intent.ACTION_MAIN + "  •  LAUNCHER\n"
                + Intent.ACTION_MAIN + "  •  HOME, DEFAULT\n"
                + FILES + "  •  DEFAULT\n"
                + PANEL + "  •  DEFAULT\n\n"
                + "Notification service  " + listener(desk.h).flattenToShortString() + "\n"
                + LISTENER + "\n"
                + "Android binding permission  android.permission.BIND_NOTIFICATION_LISTENER_SERVICE\n\n"
                + "Startup receiver  " + name + "/.Startup\n"
                + Intent.ACTION_BOOT_COMPLETED + "\n"
                + (desk.h.p.getBoolean("boot", false) ? "Enabled" : "Disabled")
                + "  •  System broadcasts only\n\n"
                + "Optional access  •  Notifications, shared storage, widget binding and Android Home\n"
                + "Manifest declarations  •  Network status and installed app discovery";
        TextView view = desk.label(details, 14);
        view.setTextIsSelectable(true);
        LinearLayout body = desk.row(true);
        body.addView(view);
        body.addView(desk.button("Copy intent declarations", () -> {
            ClipboardManager clipboard = desk.h.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("SimpleShell intents", details));
            desk.toast("Intent declarations copied.");
        }));
        desk.sheet("Advertised intents", body, "Close", null);
    }

    static boolean handle(Home home, Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        if (!FILES.equals(action) && !PANEL.equals(action)) return false;
        home.main.post(() -> {
            if (home.isFinishing() || home.isDestroyed()) return;
            home.log("Intent", action);
            home.main.hideSheet();
            if (FILES.equals(action)) home.main.files();
            else home.main.settings();
        });
        return true;
    }
}
