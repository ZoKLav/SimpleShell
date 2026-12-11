package com.zoeykl.simpleshell;

import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import java.util.*;

final class Program {
    static final String ANDROID_SETTINGS = "com.android.settings";
    static final String SETTINGS_KEY = "@android-settings";
    static final String BROWSER_KEY = "@browser";

    final ResolveInfo presentation;
    final Intent route;
    final ComponentName component;
    final String title;
    final String key;

    private Program(PackageManager manager, ResolveInfo info, Intent launch, String key) {
        presentation = info;
        component = component(info);
        route = new Intent(launch).setComponent(component);
        title = BROWSER_KEY.equals(key) ? "Browser" : info.loadLabel(manager).toString();
        this.key = key == null ? component.flattenToString() : key;
    }

    boolean internalBrowser() { return BROWSER_KEY.equals(key); }

    boolean prefersLandscape() {
        switch (presentation.activityInfo.screenOrientation) {
            case ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:
            case ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
            case ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE:
            case ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE:
                return true;
            default:
                return false;
        }
    }

    Intent launchIntent() {
        return new Intent(route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    Drawable icon(PackageManager manager) {
        return internalBrowser() ? android.content.res.Resources.getSystem().getDrawable(android.R.drawable.ic_menu_compass,null) : presentation.loadIcon(manager);
    }

    String packageName() {
        return component.getPackageName();
    }

    static ComponentName component(ResolveInfo info) {
        return new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
    }

    private static boolean auxiliary(ComponentName component) {
        String name = component.getClassName().toLowerCase(Locale.ROOT);
        return name.endsWith(".fallbackhome")
                || name.endsWith(".webxrcustomtabactivity");
    }

    private static boolean canLaunch(PackageManager manager, ResolveInfo info, String owner) {
        if (info == null || info.activityInfo == null) return false;
        ActivityInfo activity = info.activityInfo;
        return activity.exported && activity.enabled && activity.applicationInfo.enabled
                && !"android".equals(activity.packageName) && !owner.equals(activity.packageName)
                && (activity.permission == null || manager.checkPermission(activity.permission, owner)
                    == PackageManager.PERMISSION_GRANTED)
                && !auxiliary(component(info));
    }

    static List<Program> discover(Home home) {
        PackageManager manager = home.getPackageManager();
        String owner = home.getPackageName();
        LinkedHashMap<ComponentName, Program> result = new LinkedHashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : manager.queryIntentActivities(launcher, 0)) {
            if (!canLaunch(manager, info, owner)) continue;
            ComponentName name = component(info);
            result.put(name, new Program(manager, info, launcher, null));
        }
        if(manager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)){
            Intent tv=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            for(ResolveInfo info:manager.queryIntentActivities(tv,0)){
                if(!canLaunch(manager,info,owner))continue;
                ComponentName name=component(info);
                result.putIfAbsent(name,new Program(manager,info,tv,null));
            }
        }

        Intent settings = new Intent(Settings.ACTION_SETTINGS);
        ResolveInfo settingsInfo = manager.resolveActivity(settings, PackageManager.MATCH_DEFAULT_ONLY);
        if (canLaunch(manager, settingsInfo, owner)) {
            Program actual = new Program(manager, settingsInfo, settings, SETTINGS_KEY);
            result.put(actual.component, actual);
        }

        Intent browser = new Intent(home, Home.class);
        ResolveInfo shell = manager.resolveActivity(browser, 0);
        if (shell != null) {
            result.put(component(shell), new Program(manager, shell, browser, BROWSER_KEY));
        }

        ArrayList<Program> programs = new ArrayList<>(result.values());
        programs.sort(Comparator.comparing(p -> p.title, String.CASE_INSENSITIVE_ORDER));
        return programs;
    }

    static String migrateKey(String stored, List<Program> programs) {
        if("@quest-browser".equals(stored))return BROWSER_KEY;
        ComponentName old = ComponentName.unflattenFromString(stored);
        if (old == null) return stored;
        for (Program program : programs) if (program.component.equals(old)) return program.key;
        String replacement = "";
        if (ANDROID_SETTINGS.equals(old.getPackageName()) && old.getClassName().endsWith(".FallbackHome"))
            replacement = SETTINGS_KEY;
        if (!replacement.isEmpty()) {
            for (Program program : programs) if (replacement.equals(program.key)) return replacement;
        }
        return stored;
    }

    static void migrateSavedEntries(SharedPreferences prefs, List<Program> programs) {
        SharedPreferences.Editor changes = prefs.edit();
        for (String collection : new String[]{"desktop", "pins", "hiddenPrograms"}) {
            Set<String> old = prefs.getStringSet(collection, Collections.emptySet());
            Set<String> next = new LinkedHashSet<>();
            for (String stored : old) next.add(migrateKey(stored, programs));
            if (!next.equals(old)) changes.putStringSet(collection, next);
        }
        String before = prefs.getString("recent", "");
        Set<String> recent = new LinkedHashSet<>();
        for (String stored : before.split(",")) {
            if (!stored.isEmpty()) recent.add(migrateKey(stored, programs));
        }
        String after = String.join(",", recent);
        if (!before.equals(after)) changes.putString("recent", after);
        String layout = prefs.getString("desktopLayout", "");
        if (!layout.isEmpty()) try {
            org.json.JSONArray shortcuts = new org.json.JSONArray(layout);
            boolean updated = false;
            for (int i = 0; i < shortcuts.length(); i++) {
                org.json.JSONObject item = shortcuts.getJSONObject(i);
                if (!"app".equals(item.optString("kind"))) continue;
                String target = item.optString("target");
                String migrated = migrateKey(target, programs);
                if (!migrated.equals(target)) {
                    item.put("target", migrated);
                    item.put("id", "app:" + migrated);
                    updated = true;
                }
            }
            if (updated) changes.putString("desktopLayout", shortcuts.toString());
        } catch (org.json.JSONException ignored) {}
        changes.apply();
    }

    String shellOptions() {
        StringBuilder options = new StringBuilder(" -a ").append(quote(route.getAction()));
        if (route.getCategories() != null)
            for (String category : route.getCategories()) options.append(" -c ").append(quote(category));
        if (route.getDataString() != null) options.append(" -d ").append(quote(route.getDataString()));
        return options.append(" -n ").append(quote(component.flattenToString())).toString();
    }

    private static String quote(String argument) {
        return "'" + argument.replace("'", "'\\''") + "'";
    }
}
