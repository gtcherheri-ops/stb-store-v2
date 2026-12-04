package com.gtc.homeguard;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Brings GTC Launcher to the front whenever an operator/stock launcher becomes the foreground home.
 * It only reacts to home apps, never to normal apps or system dialogs, and it does not disable the stock
 * launcher. No root or ADB: the user enables this service under Accessibility.
 */
public class GuardService extends AccessibilityService {
    private static final String TAG = "GtcHomeGuard";
    private static final String TARGET = "com.gtc.launcherx";
    private static final long DEBOUNCE_MS = 1500L;

    private Set<String> homePackages;
    private long lastLaunch;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        homePackages = loadHomePackages();
        Log.i(TAG, "connected; home apps=" + homePackages);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence name = event.getPackageName();
        if (name == null) return;
        String pkg = name.toString();
        if (pkg.equals(getPackageName()) || pkg.equals(TARGET)) return;
        if (homePackages == null) homePackages = loadHomePackages();
        if (!homePackages.contains(pkg)) return;

        long now = SystemClock.elapsedRealtime();
        if (now - lastLaunch < DEBOUNCE_MS) return;
        Intent intent = getPackageManager().getLaunchIntentForPackage(TARGET);
        if (intent == null) return;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(intent);
            lastLaunch = now;
            Log.i(TAG, "GTC brought to front after " + pkg);
        } catch (Exception e) {
            Log.w(TAG, "could not start GTC", e);
        }
    }

    private Set<String> loadHomePackages() {
        Set<String> result = new HashSet<>();
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> list = getPackageManager().queryIntentActivities(intent, 0);
        if (list != null) {
            for (ResolveInfo info : list) {
                if (info.activityInfo != null) result.add(info.activityInfo.packageName);
            }
        }
        return result;
    }

    @Override
    public void onInterrupt() {
    }
}
