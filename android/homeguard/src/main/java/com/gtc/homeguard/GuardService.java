package com.gtc.homeguard;

import android.accessibilityservice.AccessibilityService;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Brings GTC Launcher to the front whenever an operator/stock launcher becomes the foreground home.
 * It only reacts to home-like apps, never to normal apps or system dialogs, and it does not disable the
 * stock launcher. No root or ADB: the user enables this service under Accessibility.
 */
public class GuardService extends AccessibilityService {
    static final String[] TARGETS = {
            "com.gtc.launcherx", "com.gtc.launcherx6", "com.gtc.appstorex"
    };
    private static final String TAG = "GtcHomeGuard";
    private static final long DEBOUNCE_MS = 1200L;

    static volatile boolean connected;
    static volatile String lastEvent = "-";
    static volatile String target = null;
    static volatile int launches;

    private Set<String> homePackages;
    private long lastLaunch;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        homePackages = loadHomePackages();
        target = resolveTarget();
        note("connected; home=" + homePackages + "; target=" + target);
        // A TV often shows its stock launcher before this service is connected, so no window event
        // arrives. Bring GTC up shortly after connect; this covers boot and a service restart.
        handler.postDelayed(() -> launch("service-connect"), 1800L);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        CharSequence name = event.getPackageName();
        if (name == null) return;
        String pkg = name.toString();
        lastEvent = pkg;
        if (pkg.equals(getPackageName()) || pkg.equals(resolveTarget())) return;
        if (!isHomeLike(pkg)) return;
        launch(pkg);
    }

    private boolean isHomeLike(String pkg) {
        if (homePackages == null) homePackages = loadHomePackages();
        if (homePackages.contains(pkg)) return true;
        // Some operator launchers declare a custom home category, so also accept the usual names.
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.contains("launcher") || p.contains(".home") || p.contains("xstream")
                || p.contains("transvision");
    }

    private synchronized void launch(String why) {
        String pkg = resolveTarget();
        if (pkg == null) {
            note("GTC belum terinstall (target kosong)");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastLaunch < DEBOUNCE_MS) return;
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            target = null;
            note("launch intent null for " + pkg);
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        lastLaunch = now;
        try {
            startActivity(intent);
            launches++;
            note("GTC direct after " + why);
        } catch (Exception e) {
            note("direct start failed: " + e);
        }
        // Second path: a PendingIntent from AlarmManager may start the activity where a background
        // start from the service is refused. Harmless when the direct start already won.
        try {
            PendingIntent pending = PendingIntent.getActivity(this, 100, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (alarms != null) alarms.set(AlarmManager.RTC, System.currentTimeMillis() + 600L, pending);
        } catch (Exception e) {
            note("alarm fallback failed: " + e);
        }
    }

    private String resolveTarget() {
        if (target != null) return target;
        for (String pkg : TARGETS) {
            if (getPackageManager().getLaunchIntentForPackage(pkg) != null) {
                target = pkg;
                return pkg;
            }
        }
        return null;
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

    private void note(String message) {
        Log.i(TAG, message);
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            File log = new File(dir, "guard.log");
            String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + message + "\n";
            try (FileWriter writer = new FileWriter(log, true)) {
                writer.write(line);
            }
            if (log.length() > 64 * 1024) log.delete();
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onInterrupt() {
    }
}
