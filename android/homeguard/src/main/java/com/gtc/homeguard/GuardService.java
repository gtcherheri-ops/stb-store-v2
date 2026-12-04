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
import android.view.accessibility.AccessibilityEvent;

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
            "com.gtc.launcherx", "com.gtc.launcherx6", "com.gtc.homelite", "com.gtc.appstorex"
    };
    /**
     * Operator packages that must NOT be overridden. On an unsubscribed Transvision/TVStorm box
     * (com.tvstorm.ott.trv) the launcher shows the "please sign in / subscription" gate; Home Guard
     * leaves that screen alone instead of fighting it. The user opens GTC manually from Home Guard.
     */
    private static final String[] IGNORED_PREFIXES = {"com.tvstorm.ott"};
    private static final long DEBOUNCE_MS = 1200L;
    private static final long WATCH_INTERVAL_MS = 5000L;

    static volatile boolean connected;
    static volatile String lastEvent = "-";
    static volatile String target;
    static volatile int launches;

    private Set<String> homePackages;
    private long lastLaunch;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (target == null) {
                String found = resolveTarget();
                if (found != null) {
                    target = found;
                    GtcLog.note(GuardService.this, "watch: GTC now installed " + found);
                    launch("watch-installed");
                }
            }
            handler.postDelayed(this, WATCH_INTERVAL_MS);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        homePackages = loadHomePackages();
        target = resolveTarget();
        GtcLog.note(this, "connected; home=" + homePackages + "; target=" + target);
        String defaultHome = defaultHomePackage();
        if (isIgnored(defaultHome)) {
            // Do not pull GTC over the operator's subscription gate: leave that screen visible.
            GtcLog.note(this, "connected; layar operator " + defaultHome
                    + " dibiarkan tampil, GTC dibuka manual");
        } else {
            // A TV often shows its stock launcher before this service is connected, so no window event
            // arrives. Bring GTC up shortly after connect; this covers boot and a service restart.
            handler.postDelayed(() -> launch("service-connect"), 1800L);
        }
        handler.removeCallbacks(watch);
        handler.postDelayed(watch, WATCH_INTERVAL_MS);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence name = event.getPackageName();
        if (name == null) return;
        String pkg = name.toString();
        lastEvent = pkg;
        if (isIgnored(pkg)) return;
        if (pkg.equals(getPackageName()) || pkg.equals(resolveTarget())) return;
        if (!isHomeLike(pkg)) return;
        launch(pkg);
    }

    private static boolean isIgnored(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String prefix : IGNORED_PREFIXES) {
            if (p.startsWith(prefix)) return true;
        }
        return false;
    }

    private String defaultHomePackage() {
        try {
            ResolveInfo info = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    PackageManager.MATCH_DEFAULT_ONLY);
            if (info != null && info.activityInfo != null) {
                return info.activityInfo.packageName;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private boolean isHomeLike(String pkg) {
        if (homePackages == null) homePackages = loadHomePackages();
        if (homePackages.contains(pkg)) return true;
        // Some operator launchers declare a custom home category, so also accept the usual names.
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.contains("launcher") || p.contains(".home") || p.contains("xstream")
                || p.contains("transvision") || p.contains("tvstorm");
    }

    private synchronized void launch(String why) {
        String pkg = target;
        if (pkg == null) pkg = resolveTarget();
        if (pkg == null) {
            GtcLog.note(this, "launch skipped: GTC not installed (why=" + why + ")");
            return;
        }
        target = pkg;
        long now = SystemClock.elapsedRealtime();
        if (now - lastLaunch < DEBOUNCE_MS) return;
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            target = null;
            GtcLog.note(this, "launch intent null for " + pkg);
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        lastLaunch = now;
        try {
            startActivity(intent);
            launches++;
            GtcLog.note(this, "GTC direct after " + why);
        } catch (Exception e) {
            GtcLog.note(this, "direct start failed: " + e);
        }
        // Second path: a PendingIntent from AlarmManager may start the activity where a background
        // start from the service is refused. Harmless when the direct start already won.
        try {
            PendingIntent pending = PendingIntent.getActivity(this, 100, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (alarms != null) alarms.set(AlarmManager.RTC, System.currentTimeMillis() + 600L, pending);
        } catch (Exception e) {
            GtcLog.note(this, "alarm fallback failed: " + e);
        }
    }

    private String resolveTarget() {
        for (String pkg : TARGETS) {
            if (getPackageManager().getLaunchIntentForPackage(pkg) != null) return pkg;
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

    @Override
    public void onInterrupt() {
    }
}
