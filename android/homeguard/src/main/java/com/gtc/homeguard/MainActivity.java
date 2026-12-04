package com.gtc.homeguard;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String BUNDLED_PACKAGE = "com.gtc.launcherx6";
    private static final String BUNDLED_APK_NAME = "GTC-Launcher-A6-v2.0.7.apk";
    private static final String BUNDLED_SHA256 =
            "800aaa4a013ab3212c4a5cfc01c4f1f2d844577877b54f4ecb6212febc3eb4a5";
    private static volatile String apkInfo = "-";

    private TextView status;
    private TextView detail;
    private TextView installState;
    private TextView logView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);
        detail = findViewById(R.id.detail);
        installState = findViewById(R.id.installState);
        logView = findViewById(R.id.log);
        GtcLog.note(this, "start on Android " + Build.VERSION.RELEASE + " API " + Build.VERSION.SDK_INT
                + " (" + Build.MANUFACTURER + " " + Build.MODEL + ")");

        Button install = findViewById(R.id.installGtc);
        install.setOnClickListener(v -> installBundledGtc());

        Button enable = findViewById(R.id.enable);
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button test = findViewById(R.id.test);
        test.setOnClickListener(v -> openGtc());

        Button open = findViewById(R.id.openGtc);
        open.setOnClickListener(v -> openGtc());
    }

    /**
     * Installs the GTC Launcher APK shipped inside this app. Publishes it to Downloads first (the same
     * route a browser download uses), then falls back to a private content provider and finally to a
     * PackageInstaller session.
     */
    private void installBundledGtc() {
        GtcLog.note(this, "install: button pressed");
        if (isGtcInstalled()) {
            GtcLog.note(this, "install: GTC already installed, opening it");
            openGtc();
            return;
        }
        // No per-app permission check here: with targetSdk 25 the installer uses the box-wide
        // "Unknown sources" toggle instead of the per-app permission that TV settings often hide.
        GtcLog.note(this, "install: canRequestPackageInstalls=" + canInstallPackages()
                + " targetSdk=" + getApplicationInfo().targetSdkVersion);
        Toast.makeText(this, "Menyiapkan GTC Launcher...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final File apk = BundledApk.ensure(this);
            final String hash = ApkHash.of(apk);
            final boolean intact = BUNDLED_SHA256.equals(hash);
            runOnUiThread(() -> {
                if (apk == null) {
                    GtcLog.note(this, "install: bundled APK missing in assets");
                    Toast.makeText(this, "APK GTC tidak ada di dalam app", Toast.LENGTH_LONG).show();
                    return;
                }
                apkInfo = apk.length() + " B, " + shortHash(hash) + (intact ? " ✓" : " ✗");
                GtcLog.note(this, "install: apk ready " + apk.length() + " bytes sha256=" + hash
                        + " expected=" + BUNDLED_SHA256 + " match=" + intact);
                if (!intact) {
                    Toast.makeText(this, "APK bundel rusak saat disalin, mencoba ulang...",
                            Toast.LENGTH_LONG).show();
                    new Thread(() -> {
                        BundledApk.reset(this);
                        final File again = BundledApk.ensure(this);
                        final String h2 = ApkHash.of(again);
                        runOnUiThread(() -> {
                            apkInfo = (again == null ? "?" : again.length() + " B") + ", "
                                    + shortHash(h2) + (BUNDLED_SHA256.equals(h2) ? " ✓" : " ✗");
                            GtcLog.note(this, "install: retry sha256=" + h2);
                            if (again != null) launchInstall(again);
                        });
                    }, "apk-recopy").start();
                    return;
                }
                launchInstall(apk);
            });
        }, "apk-copy").start();
    }

    private void launchInstall(File apk) {
        Uri media = MediaStoreApk.publish(this, apk, BUNDLED_APK_NAME);
        if (media != null && startInstallerIntent(media, "downloads")) return;
        if (startInstallerIntent(ApkProvider.uriFor(getPackageName()), "provider")) return;
        startInstallerSession(apk);
    }

    private static String shortHash(String hash) {
        return hash == null ? "?" : hash.substring(0, Math.min(10, hash.length()));
    }

    private boolean startInstallerIntent(Uri uri, String via) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
            GtcLog.note(this, "install: installer opened via " + via + " " + uri);
            return true;
        } catch (ActivityNotFoundException e) {
            GtcLog.note(this, "install: no installer activity via " + via);
        } catch (SecurityException e) {
            GtcLog.note(this, "install: blocked by policy via " + via + " " + e);
            openUnknownSourcesSettings();
            return true;
        } catch (Exception e) {
            GtcLog.note(this, "install: VIEW failed via " + via + " " + e);
        }
        return false;
    }

    private void openUnknownSourcesSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void startInstallerSession(File apk) {
        try {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(BUNDLED_PACKAGE);
            int id = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(id)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("gtc", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    session.fsync(out);
                }
                Intent result = new Intent(this, InstallResultReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                PendingIntent pending = PendingIntent.getBroadcast(this, id, result, flags);
                session.commit(pending.getIntentSender());
                GtcLog.note(this, "install: session " + id + " committed");
            }
        } catch (Exception e) {
            GtcLog.note(this, "install: session failed " + e);
            Toast.makeText(this, "Installer sistem menolak: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openGtc() {
        String target = resolveTarget();
        if (target == null) {
            Toast.makeText(this, "GTC Launcher belum terinstall", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = getPackageManager().getLaunchIntentForPackage(target);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
        }
    }

    private String resolveTarget() {
        for (String pkg : GuardService.TARGETS) {
            if (getPackageManager().getLaunchIntentForPackage(pkg) != null) return pkg;
        }
        return null;
    }

    private boolean isGtcInstalled() {
        return resolveTarget() != null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        boolean enabled = isServiceEnabled();
        status.setText(enabled
                ? (GuardService.connected ? "Status: AKTIF ✓ (service jalan)" : "Status: aktif, service belum jalan")
                : "Status: Home Guard belum aktif");

        String target = resolveTarget();
        boolean gtc = target != null;
        installState.setText(gtc
                ? "GTC Launcher: terinstall (" + target + ")"
                : "GTC Launcher: BELUM terinstall — tekan tombol 1 di atas");
        installState.setTextColor(gtc ? 0xFF4FD1FF : 0xFFFFC24B);

        detail.setText("Home Guard v" + versionName() + " • Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nAPK bundel: " + apkInfo
                + "\nTerakhir terdeteksi: " + GuardService.lastEvent
                + "\nJumlah GTC dibawa ke depan: " + GuardService.launches);
        logView.setText(GtcLog.read(this, 16));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private boolean isServiceEnabled() {        ComponentName service = new ComponentName(this, GuardService.class);
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        String needle = service.flattenToString();
        String shortNeedle = service.flattenToShortString();
        for (String part : enabled.split(":")) {
            if (part.equalsIgnoreCase(needle) || part.equalsIgnoreCase(shortNeedle)) return true;
        }
        return false;
    }

    private boolean canInstallPackages() {
        if (Build.VERSION.SDK_INT < 26) return true;
        return getPackageManager().canRequestPackageInstalls();
    }
}
